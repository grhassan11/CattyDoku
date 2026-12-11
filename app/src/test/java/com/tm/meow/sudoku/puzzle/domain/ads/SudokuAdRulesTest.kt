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
    fun useCaseAsksPolicyWithTierSlot() = runTest {
        val show = mockk<ShowInterstitialIfAllowed>()
        coEvery { show(any(), any(), any(), any()) } returns true
        val uc = ShowSudokuInterstitialIfAllowed(show, AdPolicyConfig())

        assertTrue(uc.onWin(SudokuTier.EASY))
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_WON_CONTINUE, 0, false, InterstitialSlot.SUDOKU_EASY) }
        assertTrue(uc.onWin(SudokuTier.MASTER)) // slot is the tier's own unit
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_WON_CONTINUE, 0, false, InterstitialSlot.SUDOKU_MASTER) }
        assertTrue(uc.onRestart(SudokuTier.EASY))
        assertTrue(uc.onRestart(SudokuTier.HARD))
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_RESTART, 0, false, InterstitialSlot.SUDOKU_EASY) }
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_RESTART, 0, false, InterstitialSlot.SUDOKU_HARD) }
        assertTrue(uc.onBack(SudokuTier.EXPERT))
        coVerify(exactly = 1) { show(AdTrigger.SUDOKU_GAME_BACK, 0, false, InterstitialSlot.SUDOKU_EXPERT) }
    }
}
