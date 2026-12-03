package com.tm.meow.sudoku.puzzle.domain.repository

import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    val profile: Flow<PlayerProfile>

    /**
     * Atomically stores [defaults] for whichever of avatar / username is not stored yet; stored values are never touched.
     * [defaults] runs inside the write transaction, only when something is missing.
     */
    suspend fun ensureProfile(defaults: () -> PlayerProfile)

    suspend fun setAvatar(id: Int)

    suspend fun setUsername(name: String)
}
