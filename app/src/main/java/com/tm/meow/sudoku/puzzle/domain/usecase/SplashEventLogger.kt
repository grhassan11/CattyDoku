package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter

/**
 * Splash diagnostics: Crashlytics breadcrumbs + `last_splash_step` key per step (ANR / hang triage), and the splash analytics
 * events (offline, ad outcome, done). No PII. Never throws. Defaults = no-op (tests / previews).
 */
class SplashEventLogger(
    private val analytics: AnalyticsLogger = NoopAnalyticsLogger,
    private val crash: CrashReporter = NoopCrashReporter,
) {
    fun step(step: String, elapsedMs: Long) = safe {
        crash.log("splash:$step elapsed_ms=$elapsedMs")
        crash.setCustomKey(KEY_LAST_STEP, step)
    }

    fun offline() = safe {
        crash.log("splash:offline")
        analytics.log(AnalyticsEvent.SplashOffline)
    }

    fun adOutcome(outcome: SplashAdOutcome, firstSession: Boolean, elapsedMs: Long) = safe {
        crash.log("splash:ad outcome=${outcome.label} first_session=$firstSession elapsed_ms=$elapsedMs")
        crash.setCustomKey(KEY_LAST_AD_OUTCOME, outcome.label)
        analytics.log(AnalyticsEvent.SplashAdResult(outcome.label, firstSession))
    }

    fun done(elapsedMs: Long, returning: Boolean) = safe {
        crash.log("splash:done elapsed_ms=$elapsedMs")
        crash.setCustomKey(KEY_LAST_STEP, "done")
        analytics.log(AnalyticsEvent.SplashDone(elapsedMs, returning))
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            // logging must never affect the splash
        }
    }

    companion object {
        const val KEY_LAST_STEP = "last_splash_step"
        const val KEY_LAST_AD_OUTCOME = "last_splash_ad_outcome"
    }
}
