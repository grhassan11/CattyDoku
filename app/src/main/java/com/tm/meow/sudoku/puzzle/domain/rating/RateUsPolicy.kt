package com.tm.meow.sudoku.puzzle.domain.rating

import com.tm.meow.sudoku.puzzle.domain.model.AppFlags

/** What a star rating leads to. */
enum class RateAction {
    /** 4-5 stars: open the Play Store listing so the player rates there. */
    STORE_LISTING,

    /** 1-3 stars: the UI opens the feedback email draft (enum name kept for stable analytics/tests). */
    SUBMITTED_LOW,
}

/**
 * The ONE rule for the "Rate us" prompt. Pure, no Android, no clock.
 *
 * Shown at most ONCE ever (automatically): once [AppFlags.rateUsShown] or [AppFlags.rateUsRated] is set it never comes
 * back (re-ask policy: once only). Eligible after the player has WON level [AFTER_LEVEL]; only at a boundary the caller
 * picks (Home, or the user-initiated "next level" tap), never mid-play, never in the tutorial or the daily.
 * Never while a full-screen ad / the consent form is on screen.
 */
object RateUsPolicy {
    /** Prompt becomes eligible once this level has been won. */
    const val AFTER_LEVEL = 5

    const val MAX_STARS = 5

    /** 4 and 5 stars go to the store listing. */
    const val STORE_MIN_STARS = 4

    fun shouldPrompt(
        highestLevelWon: Int,
        flags: AppFlags,
        startFlowComplete: Boolean,
        fullScreenAdShowing: Boolean,
        consentFormShowing: Boolean,
    ): Boolean = when {
        flags.rateUsShown || flags.rateUsRated -> false
        highestLevelWon < AFTER_LEVEL -> false
        !startFlowComplete -> false
        fullScreenAdShowing || consentFormShowing -> false
        else -> true
    }

    fun actionFor(stars: Int): RateAction =
        if (stars.coerceIn(1, MAX_STARS) >= STORE_MIN_STARS) RateAction.STORE_LISTING else RateAction.SUBMITTED_LOW
}
