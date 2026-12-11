package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import org.junit.Assert.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RefreshRemoteConfigTest {

    private class Repo : RemoteConfigRepository {
        var refreshes = 0
        override fun current() = AppRemoteConfig()
        override fun refresh() { refreshes++ }
    }

    private class ThrowingRepo : RemoteConfigRepository {
        override fun current() = AppRemoteConfig()
        override fun refresh() = Unit
        override suspend fun refreshAndAwait() { error("rc down") }
    }

    @Test
    fun invokeAlwaysFetches() {
        val repo = Repo()
        RefreshRemoteConfig(repo)()
        RefreshRemoteConfig(repo)()
        assertEquals(2, repo.refreshes)
    }

    @Test
    fun awaitFetchesAndReturnsWhenDone() = runTest {
        val repo = Repo()
        RefreshRemoteConfig(repo).await()
        assertEquals(1, repo.refreshes)
    }

    @Test
    fun awaitFailsOpen() = runTest {
        RefreshRemoteConfig(ThrowingRepo()).await() // no throw = ready
    }
}
