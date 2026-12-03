package com.tm.meow.sudoku.puzzle.domain.startup

import com.tm.meow.sudoku.puzzle.domain.model.AppFlags

/**
 * First vs later session for the splash app-open ad (picks the RC flag and the ad unit). Pure.
 *
 * First session = Home has never been reached. The persisted [AppFlags.homeReached] decides once it is stored. When it was
 * never stored (installs from before the flag existed, or a fresh install not yet at Home) the answer is derived from
 * progress that only an existing player can have: an upgraded install counts as a LATER session, never as a first one.
 */
object LaunchSessionPolicy {

    fun isFirstSession(flags: AppFlags): Boolean {
        flags.homeReached?.let { return !it }
        return !hasExistingProgress(flags)
    }

    /** Any trace of an earlier session (each of these is only ever set by a player who used the app before). */
    fun hasExistingProgress(flags: AppFlags): Boolean =
        flags.tutorialDone ||
            flags.termsAccepted ||
            flags.notificationPromptAsked ||
            flags.lastPlayedLevel > 0 ||
            flags.sudokuTutorialSeen.isNotEmpty() ||
            flags.rateUsShown ||
            flags.payer
}
