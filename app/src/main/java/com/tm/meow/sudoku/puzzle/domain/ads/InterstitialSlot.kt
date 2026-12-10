package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier

/**
 * One interstitial ad slot per AdMob interstitial unit of the ad strategy sheet. The data layer maps a slot to its unit id
 * (BuildConfig); the domain only picks the slot. Pure Kotlin, no Android / SDK types.
 *
 * Levels: one slot per level 1..10 plus [LEVEL_11_PLUS]. Sudoku: one slot per tier. [SUDOKU_EXTREME] has no unit of its own
 * yet: the data layer points it at the Master unit (one BuildConfig field to swap when the Extreme unit exists).
 */
enum class InterstitialSlot {
    LEVEL_1, LEVEL_2, LEVEL_3, LEVEL_4, LEVEL_5, LEVEL_6, LEVEL_7, LEVEL_8, LEVEL_9, LEVEL_10,
    LEVEL_11_PLUS,
    SUDOKU_EASY, SUDOKU_MEDIUM, SUDOKU_HARD, SUDOKU_EXPERT, SUDOKU_MASTER, SUDOKU_EXTREME;

    companion object {
        /**
         * Slot of the level being played / just completed (1-based). Level 11 and up, daily (0) and unknown levels (<= 0)
         * use the catch-all [LEVEL_11_PLUS] slot.
         */
        fun forLevel(level: Int): InterstitialSlot = when (level) {
            1 -> LEVEL_1
            2 -> LEVEL_2
            3 -> LEVEL_3
            4 -> LEVEL_4
            5 -> LEVEL_5
            6 -> LEVEL_6
            7 -> LEVEL_7
            8 -> LEVEL_8
            9 -> LEVEL_9
            10 -> LEVEL_10
            else -> LEVEL_11_PLUS
        }

        fun forTier(tier: SudokuTier): InterstitialSlot = when (tier) {
            SudokuTier.EASY -> SUDOKU_EASY
            SudokuTier.MEDIUM -> SUDOKU_MEDIUM
            SudokuTier.HARD -> SUDOKU_HARD
            SudokuTier.EXPERT -> SUDOKU_EXPERT
            SudokuTier.MASTER -> SUDOKU_MASTER
            SudokuTier.EXTREME -> SUDOKU_EXTREME
        }
    }
}
