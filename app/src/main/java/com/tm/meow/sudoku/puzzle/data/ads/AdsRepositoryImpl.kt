package com.tm.meow.sudoku.puzzle.data.ads

import android.content.Context
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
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
 * GMA Next-Gen SDK wrapper (com.google.android.libraries.ads.mobile.sdk). Interstitial (single InterstitialAd.load per trigger) + SDK init state ([AdsSdkStatus]) shared with native / app-open.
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

    /**
     * Load state of ONE interstitial unit (slots sharing a unit share it). Deterministic single-load design: no SDK preloader
     * (it auto-refills / auto-retries, which cannot be proven to be one request), exactly one [InterstitialAd.load] per trigger.
     */
    private class UnitState(val unitId: String) {
        val loadState = MutableStateFlow(AdLoadState.IDLE)
        @Volatile var lastPreloadFailed = false

        /** Loaded, not yet shown ad (main thread only). */
        var ad: InterstitialAd? = null

        /** True while one load request is in flight (main thread only). */
        var inFlight = false

        /** Bumped on stop / consume: a late callback of an older request is dropped (and its ad destroyed). */
        var generation = 0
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

    /** Drops every unit's loaded ad / in-flight load (Remove Ads bought / consent withdrawn). */
    private fun stopAllPreloads() = units.values.forEach { stopPreload(it) }

    private fun stopPreload(st: UnitState) {
        st.lastPreloadFailed = false
        st.loadState.value = AdLoadState.IDLE
        st.generation++
        st.inFlight = false
        val held = st.ad
        st.ad = null
        if (held != null) {
            try {
                held.destroy()
            } catch (t: Throwable) {
                Log.w(TAG, "interstitial destroy failed", t)
            }
        }
    }

    /** Only the focused slot stays loaded: drop every other unit's ad / load (no wasted requests), except one on screen. */
    private fun stopOthers(keep: UnitState) {
        units.values.forEach { if (it !== keep && it.unitId != showingUnitId) stopPreload(it) }
    }

    /**
     * Idempotent load kick for [slot] (main thread); null = last requested slot. Exactly one network request per call that passes
     * the gates: no-op while a load is in flight or an ad is held. A failed unit loads again on the next trigger (online only).
     * No auto-refill after show, no SDK retry, no backoff: every call site is a screen / boundary trigger.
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
            when {
                st.ad != null || st.inFlight ->
                    dbg("interstitial load skipped: already loading / cached (slot=$target inFlight=${st.inFlight} held=${st.ad != null})")
                st.lastPreloadFailed && !connectivity.isOnline.value ->
                    dbg("interstitial load skipped: previous load failed and offline (slot=$target)")
                else -> loadOne(st, target)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            dbg("preloadInterstitial error: $t")
        }
    }

    /** THE single point where an interstitial network request is made (main thread). */
    private fun loadOne(st: UnitState, slot: InterstitialSlot) {
        // All per-surface interstitial switches off: never request an interstitial.
        if (!policy.current().anyInterstitialShow) return
        if (!consent.state.value.canRequestAds) return
        val gen = ++st.generation
        st.inFlight = true
        st.lastPreloadFailed = false
        st.loadState.value = AdLoadState.LOADING
        st.lastRequestMs = tracker.now()
        funnel.requested(AdFormat.INTERSTITIAL)
        dbg("NETWORK REQUEST interstitial slot=$slot unit=${st.unitId}")
        try {
            InterstitialAd.load(
                AdRequest.Builder(st.unitId).build(),
                object : AdLoadCallback<InterstitialAd> {
                    // SDK callbacks arrive on a background thread: hop to main before touching state.
                    override fun onAdLoaded(ad: InterstitialAd) {
                        scope.launch {
                            if (st.generation != gen) { // stopped / superseded meanwhile
                                runCatching { ad.destroy() }
                                return@launch
                            }
                            st.inFlight = false
                            st.ad = ad
                            st.lastPreloadFailed = false
                            st.loadState.value = AdLoadState.READY
                            funnel.loaded(AdFormat.INTERSTITIAL, tracker.now() - st.lastRequestMs)
                            dbg("interstitial loaded slot=$slot unit=${st.unitId}")
                        }
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        scope.launch {
                            if (st.generation != gen) return@launch
                            st.inFlight = false
                            st.lastPreloadFailed = true
                            st.loadState.value = AdLoadState.FAILED
                            funnel.failed(AdFormat.INTERSTITIAL, adError.code.toString(), tracker.now() - st.lastRequestMs)
                            dbg("interstitial load failed slot=$slot unit=${st.unitId}: $adError")
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            st.generation++
            st.inFlight = false
            st.loadState.value = AdLoadState.IDLE
            dbg("interstitial load threw: $t")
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
            // No load kick here: a request is sent only by the screen-entry / restart triggers (strategy sheet), never at show time.
            withContext(main) {
                // Ready now or not at all: no load wait.
                val ad = st.ad ?: run {
                    dbg("showIfReady NOT_READY: no loaded ad slot=$slot (lastPreloadFailed=${st.lastPreloadFailed}, inFlight=${st.inFlight})")
                    return@withContext AdShowResult.NOT_READY
                }
                val activity = activities.current() ?: run {
                    dbg("showIfReady NOT_READY: no current activity")
                    return@withContext AdShowResult.NOT_READY
                }
                // Consume: one ad, one show. No refill after it; the next screen-entry / restart trigger loads the next one.
                st.ad = null
                st.loadState.value = AdLoadState.IDLE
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
                            }

                            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                                funnel.showFailed()
                                dbg("showIfReady FAILED: onAdFailedToShowFullScreenContent $fullScreenContentError")
                                showingUnitId = null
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
