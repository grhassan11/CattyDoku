package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.consent.TelemetryConsentPolicy
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter

/** Push the current consent into Analytics (collection + consent mode) and Crashlytics (collection). Idempotent. */
class ApplyTelemetryConsent(
    private val analytics: AnalyticsLogger,
    private val crash: CrashReporter,
) {
    operator fun invoke(state: ConsentState) {
        val consent = TelemetryConsentPolicy.from(state)
        analytics.applyConsent(
            consent.analytics,
            consent.adStorage,
            consent.adUserData,
            consent.adPersonalization,
        )
        crash.setCollectionEnabled(consent.analytics)
    }
}

/**
 * Splash diagnostics: Crashlytics breadcrumbs + `last_splash_step` key per step (ANR / hang triage), and the splash analytics
 * events (offline, ad outcome, done). No PII. Never throws. Defaults = no-op (tests / previews).
 */
class SplashTelemetry(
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
            // telemetry must never affect the splash
        }
    }

    companion object {
        const val KEY_LAST_STEP = "last_splash_step"
        const val KEY_LAST_AD_OUTCOME = "last_splash_ad_outcome"
    }
}

/**
 * Kick a background Remote Config fetch + activate. Returns immediately; never blocks or extends the splash.
 * [allowed] is the consent gate (A-003): the fetch creates a Firebase installation id and contacts Google, so it only
 * runs once consent allows it. When gated, cached / in-app default values keep working.
 */
class RefreshRemoteConfig(
    private val repository: RemoteConfigRepository,
    private val allowed: () -> Boolean = { true },
    private val online: () -> Boolean = { true },
) {
    operator fun invoke() {
        if (allowed()) repository.refresh()
    }

    /**
     * Splash variant (B): same consent gate, plus skipped while offline (no pointless wait). Bounded by [timeoutMs]; the
     * fetch result activates into [RemoteConfigRepository.current]. Returns true when fresh values are active. Never throws.
     */
    suspend fun awaitFirst(timeoutMs: Long): Boolean {
        if (!allowed()) return false
        if (!online()) {
            repository.refresh() // offline: still arm the single-flight attempt, but do not wait
            return false
        }
        return try {
            repository.refreshAndAwait(timeoutMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            false
        }
    }
}
