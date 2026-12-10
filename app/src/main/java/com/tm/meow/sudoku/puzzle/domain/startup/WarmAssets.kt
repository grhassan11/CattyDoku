package com.tm.meow.sudoku.puzzle.domain.startup

/**
 * Best-effort art / font / audio pre-warm. Pure contract (no Android types); the Android impl lives in ui/preload.
 * Never touches consent or ad gates. Every call is idempotent and never throws.
 */
interface WarmAssets {
    /**
     * Tier 1, called from the splash warm-up job (parallel with the puzzle prefetch): only what Home and the first screens draw
     * (current world art, nav / heading art, key icons, font). Suspends until done; cancellable.
     */
    suspend fun warmCritical(startLevel: Int)

    /** Tiers 2 + 3, fire-and-forget after Home drew its first frame (neighbour worlds, HUD icons, shop / flags, award cue). */
    fun warmAfterHome()

    companion object {
        /** Does nothing (tests, previews). */
        val NONE: WarmAssets = object : WarmAssets {
            override suspend fun warmCritical(startLevel: Int) = Unit
            override fun warmAfterHome() = Unit
        }
    }
}
