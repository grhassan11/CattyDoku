package com.tm.meow.sudoku.puzzle.ui.preload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreloadPolicyTest {
    @Test
    fun lowRamByFlagOrHeapClass() {
        assertTrue(PreloadPolicy.isLowRam(isLowRamDevice = true, memoryClassMb = 512))
        assertTrue(PreloadPolicy.isLowRam(false, 128))
        assertTrue(PreloadPolicy.isLowRam(false, 64))
        assertFalse(PreloadPolicy.isLowRam(false, 129))
        assertFalse(PreloadPolicy.isLowRam(false, 256))
    }

    @Test
    fun budgetIsEighthOfHeapClassClamped() {
        val mb = 1024L * 1024L
        assertEquals(32 * mb, PreloadPolicy.cacheBudgetBytes(256))
        assertEquals(64 * mb, PreloadPolicy.cacheBudgetBytes(512))
        assertEquals(64 * mb, PreloadPolicy.cacheBudgetBytes(4096))
        assertEquals(16 * mb, PreloadPolicy.cacheBudgetBytes(128))
        assertEquals(2 * mb, PreloadPolicy.cacheBudgetBytes(8))
        assertEquals(2 * mb, PreloadPolicy.cacheBudgetBytes(-5))
    }

    @Test
    fun halfResAndRgb565OnlyOnLowRam() {
        assertEquals(2, PreloadPolicy.sampleSize(lowRam = true, halvable = true))
        assertEquals(1, PreloadPolicy.sampleSize(lowRam = true, halvable = false))
        assertEquals(1, PreloadPolicy.sampleSize(lowRam = false, halvable = true))
        assertTrue(PreloadPolicy.useRgb565(lowRam = true, opaque = true))
        assertFalse(PreloadPolicy.useRgb565(lowRam = true, opaque = false))
        assertFalse(PreloadPolicy.useRgb565(lowRam = false, opaque = true))
    }

    @Test
    fun secondaryTiersSkippedOnLowRam() {
        assertFalse(PreloadPolicy.runSecondaryTiers(lowRam = true))
        assertTrue(PreloadPolicy.runSecondaryTiers(lowRam = false))
    }

    @Test
    fun currentWorldTheme() {
        assertEquals(0, PreloadPolicy.currentThemeIndex(1))
        assertEquals(0, PreloadPolicy.currentThemeIndex(10))
        assertEquals(1, PreloadPolicy.currentThemeIndex(11))
        assertEquals(0, PreloadPolicy.currentThemeIndex(141)) // world 15 cycles back to theme 0
    }

    @Test
    fun neighboursAreOnePerSideAndWorldOneHasNoPrevious() {
        assertEquals(listOf(1), PreloadPolicy.neighbourThemeIndices(5))
        assertEquals(listOf(0, 2), PreloadPolicy.neighbourThemeIndices(15))
    }

    @Test
    fun neighboursWrapAroundTheThemeCycle() {
        // world 14 (theme 13): previous theme 12, next world 15 = theme 0
        assertEquals(listOf(12, 0), PreloadPolicy.neighbourThemeIndices(135))
        // world 15 (theme 0): previous world 14 = theme 13, next theme 1
        assertEquals(listOf(13, 1), PreloadPolicy.neighbourThemeIndices(141))
    }

    @Test
    fun trimActions() {
        assertEquals(TrimAction.NONE, PreloadPolicy.trimAction(5, lowRam = false))
        assertEquals(TrimAction.HALF, PreloadPolicy.trimAction(10, lowRam = false))
        assertEquals(TrimAction.CLEAR, PreloadPolicy.trimAction(15, lowRam = false))
        assertEquals(TrimAction.NONE, PreloadPolicy.trimAction(20, lowRam = false))
        assertEquals(TrimAction.CLEAR, PreloadPolicy.trimAction(20, lowRam = true))
        assertEquals(TrimAction.CLEAR, PreloadPolicy.trimAction(40, lowRam = false))
        assertEquals(TrimAction.CLEAR, PreloadPolicy.trimAction(80, lowRam = false))
    }
}
