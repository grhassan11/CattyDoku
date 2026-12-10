package com.tm.meow.sudoku.puzzle.ui.preload

import com.tm.meow.sudoku.puzzle.domain.model.WorldRules

/** What to do with the art cache on a memory-trim callback. */
enum class TrimAction { NONE, HALF, CLEAR }

/** Pure decisions for the asset pre-warm (no Android types; unit tested). */
object PreloadPolicy {
    /** Devices at or below this heap class (MB) are treated as low-RAM. */
    const val LOW_MEMORY_CLASS_MB = 128

    private const val MB = 1024L * 1024L
    private const val MIN_BUDGET = 2 * MB
    private const val MAX_BUDGET = 64 * MB

    // ComponentCallbacks2 trim levels (literals: the RUNNING_* constants are deprecated on API 34+).
    private const val TRIM_RUNNING_LOW = 10
    private const val TRIM_RUNNING_CRITICAL = 15
    private const val TRIM_UI_HIDDEN = 20
    private const val TRIM_BACKGROUND = 40

    fun isLowRam(isLowRamDevice: Boolean, memoryClassMb: Int): Boolean =
        isLowRamDevice || memoryClassMb <= LOW_MEMORY_CLASS_MB

    /** Art cache budget in bytes: memoryClass / 8 MB, clamped to 2..64 MB. */
    fun cacheBudgetBytes(memoryClassMb: Int): Long = ((memoryClassMb.coerceAtLeast(0) / 8L) * MB).coerceIn(MIN_BUDGET, MAX_BUDGET)

    /** Decode sample size: halve only assets that allow it, only on low-RAM devices. */
    fun sampleSize(lowRam: Boolean, halvable: Boolean): Int = if (lowRam && halvable) 2 else 1

    /** RGB_565 only for opaque assets, only on low-RAM devices. */
    fun useRgb565(lowRam: Boolean, opaque: Boolean): Boolean = lowRam && opaque

    /** Tier 2 / 3 run on normal devices only. */
    fun runSecondaryTiers(lowRam: Boolean): Boolean = !lowRam

    /** Theme index of the world [startLevel] belongs to (tier 1). */
    fun currentThemeIndex(startLevel: Int): Int = WorldRules.themeIndex(startLevel)

    /** Theme indices of the worlds just before / after [startLevel]'s world (tier 2). World 1 has no previous; themes cycle. */
    fun neighbourThemeIndices(startLevel: Int): List<Int> {
        val world = WorldRules.worldNumber(startLevel)
        val current = WorldRules.themeIndex(startLevel)
        val out = ArrayList<Int>(2)
        if (world > 1) out += (world - 2) % WorldRules.THEME_COUNT
        out += world % WorldRules.THEME_COUNT
        return out.filter { it != current }.distinct()
    }

    fun trimAction(level: Int, lowRam: Boolean): TrimAction = when {
        level >= TRIM_BACKGROUND -> TrimAction.CLEAR
        level >= TRIM_UI_HIDDEN -> if (lowRam) TrimAction.CLEAR else TrimAction.NONE
        level >= TRIM_RUNNING_CRITICAL -> TrimAction.CLEAR
        level >= TRIM_RUNNING_LOW -> TrimAction.HALF
        else -> TrimAction.NONE
    }
}
