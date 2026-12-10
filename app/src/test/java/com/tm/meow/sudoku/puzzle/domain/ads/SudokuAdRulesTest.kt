package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.domain.sudoku.usecase.ShowSudokuInterstitialIfAllowed
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowInterstitialIfAllowed
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuAdRulesTest {

    @Test
    fun restartShowsOnEveryTier() {
        for (t in SudokuTier.entries) assertTrue("$t", SudokuAdRules.showOnRestart(t))
    }

    @Test
    fun useCaseAsksPolicyWithTierSlotAndTotalWins() = runTest {
        val show = mockk<ShowInterstitialIfAllowed>()
        coEvery { show(any(), any(), any(), any(), any()) } returns true
        val uc = ShowSudokuInterstitialIfAllowed(show, AdPolicyConfig())

        for (n in listOf(null, 1, 2, 3, 7)) assertTrue("win $n", uc.onWin(SudokuTier.EASY, n))
        for (n in listOf(null, 1, 2, 3, 7)) {
            coVerify(exactly = 1) { show(AdTrigger.SUDOKU_WON_CONTINUE, 0, false, InterstitialSlot.SUDOKU_EASY, n) }
        }
        assertTrue(uc.onWin(SudokuTier.MASTER, 4)) // cadence input is the all-tier total, slot is the tier's own unit
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_WON_CONTINUE, 0, false, InterstitialSlot.SUDOKU_MASTER, 4) }
        assertTrue(uc.onRestart(SudokuTier.EASY))
        assertTrue(uc.onRestart(SudokuTier.HARD))
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_RESTART, 0, false, InterstitialSlot.SUDOKU_EASY, null) }
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_RESTART, 0, false, InterstitialSlot.SUDOKU_HARD, null) }
        assertTrue(uc.onBack(SudokuTier.EXPERT))
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_GAME_BACK, 0, false, InterstitialSlot.SUDOKU_EXPERT, null) }
    }
}
