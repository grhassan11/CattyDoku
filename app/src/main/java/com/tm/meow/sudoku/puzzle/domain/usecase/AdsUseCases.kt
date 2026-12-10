package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.domain.ads.AdDecision
import com.tm.meow.sudoku.puzzle.domain.ads.AdFormat
import com.tm.meow.sudoku.puzzle.domain.ads.AdFreePolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AdLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.AdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicySource
import com.tm.meow.sudoku.puzzle.domain.ads.NoopAdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdTrigger
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialContext
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialPolicy
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.NoAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/**
 * Startup step: gather consent (UMP), THEN initialise ads, only if consent allows. Order is the contract (consent before init).
 * Never throws: consent / ads problems must not block the app (fail open to "continue", ads stay off).
 */
class GatherConsentAndInitAds(
    private val consent: ConsentRepository,
    private val ads: AdsRepository,
    private val tracker: AdSessionTracker? = null,
) {
    suspend operator fun invoke() {
        tracker?.startupGatherStarted = true
        safely { consent.gatherConsent() }
        if (consent.state.value.canRequestAds) safely { ads.initialize() }
        tracker?.startupGatherFinished = true
    }

    /**
     * Re-attempt SDK init after a failed / skipped first attempt. No UMP form. No-op unless the
     * startup gather finished, no form is on screen, consent allows ads and the SDK is not up. Repo init is mutex-guarded.
     */
    suspend fun retryInit() {
        val t = tracker ?: return
        if (!t.startupGatherFinished || t.consentFormShowing) return
        if (ads.isSdkInitialized || !consent.state.value.canRequestAds) return
        safely { ads.initialize() }
    }
}

/** Interstitial preload state of [InterstitialSlot], for the one delayed retry after a failed load. */
class ObserveInterstitialLoad(private val ads: AdsRepository) {
    operator fun invoke(slot: InterstitialSlot): Flow<AdLoadState> = ads.interstitialLoadState(slot)
}

/** Re-try a failed / skipped SDK init (game screen entry). See [GatherConsentAndInitAds.retryInit]; no-op when not applicable. Never throws. */
class RetryAdsInit(private val gather: GatherConsentAndInitAds) {
    suspend operator fun invoke() = safely { gather.retryInit() }
}

/**
 * Fallback for a launch that skips the in-app splash: after process death the nav back stack is restored (e.g. Home / Game)
 * and the splash, which normally runs [GatherConsentAndInitAds], is not on it. Runs the same startup step (UMP consent, then
 * ads init; the Remote Config fetch starts first and never waits for consent) unless it already started this process. Idempotent; never throws.
 * App Open needs only consent + SDK init (no start-flow gate).
 */
class EnsureConsentAndAdsInit(
    private val gather: GatherConsentAndInitAds,
    private val refreshRemoteConfig: RefreshRemoteConfig,
    private val tracker: AdSessionTracker,
) {
    /** True when this call ran the startup step, false when it had already started. */
    suspend operator fun invoke(): Boolean {
        if (tracker.startupGatherStarted) {
            safely { gather.retryInit() } // startup already ran: only re-try a failed SDK init
            return false
        }
        tracker.startupGatherStarted = true // claim before the first suspension: no second caller can slip in
        // Remote Config is not consent-gated (Rule 1): kick its fetch first (non-blocking), then run consent + ads init.
        safely { refreshRemoteConfig() }
        safely { gather() }
        return true
    }
}

/** True while the UMP form is on screen. The splash stops its hard-cap clock meanwhile (the user is reading). */
class IsConsentFormShowing(private val tracker: AdSessionTracker) {
    operator fun invoke(): Boolean = tracker.consentFormShowing
}

class ObserveConsentState(private val consent: ConsentRepository) {
    operator fun invoke(): Flow<ConsentState> = consent.state
}

/** Settings "Privacy settings": reopen the UMP form; if that grants ads, bring the SDK up. */
class ShowPrivacyOptions(
    private val consent: ConsentRepository,
    private val ads: AdsRepository,
) {
    suspend operator fun invoke() {
        safely { consent.showPrivacyOptions() }
        if (consent.state.value.canRequestAds) safely { ads.initialize() }
    }
}

/** Count a completed (won) non-daily level (diagnostic win counter; Levels cadence is level-number based). */
class RecordLevelWon(private val tracker: AdSessionTracker) {
    operator fun invoke(isDaily: Boolean) {
        if (!isDaily) tracker.recordWin()
    }
}

/** Count a completed Sudoku win (own diagnostic counter; Levels counter untouched). */
class RecordSudokuWon(private val tracker: AdSessionTracker) {
    operator fun invoke() = tracker.recordSudokuWin()
}

