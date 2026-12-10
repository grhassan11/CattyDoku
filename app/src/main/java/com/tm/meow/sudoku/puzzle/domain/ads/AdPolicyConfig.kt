package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement

/** Rewarded surfaces, each with its own remote switch (see [AdPolicyConfig.rewardedShowFor]). */
enum class RewardedPlacement {
    /** Levels booster "Need one?" dialog + empty-booster play badge (remote `levels_game_boosters_rewarded_ad_show`). */
    LEVELS_BOOSTERS,

    /** Levels lose-screen revive heart (remote `levels_game_revive_rewarded_ad_show`). */
    LEVELS_REVIVE,

    /** Sudoku out-of-hints dialog (remote `sudoku_game_boosters_rewarded_ad_show`). */
    SUDOKU_BOOSTERS,

    /** Sudoku game-over revive (remote `sudoku_game_revive_rewarded_ad_show`). */
    SUDOKU_REVIVE,
}

/**
 * Live source of the ad policy. Consumers call [current] ONCE per decision (atomic read) instead of capturing a config at
 * construction, so a Remote Config value activated mid-session (late fetch, B+C) applies to the next decision. A plain
 * [AdPolicyConfig] is itself a fixed source (defaults / tests).
 */
fun interface AdPolicySource {
    fun current(): AdPolicyConfig
}

/**
 * Ad policy constants in ONE place. Defaults ship in the app; Remote Config overrides by providing a different instance
 * in AdsModule. Nothing else reads raw numbers. There is NO master switch: every format has its own per-surface switch.
 */
