package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier

/**
 * Pure Sudoku interstitial rules (product spec). Consent / Remove Ads / kill switch are enforced afterwards by
 * [InterstitialPolicy]; ad readiness / load failure by the AdsRepository (fail open).
 *
 * Win and restart: every tier shows (no frequency capping).
 */
object SudokuAdRules {
    fun showOnRestart(@Suppress("UNUSED_PARAMETER") tier: SudokuTier): Boolean = true
}
