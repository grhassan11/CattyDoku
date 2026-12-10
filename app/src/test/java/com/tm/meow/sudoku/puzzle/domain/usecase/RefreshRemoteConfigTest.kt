package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshRemoteConfigTest {

    private class Repo : RemoteConfigRepository {
        var refreshes = 0
        override fun current() = AppRemoteConfig()
        override fun refresh() { refreshes++ }
    }

    @Test
    fun invokeAlwaysFetches() {
        val repo = Repo()
        RefreshRemoteConfig(repo)()
        RefreshRemoteConfig(repo)()
        assertEquals(2, repo.refreshes)
    }
}