data class AdPolicyConfig(
    /** Levels Home bottom native ad (remote `level_home_native_ad_show`). */
    val levelsHomeNativeShow: Boolean = DEFAULT_SHOW,
    /** Levels game-screen compact native slot (remote `levels_game_native_ad_show`). */
    val levelsGameNativeShow: Boolean = DEFAULT_SHOW,
    /** Sudoku game-screen compact native slot (remote `sudoku_game_native_ad_show`). */
    val sudokuGameNativeShow: Boolean = DEFAULT_SHOW,
    /** Levels Level Completed (win) screen sticky bottom native (remote `levels_game_completed_native_ad_show`). */
    val levelsCompleteNativeShow: Boolean = DEFAULT_SHOW,
    /** Sudoku Puzzle solved (win) screen sticky bottom native (remote `sudoku_game_completed_native_ad_show`). */
    val sudokuCompleteNativeShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Levels win (remote `levels_game_completed_interstitial_ad_show`). */
    val levelsWinInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Sudoku win (remote `sudoku_game_completed_interstitial_ad_show`), ANDed with [SudokuAdRules]. */
    val sudokuWinInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Levels lose-dialog Retry (remote `levels_game_restarted_interstitial_ad_show`). */
    val levelsRestartInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Sudoku restart / game-over Retry (remote `sudoku_game_restarted_interstitial_ad_show`), ANDed with [SudokuAdRules]. */
    val sudokuRestartInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Levels / Daily gameplay BACK (remote `levels_gameplay_back_button_interstitial_ad_show`). */
    val levelsBackInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Interstitial on Sudoku gameplay BACK (remote `sudoku_game_back_interstitial_ad_show`). */
    val sudokuBackInterstitialShow: Boolean = DEFAULT_SHOW,
    /** Levels booster rewarded (remote `levels_game_boosters_rewarded_ad_show`). */
    val levelsBoostersRewardedShow: Boolean = DEFAULT_SHOW,
    /** Sudoku hint rewarded (remote `sudoku_game_boosters_rewarded_ad_show`). */
    val sudokuBoostersRewardedShow: Boolean = DEFAULT_SHOW,
    /** Levels revive rewarded (remote `levels_game_revive_rewarded_ad_show`). */
    val levelsReviveRewardedShow: Boolean = DEFAULT_SHOW,
    /** Sudoku revive rewarded (remote `sudoku_game_revive_rewarded_ad_show`). */
    val sudokuReviveRewardedShow: Boolean = DEFAULT_SHOW,
    /** Levels win interstitial cadence from Level 11 on: shows when level % N == 0 (1 = every level). Remote `levels_game_completed_interstitial_ad_frequency`. */
    val levelsWinInterstitialFrequency: Int = DEFAULT_FREQUENCY,
    /** Levels 1..10 that show a win interstitial. Remote `levels_game_first_10_levels_completed_interstitial_ad_frequency`. */
    val levelsFirst10WinInterstitialLevels: Set<Int> = parseLevelList(DEFAULT_FIRST_10_LEVELS),
    /** Sudoku win interstitial cadence on the TOTAL Sudoku win count across all tiers: shows when totalWins % N == 0 (1 = every win). Remote `sudoku_game_completed_interstitial_ad_frequency`. */
    val sudokuWinInterstitialFrequency: Int = DEFAULT_FREQUENCY,
    /** Slot size per native placement (remote `home_native_ad_size`, `levels_game_native_ad_size`, `sudoku_game_native_ad_size`, `levels_game_completed_native_ad_size`, `sudoku_game_completed_native_ad_size`). */
    val levelsHomeNativeSize: NativeAdSize = DEFAULT_HOME_NATIVE_SIZE,
    val levelsGameNativeSize: NativeAdSize = DEFAULT_GAME_NATIVE_SIZE,
    val sudokuGameNativeSize: NativeAdSize = DEFAULT_GAME_NATIVE_SIZE,
    val levelsCompleteNativeSize: NativeAdSize = DEFAULT_COMPLETE_NATIVE_SIZE,
    val sudokuCompleteNativeSize: NativeAdSize = DEFAULT_COMPLETE_NATIVE_SIZE,
) : AdPolicySource {
    override fun current(): AdPolicyConfig = this

    /** Slot size for a native [placement] (what the UI renders and which unit the load uses). */
    fun nativeSizeFor(placement: AdPlacement): NativeAdSize = when (placement) {
        AdPlacement.LEVELS_HOME -> levelsHomeNativeSize
        AdPlacement.LEVELS_GAME -> levelsGameNativeSize
        AdPlacement.SUDOKU_GAME -> sudokuGameNativeSize
        AdPlacement.LEVELS_COMPLETE -> levelsCompleteNativeSize
        AdPlacement.SUDOKU_COMPLETE -> sudokuCompleteNativeSize
    }

    /** False = no interstitial surface is on: never preload or request one. */
    val anyInterstitialShow: Boolean
        get() = levelsWinInterstitialShow || sudokuWinInterstitialShow ||
            levelsRestartInterstitialShow || sudokuRestartInterstitialShow ||
            levelsBackInterstitialShow || sudokuBackInterstitialShow

    /** False = no rewarded surface is on: never preload one. */
    val anyRewardedShow: Boolean
        get() = levelsBoostersRewardedShow || sudokuBoostersRewardedShow ||
            levelsReviveRewardedShow || sudokuReviveRewardedShow

    fun rewardedShowFor(placement: RewardedPlacement): Boolean = when (placement) {
        RewardedPlacement.LEVELS_BOOSTERS -> levelsBoostersRewardedShow
        RewardedPlacement.LEVELS_REVIVE -> levelsReviveRewardedShow
        RewardedPlacement.SUDOKU_BOOSTERS -> sudokuBoostersRewardedShow
        RewardedPlacement.SUDOKU_REVIVE -> sudokuReviveRewardedShow
    }

    /** Cadence for the Levels win interstitial (non-daily): Levels 1..10 use the explicit list, Level 11+ use level % N == 0. */
    fun levelsWinCadenceAllows(level: Int): Boolean = when {
        level <= 0 -> true // unknown level: fail open
        level <= 10 -> level in levelsFirst10WinInterstitialLevels
        else -> level % levelsWinInterstitialFrequency.coerceAtLeast(1) == 0
    }

    /** Cadence for the Sudoku win interstitial: [totalWinsIncludingThis] (all tiers together, persisted) % N == 0. Unknown count (<= 0): fail open. N < 1 falls back to the default. */
    fun sudokuWinCadenceAllows(totalWinsIncludingThis: Int): Boolean {
        if (totalWinsIncludingThis <= 0) return true
        val n = if (sudokuWinInterstitialFrequency >= 1) sudokuWinInterstitialFrequency else DEFAULT_FREQUENCY
        return totalWinsIncludingThis % n == 0
    }

    companion object {
        /** Default of every per-surface show switch. */
        const val DEFAULT_SHOW = true

        /** Shipped slot sizes (never banner by default): Home strip + both completion screens = 112dp native, game slots = 88dp native. */
        val DEFAULT_HOME_NATIVE_SIZE = NativeAdSize.SMALL
        val DEFAULT_GAME_NATIVE_SIZE = NativeAdSize.XSMALL
        val DEFAULT_COMPLETE_NATIVE_SIZE = NativeAdSize.SMALL

        /** Default cadence: every level / win. */
        const val DEFAULT_FREQUENCY = 1

        /** Default Levels 1..10 list (sheet default; the console value is all ten). */
        const val DEFAULT_FIRST_10_LEVELS = "2,4,6,8,10"

        /** "2,4,6" -> {2,4,6}. Tokens that are not ints in 1..10 are dropped. An all-invalid / blank string falls back to the default list. */
        fun parseLevelList(raw: String): Set<Int> {
            val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..10 }.toSet()
            return parsed.ifEmpty { DEFAULT_FIRST_10_LEVELS.split(',').map { it.toInt() }.toSet() }
        }
    }
}
