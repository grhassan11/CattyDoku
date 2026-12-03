package com.tm.meow.sudoku.puzzle.domain.startup

import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.model.AppFlags
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuSize
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeTimeProvider
import com.tm.meow.sudoku.puzzle.domain.usecase.IsFirstSession
import com.tm.meow.sudoku.puzzle.domain.usecase.MarkStartFlowComplete
import com.tm.meow.sudoku.puzzle.ui.screens.game.FakeAppFlagsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchSessionPolicyTest {

    private fun first(flags: AppFlags) = LaunchSessionPolicy.isFirstSession(flags)

    @Test
    fun freshInstallIsFirstSession() {
        assertTrue(first(AppFlags()))
        // install date alone is written on every launch, including the very first one: not a sign of an earlier session
        assertTrue(first(AppFlags(installDateEpochDay = 20_000L)))
    }

    @Test
    fun upgradedInstallsWithAnyProgressAreLaterSessions() {
        assertFalse(first(AppFlags(tutorialDone = true)))
        assertFalse(first(AppFlags(termsAccepted = true)))
        assertFalse(first(AppFlags(notificationPromptAsked = true)))
        assertFalse(first(AppFlags(lastPlayedLevel = 3)))
        assertFalse(first(AppFlags(sudokuTutorialSeen = setOf(SudokuSize.entries.first()))))
        assertFalse(first(AppFlags(rateUsShown = true)))
        assertFalse(first(AppFlags(payer = true)))
    }

    @Test
    fun storedFlagWins() {
        assertFalse(first(AppFlags(homeReached = true)))
        assertTrue(first(AppFlags(homeReached = false, tutorialDone = true)))
    }

    @Test
    fun homeReachedIsPersistedOnceAndFlipsToLaterSession() = runTest {
        val flags = FakeAppFlagsRepository(AppFlags())
        val tracker = AdSessionTracker(FakeTimeProvider())
        val mark = MarkStartFlowComplete(tracker, flags)
        assertTrue(IsFirstSession(flags)())
        mark()
        mark.persistHomeReached()
        assertTrue(tracker.startFlowComplete)
        assertEquals(true, flags.flags.first().homeReached)
        assertFalse(IsFirstSession(flags)())
        mark.persistHomeReached() // idempotent
        assertEquals(true, flags.flags.first().homeReached)
    }

    @Test
    fun markWithoutFlagsStoreIsANoOp() = runTest {
        MarkStartFlowComplete(AdSessionTracker(FakeTimeProvider())).persistHomeReached() // must not throw
    }
}
