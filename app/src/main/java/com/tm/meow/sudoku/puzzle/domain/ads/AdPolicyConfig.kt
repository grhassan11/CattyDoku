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
    SUDOKU_REVIVE;

    /** Booster units: exactly one network request per "Watch ad" tap (no tap-time retry, never preloaded). */
    val isBooster: Boolean get() = this == LEVELS_BOOSTERS || this == SUDOKU_BOOSTERS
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
    /** Home bottom native ad under the bottom navigation (remote `home_native_ad_show`; the old `level_home_native_ad_show` / `sudoku_home_native_ad_show` keys are unused). */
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

    companion object {
        /** Default of every per-surface show switch. */
        const val DEFAULT_SHOW = true

        /** Shipped slot sizes (never banner by default): Home strip + both completion screens = 112dp native, game slots = 88dp native. */
        val DEFAULT_HOME_NATIVE_SIZE = NativeAdSize.SMALL
        val DEFAULT_GAME_NATIVE_SIZE = NativeAdSize.XSMALL
        val DEFAULT_COMPLETE_NATIVE_SIZE = NativeAdSize.SMALL
    }
}
