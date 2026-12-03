package com.tm.meow.sudoku.puzzle.domain.model

import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuSize

/** User settings. Defaults match the reference screenshot. */
data class Settings(
    val music: Boolean = true,
    val sfx: Boolean = true,
    val voice: Boolean = true,
    val haptics: Boolean = true,
    val patternMode: Boolean = false,
    /** Evening "streak is about to break" notification. Default ON (still needs the OS permission). */
    val streakReminders: Boolean = true,
    /** Daily 20:00 "Daily Challenge" notification. Default ON (still needs the OS permission). */
    val dailyReminders: Boolean = true,
    /** "Unfinished Sudoku game" notification (~4 h after leaving). Default ON (still needs the OS permission). */
    val sudokuReminders: Boolean = true,
    /** Cosmetic: turns off particles / looping motion / long effects (Levels). Default OFF = effects on. Never changes gameplay or score. */
    val reduceEffects: Boolean = false,
)

/**
 * One-time / bookkeeping flags.
 * [lastPlayedLevel]: 0 = none yet. [installDateEpochDay]: local date, null = not recorded yet.
 * [lastInterstitialLevel] / [sessionAdCount]: ad-gate counters (0 = none).
 */
data class AppFlags(
    val termsAccepted: Boolean = false,
    val tutorialDone: Boolean = false,
    val notificationPromptAsked: Boolean = false,
    val lastPlayedLevel: Int = 0,
    val installDateEpochDay: Long? = null,
    val lastInterstitialLevel: Int = 0,
    val sessionAdCount: Int = 0,
    /** Legacy: Terms/Privacy version accepted on the removed Welcome screen. Kept only so stored prefs stay readable; unused. */
    val termsVersion: Int = 0,
    /** Rate us dialog was shown (the automatic prompt is once only, see RateUsPolicy). */
    val rateUsShown: Boolean = false,
    /** Times the player closed the Rate us dialog without rating ("Not now", back, scrim). */
    val rateUsDismissedCount: Int = 0,
    /** Player gave 4-5 stars and was sent to the store review flow. */
    val rateUsRated: Boolean = false,
    /** Board sizes whose Sudoku tutorial was finished or skipped (mode-local; separate from [tutorialDone]). */
    val sudokuTutorialSeen: Set<SudokuSize> = emptySet(),
    /** Player has had at least one fresh purchase granted. Sticky; stored regardless of analytics consent (feeds the `payer` user property). */
    val payer: Boolean = false,
    /**
     * Last OS notification-permission state the app acted on. A false -> true transition turns every reminder ON once
     * (SyncNotificationPermission); while it stays true the user's per-toggle choices stick.
     */
    val notificationPermissionGranted: Boolean = false,
    /**
     * Home screen reached at least once (persisted on first Home entry). null = never stored: installs from before this
     * flag existed, or a fresh install that has not reached Home yet. See [com.tm.meow.sudoku.puzzle.domain.startup.LaunchSessionPolicy].
     */
    val homeReached: Boolean? = null,
)
