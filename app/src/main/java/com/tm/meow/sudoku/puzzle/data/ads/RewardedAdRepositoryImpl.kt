package com.tm.meow.sudoku.puzzle.data.ads

import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.rewarded.OnUserEarnedRewardListener
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardItem
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.data.platform.CurrentActivityProvider
import com.tm.meow.sudoku.puzzle.di.MainDispatcher
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFormat
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFunnelTracker
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * GMA Next-Gen rewarded (com.google.android.libraries.ads.mobile.sdk.rewarded), deterministic single-load design (same as the
 * interstitials in AdsRepositoryImpl): NO SDK preloader (it auto-refills, which cannot be proven to be one request), exactly one
 * [RewardedAd.load] per [retryNow] call that passes the gates. One unit per [RewardedPlacement] ([RewardedUnitIds]).
 * Nothing is requested ahead of time: [preload] is a no-op and every request comes from a user tap (booster / revive "Watch ad").
 * The loaded ad is held per unit, consumed by [show], and destroyed on dismiss / show failure. No refill after show or failure.
 * Placeholder unit ID = off. Reward = [OnUserEarnedRewardListener] fired; a plain dismiss is [RewardedResult.DISMISSED] (no reward).
 */
@Singleton
class RewardedAdRepositoryImpl @Inject constructor(
    private val status: AdsSdkStatus,
    private val activities: CurrentActivityProvider,
    private val tracker: AdSessionTracker,
    private val consent: ConsentRepository,
    @MainDispatcher main: CoroutineDispatcher,
    private val crash: CrashReporter = NoopCrashReporter,
    analytics: AnalyticsLogger = NoopAnalyticsLogger,
) : RewardedAdRepository {

    private val funnel = AdFunnelTracker(analytics, crash)

    /** State of ONE rewarded unit. Placements sharing a unit share it. Mutated under [lock] (callbacks hop to main first). */
    private class UnitState(val unitId: String) {
        val loadState = MutableStateFlow(RewardedLoadState.IDLE)

        /** Loaded, not yet shown ad. */
        var ad: RewardedAd? = null

        /** True while one load request is in flight. */
        var inFlight = false

        /** Bumped on consent-stop / failed start: a late callback of an older request is dropped (and its ad destroyed). */
        var generation = 0
        var requestAtMs = 0L
    }

    private val units = ConcurrentHashMap<String, UnitState>()

    private fun stateOf(placement: RewardedPlacement): UnitState =
        RewardedUnitIds.of(placement).let { id -> units.getOrPut(id) { UnitState(id) } }

    override val isConfigured: Boolean
        get() = RewardedPlacement.entries.all { !RewardedUnitIds.of(it).contains(PLACEHOLDER_MARK) }

    override fun loadState(placement: RewardedPlacement): StateFlow<RewardedLoadState> = stateOf(placement).loadState

    private val lock = Any()

    private val scope = CoroutineScope(SupervisorJob() + main)
    private var consentWatch = false

    /** Consent withdrawn mid-session: drop every held ad / in-flight load. A tap restarts one once consent is back. */
    private fun watchConsent() {
        if (consentWatch) return
        consentWatch = true
        scope.launch {
            consent.state.map { it.canRequestAds }.distinctUntilChanged().collect { allowed ->
                if (allowed) return@collect
                synchronized(lock) { units.values.forEach { stop(it) } }
            }
        }
    }

    /** Caller holds [lock]. */
    private fun stop(st: UnitState) {
        st.generation++
        st.inFlight = false
        st.loadState.value = RewardedLoadState.IDLE
        val held = st.ad
        st.ad = null
        if (held != null) runCatching { held.destroy() }
    }

    /** No early request, ever: boosters and revive both request from the tap ([retryNow]). Intentionally empty. */
    override fun preload(placement: RewardedPlacement) = Unit

    override fun isAdAvailable(placement: RewardedPlacement): Boolean =
        synchronized(lock) { stateOf(placement).ad != null }

    /**
     * THE only entry that can cause a rewarded network request (called from the tap). No-op while a load is in flight or an ad is
     * already held (double tap never sends two requests). A failed unit loads again only on the next tap.
     */
    override fun retryNow(placement: RewardedPlacement) {
        if (!isConfigured || !status.isInitialized.value) return
        if (!consent.state.value.canRequestAds) return
        watchConsent()
        val st = stateOf(placement)
        try {
            synchronized(lock) {
                if (st.ad != null) {
                    st.loadState.value = RewardedLoadState.READY
                    return
                }
                if (st.inFlight) return // never a second concurrent load
                loadOne(st)
            }
        } catch (t: Throwable) {
            crash.recordNonFatal(t, "rewarded.retryNow")
            dbg("rewarded retryNow threw unit=${st.unitId} ${t.javaClass.name}: ${t.message}")
            synchronized(lock) {
                st.generation++
                st.inFlight = false
                st.loadState.value = RewardedLoadState.FAILED
            }
        }
    }

    /** THE single point where a rewarded network request is made. Caller holds [lock]. */
    private fun loadOne(st: UnitState) {
        val gen = ++st.generation
        st.inFlight = true
        st.requestAtMs = tracker.now()
        st.loadState.value = RewardedLoadState.LOADING
        funnel.requested(AdFormat.REWARDED)
        dbg("NETWORK REQUEST rewarded unit=${st.unitId}")
        RewardedAd.load(
            AdRequest.Builder(st.unitId).build(),
            object : AdLoadCallback<RewardedAd> {
                // SDK callbacks arrive on a background thread: hop to main before touching state.
                override fun onAdLoaded(ad: RewardedAd) {
                    scope.launch {
                        synchronized(lock) {
                            if (st.generation != gen) { // stopped / superseded meanwhile
                                runCatching { ad.destroy() }
                                return@launch
                            }
                            st.inFlight = false
                            st.ad = ad
                            st.loadState.value = RewardedLoadState.READY
                        }
                        funnel.loaded(AdFormat.REWARDED, tracker.now() - st.requestAtMs)
                        dbg("rewarded loaded unit=${st.unitId}")
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    scope.launch {
                        synchronized(lock) {
                            if (st.generation != gen) return@launch
                            st.inFlight = false
                            st.loadState.value = RewardedLoadState.FAILED
                        }
                        dbg("rewarded load failed unit=${st.unitId} code=${adError.code} msg=${adError.message}")
                        funnel.failed(AdFormat.REWARDED, adError.code.toString(), tracker.now() - st.requestAtMs)
                    }
                }
            },
        )
    }

    override suspend fun show(placement: RewardedPlacement): RewardedResult {
        if (!status.isInitialized.value || !isConfigured) return RewardedResult.NOT_READY
        val st = stateOf(placement)
        val unitId = st.unitId
        // True from ad.show() until the SDK reports dismiss / show-failed. While true, a cancelled caller must NOT
        // clear tracker.fullScreenAdShowing: the SDK callback does it once the ad really leaves the screen.
        val adOnScreen = AtomicBoolean(false)
        return try {
            withContext(Dispatchers.Main.immediate) {
                val activity = activities.current() ?: return@withContext RewardedResult.NOT_READY
                // Consume: one ad, one show. No refill; the next request comes only from the next tap.
                val ad = synchronized(lock) {
                    val held = st.ad
                    st.ad = null
                    if (!st.inFlight) st.loadState.value = RewardedLoadState.IDLE
                    held
                } ?: return@withContext RewardedResult.NOT_READY
                suspendCancellableCoroutine { cont ->
                    if (!cont.isActive) { // cancelled before show: never show an orphan ad
                        runCatching { ad.destroy() }
                        return@suspendCancellableCoroutine
                    }
                    val earned = AtomicBoolean(false)
                    ad.adEventCallback = object : RewardedAdEventCallback {
                        override fun onAdShowedFullScreenContent() = funnel.shown(AdFormat.REWARDED, unitId)
                        override fun onAdImpression() = Unit

                        // Click-out (browser / store): the matching foreground must not trigger an app-open ad.
                        override fun onAdClicked() {
                            tracker.markAdClicked()
                            funnel.clicked(AdFormat.REWARDED)
                        }

                        override fun onAdDismissedFullScreenContent() {
                            funnel.dismissed(AdFormat.REWARDED)
                            val result = if (earned.get()) RewardedResult.EARNED else RewardedResult.DISMISSED
                            adOnScreen.set(false)
                            tracker.fullScreenAdShowing = false
                            if (cont.isActive) cont.resume(result)
                            ad.adEventCallback = null
                            runCatching { ad.destroy() }
                        }

                        override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                            funnel.showFailed()
                            adOnScreen.set(false)
                            tracker.fullScreenAdShowing = false
                            if (cont.isActive) cont.resume(RewardedResult.FAILED)
                            ad.adEventCallback = null
                            runCatching { ad.destroy() }
                        }
                    }
                    // Caller cancelled while the ad is up: swap in a continuation-free callback that only does the
                    // cleanup (flag + callback release + destroy) when the SDK reports dismiss / show-failed.
                    cont.invokeOnCancellation {
                        ad.adEventCallback = object : RewardedAdEventCallback {
                            override fun onAdShowedFullScreenContent() = Unit
                            override fun onAdImpression() = Unit
                            override fun onAdClicked() = tracker.markAdClicked()

                            override fun onAdDismissedFullScreenContent() = finishOrphan()
                            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) = finishOrphan()

                            private fun finishOrphan() {
                                adOnScreen.set(false)
                                tracker.fullScreenAdShowing = false
                                ad.adEventCallback = null
                                runCatching { ad.destroy() }
                            }
                        }
                    }
                    adOnScreen.set(true)
                    ad.show(
                        activity,
                        object : OnUserEarnedRewardListener {
                            override fun onUserEarnedReward(rewardItem: RewardItem) {
                                earned.set(true)
                            }
                        },
                    )
                }
            }
        } catch (e: CancellationException) {
            // Cancelled with no ad on screen (before show): nothing will call back, clear now.
            if (!adOnScreen.get()) tracker.fullScreenAdShowing = false
            throw e
        } catch (t: Throwable) {
            crash.recordNonFatal(t, "rewarded.show")
            RewardedResult.FAILED
        }
    }

    private fun dbg(msg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, msg)
    }

    private companion object {
        const val TAG = "MeowAds"

        /** Release placeholder IDs contain this (see app/build.gradle.kts). */
        const val PLACEHOLDER_MARK = "0000000000000000"
    }
}
