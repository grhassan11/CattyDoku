package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialSlotTest {

    @Test
    fun levelsOneToTenEachGetTheirOwnSlot() {
        val slots = (1..10).map { InterstitialSlot.forLevel(it) }
        assertEquals(10, slots.toSet().size)
        assertEquals(InterstitialSlot.LEVEL_1, slots.first())
        assertEquals(InterstitialSlot.LEVEL_10, slots.last())
        for (n in 1..10) assertEquals("LEVEL_$n", InterstitialSlot.forLevel(n).name)
    }

    @Test
    fun levelElevenOnwardsDailyAndUnknownUseTheCatchAllSlot() {
        for (n in listOf(11, 12, 50, 999, 0, -1)) assertEquals("$n", InterstitialSlot.LEVEL_11_PLUS, InterstitialSlot.forLevel(n))
    }

    @Test
    fun onlyLevelElevenAndUpResolveToTheElevenPlusSlotForRealLevels() {
        for (n in 1..10) assertTrue("$n", InterstitialSlot.forLevel(n) != InterstitialSlot.LEVEL_11_PLUS)
        assertEquals(InterstitialSlot.LEVEL_11_PLUS, InterstitialSlot.forLevel(11))
    }

    @Test
    fun everySudokuTierMapsToItsOwnSlot() {
        assertEquals(InterstitialSlot.SUDOKU_EASY, InterstitialSlot.forTier(SudokuTier.EASY))
        assertEquals(InterstitialSlot.SUDOKU_MEDIUM, InterstitialSlot.forTier(SudokuTier.MEDIUM))
        assertEquals(InterstitialSlot.SUDOKU_HARD, InterstitialSlot.forTier(SudokuTier.HARD))
        assertEquals(InterstitialSlot.SUDOKU_EXPERT, InterstitialSlot.forTier(SudokuTier.EXPERT))
        assertEquals(InterstitialSlot.SUDOKU_MASTER, InterstitialSlot.forTier(SudokuTier.MASTER))
        assertEquals(InterstitialSlot.SUDOKU_EXTREME, InterstitialSlot.forTier(SudokuTier.EXTREME))
        assertEquals(SudokuTier.entries.size, SudokuTier.entries.map { InterstitialSlot.forTier(it) }.toSet().size)
    }

    @Test
    fun levelAndSudokuSlotsNeverCollide() {
        val levels = (0..12).map { InterstitialSlot.forLevel(it) }.toSet()
        val sudoku = SudokuTier.entries.map { InterstitialSlot.forTier(it) }.toSet()
        assertTrue(levels.intersect(sudoku).isEmpty())
    }
}
