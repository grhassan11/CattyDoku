package com.tm.meow.sudoku.puzzle.domain.ads

/** Moments the app could consider an ad. Only the boundary triggers below can ever show. */
enum class AdTrigger {
    /**
     * Levels win: fired the moment the LAST cat is placed (puzzle solved), BEFORE the Level Complete dialog (name kept for history;
     * there is no Continue-tap ad any more). Cadence: levels frequency / first-10 list.
     */
    LEVEL_WON_CONTINUE,

    /**
     * Sudoku win: fired the moment the LAST number is placed, BEFORE the win dialog (name kept for history; no Continue-tap ad).
     * Cadence: persisted all-tier win total % frequency. Per-surface switch, Remove Ads, tutorial and consent also apply.
     */
    SUDOKU_WON_CONTINUE,

    /** User confirmed a Sudoku restart (Restart dialog) or game-over Retry (once per failed game: VM rule). Not cadence-paced. */
    SUDOKU_RESTART,

    /** User tapped Home / Quit (or system back) on the Sudoku out-of-hearts dialog. Same switch as [SUDOKU_RESTART]; not cadence-paced. */
    SUDOKU_HOME,

    /**
     * User tapped Retry on the lose dialog (remote `levels_game_restarted_interstitial_ad_show`, default on). Shows from Level 1 (no ad-free gate).
     * At most once per failed level (AdsViewModel rule, not a policy rule).
     */
    LOSE_RETRY,

    /** User tapped Home (or system back) on the Levels lose screen. Same gating as [LOSE_RETRY] (same remote switch); own name for analytics. */
    LOSE_HOME,

    /**
     * User tapped the top-bar BACK icon (or system back) mid-game on Levels / Daily. Remote `levels_gameplay_back_button_interstitial_ad_show`.
     * No progress requirement (any tap on a live game).
     * Ad shows only if already loaded (no wait).
     */
    LEVELS_GAME_BACK,

    /** Same as [LEVELS_GAME_BACK] for Sudoku (remote `sudoku_game_back_interstitial_ad_show`). */
    SUDOKU_GAME_BACK,

    // Never boundaries: listed so callers state intent and tests pin the rule.
    DAILY_START,
    APP_LAUNCH,
    APP_RESUME,
    MID_GAMEPLAY,
    TUTORIAL,
}

enum class AdSkipReason {
    DISABLED,
    NOT_A_BOUNDARY,
    NO_CONSENT,
    TUTORIAL,
    /** Player bought Remove Ads (monthly active or forever). */
    ADS_REMOVED,

    /** No validated internet connection: no ad can load, never wait for one. */
    OFFLINE,

    /** Win cadence (Levels: remote frequency / first-10 list; Sudoku: total-win frequency): this win is not an ad win. */
    CADENCE,
}

sealed interface AdDecision {
    data object Show : AdDecision
    data class Skip(val reason: AdSkipReason) : AdDecision
}

/** Everything the policy needs; no Android, no clock reads. */
data class InterstitialContext(
    val trigger: AdTrigger,
    val canRequestAds: Boolean,
    /** Level just completed (win) / failed (retry), 1-based. Ignored for daily. */
    val level: Int,
    val isDaily: Boolean = false,
    val inTutorial: Boolean = false,
    /** Diagnostic only (debug log). Not part of any decision: Levels cadence is level-number based. */
    val winsSinceLastAd: Int = 0,
    /** Remove Ads owned (monthly active OR forever): no interstitial ever. */
    val adsRemoved: Boolean = false,
    /** Validated internet connection present. Default true (callers that do not track connectivity). */
    val online: Boolean = true,
    /** Sudoku win only: persisted total Sudoku wins across ALL tiers, counting this one. Null / <= 0 = unknown (fail open). */
    val sudokuTotalWins: Int? = null,
)

/** Pure show/skip decision. Ad readiness is NOT decided here (that is the AdsRepository's job). */
object InterstitialPolicy {
    fun decide(ctx: InterstitialContext, config: AdPolicyConfig = AdPolicyConfig()): AdDecision {
        fun skip(r: AdSkipReason) = AdDecision.Skip(r)

        if (!switchOn(ctx.trigger, config)) return skip(AdSkipReason.DISABLED)
        if (AdFreePolicy.isSuppressedByPurchase(AdFormat.INTERSTITIAL, ctx.adsRemoved)) return skip(AdSkipReason.ADS_REMOVED)
        val sudoku = ctx.trigger == AdTrigger.SUDOKU_WON_CONTINUE || ctx.trigger == AdTrigger.SUDOKU_RESTART || ctx.trigger == AdTrigger.SUDOKU_HOME
        val back = ctx.trigger == AdTrigger.LEVELS_GAME_BACK || ctx.trigger == AdTrigger.SUDOKU_GAME_BACK
        if (ctx.trigger != AdTrigger.LEVEL_WON_CONTINUE && ctx.trigger != AdTrigger.LOSE_RETRY && ctx.trigger != AdTrigger.LOSE_HOME && !sudoku && !back) {
            return if (ctx.trigger == AdTrigger.TUTORIAL) skip(AdSkipReason.TUTORIAL) else skip(AdSkipReason.NOT_A_BOUNDARY)
        }
        if (ctx.inTutorial) return skip(AdSkipReason.TUTORIAL)
        if (!ctx.online) return skip(AdSkipReason.OFFLINE)
        if (!ctx.canRequestAds) return skip(AdSkipReason.NO_CONSENT)
        // Levels win cadence (sheet v2.1): level-number based, daily always shows. No time-based cap.
        if (ctx.trigger == AdTrigger.LEVEL_WON_CONTINUE && !ctx.isDaily && !config.levelsWinCadenceAllows(ctx.level)) {
            return skip(AdSkipReason.CADENCE)
        }
        // Sudoku win cadence: total wins across all tiers % N == 0 (N = 1: every win). Restart / back are not paced.
        if (ctx.trigger == AdTrigger.SUDOKU_WON_CONTINUE && !config.sudokuWinCadenceAllows(ctx.sudokuTotalWins ?: 0)) {
            return skip(AdSkipReason.CADENCE)
        }
        return AdDecision.Show
    }

    /** Per-surface remote switch of [trigger]. Non-boundary triggers pass here and are rejected as NOT_A_BOUNDARY / TUTORIAL. */
    private fun switchOn(trigger: AdTrigger, config: AdPolicyConfig): Boolean = when (trigger) {
        AdTrigger.LEVEL_WON_CONTINUE -> config.levelsWinInterstitialShow
        AdTrigger.LOSE_RETRY, AdTrigger.LOSE_HOME -> config.levelsRestartInterstitialShow
        AdTrigger.SUDOKU_WON_CONTINUE -> config.sudokuWinInterstitialShow
        AdTrigger.SUDOKU_RESTART, AdTrigger.SUDOKU_HOME -> config.sudokuRestartInterstitialShow
        AdTrigger.LEVELS_GAME_BACK -> config.levelsBackInterstitialShow
        AdTrigger.SUDOKU_GAME_BACK -> config.sudokuBackInterstitialShow
        else -> true
    }
}
