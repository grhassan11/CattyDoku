package com.tm.meow.sudoku.puzzle.data.ads

import android.app.Activity
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAd
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.data.platform.CurrentActivityProvider
import com.tm.meow.sudoku.puzzle.di.MainDispatcher
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.SplashAppOpenAdRepository
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFormat
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFunnelTracker
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * GMA Next-Gen splash app-open slot: own units ([BuildConfig.ADMOB_SPLASH_FIRST_APP_OPEN_ID] on a first session,
 * [BuildConfig.ADMOB_SPLASH_LATER_APP_OPEN_ID] afterwards), own held ad. Never shared with the resume ad ([AppOpenAdRepositoryImpl]).
 * After [abandon] a held ad is destroyed, a late load is destroyed on arrival, and a pending [show] is released.
 * Main-thread use; fields are @Volatile because load callbacks may arrive on another thread.
 */
@Singleton
class SplashAppOpenAdRepositoryImpl @Inject constructor(
    private val status: AdsSdkStatus,
    private val activities: CurrentActivityProvider,
    private val tracker: AdSessionTracker,
    private val consent: ConsentRepository,
    @MainDispatcher private val main: CoroutineDispatcher,
    private val crash: CrashReporter,
    analytics: AnalyticsLogger,
) : SplashAppOpenAdRepository {

    private val funnel = AdFunnelTracker(analytics, crash)

    @Volatile private var ad: AppOpenAd? = null
    @Volatile private var loadedAtMs: Long = 0L
    @Volatile private var loading = false

    /** Splash wait over: nothing may show any more until the next [load]. */
    @Volatile private var abandoned = false

    /** Load generation: a callback from an older load (before an abandon / newer load) is destroyed, never kept. */
    @Volatile private var generation = 0

    /** Completed when the pending show ends (dismissed / failed / released by [abandon]). */
    @Volatile private var pendingResult: CompletableDeferred<AdShowResult>? = null
    @Volatile private var displayed = false

    override fun load(firstSession: Boolean) {
        abandoned = false
        if (!consent.state.value.canRequestAds) {
            dbg("load skip: no consent")
            return
        }
        val unitId = if (firstSession) BuildConfig.ADMOB_SPLASH_FIRST_APP_OPEN_ID else BuildConfig.ADMOB_SPLASH_LATER_APP_OPEN_ID
        if (!status.isInitialized.value || unitId.contains(PLACEHOLDER_MARK)) {
            dbg("load skip: sdkInit=${status.isInitialized.value} placeholder=${unitId.contains(PLACEHOLDER_MARK)}")
            return
        }
        if (loading || ad != null) {
            dbg("load skip: loading=$loading held=${ad != null}")
            return
        }
        loading = true
        val gen = ++generation
        val requestMs = tracker.now()
        crash.log("splash_app_open: request first_session=$firstSession")
        funnel.requested(AdFormat.APP_OPEN)
        try {
            AppOpenAd.load(
                AdRequest.Builder(unitId).build(),
                object : AdLoadCallback<AppOpenAd> {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        funnel.loaded(AdFormat.APP_OPEN, tracker.now() - requestMs)
                        if (gen != generation || abandoned || !consent.state.value.canRequestAds) {
                            // Splash already over (or consent withdrawn): a late ad is never shown.
                            dbg("late / disallowed ad destroyed (abandoned=$abandoned)")
                            crash.log("splash_app_open: late ad destroyed")
                            if (gen == generation) loading = false
                            safeDestroy(ad)
                            return
                        }
                        this@SplashAppOpenAdRepositoryImpl.ad = ad
                        loadedAtMs = tracker.now()
                        loading = false
                        dbg("loaded")
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        if (gen == generation) loading = false
                        funnel.failed(AdFormat.APP_OPEN, adError.code.toString(), tracker.now() - requestMs)
                        dbg("load failed: ${adError.code} ${adError.message}")
                    }
                },
            )
        } catch (t: Throwable) {
            dbg("load threw: $t")
            crash.recordNonFatal(t, "splash_appopen.load")
            loading = false
        }
    }

    override fun isLoading(): Boolean = loading

    override fun readyAdAgeMs(): Long? = if (ad == null || abandoned) null else tracker.now() - loadedAtMs

    override suspend fun show(): AdShowResult {
        val taken = ad ?: run {
            dbg("show NOT_READY: no held ad")
            return AdShowResult.NOT_READY
        }
        ad = null // single-use: consumed even if the show fails
        if (abandoned) {
            safeDestroy(taken)
            return AdShowResult.FAILED
        }
        return try {
            withContext(main) {
                val activity = awaitResumedActivity()
                if (activity == null || abandoned) {
                    dbg("show FAILED: no RESUMED activity within ${RESUME_WAIT_MS}ms (abandoned=$abandoned)")
                    safeDestroy(taken)
                    return@withContext AdShowResult.FAILED
                }
                val result = CompletableDeferred<AdShowResult>()
                displayed = false
                pendingResult = result
                taken.adEventCallback = object : AppOpenAdEventCallback {
                    override fun onAdShowedFullScreenContent() {
                        displayed = true
                        crash.log("splash_app_open: shown")
                        funnel.shown(AdFormat.APP_OPEN, "splash")
                    }

                    override fun onAdClicked() {
                        tracker.markAdClicked()
                        funnel.clicked(AdFormat.APP_OPEN)
                    }

                    override fun onAdDismissedFullScreenContent() {
                        crash.log("splash_app_open: dismissed")
                        funnel.dismissed(AdFormat.APP_OPEN)
                        result.complete(AdShowResult.SHOWN)
                    }

                    override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                        crash.log("splash_app_open: show failed")
                        funnel.showFailed()
                        dbg("show failed: ${fullScreenContentError.message}")
                        result.complete(AdShowResult.FAILED)
                    }
                }
                try {
                    taken.show(activity)
                } catch (t: Throwable) {
                    crash.recordNonFatal(t, "splash_appopen.show")
                    safeDestroy(taken)
                    return@withContext AdShowResult.FAILED
                }
                // Start watchdog: the SDK never reports showed / failed = treat as failed (the "ad showing" state never sticks).
                val started = withTimeoutOrNull(SHOW_START_TIMEOUT_MS) {
                    while (!displayed && !result.isCompleted) delay(POLL_MS)
                    true
                }
                if (started == null) {
                    crash.log("splash_app_open: show watchdog")
                    funnel.showFailed()
                    result.complete(AdShowResult.FAILED)
                }
                val outcome = result.await() // dismissed / failed, or released by abandon (lost close callback)
                safeDestroy(taken)
                outcome
            }
        } catch (e: CancellationException) {
            safeDestroy(taken)
            throw e
        } catch (t: Throwable) {
            crash.recordNonFatal(t, "splash_appopen.show.outer")
            AdShowResult.FAILED
        } finally {
            pendingResult = null
        }
    }

    override fun abandon() {
        abandoned = true
        generation++ // any load still in flight is now stale: destroyed on arrival
        loading = false
        ad?.let { safeDestroy(it) }
        ad = null
        pendingResult?.let { pending ->
            if (!pending.isCompleted) {
                crash.log("splash_app_open: abandoned with a pending show (displayed=$displayed)")
                funnel.showFailed() // clears the ad-showing Crashlytics keys
                pending.complete(if (displayed) AdShowResult.SHOWN else AdShowResult.FAILED)
            }
        }
    }

    private fun safeDestroy(target: AppOpenAd) {
        try {
            target.destroy()
        } catch (t: Throwable) {
            // already gone
        }
    }

    /** Wait briefly for a RESUMED app activity to host the ad. */
    private suspend fun awaitResumedActivity(): Activity? {
        var waited = 0L
        while (waited <= RESUME_WAIT_MS) {
            val a = activities.current()
            val resumed = (a as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
            if (a != null && resumed) return a
            delay(POLL_MS)
            waited += POLL_MS
        }
        return null
    }

    private fun dbg(msg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "splash app-open repo: $msg")
    }

    private companion object {
        const val TAG = "MeowAds"
        const val POLL_MS = 50L
        const val RESUME_WAIT_MS = 1_500L

        /** Start watchdog only (show never reported). There is no long show guard: lost dismiss = ShowAppOpenOnSplash recovery. */
        const val SHOW_START_TIMEOUT_MS = 8_000L

        /** Release placeholder IDs contain this (see app/build.gradle.kts). */
        const val PLACEHOLDER_MARK = "0000000000000000"
    }
}
