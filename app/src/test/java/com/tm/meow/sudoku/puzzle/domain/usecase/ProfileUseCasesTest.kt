package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.domain.model.ProfileRules
import com.tm.meow.sudoku.puzzle.domain.repository.ProfileRepository
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileUseCasesTest {

    /** Mirrors the DataStore impl: stores defaults only for missing parts. */
    private class FakeProfileRepository(avatar: Int? = null, name: String? = null) : ProfileRepository {
        private val store = MutableStateFlow(avatar to name)
        var ensureCalls = 0
        override val profile: Flow<PlayerProfile> = store.map { (a, n) -> PlayerProfile(a ?: 1, n ?: "?") }
        override suspend fun ensureProfile(defaults: () -> PlayerProfile) {
            ensureCalls++
            val (a, n) = store.value
            if (a == null || n.isNullOrBlank()) {
                val d = defaults()
                store.value = (a ?: d.avatarId) to (if (n.isNullOrBlank()) d.username else n)
            }
        }
        override suspend fun setAvatar(id: Int) { store.value = id to store.value.second }
        override suspend fun setUsername(name: String) { store.value = store.value.first to name }
    }

    @Test
    fun poolHasTwentyDistinctShortAsciiNames() {
        val names = ProfileRules.DEFAULT_NAMES
        assertEquals(ProfileRules.AVATAR_COUNT, names.size)
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.length in 1..ProfileRules.USERNAME_MAX && it.all { c -> c.code in 33..126 } })
    }

    @Test
    fun usernameIsTrimmedCappedAndBlankRejected() = runTest {
        val repo = FakeProfileRepository(3, "Old")
        val set = SetUsername(repo)
        assertEquals(SetUsernameResult.Blank, set("   "))
        assertEquals(SetUsernameResult.Blank, set(""))
        assertEquals("Old", repo.profile.first().username)
        assertEquals(SetUsernameResult.Saved("Kit"), set("  Kit  "))
        assertEquals(SetUsernameResult.Saved("ABCDEFGHIJ"), set("ABCDEFGHIJKLMN"))
        assertEquals("ABCDEFGHIJ", repo.profile.first().username)
    }

    @Test
    fun avatarOutOfRangeIsRejected() = runTest {
        val repo = FakeProfileRepository(5, "N")
        val set = SetAvatar(repo)
        assertEquals(false, set(0))
        assertEquals(false, set(21))
        assertEquals(5, repo.profile.first().avatarId)
        assertEquals(true, set(20))
        assertEquals(20, repo.profile.first().avatarId)
    }

    @Test
    fun firstLaunchAssignsRandomProfileOnceAndKeepsIt() = runTest {
        val repo = FakeProfileRepository()
        val first = ObserveProfile(repo, Random(1))().first()
        assertTrue(first.avatarId in 1..ProfileRules.AVATAR_COUNT)
        assertTrue(first.username in ProfileRules.DEFAULT_NAMES)
        // A later start (different random source) must not change the stored profile.
        val second = ObserveProfile(repo, Random(999))().first()
        assertEquals(first, second)
    }

    @Test
    fun existingProfileIsNeverOverwritten() = runTest {
        val repo = FakeProfileRepository(7, "Mine")
        assertEquals(PlayerProfile(7, "Mine"), ObserveProfile(repo, Random(5))().first())
    }
}
