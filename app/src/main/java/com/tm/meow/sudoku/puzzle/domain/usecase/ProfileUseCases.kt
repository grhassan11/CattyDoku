package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.domain.model.ProfileRules
import com.tm.meow.sudoku.puzzle.domain.repository.ProfileRepository
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * Live profile. First collection (new install or an upgrade without a profile) stores a random avatar + random name from
 * [ProfileRules.DEFAULT_NAMES] once, atomically; afterwards they only change when the player edits them.
 */
class ObserveProfile(
    private val repo: ProfileRepository,
    private val random: Random = Random.Default,
) {
    operator fun invoke(): Flow<PlayerProfile> = flow {
        repo.ensureProfile {
            PlayerProfile(
                avatarId = random.nextInt(1, ProfileRules.AVATAR_COUNT + 1),
                username = ProfileRules.DEFAULT_NAMES[random.nextInt(ProfileRules.DEFAULT_NAMES.size)],
            )
        }
        emitAll(repo.profile)
    }
}

/** Select an avatar. Returns false (nothing stored) for an id outside 1..[ProfileRules.AVATAR_COUNT]. */
class SetAvatar(private val repo: ProfileRepository) {
    suspend operator fun invoke(id: Int): Boolean {
        if (!ProfileRules.isValidAvatar(id)) return false
        repo.setAvatar(id)
        return true
    }
}

sealed interface SetUsernameResult {
    data class Saved(val name: String) : SetUsernameResult
    data object Blank : SetUsernameResult
}

/** Trim, cut to [ProfileRules.USERNAME_MAX], reject blank. */
class SetUsername(private val repo: ProfileRepository) {
    suspend operator fun invoke(raw: String): SetUsernameResult {
        val name = ProfileRules.normalizeUsername(raw) ?: return SetUsernameResult.Blank
        repo.setUsername(name)
        return SetUsernameResult.Saved(name)
    }
}
