package com.tm.meow.sudoku.puzzle.domain.model

/** The player's public profile: avatar id (1..[ProfileRules.AVATAR_COUNT]) and display name (1..[ProfileRules.USERNAME_MAX] chars). */
data class PlayerProfile(val avatarId: Int, val username: String)

object ProfileRules {
    const val AVATAR_COUNT = 20
    const val USERNAME_MAX = 10

    /** First-launch / upgrade name pool: ASCII, no spaces, each at most [USERNAME_MAX] chars. Persisted once, never re-rolled. */
    val DEFAULT_NAMES: List<String> = listOf(
        "Whiskers", "MeowMaster", "Purrfect", "Pawsome", "Mittens",
        "Kitty", "Sudokat", "Puzzlecat", "Fluffy", "Tigger",
        "Snowball", "Biscuit", "Noodle", "Muffin", "Pumpkin",
        "Cuddles", "Marshmallo", "SirPurr", "Boba", "Nyan",
    )

    fun isValidAvatar(id: Int): Boolean = id in 1..AVATAR_COUNT

    /** Trimmed name, or null when blank. Longer input is cut to [USERNAME_MAX]. */
    fun normalizeUsername(raw: String): String? = raw.trim().take(USERNAME_MAX).trim().ifEmpty { null }
}
