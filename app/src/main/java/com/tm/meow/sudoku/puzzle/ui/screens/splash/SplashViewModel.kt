package com.tm.meow.sudoku.puzzle.ui.screens.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.config.NoopRemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.startup.SplashTiming
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.GatherConsentAndInitAds
import com.tm.meow.sudoku.puzzle.domain.usecase.IsConsentFormShowing
import com.tm.meow.sudoku.puzzle.domain.usecase.IsFirstSession
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveOnline
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveReturningLaunch
import com.tm.meow.sudoku.puzzle.domain.usecase.PrefetchLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadGameNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.RefreshRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.usecase.ResolveStartLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowAppOpenOnSplash
import com.tm.meow.sudoku.puzzle.domain.usecase.SplashAdOutcome
import com.tm.meow.sudoku.puzzle.domain.usecase.SplashTelemetry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface SplashEvent {
    /** Splash started with no validated internet connection: the screen shows a Toast. At most once per splash. */
    data object Offline : SplashEvent

    /** Consent + ads init done (or timed out / failed open), splash ad step over: move on to the next start step. */
    data object Finished : SplashEvent
}

/**
 * In-app splash and startup gate. Order (consent first, unchanged): UMP consent -> ads SDK init ([GatherConsentAndInitAds],
 * fail-open) -> Remote Config await (bounded) -> splash app-open load. Alongside, best-effort warm-up of the puzzle cache. The gate
 * loop ([SplashTiming]) holds until consent is done + the brand minimum + warm-up (capped); hard cap [SplashTiming.MAX_MS]. Then the
 * splash app-open wait / show ([ShowAppOpenOnSplash], own slot, first / later session unit), then the Home native preloads, then
 * [SplashEvent.Finished]. Home / Tutorial never appears under the ad.
 *
 * Clocks count FOREGROUND time only: [onForeground] (fed by the screen's start / stop) pauses the gate loop and the ad wait while
 * the app is in the background; the UMP form on screen pauses the gate loop too. While the splash runs the resume app-open is
 * blocked ([ShowAppOpenOnSplash.onSplashStart] / [ShowAppOpenOnSplash.onSplashEnd], the end also runs on error / cancellation).
 *
 * [start] is idempotent and called by the route once the screen is RESUMED (UMP needs a resumed Activity). The ViewModel survives
 * rotation, so consent never runs twice. If the Activity finishes (Back = exit), viewModelScope cancels the work and the
 * `finally` still clears the splash gate.
 */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val observeReturningLaunch: ObserveReturningLaunch,
    private val isFirstSession: IsFirstSession,
    private val resolveStartLevel: ResolveStartLevel,
    private val prefetchLevel: PrefetchLevel,
    private val gather: GatherConsentAndInitAds,
    private val isConsentFormShowing: IsConsentFormShowing,
    private val showAppOpenOnSplash: ShowAppOpenOnSplash,
    private val preloadNative: PreloadGameNativeAd,
    private val refreshRemoteConfig: RefreshRemoteConfig = RefreshRemoteConfig(NoopRemoteConfigRepository),
    private val observeOnline: ObserveOnline = ObserveOnline(AlwaysOnline),
    private val telemetry: SplashTelemetry = SplashTelemetry(),
) : ViewModel() {

    private val eventChannel = Channel<SplashEvent>(Channel.BUFFERED)
    val events: Flow<SplashEvent> = eventChannel.receiveAsFlow()

    private val foreground = MutableStateFlow(true)

    /** Splash screen started (true) / stopped (false: background, or the ad activity on top). */
    val isForeground: StateFlow<Boolean> = foreground.asStateFlow()

    private var started = false

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch { run() }
    }

    /** Fed by the screen's lifecycle: start = true, stop / dispose = false. Pauses the splash clocks while false. */
    fun onForeground(isStarted: Boolean) {
        foreground.value = isStarted
    }

    private suspend fun run() {
        var elapsed = 0L
        showAppOpenOnSplash.onSplashStart() // resume app-open blocked from here until the finally below
        try {
            telemetry.step("start", elapsed)
            val offline = try {
                !observeOnline().value
            } catch (t: Throwable) {
                false
            }
            if (offline) {
                telemetry.offline()
                eventChannel.trySend(SplashEvent.Offline)
            }
            // Tutorial done = a returning launch (short minimum). A read failure counts as first launch.
            val returning = try {
                observeReturningLaunch().first()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                false
            }
            // First session = Home never reached (upgrade-safe). Picks the splash ad flag + unit. Read failure = later session.
            val firstSession = try {
                isFirstSession()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                false
            }
            val consent: Job = viewModelScope.launch {
                try {
                    gather()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // fail open: ads stay off
                }
                telemetry.step("consent_done", elapsed)
                // Remote Config: consent is resolved, so the consent-gated fetch may start. Await it briefly BEFORE the first policy
                // read below, so a freshly published value applies on this very launch. Bounded (RC_AWAIT_MS), skipped offline /
                // without consent; timeout or failure = cached / default values. Inside the consent job: covered by MAX_MS.
                try {
                    refreshRemoteConfig.awaitFirst(SplashTiming.RC_AWAIT_MS)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // defaults stay
                }
                telemetry.step("rc_done", elapsed)
                // Consent + SDK init done: start the splash app-open load now, in parallel with the min splash / warm-up.
                // Gated inside (RC flags, Remove Ads, offline, consent, SDK), idempotent, never throws.
                showAppOpenOnSplash.preload(firstSession)
            }
            val warm: Job = viewModelScope.launch {
                try {
                    prefetchLevel(resolveStartLevel())
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // best effort: the game screen loads (and reports failure) by itself
                }
            }
            while (!SplashTiming.shouldProceed(elapsed, consent.isCompleted, warm.isCompleted, returning)) {
                // Background: the clock stops (time already counted is kept).
                if (!foreground.value) foreground.first { it }
                delay(SplashTiming.TICK_MS)
                // A tick during which the app went to the background, or the user reads the consent form, is not counted.
                elapsed += SplashTiming.countedTickMs(foreground.value, isConsentFormShowing())
            }
            telemetry.step("gate_done", elapsed)
            // Splash app-open: wait (foreground time, rest of the 15 s budget, floor 5 s) + show. Returns when dismissed / failed /
            // skipped / timed out; Finished only follows, so Home / Tutorial never appears under the ad. Never throws.
            val outcome = try {
                showAppOpenOnSplash(SplashTiming.appOpenWaitMs(returning, elapsed), firstSession, foreground)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                SplashAdOutcome.ERROR
            }
            telemetry.adOutcome(outcome, firstSession, elapsed)
            // The shared bottom native ad (LEVELS_HOME placement; one slot for all tabs) into the app-wide cache, started only AFTER the app-open step so the requests never
            // compete (the app-open load must win). Each gated inside the use case. Not awaited; Home joins an in-flight one.
            try {
                preloadNative(AdPlacement.LEVELS_HOME)
            } catch (t: Throwable) {
                // best effort: Home loads by itself
            }
            telemetry.done(elapsed, returning)
        } finally {
            // Normal end, error or cancellation (Activity finished): late splash ad destroyed, resume app-open allowed again.
            showAppOpenOnSplash.onSplashEnd()
        }
        eventChannel.send(SplashEvent.Finished)
    }
}
