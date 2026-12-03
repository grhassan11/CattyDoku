package com.tm.meow.sudoku.puzzle.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.tm.meow.sudoku.puzzle.data.local.prefs.PrefKeys
import com.tm.meow.sudoku.puzzle.data.local.prefs.ioSafe
import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.domain.model.ProfileRules
import com.tm.meow.sudoku.puzzle.domain.repository.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Profile in the shared Preferences DataStore (two keys; other prefs are never touched). */
@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ProfileRepository {
    // Missing keys read as avatar 1 / first pool name; ObserveProfile stores real random values before collecting this.
    override val profile: Flow<PlayerProfile> = dataStore.data.ioSafe().map { p ->
        PlayerProfile(
            avatarId = (p[PrefKeys.PROFILE_AVATAR_ID] ?: 1).let { if (ProfileRules.isValidAvatar(it)) it else 1 },
            username = p[PrefKeys.PROFILE_USERNAME] ?: ProfileRules.DEFAULT_NAMES.first(),
        )
    }.distinctUntilChanged()

    override suspend fun ensureProfile(defaults: () -> PlayerProfile) {
        dataStore.edit { p ->
            val missingAvatar = p[PrefKeys.PROFILE_AVATAR_ID] == null
            val missingName = p[PrefKeys.PROFILE_USERNAME].isNullOrBlank()
            if (missingAvatar || missingName) {
                val d = defaults()
                if (missingAvatar) p[PrefKeys.PROFILE_AVATAR_ID] = d.avatarId
                if (missingName) p[PrefKeys.PROFILE_USERNAME] = d.username
            }
        }
    }

    override suspend fun setAvatar(id: Int) {
        dataStore.edit { it[PrefKeys.PROFILE_AVATAR_ID] = id }
    }

    override suspend fun setUsername(name: String) {
        dataStore.edit { it[PrefKeys.PROFILE_USERNAME] = name }
    }
}
