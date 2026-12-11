package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.startup.SplashTiming
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.domain.ads.AdFormat
import com.tm.meow.sudoku.puzzle.domain.ads.AdFreePolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.NoopAdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenContext
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenDecision
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenPolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenSkipReason
import com.tm.meow.sudoku.puzzle.domain.ads.SplashAppOpenAdRepository
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.NoAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.config.NoopRemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Start loading the next RESUME app-open ad when SDK is up and consent allows. Idempotent, never throws. Skipped while the
 * in-app splash runs ([AdSessionTracker.splashActive]): the splash has its own slot, and the resume ad would only compete with
 * it for the network. The splash end preloads it ([ShowAppOpenOnSplash.onSplashEnd]).
 */
class PreloadAppOpenAd(
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val repository: AppOpenAdRepository,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
    private val logger: AdLogger = NoopAdLogger,
    private val tracker: AdSessionTracker? = null,
    private val remoteConfig: RemoteConfigRepository = NoopRemoteConfigRepository,
) {
    operator fun invoke() {
        try {
            // Remote kill switch `app_open_ad_show` (inner app-open only; the splash slot has its own flags).
            if (!remoteConfig.current().appOpenAdShow) {
                logger.log("app-open preload: skip reason=FLAG_OFF")
                return
            }
            if (tracker?.splashActive == true) {
                logger.log("app-open preload: skip reason=SPLASH_ACTIVE")
                return
            }
            // Remove Ads: never request an app-open ad.
            if (AdFreePolicy.isSuppressedByPurchase(AdFormat.APP_OPEN, adsRemoved.adsRemoved.value)) {
                logger.log("app-open preload: skip reason=ADS_REMOVED")
                return
            }
            if (!connectivity.isOnline.value) {
                logger.log("app-open preload: skip reason=OFFLINE")
                return
            }
            if (!consent.state.value.canRequestAds) {
                logger.log("app-open preload: skip reason=NO_CONSENT")
                return
            }
            if (!sdk.isInitialized.value) {
                logger.log("app-open preload: skip reason=SDK_NOT_READY")
                return
            }
            repository.preload()
        } catch (t: Throwable) {
            logger.log("app-open preload: threw $t")
            // fail open
        }
    }
}

/**
 * Resume-only app-open. Called by the process-lifecycle observer on every foreground; the observer reports whether this
 * is the cold-start foreground. No discretionary gates (user order).
 * Decision is the pure [AppOpenPolicy]. The foreground right after an ad click-out (browser / store) is skipped once
 * ([AdSessionTracker.consumeAdClicked]). Coherence with interstitials via [AdSessionTracker]: a shown app-open sets the
 * shared last-shown time (read by Rate us) but does not touch the every-Nth-win counter or the interstitial cap, and
 * an on-screen interstitial blocks it. After a show (or any skip that leaves no fresh ad) the next ad is preloaded.
 * Returns true when an ad was shown. Never throws.
 */
