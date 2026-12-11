package com.tm.meow.sudoku.puzzle.data.ads

import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement

/**
 * [RewardedPlacement] -> AdMob rewarded unit id (BuildConfig, defined once in app/build.gradle.kts). Four separate real units
 * (sheet: Level Failed / Level Boosters / Sudoku Failed / Sudoku Boosters). Placements may share a unit (test ids are one Google
 * sample unit); the preloader is keyed by unit id, so shared placements share one preloader.
 */
internal object RewardedUnitIds {
    fun of(placement: RewardedPlacement): String = when (placement) {
        RewardedPlacement.LEVELS_REVIVE -> BuildConfig.ADMOB_REWARDED_LEVEL_FAILED_ID
        RewardedPlacement.LEVELS_BOOSTERS -> BuildConfig.ADMOB_REWARDED_LEVEL_BOOSTERS_ID
        RewardedPlacement.SUDOKU_REVIVE -> BuildConfig.ADMOB_REWARDED_SUDOKU_FAILED_ID
        RewardedPlacement.SUDOKU_BOOSTERS -> BuildConfig.ADMOB_REWARDED_SUDOKU_BOOSTERS_ID
    }
}
