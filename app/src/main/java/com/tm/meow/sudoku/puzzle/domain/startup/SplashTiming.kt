package com.tm.meow.sudoku.puzzle.domain.startup

/**
 * When the in-app splash may hand over. Pure: callers pass elapsed time and what finished.
 *
 * Three jobs run in parallel while the splash shows:
 *  - consent gate (UMP + MobileAds.initialize): REQUIRED, no app-side cap (relies on the SDK callbacks; fail-open inside the use case);
 *  - Remote Config fetch: REQUIRED, no app-side cap; success or failure = done; offline = done at once (cached / defaults). Never behind consent;
 *  - warm-up (puzzle cache prefetch): best effort, abandoned after [WARM_CAP_MS].
 * No fake waits beyond the brand minimum. The caller does not advance [elapsedMs] while the UMP form is on
 * screen (the user is reading it) or while the app is in the background, so the caps only measure our own foreground waiting.
 */
object SplashTiming {
    /** First launch (terms not yet accepted): show the brand frame long enough to read. */
    const val MIN_FIRST_MS = 1_200L

    /** Returning launch: only a short beat so the cream frame does not read as a flash. */
    const val MIN_RETURNING_MS = 350L

    /**
     * Splash app-open ad budget (12 s), always the FULL amount (nothing is subtracted). Starts at 0 once consent + SDK init and
     * Remote Config are done and the splash ad wait begins, in foreground time; UMP form time, the RC wait and the warm-up are
     * not part of it. On expiry the splash proceeds without an ad.
     */
    const val MAX_MS = 12_000L

    /** Warm-up is optional: stop waiting for it after this. */
    const val WARM_CAP_MS = 3_000L

    /** Loop step for the ticker. */
    const val TICK_MS = 50L

    /** Splash app-open wait: decision check period (first check at once, then every period of foreground time). */
    const val AD_CHECK_MS = 1_000L

    /** Splash app-open wait: sub-step inside a check period (background pause + retry timing granularity). */
    const val AD_SUB_TICK_MS = 100L

    /** Splash app-open: the single retry goes out this long (foreground time) after a load came back without an ad. */
    const val AD_RETRY_DELAY_MS = 2_000L

    /**
     * Lost close callback: the app came back to the foreground while the splash ad was "showing" and no dismiss arrived within
     * this time = treated as closed.
     */
    const val CLOSE_RECOVERY_MS = 1_000L

    /**
     * One tick of the splash gate loop. Background ([foregroundAfterTick] false) pauses it: no time is counted while in the background,
     * and a tick during which the app went to the background is not counted either. The UMP form on screen pauses it too.
     * Returns the elapsed time to add (0 or [TICK_MS]).
     */
    fun countedTickMs(foregroundAfterTick: Boolean, consentFormShowing: Boolean): Long =
        if (foregroundAfterTick && !consentFormShowing) TICK_MS else 0L

    fun minMs(returning: Boolean): Long = if (returning) MIN_RETURNING_MS else MIN_FIRST_MS

    /** Gate: consent + SDK init done AND Remote Config done (success or failure) AND brand minimum AND (warm-up done or capped). */
    fun shouldProceed(
        elapsedMs: Long,
        consentDone: Boolean,
        configDone: Boolean,
        warmDone: Boolean,
        returning: Boolean,
    ): Boolean =
        consentDone && configDone && elapsedMs >= minMs(returning) && (warmDone || elapsedMs >= WARM_CAP_MS)
}
