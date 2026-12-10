package com.tm.meow.sudoku.puzzle.domain.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AdShowResult {
    /** Ad was shown and dismissed by the user. */
    SHOWN,

    /** Nothing to show (not initialised, no ad loaded, wait timed out, no foreground activity). */
    NOT_READY,

    /** SDK reported a show failure. */
    FAILED,
}

/** Interstitial preload state (domain mirror; the SDK preloader lives in data/ads). */
enum class AdLoadState { IDLE, LOADING, READY, FAILED }

private val IdleLoadState: StateFlow<AdLoadState> = MutableStateFlow(AdLoadState.IDLE)

/** Ads SDK boundary. Domain stays free of Android / SDK types; impl lives in data/ads. */
interface AdsRepository {
    /** Idempotent, once per process, off the main thread. Call ONLY when consent allows ads. */
    suspend fun initialize()

    /** True once the SDK is up. Default true: no-op / fake impls have nothing to retry. Real impl overrides. */
    val isSdkInitialized: Boolean get() = true

    /**
     * Idempotent readiness kick for [slot] (one interstitial unit per slot): starts loading when idle, never double-loads while
     * loading or cached, restarts after a failure on the next trigger (no backoff). Only the focused slot stays loaded: asking for
     * another slot stops the others. `null` = re-kick the last requested slot (reconnect recovery). Default no-op (fakes). Never throws.
     */
    fun preloadInterstitial(slot: InterstitialSlot? = null) = Unit

    /** Interstitial preload state of [slot] (slots sharing a unit share the state). Default: always IDLE (fakes / no-op impls). */
    fun interstitialLoadState(slot: InterstitialSlot): StateFlow<AdLoadState> = IdleLoadState

    /** Shows the preloaded interstitial of [slot] if one is ready right now (no wait for one still loading). Never throws. */
    suspend fun showIfReady(slot: InterstitialSlot): AdShowResult
}
