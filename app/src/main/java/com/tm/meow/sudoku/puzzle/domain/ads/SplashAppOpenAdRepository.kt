package com.tm.meow.sudoku.puzzle.domain.ads

/**
 * Splash app-open ad slot, separate from the resume ("inner") [AppOpenAdRepository]: its own ad units (first session / later
 * sessions) and its own held ad, so a splash ad is never shown by the resume path and vice versa. Impl lives in data/ads.
 * Retry / wait / show rules live in the domain (ShowAppOpenOnSplash). Never throws.
 */
interface SplashAppOpenAdRepository {
    /**
     * Start ONE load on the unit for this launch type ([firstSession] = first-session unit, else later-session unit). No-op while
     * a load is in flight or an ad is held. Clears an earlier [abandon]. Compliance gates (consent, SDK init) are re-checked.
     */
    fun load(firstSession: Boolean)

    /** True while a load request is in flight. */
    fun isLoading(): Boolean

    /** Age of the held ad in monotonic ms, or null when none is held. */
    fun readyAdAgeMs(): Long?

    /**
     * Show the held ad on the foreground activity; suspends until dismissed / failed, or until [abandon] releases it (lost close
     * callback). The ad is consumed. [AdShowResult.NOT_READY] when none is held. Implementations keep a short start watchdog
     * (show never reported = FAILED).
     */
    suspend fun show(): AdShowResult

    /**
     * Splash wait is over: drop the held ad, destroy a load that lands later (never shown), and release a pending [show]
     * (returns SHOWN when the ad was displayed, else FAILED). Idempotent.
     */
    fun abandon()
}
