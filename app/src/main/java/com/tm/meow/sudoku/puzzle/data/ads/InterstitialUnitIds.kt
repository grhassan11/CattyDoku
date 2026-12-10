package com.tm.meow.sudoku.puzzle.data.ads

import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot

/**
 * [InterstitialSlot] -> AdMob interstitial unit id (BuildConfig, defined once in app/build.gradle.kts). Slots may share a unit
 * (Extreme = Master until its own unit exists); the preloader is keyed by unit id, so shared slots share one preloader.
 */
internal object InterstitialUnitIds {
    fun of(slot: InterstitialSlot): String = when (slot) {
        InterstitialSlot.LEVEL_1 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_1_ID
        InterstitialSlot.LEVEL_2 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_2_ID
        InterstitialSlot.LEVEL_3 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_3_ID
        InterstitialSlot.LEVEL_4 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_4_ID
        InterstitialSlot.LEVEL_5 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_5_ID
        InterstitialSlot.LEVEL_6 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_6_ID
        InterstitialSlot.LEVEL_7 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_7_ID
        InterstitialSlot.LEVEL_8 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_8_ID
        InterstitialSlot.LEVEL_9 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_9_ID
        InterstitialSlot.LEVEL_10 -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_10_ID
        InterstitialSlot.LEVEL_11_PLUS -> BuildConfig.ADMOB_INTERSTITIAL_LEVEL_11_PLUS_ID
        InterstitialSlot.SUDOKU_EASY -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_EASY_ID
        InterstitialSlot.SUDOKU_MEDIUM -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_MEDIUM_ID
        InterstitialSlot.SUDOKU_HARD -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_HARD_ID
        InterstitialSlot.SUDOKU_EXPERT -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_EXPERT_ID
        InterstitialSlot.SUDOKU_MASTER -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_MASTER_ID
        InterstitialSlot.SUDOKU_EXTREME -> BuildConfig.ADMOB_INTERSTITIAL_SUDOKU_EXTREME_ID
    }
}
