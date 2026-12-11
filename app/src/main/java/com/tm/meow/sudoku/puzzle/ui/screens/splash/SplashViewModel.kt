package com.tm.meow.sudoku.puzzle.ui.screens.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.config.NoopRemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.startup.SplashTiming
import com.tm.meow.sudoku.puzzle.domain.startup.WarmAssets
import com.tm.meow.sudoku.puzzle.domain.usecase.GatherConsentAndInitAds
import com.tm.meow.sudoku.puzzle.domain.usecase.IsConsentFormShowing
import com.tm.meow.sudoku.puzzle.domain.usecase.IsFirstSession
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveOnline
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveReturningLaunch
import com.tm.meow.sudoku.puzzle.domain.usecase.PrefetchLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.RefreshRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.usecase.ResolveStartLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowAppOpenOnSplash
import com.tm.meow.sudoku.puzzle.domain.usecase.SplashAdOutcome
import com.tm.meow.sudoku.puzzle.domain.usecase.SplashEventLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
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

    /** Consent + ads init done (or failed open), splash ad step over: move on to the next start step. */
    data object Finished : SplashEvent
}

/**
 * In-app splash and startup gate. Three jobs start together: UMP consent -> ads SDK init ([GatherConsentAndInitAds], fail-open);
 * Remote Config fetch ([RefreshRemoteConfig.await]; runs PARALLEL to consent, never behind it, awaited by the splash; success or
 * failure = ready, offline = ready at once with cached / default values, no app-side cap); best-effort warm-up of the puzzle cache.
 * The gate loop ([SplashTiming]) holds until consent + SDK init are done AND config is ready, plus the brand minimum and warm-up
 * (capped); consent and config have no app-side cap. Once both are ready the splash app-open load starts (RC flags are fresh), and
 * the splash app-open wait / show ([ShowAppOpenOnSplash], own slot, first / later session unit) gets the FULL 12 s budget from 0
 * (foreground time; UMP, RC wait and warm-up are not counted). Offline = no ad request, straight on. Then the Home native
 * preloads, then [SplashEvent.Finished]. Home / Tutorial never appears under the ad.
 *
 * Clocks count FOREGROUND time only: [onForeground] (fed by the screen's start / stop) pauses the gate loop and the ad wait while
 * the app is in the background; the UMP form on screen pauses the gate loop too. While the splash runs the resume app-open is
 * blocked ([ShowAppOpenOnSplash.onSplashStart] / [ShowAppOpenOnSplash.onSplashEnd], the end also runs on error / cancellation).
 * Remove Ads is never awaited here: the saved entitlement is read live before every ad request and before the show.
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
    private val refreshRemoteConfig: RefreshRemoteConfig = RefreshRemoteConfig(NoopRemoteConfigRepository),
    private val observeOnline: ObserveOnline = ObserveOnline(AlwaysOnline),
    private val splashEvents: SplashEventLogger = SplashEventLogger(),
    private val warmAssets: WarmAssets = WarmAssets.NONE,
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
            splashEvents.step("start", elapsed)
            val offline = try {
                !observeOnline().value
            } catch (t: Throwable) {
                false
            }
            if (offline) {
                splashEvents.offline()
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
            // Remote Config: starts at once, PARALLEL to consent, NEVER behind it (Rule 1). The splash AWAITS it (the gate below):
            // fetch finished, success or failure = ready. Offline = ready at once (cached / defaults; a fetch is still kicked
            // fire-and-forget so a flaky "offline" reading does not skip it). No cap.
            val config: Job = viewModelScope.launch {
                try {
                    if (offline) refreshRemoteConfig() else refreshRemoteConfig.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // fail open: defaults stay, config counts as ready
                }
                splashEvents.step("config_done", elapsed)
            }
            val consent: Job = viewModelScope.launch {
                try {
                    gather()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // fail open: ads stay off
                }
                splashEvents.step("consent_done", elapsed)
            }
            // Splash app-open load: only once consent + SDK init AND config (its flags) are done, in parallel with the min splash /
            // warm-up. Gated inside (RC flags, Remove Ads read live, offline checked right now, consent, SDK), idempotent, never throws.
            viewModelScope.launch {
                consent.join()
                config.join()
                showAppOpenOnSplash.preload(firstSession)
            }
            val warm: Job = viewModelScope.launch {
                // Puzzle prefetch + tier-1 art / font warm-up run in parallel inside this one job: the gate still waits for it
                // only until WARM_CAP_MS, so the art warm-up never extends the splash past the cap. Each child swallows its own failure.
                val startLevel = try {
                    resolveStartLevel()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    null // best effort: the game screen loads (and reports failure) by itself
                }
                coroutineScope {
                    launch {
                        try {
                            warmAssets.warmCritical(startLevel ?: 1)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            // best effort: screens decode their own art
                        }
                    }
                    if (startLevel != null) {
                        try {
                            prefetchLevel(startLevel)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            // best effort
                        }
                    }
                }
            }
            while (!SplashTiming.shouldProceed(elapsed, consent.isCompleted, config.isCompleted, warm.isCompleted, returning)) {
                // Background: the clock stops (time already counted is kept).
                if (!foreground.value) foreground.first { it }
                delay(SplashTiming.TICK_MS)
                // A tick during which the app went to the background, or the user reads the consent form, is not counted.
                elapsed += SplashTiming.countedTickMs(foreground.value, isConsentFormShowing())
            }
            splashEvents.step("gate_done", elapsed)
            // Splash app-open: full 12 s budget from 0 (foreground time; consent / UMP, RC wait and warm-up not counted) + show.
            // Offline (checked again inside, right now) = leaves at once, no request. Returns when dismissed / failed / skipped /
            // timed out; Finished only follows, so Home / Tutorial never appears under the ad. Never throws.
            val outcome = try {
                showAppOpenOnSplash(SplashTiming.MAX_MS, firstSession, foreground)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                SplashAdOutcome.ERROR
            }
            splashEvents.adOutcome(outcome, firstSession, elapsed)
            // No native warm-up here: the Home native is requested by Home itself the moment Home opens (sheet).
            splashEvents.done(elapsed, returning)
        } finally {
            // Normal end, error or cancellation (Activity finished): late splash ad destroyed, resume app-open allowed again.
            showAppOpenOnSplash.onSplashEnd()
        }
        eventChannel.send(SplashEvent.Finished)
    }
}
