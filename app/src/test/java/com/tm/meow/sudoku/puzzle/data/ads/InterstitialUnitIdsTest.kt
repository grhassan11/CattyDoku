package com.tm.meow.sudoku.puzzle.data.ads

import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialUnitIdsTest {

    @Test
    fun everySlotHasAnInterstitialUnitId() {
        for (slot in InterstitialSlot.entries) {
            val id = InterstitialUnitIds.of(slot)
            assertTrue("$slot: $id", id.matches(Regex("ca-app-pub-\d+/\d+")))
        }
    }

    @Test
    fun extremeReusesMasterUntilItsOwnUnitExists() {
        assertEquals(InterstitialUnitIds.of(InterstitialSlot.SUDOKU_MASTER), InterstitialUnitIds.of(InterstitialSlot.SUDOKU_EXTREME))
    }

    @Test
    fun allOtherSlotsHaveDistinctUnits() {
        val ids = InterstitialSlot.entries.filter { it != InterstitialSlot.SUDOKU_EXTREME }.map { InterstitialUnitIds.of(it) }
        assertEquals(16, ids.toSet().size)
    }

    @Test
    fun levelSlotsAndSudokuTiersDoNotShareAUnit() {
        assertNotEquals(InterstitialUnitIds.of(InterstitialSlot.LEVEL_11_PLUS), InterstitialUnitIds.of(InterstitialSlot.SUDOKU_EASY))
        assertNotEquals(InterstitialUnitIds.of(InterstitialSlot.LEVEL_1), InterstitialUnitIds.of(InterstitialSlot.LEVEL_2))
    }
}