/**
 * Keep the interstitial of [InterstitialSlot] loaded for the next win / restart boundary (only that slot stays loaded).
 * `null` slot = re-kick the last requested slot (reconnect recovery). Idempotent, never throws.
 */
class PreloadInterstitialAd(
    private val consent: ConsentRepository,
    private val ads: AdsRepository,
    private val config: AdPolicySource,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val logger: AdLogger = NoopAdLogger,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
) {
    operator fun invoke(slot: InterstitialSlot? = null) {
        try {
            val cfg = config.current()
            val why = when {
                !cfg.anyInterstitialShow -> "all interstitial switches off"
                AdFreePolicy.isSuppressedByPurchase(AdFormat.INTERSTITIAL, adsRemoved.adsRemoved.value) -> "ads removed"
                !connectivity.isOnline.value -> "offline"
                !consent.state.value.canRequestAds -> "no consent"
                !ads.isSdkInitialized -> "sdk not initialized"
                else -> null
            }
            if (why != null) {
                logger.log("preload interstitial skipped: $why")
                return
            }
            ads.preloadInterstitial(slot)
        } catch (t: Throwable) {
            // fail open
        }
    }
}

/**
 * Decide with the pure [InterstitialPolicy], show if allowed, record. Returns true when an ad was shown.
 * Always returns (fail open): the caller continues navigation whatever happens.
 */
class ShowInterstitialIfAllowed(
    private val consent: ConsentRepository,
    private val ads: AdsRepository,
    private val tracker: AdSessionTracker,
    private val config: AdPolicySource,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val logger: AdLogger = NoopAdLogger,
    private val analytics: AnalyticsLogger = NoopAnalyticsLogger,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
) {
    suspend operator fun invoke(
        trigger: AdTrigger,
        level: Int,
        isDaily: Boolean = false,
        /** Interstitial slot to show. Null = Levels triggers use [InterstitialSlot.forLevel]; Sudoku triggers MUST pass their tier slot. */
        slot: InterstitialSlot? = null,
        /** Sudoku win only: persisted total Sudoku wins (all tiers) including this one, for the cadence. Null = unknown (fail open). */
        sudokuTotalWins: Int? = null,
    ): Boolean {
        return try {
            val cfg = config.current() // one read per decision
            val ctx = InterstitialContext(
                trigger = trigger,
                canRequestAds = consent.state.value.canRequestAds,
                level = level,
                isDaily = isDaily,
                winsSinceLastAd = if (trigger == AdTrigger.SUDOKU_WON_CONTINUE || trigger == AdTrigger.SUDOKU_RESTART || trigger == AdTrigger.SUDOKU_HOME) tracker.sudokuWinsSinceLastAd else tracker.winsSinceLastAd,
                adsRemoved = adsRemoved.adsRemoved.value,
                online = connectivity.isOnline.value,
                sudokuTotalWins = sudokuTotalWins,
            )
            val decision = InterstitialPolicy.decide(ctx, cfg)
            val inputs = "trigger=${ctx.trigger} level=${ctx.level} daily=${ctx.isDaily} wins=${ctx.winsSinceLastAd} " +
                "consent=${ctx.canRequestAds} adsRemoved=${ctx.adsRemoved}"
            if (decision != AdDecision.Show) {
                logger.log("decide -> SKIP ${(decision as? AdDecision.Skip)?.reason} | $inputs")
                return false
            }
            val sudokuTrigger = trigger == AdTrigger.SUDOKU_WON_CONTINUE || trigger == AdTrigger.SUDOKU_RESTART || trigger == AdTrigger.SUDOKU_HOME || trigger == AdTrigger.SUDOKU_GAME_BACK
            val resolved = slot ?: if (sudokuTrigger) null else InterstitialSlot.forLevel(level)
            if (resolved == null) {
                logger.log("decide -> SKIP no slot for sudoku trigger | $inputs")
                return false
            }
            logger.log("decide -> SHOW slot=$resolved | $inputs sudokuTotalWins=$sudokuTotalWins")
            // Blocks app-open while the interstitial (and its load wait) is in flight.
            tracker.fullScreenAdShowing = true
            val result = try {
                // Only a READY preloaded ad: no load wait for any trigger (never delay the player).
                ads.showIfReady(resolved)
            } finally {
                tracker.fullScreenAdShowing = false
            }
            logger.log("showIfReady -> $result (level=$level)")
            analytics.log(AnalyticsEvent.AdInterstitial(if (result == AdShowResult.SHOWN) "shown" else "failed", trigger.name.lowercase()))
            if (result == AdShowResult.SHOWN) {
                tracker.recordShown()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            false
        }
    }
}

private suspend inline fun safely(block: () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        // fail open
    }
}
