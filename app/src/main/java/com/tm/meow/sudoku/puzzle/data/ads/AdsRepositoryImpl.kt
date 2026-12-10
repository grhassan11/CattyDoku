package com.tm.meow.sudoku.puzzle.data.ads

import android.content.Context
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.common.PreloadCallback
import com.google.android.libraries.ads.mobile.sdk.common.PreloadConfiguration
import com.google.android.libraries.ads.mobile.sdk.common.ResponseInfo
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdPreloader
import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicySource
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.data.platform.CurrentActivityProvider
import com.tm.meow.sudoku.puzzle.di.IoDispatcher
import com.tm.meow.sudoku.puzzle.di.MainDispatcher
import com.tm.meow.sudoku.puzzle.domain.ads.AdLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFormat
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFunnelTracker
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * GMA Next-Gen SDK wrapper (com.google.android.libraries.ads.mobile.sdk). Interstitial (preload API) + SDK init state ([AdsSdkStatus]) shared with native / app-open.
 * IDs come from BuildConfig (all build types currently use Google TEST ids; a placeholder id, if one is ever set, keeps the SDK uninitialised = ads off).
 * Child-directed / under-age: app is general audience, RequestConfiguration left at SDK defaults (decision, not an omission).
 */
@Singleton
class AdsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val activities: CurrentActivityProvider,
    private val tracker: AdSessionTracker,
    private val adsRemoved: AdsRemovedRepository,
    private val policy: AdPolicySource,
    @IoDispatcher private val io: CoroutineDispatcher,
    @MainDispatcher private val main: CoroutineDispatcher,
    private val connectivity: ConnectivityObserver,
    private val consent: ConsentRepository,
    private val crash: CrashReporter = NoopCrashReporter,
    analytics: AnalyticsLogger = NoopAnalyticsLogger,
) : AdsRepository, AdsSdkStatus {

    private val funnel = AdFunnelTracker(analytics, crash)


    private val initMutex = Mutex()

    private val _initialized = MutableStateFlow(false)
    override val isInitialized: StateFlow<Boolean> = _initialized

    override val isSdkInitialized: Boolean get() = _initialized.value

    /** Preload state of ONE interstitial unit. Slots sharing a unit share it (the SDK preloader is keyed by unit id). */
    private class UnitState(val unitId: String) {
        val loadState = MutableStateFlow(AdLoadState.IDLE)
        @Volatile var lastPreloadFailed = false

        /** True while this unit's preloader is running (main thread only). */
        var preloading = false
        var lastRequestMs = 0L
    }

    private val units = ConcurrentHashMap<String, UnitState>()

    private fun stateOf(slot: InterstitialSlot): UnitState =
        InterstitialUnitIds.of(slot).let { id -> units.getOrPut(id) { UnitState(id) } }

    /** Last slot a screen asked for (reconnect recovery re-kicks it). */
    @Volatile private var focusSlot: InterstitialSlot? = null

    /** Unit whose ad is on screen right now: its preloader is never stopped by a focus change. */
    @Volatile private var showingUnitId: String? = null

    override fun interstitialLoadState(slot: InterstitialSlot): StateFlow<AdLoadState> = stateOf(slot).loadState

    private val scope = CoroutineScope(SupervisorJob() + main)

    private val idsConfigured: Boolean
        get() = !BuildConfig.ADMOB_APP_ID.contains(PLACEHOLDER_MARK)

    override suspend fun initialize() {
        if (_initialized.value) return
        initMutex.withLock {
            if (_initialized.value) return
            if (!idsConfigured) {
                Log.w(TAG, "AdMob IDs are placeholders (release TBD): ads disabled")
                return
            }
            // Background thread per Google guidance.
            try {
                withContext(io) {
                    MobileAds.initialize(context, InitializationConfig.Builder(BuildConfig.ADMOB_APP_ID).build()) {
                        // adapter initialisation complete (not awaited: bidding adapters must not delay the first ad)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // Stay uninitialised: a later initialize() call (resume / ensure) retries.
                dbg("MobileAds.initialize FAILED, will retry on next trigger: $t")
                crash.recordNonFatal(t, "ads.init")
                return
            }
            _initialized.value = true
            // Remove Ads: do not request interstitials at all. The collector stops the preloader when the entitlement
            // turns on at runtime (bought). Starting is driven by game-screen entry via [preloadInterstitial] (policy-gated).
            scope.launch {
                adsRemoved.adsRemoved.collect { removed ->
                    if (removed) stopAllPreloads()
                }
            }
            // Consent withdrawn mid-session (Privacy options): stop the interstitial preloader. Restart only through the
            // existing policy-gated [preloadInterstitial] path once canRequestAds is true again.
            scope.launch {
                consent.state.map { it.canRequestAds }.distinctUntilChanged().collect { allowed ->
                    if (!allowed) stopAllPreloads()
                }
            }
        }
    }

    /** Stops every interstitial preloader (Remove Ads bought / consent withdrawn). */
    private fun stopAllPreloads() = units.values.forEach { stopPreload(it) }

    private fun stopPreload(st: UnitState) {
        st.lastPreloadFailed = false
        st.loadState.value = AdLoadState.IDLE
        if (!st.preloading) return
        st.preloading = false
        try {
            InterstitialAdPreloader.destroy(st.unitId)
        } catch (t: Throwable) {
            Log.w(TAG, "interstitial preloader destroy failed", t)
        }
    }

    /** Only the focused slot stays loaded: stop every other unit's preloader (no wasted requests), except one on screen. */
    private fun stopOthers(keep: UnitState) {
        units.values.forEach { if (it !== keep && it.unitId != showingUnitId) stopPreload(it) }
    }

    /**
     * Idempotent readiness kick for [slot] (main thread); null = last requested slot. Never double-loads: no-op while a load is
     * in flight or a fresh ad is cached. Starts the slot's preloader when idle and restarts it on the next trigger after a failed
     * load (online only), stopping other slots' preloaders. No backoff, no throttle, no age expiry: every call site is a screen /
     * boundary trigger.
     */
    override fun preloadInterstitial(slot: InterstitialSlot?) {
        try {
            if (!_initialized.value || !policy.current().anyInterstitialShow || adsRemoved.adsRemoved.value) return
            if (!consent.state.value.canRequestAds) return
            val target = slot ?: focusSlot ?: return
            focusSlot = target
            val st = stateOf(target)
            if (st.unitId.contains(PLACEHOLDER_MARK)) return
            stopOthers(st)
            if (!st.preloading) {
                dbg("interstitial load requested (idle, start) slot=$target")
                startPreload(st)
                return
            }
            if (InterstitialAdPreloader.isAdAvailable(st.unitId)) return
            // Last load failed: the next trigger starts a fresh one (offline: wait for a trigger once back online).
            if (st.lastPreloadFailed && connectivity.isOnline.value) {
                dbg("interstitial load requested (previous load failed, new trigger) slot=$target")
                stopPreload(st)
                startPreload(st)
                return
            }
            dbg("interstitial load skipped: already loading / cached (slot=$target failed=${st.lastPreloadFailed})")
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            dbg("preloadInterstitial error: $t")
        }
    }

    private fun startPreload(st: UnitState) {
        if (st.preloading) return
        // All per-surface interstitial switches off: never request an interstitial.
        if (!policy.current().anyInterstitialShow) return
        if (!consent.state.value.canRequestAds) return
        st.preloading = true
        st.lastPreloadFailed = false
        st.loadState.value = AdLoadState.LOADING
        st.lastRequestMs = tracker.now()
        funnel.requested(AdFormat.INTERSTITIAL)
        val request = AdRequest.Builder(st.unitId).build()
        val config = PreloadConfiguration(request)
        try {
            InterstitialAdPreloader.start(
                st.unitId,
                config,
                object : PreloadCallback {
                    override fun onAdPreloaded(preloadId: String, responseInfo: ResponseInfo) {
                        scope.launch {
                            st.lastPreloadFailed = false
                            st.loadState.value = AdLoadState.READY
                            funnel.loaded(AdFormat.INTERSTITIAL, tracker.now() - st.lastRequestMs)
                            dbg("interstitial loaded ${st.unitId}")
                        }
                    }

                    override fun onAdFailedToPreload(preloadId: String, adError: LoadAdError) {
                        st.lastPreloadFailed = true
                        st.loadState.value = AdLoadState.FAILED
                        funnel.failed(AdFormat.INTERSTITIAL, adError.code.toString(), tracker.now() - st.lastRequestMs)
                        dbg("interstitial load failed ${st.unitId}: $adError")
                    }

                    override fun onAdsExhausted(preloadId: String) = Unit
                },
            )
        } catch (t: Throwable) {
            st.preloading = false
            st.loadState.value = AdLoadState.IDLE
            dbg("interstitial preloader start threw: $t")
        }
    }

    override suspend fun showIfReady(slot: InterstitialSlot): AdShowResult {
        if (!_initialized.value) {
            dbg("showIfReady NOT_READY: SDK not initialized (idsConfigured=$idsConfigured)")
            return AdShowResult.NOT_READY
        }
        val st = stateOf(slot)
        val unitId = st.unitId
        return try {
            withContext(main) {
                // Start if idle (entry kick missed).
                preloadInterstitial(slot)
            }
            if (!InterstitialAdPreloader.isAdAvailable(unitId)) { // ready now or not at all: no load wait
                dbg("showIfReady NOT_READY: no buffered ad slot=$slot (lastPreloadFailed=${st.lastPreloadFailed}, preloading=${st.preloading})")
                return AdShowResult.NOT_READY
            }
            withContext(main) {
                val activity = activities.current() ?: run {
                    dbg("showIfReady NOT_READY: no current activity")
                    return@withContext AdShowResult.NOT_READY
                }
                // Do not store the ad: poll at the placement. The preloader refills its buffer after a poll,
                // which is the "preload next after dismissal" requirement.
                val ad = InterstitialAdPreloader.pollAd(unitId) ?: run {
                    dbg("showIfReady NOT_READY: pollAd returned null")
                    return@withContext AdShowResult.NOT_READY
                }
                showingUnitId = unitId
                try {
                    suspendCancellableCoroutine { cont ->
                        ad.adEventCallback = object : InterstitialAdEventCallback {
                            override fun onAdShowedFullScreenContent() { funnel.shown(AdFormat.INTERSTITIAL, unitId) }
                            override fun onAdImpression() = Unit
                            // Click-out (browser / store): the matching foreground must not trigger an app-open ad.
                            override fun onAdClicked() {
                                tracker.markAdClicked()
                                funnel.clicked(AdFormat.INTERSTITIAL)
                            }

                            override fun onAdDismissedFullScreenContent() {
                                funnel.dismissed(AdFormat.INTERSTITIAL)
                                showingUnitId = null
                                if (cont.isActive) cont.resume(AdShowResult.SHOWN)
                                preloadInterstitial(slot) // next one of this slot (the preloader also refills after pollAd; idempotent)
                            }

                            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                                funnel.showFailed()
                                dbg("showIfReady FAILED: onAdFailedToShowFullScreenContent $fullScreenContentError")
                                showingUnitId = null
                                preloadInterstitial(slot)
                                if (cont.isActive) cont.resume(AdShowResult.FAILED)
                            }
                        }
                        ad.show(activity)
                    }
                } finally {
                    showingUnitId = null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            dbg("showIfReady FAILED: $t")
            crash.recordNonFatal(t, "interstitial.show")
            AdShowResult.FAILED
        }
    }

    private fun dbg(message: String) {
        if (BuildConfig.DEBUG) Log.d(DEBUG_TAG, message)
    }

    private companion object {
        const val TAG = "AdsRepository"
        const val DEBUG_TAG = "MeowAds"
        /** Release placeholder IDs contain this (see app/build.gradle.kts). */
        const val PLACEHOLDER_MARK = "0000000000000000"
    }
}
