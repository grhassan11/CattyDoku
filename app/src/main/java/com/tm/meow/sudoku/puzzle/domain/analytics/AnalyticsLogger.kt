package com.tm.meow.sudoku.puzzle.domain.analytics

/**
 * Analytics boundary. Impl (firebase/) never throws; callers never check for Firebase. Collection is on from process
 * start.
 */
interface AnalyticsLogger {
    fun log(event: AnalyticsEvent)

    /** GA4 user property. [name] <= 24 chars, [value] <= 36 chars (see [AnalyticsUserProps]); null clears it. */
    fun setUserProperty(name: String, value: String?)
}

/** Used when Firebase is not configured (no google-services.json) and as the default in tests. */
object NoopAnalyticsLogger : AnalyticsLogger {
    override fun log(event: AnalyticsEvent) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
}