class ShowAppOpenIfAllowed(
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val repository: AppOpenAdRepository,
    private val tracker: AdSessionTracker,
    private val preload: PreloadAppOpenAd,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
    private val logger: AdLogger = NoopAdLogger,
    private val remoteConfig: RemoteConfigRepository = NoopRemoteConfigRepository,
) {
    suspend operator fun invoke(coldStart: Boolean, fromSplash: Boolean = false): Boolean {
        return try {
            // Remote kill switch `app_open_ad_show`: inner (resume) app-open only.
            if (!fromSplash && !remoteConfig.current().appOpenAdShow) {
                logger.log("app-open gate: FLAG_OFF")
                return false
            }
            val externalReturn = !fromSplash && tracker.consumeExternalLaunch()
            val ctx = AppOpenContext(
                coldStart = coldStart,
                fromSplash = fromSplash,
                returnFromExternalLaunch = externalReturn,
                canRequestAds = consent.state.value.canRequestAds,
                sdkInitialized = sdk.isInitialized.value,
                fullScreenAdShowing = tracker.fullScreenAdShowing,
                consentFormShowing = tracker.consentFormShowing,
                adAgeMs = repository.readyAdAgeMs(),
                adsRemoved = adsRemoved.adsRemoved.value,
                online = connectivity.isOnline.value,
                // One-shot: consumed on every foreground so the flag cannot stick; the splash path never consumes.
                returnFromAdClick = !fromSplash && tracker.consumeAdClicked(),
                suppressedScreen = tracker.appOpenSuppressedScreen,
                splashActive = tracker.splashActive,
            )
            val decision = AppOpenPolicy.decide(ctx)
            logger.log("app-open gate: coldStart=$coldStart fromSplash=$fromSplash -> $decision ctx=$ctx")
            when (decision) {
                AppOpenDecision.Show -> showNow()
                // Splash up: the splash owns the app-open moment. No resume ad, no resume preload (splash end does it).
                AppOpenDecision.Skip(AppOpenSkipReason.SPLASH_ACTIVE) -> false
                is AppOpenDecision.Skip -> {
                    if (decision.reason == AppOpenSkipReason.ADS_REMOVED) {
                        repository.discard() // no longer allowed (Remove Ads bought while one was held)
                    }
                    // A skipped foreground must still leave a fresh ad ready for the next one.
                    preload()
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logger.log("app-open gate: threw $t")
            false
        }
    }

    private suspend fun showNow(): Boolean {
        tracker.fullScreenAdShowing = true
        val result = try {
            repository.show()
        } finally {
            tracker.fullScreenAdShowing = false
        }
        logger.log("app-open show result=$result")
        if (result == AdShowResult.SHOWN) tracker.recordAppOpenShown()
        preload()
        return result == AdShowResult.SHOWN
    }
}

/** Why the splash app-open step ended. Every value means "continue to the next screen". [label] = analytics value. */
enum class SplashAdOutcome(val label: String) {
    /** The ad was displayed and closed (or its lost close callback was recovered). */
    SHOWN("shown"),

    /** A loaded ad could not be shown (policy gate at show time, expired, SDK show failure, start watchdog). */
    SHOW_FAILED("show_failed"),

    /** Remove Ads owned. */
    ADS_REMOVED("ads_removed"),

    /** Remote Config: master `splash_app_open_ad_show` or this launch type's flag is off. */
    FLAG_OFF("flag_off"),

    /** Offline / no consent / SDK not ready: no request possible. Skipped at once. */
    UNAVAILABLE("unavailable"),

    /** The load and its single retry both came back without an ad. */
    NO_FILL("no_fill"),

    /** Wait budget used up with no ad. */
    TIMED_OUT("timed_out"),

    /**
     * Another full-screen ad was already shown since this splash started (e.g. the resume ad on a warm relaunch, decided before
     * the splash gate was set). Never two full-screen ads in one splash.
     */
    ALREADY_SHOWN("already_shown"),

    /** Unexpected failure (caught). */
    ERROR("error"),
}

/**
 * Splash app-open, own ad slot ([SplashAppOpenAdRepository], first-session / later-session units), separate from the resume ad.
 *
 *  - [onSplashStart] / [onSplashEnd] bracket the splash: while active, the resume app-open never shows and is not preloaded
 *    ([AdSessionTracker.splashActive]). The end abandons the splash slot (a late load is destroyed, never shown) and preloads the
 *    resume ad.
 *  - [preload] starts the splash load once consent + SDK init are done. Gated: Remove Ads, RC flag (master AND launch type),
 *    offline, consent, SDK. ONE retry [SplashTiming.AD_RETRY_DELAY_MS] after a failed load, no more.
 *  - [invoke] waits up to `waitMs` of FOREGROUND time (budget: the full 12 s, handed in by the splash, starting at 0 when the wait begins). Checks at once, then every
 *    [SplashTiming.AD_CHECK_MS]: Remove Ads / flag off / consent or SDK gone = leave; ad loaded = show now; load + retry failed =
 *    leave; budget used = leave. Offline at start = leave at once. While `foreground` is false (app in background) the wait and the
 *    checks pause; the next check comes one full period after the return.
 *  - Show goes through [AppOpenPolicy] (fromSplash lifts only the cold-start skip). Lost close callback: a background -> foreground
 *    round trip of the app with no dismiss within [SplashTiming.CLOSE_RECOVERY_MS] counts as closed (slot abandoned, show released).
 *    The repository keeps its own short start watchdog. No long show guard.
 * Never throws (except cancellation).
 */
class ShowAppOpenOnSplash(
    private val splashAds: SplashAppOpenAdRepository,
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val tracker: AdSessionTracker,
    private val preloadInner: PreloadAppOpenAd? = null,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
    private val remoteConfig: RemoteConfigRepository = NoopRemoteConfigRepository,
    private val logger: AdLogger = NoopAdLogger,
) {
    /** Loads requested from the splash slot this splash (1 = first load, 2 = the single retry). */
    @Volatile private var attempts = 0

    /** Monotonic time of [onSplashStart]; MAX = never started (direct use, tests): the "already shown" guard is off. */
    @Volatile private var splashStartMs = Long.MAX_VALUE

    /** Splash is up: blocks the resume app-open (show + preload). Call first thing in the splash. */
    fun onSplashStart() {
        attempts = 0
        splashStartMs = tracker.now()
        tracker.splashActive = true
    }

    /** A full-screen ad (any format) was shown after this splash started. */
    private fun fullScreenAdShownThisSplash(): Boolean {
        val last = tracker.lastAdShownMs ?: return false
        return last >= splashStartMs
    }

    /**
     * Splash is over (normal end, error or cancellation; call from `finally`): abandon the splash slot so a late ad is destroyed,
     * clear the gate, then preload the resume ad. Never throws.
     */
    fun onSplashEnd() {
        try {
            splashAds.abandon()
        } catch (t: Throwable) {
            logger.log("splash-app-open: abandon threw $t")
        }
        tracker.splashActive = false
        try {
            preloadInner?.invoke()
        } catch (t: Throwable) {
            // best effort
        }
    }

    /**
     * Remote Config: master `splash_app_open_ad_show` AND this launch type's flag. Synchronous read of the latest activated snapshot
     * (cached / default); never awaits a fetch. Fails open (true) on any error. Splash only; the resume app-open ignores it.
     */
    fun isEnabled(firstSession: Boolean): Boolean = try {
        remoteConfig.current().splashAppOpenEnabled(firstSession)
    } catch (t: Throwable) {
        true
    }

    /** Start the splash ad load (consent + SDK init + config done). Offline right now = no request. Idempotent, gated, never throws. */
    fun preload(firstSession: Boolean) {
        try {
            val blocked = requestBlocker(firstSession)
            if (blocked != null) {
                logger.log("splash-app-open preload: skip reason=$blocked")
                return
            }
            requestLoad(firstSession)
        } catch (t: Throwable) {
            logger.log("splash-app-open preload: threw $t")
        }
    }

    /** [waitMs]: foreground-time budget for this wait. [foreground]: splash screen started; false pauses the wait. */
    suspend operator fun invoke(
        waitMs: Long,
        firstSession: Boolean,
        foreground: StateFlow<Boolean> = ALWAYS_FOREGROUND,
    ): SplashAdOutcome = try {
        runWait(waitMs, firstSession, foreground)
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        logger.log("splash-app-open: skip reason=EXCEPTION $t")
        SplashAdOutcome.ERROR
    }

    private suspend fun runWait(waitMs: Long, firstSession: Boolean, foreground: StateFlow<Boolean>): SplashAdOutcome {
        requestBlocker(firstSession)?.let { blocked ->
            logger.log("splash-app-open: skip reason=$blocked")
            return blocked
        }
        if (attempts == 0) requestLoad(firstSession)
        logger.log("splash-app-open: wait start budget=${waitMs}ms first=$firstSession attempts=$attempts")
        var waitedMs = 0L
        var idleMs = 0L
        while (true) {
            // Never decide / show while the app is in the background (a show would fail without a resumed Activity).
            if (!foreground.value) foreground.first { it }
            leaveOutcome(firstSession, waitedMs, waitMs)?.let { return it }
            if (splashAds.readyAdAgeMs() != null) return showNow(foreground)
            // One check period of foreground time, in sub-ticks (background pause, retry timing). Cut short at the budget, so the
            // timeout check lands exactly on it.
            var sliceMs = 0L
            while (sliceMs < SplashTiming.AD_CHECK_MS && waitedMs < waitMs) {
                if (!foreground.value) {
                    foreground.first { it } // paused in the background: time already waited is kept
                    sliceMs = 0L // back: next check one full period later
                }
                delay(SplashTiming.AD_SUB_TICK_MS)
                if (!foreground.value) continue // went to the background during this slice: not counted
                sliceMs += SplashTiming.AD_SUB_TICK_MS
                waitedMs += SplashTiming.AD_SUB_TICK_MS
                val idle = splashAds.readyAdAgeMs() == null && !splashAds.isLoading()
                idleMs = if (idle) idleMs + SplashTiming.AD_SUB_TICK_MS else 0L
                if (idle && attempts < MAX_ATTEMPTS && idleMs >= SplashTiming.AD_RETRY_DELAY_MS) {
                    requestBlocker(firstSession)?.let { blocked ->
                        logger.log("splash-app-open: retry blocked reason=$blocked")
                        return blocked
                    }
                    logger.log("splash-app-open: retry after failed load")
                    requestLoad(firstSession)
                    idleMs = 0L
                }
            }
        }
    }

    /** Leave-now outcome at a check, or null to keep waiting / show. */
    private fun leaveOutcome(firstSession: Boolean, waitedMs: Long, waitMs: Long): SplashAdOutcome? = when {
        fullScreenAdShownThisSplash() -> SplashAdOutcome.ALREADY_SHOWN
        AdFreePolicy.isSuppressedByPurchase(AdFormat.APP_OPEN, adsRemoved.adsRemoved.value) -> SplashAdOutcome.ADS_REMOVED
        !isEnabled(firstSession) -> SplashAdOutcome.FLAG_OFF
        !consent.state.value.canRequestAds || !sdk.isInitialized.value -> SplashAdOutcome.UNAVAILABLE
        splashAds.readyAdAgeMs() != null -> null // show it now
        !connectivity.isOnline.value -> SplashAdOutcome.UNAVAILABLE // went offline while waiting: no point waiting, go to Home
        attempts >= MAX_ATTEMPTS && !splashAds.isLoading() -> SplashAdOutcome.NO_FILL
        waitedMs >= waitMs -> SplashAdOutcome.TIMED_OUT
        else -> null
    }

    /** Why no request may go out now, or null. */
    private fun requestBlocker(firstSession: Boolean): SplashAdOutcome? = when {
        AdFreePolicy.isSuppressedByPurchase(AdFormat.APP_OPEN, adsRemoved.adsRemoved.value) -> SplashAdOutcome.ADS_REMOVED
        !isEnabled(firstSession) -> SplashAdOutcome.FLAG_OFF
        !connectivity.isOnline.value -> SplashAdOutcome.UNAVAILABLE
        !consent.state.value.canRequestAds -> SplashAdOutcome.UNAVAILABLE
        !sdk.isInitialized.value -> SplashAdOutcome.UNAVAILABLE
        else -> null
    }

    /** One load on the splash slot, counted. No-op (not counted) while one is in flight or an ad is held. */
    private fun requestLoad(firstSession: Boolean) {
        if (splashAds.isLoading() || splashAds.readyAdAgeMs() != null) return
        if (attempts >= MAX_ATTEMPTS) return
        attempts += 1
        splashAds.load(firstSession)
    }

    private suspend fun showNow(foreground: StateFlow<Boolean>): SplashAdOutcome {
        if (fullScreenAdShownThisSplash()) return SplashAdOutcome.ALREADY_SHOWN
        val ctx = AppOpenContext(
            coldStart = true,
            fromSplash = true,
            canRequestAds = consent.state.value.canRequestAds,
            sdkInitialized = sdk.isInitialized.value,
            fullScreenAdShowing = tracker.fullScreenAdShowing,
            consentFormShowing = tracker.consentFormShowing,
            adAgeMs = splashAds.readyAdAgeMs(),
            adsRemoved = adsRemoved.adsRemoved.value,
            online = connectivity.isOnline.value,
        )
        val decision = AppOpenPolicy.decide(ctx)
        logger.log("splash-app-open gate -> $decision ctx=$ctx")
        if (decision is AppOpenDecision.Skip) {
            return when (decision.reason) {
                AppOpenSkipReason.ADS_REMOVED -> SplashAdOutcome.ADS_REMOVED
                AppOpenSkipReason.OFFLINE, AppOpenSkipReason.NO_CONSENT, AppOpenSkipReason.SDK_NOT_READY -> SplashAdOutcome.UNAVAILABLE
                else -> SplashAdOutcome.SHOW_FAILED
            }
        }
        tracker.fullScreenAdShowing = true
        val result = try {
            showWithRecovery(foreground)
        } finally {
            tracker.fullScreenAdShowing = false
        }
        logger.log("splash-app-open show result=$result")
        if (result == AdShowResult.SHOWN) tracker.recordAppOpenShown()
        return if (result == AdShowResult.SHOWN) SplashAdOutcome.SHOWN else SplashAdOutcome.SHOW_FAILED
    }

    /**
     * Shows the held ad. The ad activity covers ours (foreground false); our return (foreground true) with no dismiss within
     * [SplashTiming.CLOSE_RECOVERY_MS] = the close callback was lost: abandon releases [SplashAppOpenAdRepository.show].
     */
    private suspend fun showWithRecovery(foreground: StateFlow<Boolean>): AdShowResult = coroutineScope {
        val recovery = launch {
            foreground.first { !it }
            foreground.first { it }
            delay(SplashTiming.CLOSE_RECOVERY_MS)
            logger.log("splash-app-open: close callback lost, recovered")
            splashAds.abandon()
        }
        try {
            splashAds.show()
        } finally {
            recovery.cancel()
        }
    }

    companion object {
        /** First load + exactly one retry. */
        const val MAX_ATTEMPTS = 2

        /** Default for callers without a lifecycle signal (always counted as foreground). */
        val ALWAYS_FOREGROUND: StateFlow<Boolean> = MutableStateFlow(true)
    }
}
