package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRemoteConfigTest {

    private class Repo : RemoteConfigRepository {
        var refreshes = 0
        var awaits = 0
        override fun current() = AppRemoteConfig()
        override fun refresh() { refreshes++ }
        override suspend fun refreshAndAwait(timeoutMs: Long): Boolean {
            awaits++
            return true
        }
    }

    @Test
    fun invokeAlwaysFetches() {
        val repo = Repo()
        RefreshRemoteConfig(repo)()
        RefreshRemoteConfig(repo, online = { false })()
        assertEquals(2, repo.refreshes)
    }

    @Test
    fun awaitFirstOnlineAwaitsTheFetch() = runTest {
        val repo = Repo()
        assertTrue(RefreshRemoteConfig(repo).awaitFirst(1_000L))
        assertEquals(1, repo.awaits)
    }

    @Test
    fun awaitFirstOfflineStartsTheFetchWithoutWaiting() = runTest {
        val repo = Repo()
        assertFalse(RefreshRemoteConfig(repo, online = { false }).awaitFirst(1_000L))
        assertEquals(1, repo.refreshes)
        assertEquals(0, repo.awaits)
    }
}
