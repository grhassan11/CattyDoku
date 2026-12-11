package com.tm.meow.sudoku.puzzle.ui.screens.game

import com.tm.meow.sudoku.puzzle.domain.model.CellMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PraiseAndLineClearTest {
    @Test
    fun catPoolExcludesClearAndNeverRepeats() {
        assertFalse(PraiseKind.CLEAR in PraisePicker.CAT_POOL)
        var prev: PraiseKind? = null
        for (roll in -50..200) {
            val k = PraisePicker.nextForCat(prev, roll * 7919)
            assertTrue(k in PraisePicker.CAT_POOL)
            assertTrue(k != prev)
            prev = k
        }
    }

    @Test
    fun perfectAndClearHaveNoVoice() {
        assertNull(PraisePicker.voiceSfx(PraiseKind.PERFECT))
        assertNull(PraisePicker.voiceSfx(PraiseKind.CLEAR))
        assertTrue(PraisePicker.hasVoice(PraiseKind.WOW))
        assertEquals(8, PraisePicker.CAT_POOL.count { PraisePicker.hasVoice(it) })
    }

    // 3x3 solution columns: row0->0, row1->2, row2->1
    private val sol = intArrayOf(0, 2, 1)
    private fun marks(vararg xs: Int, cats: List<Int> = emptyList()): List<CellMark> =
        List(9) { if (it in xs) CellMark.X else if (it in cats) CellMark.CAT else CellMark.EMPTY }

    @Test
    fun rowOfCorrectCrossesCompletes() {
        // row 0: cat cell is col 0, crosses at 1 and 2
        assertTrue(LineClear.newlyCompleted(3, { sol[it] }, marks(), marks(1, 2)))
    }

    @Test
    fun crossOnSolutionCellDoesNotCount() {
        assertFalse(LineClear.newlyCompleted(3, { sol[it] }, marks(), marks(0, 1, 2)))
    }

    @Test
    fun alreadyCompleteLineIsNotNew() {
        assertFalse(LineClear.newlyCompleted(3, { sol[it] }, marks(1, 2), marks(1, 2, 5)))
    }

    @Test
    fun columnOfCorrectCrossesCompletes() {
        // col 0: cat row is 0, crosses at rows 1, 2 -> idx 3, 6
        assertTrue(LineClear.newlyCompleted(3, { sol[it] }, marks(), marks(3, 6)))
    }
}
