package com.tm.meow.sudoku.puzzle.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ComboScoringTest {
    @Test
    fun firstPlacementIsBaseOnly() {
        assertEquals(0, ComboScoring.bonusFor(0))
        assertEquals(0, ComboScoring.bonusFor(1))
        assertEquals(100, ComboScoring.pointsFor(1))
    }

    @Test
    fun bonusGrowsWithStreak() {
        assertEquals(listOf(100, 120, 150, 180, 210, 240, 270, 300), (1..8).map { ComboScoring.pointsFor(it) })
    }

    @Test
    fun bonusIsCapped() {
        assertEquals(ComboScoring.MAX_BONUS, ComboScoring.bonusFor(8))
        assertEquals(ComboScoring.MAX_BONUS, ComboScoring.bonusFor(500))
    }

    @Test
    fun comboBonusAddsToScoreAndIsNotNegative() {
        val calc = ScoreCalculator()
        val base = ScoreInput(size = 5, correctPlacements = 2, heartsLost = 0, hintsUsed = 0, elapsedSeconds = 0, won = false)
        assertEquals(200, calc.compute(base).total)
        val withCombo = calc.compute(base.copy(comboBonus = 20))
        assertEquals(220, withCombo.total)
        assertEquals(20, withCombo.comboBonus)
        assertEquals(200, calc.compute(base.copy(comboBonus = -50)).total)
    }
}
