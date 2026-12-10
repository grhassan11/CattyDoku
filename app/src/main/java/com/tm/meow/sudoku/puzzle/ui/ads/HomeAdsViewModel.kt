package com.tm.meow.sudoku.puzzle.ui.ads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.LoadNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.MarkStartFlowComplete
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadGameNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.TakeGameNativeAd
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Ads on the Home screen: the bottom native ad. Use cases only; no SDK type is touched here (the ad is an opaque
 * NativeAdHandle). [slot] drives the screen: Hidden (kill switch / Remove Ads only) = no slot; Loading and Failed = skeleton
 * (also offline / no consent / SDK not ready: no request, skeleton stays); Loaded shows the ad.
 *
 * Lifecycle: [onScreenStart] loads when no ad is held (a held ad is kept: no age expiry); a failed load is retried ONCE after
 * [RETRY_DELAY_MS], then it stops until the next screen entry (counter reset on success / new entry). [release] destroys the ad when Home leaves
 * the bottom chrome (and in [onCleared]); the next [onScreenStart] loads a fresh one, so a destroyed ad is never re-bound.
 * One concrete subclass (Levels Home placement), activity-scoped, hosted by the persistent bottom chrome. Also marks the start flow complete: reaching Home is what unlocks app-open ads.
 */
abstract class HomeAdsViewModel(
    private val placement: AdPlacement,
    private val loadNativeAd: LoadNativeAd,
    private val markStartFlowComplete: MarkStartFlowComplete,
    observeAdsRemoved: ObserveAdsRemoved,
    private val preloadGameNative: PreloadGameNativeAd,
    private var gamePlacement: AdPlacement,
    private val takeNativeAd: TakeGameNativeAd,
) : ViewModel() {

    // Loading from the start when ads are allowed, so the slot is reserved on the very first frame (no shift).
    private val _slot = MutableStateFlow(idleState())
    val slot: StateFlow<NativeAdSlotState> = _slot

    // Slot size (RC `home_native_ad_size`), captured whenever no ad is held so the reserved height and the loaded ad always agree;
    // a held ad keeps its size until [release] (Home leaves the chrome) or the slot reloads.
    private val _slotSize = MutableStateFlow(loadNativeAd.sizeFor(placement))
    val slotSize: StateFlow<NativeAdSize> = _slotSize

    private var loadJob: Job? = null
    private var retriesUsed = 0
    private var screenStarted = false
    private var homeReachedSaved = false

    // Declared after the fields it touches: Main.immediate runs the first collection inline.
    init {
        // Remove Ads bought (or restored) while Home is alive: drop the held / loading ad right away. Later loads are
        // refused by LoadNativeAd itself.
        viewModelScope.launch {
            observeAdsRemoved().collect { removed -> if (removed) release() }
        }
        // SDK init / consent can finish after the screen started (slot stayed Hidden): load once allowed.
        viewModelScope.launch {
            loadNativeAd.allowedChanges(placement).collect { allowed ->
                if (!screenStarted) return@collect
                when {
                    // Slot switched off (kill switch / Remove Ads): the ONLY reason the slot disappears.
                    !loadNativeAd.isSlotEnabled(placement) -> collapse()
                    allowed -> if (_slot.value !is NativeAdSlotState.Loaded && loadJob?.isActive != true) onScreenStart()
                    // Not allowed to REQUEST (offline, consent, SDK not ready): drop the ad / load, keep the skeleton. screenStarted
                    // stays true so it loads by itself when allowed again (connectivity returns).
                    else -> toSkeleton()
                }
            }
        }
    }

    /**
     * Which game native to preload once the bar native has settled (Levels game vs Sudoku game). Called by the host when the
     * current tab changes; if the slot has already settled it preloads right away (idempotent, cache de-dupes), otherwise
     * the load completion preloads the new choice.
     */
    fun setGamePlacement(placement: AdPlacement) {
        if (gamePlacement == placement) return
        gamePlacement = placement
        if (screenStarted && loadJob?.isActive != true) preloadGameNative(placement)
    }

    fun onScreenStart() {
        screenStarted = true
        markStartFlowComplete()
        if (!homeReachedSaved) {
            homeReachedSaved = true
            // Persisted once: later launches are "later sessions" for the splash app-open ad. Idempotent, never throws.
            viewModelScope.launch { markStartFlowComplete.persistHomeReached() }
        }
        if (_slot.value is NativeAdSlotState.Loaded) {
            preloadGameNative(gamePlacement)
            return
        }
        if (!loadNativeAd.isSlotEnabled(placement)) {
            _slot.value = NativeAdSlotState.Hidden // kill switch / Remove Ads: no slot at all
            preloadGameNative(gamePlacement) // the game slot has its own switch
            return
        }
        if (!loadNativeAd.isAllowed(placement)) {
            // Offline / no consent / SDK not ready: skeleton stays, NO request. allowedChanges reloads when allowed again.
            _slotSize.value = loadNativeAd.sizeFor(placement) // nothing held: skeleton takes the current RC size
            _slot.value = NativeAdSlotState.Loading
            preloadGameNative(gamePlacement)
            return
        }
        if (loadJob?.isActive == true) return // its completion kicks the game preload
        retriesUsed = 0 // new screen entry: the single retry is available again
        val size = loadNativeAd.sizeFor(placement)
        _slotSize.value = size // no ad held here (Loaded returned above): safe to change the reserved size
        _slot.value = NativeAdSlotState.Loading
        loadJob = viewModelScope.launch {
            // No skeleton timeout: the skeleton stays until the ad arrives (the SDK callback decides). One retry after a failure.
            suspend fun attempt(): NativeAdHandle? = try {
                // Splash-preloaded ad first (waits for an in-flight preload; banner is never cached); else load now.
                takeNativeAd(placement, Int.MAX_VALUE, size) ?: loadNativeAd(placement, Int.MAX_VALUE, size)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null
            }
            var handle = attempt()
            if (handle == null && isActive && retriesUsed < MAX_RETRIES) {
                retriesUsed++
                delay(RETRY_DELAY_MS)
                if (isActive && loadNativeAd.isAllowed(placement)) handle = attempt()
            }
            if (!isActive) {
                handle?.destroy() // released / cleared while loading
                return@launch
            }
            if (handle == null) {
                // Skeleton stays either way; Hidden only if the slot was switched off meanwhile.
                _slot.value = if (loadNativeAd.isSlotEnabled(placement)) NativeAdSlotState.Failed else NativeAdSlotState.Hidden
            } else {
                retriesUsed = 0
                _slot.value = NativeAdSlotState.Loaded(handle)
            }
            // Home native settled: only now preload the game ad of this mode (never two native loads at once on the shared unit).
            preloadGameNative(gamePlacement)
        }
    }

    /** Request no longer allowed (offline / consent / SDK): drop the held / loading ad, show the skeleton, stay "started" so a later allow reloads. */
    private fun toSkeleton() {
        loadJob?.cancel()
        loadJob = null
        (_slot.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        _slot.value = NativeAdSlotState.Loading
    }

    /** Hide the slot (no layout space; kill switch / Remove Ads only) and drop the held / loading ad, but keep the screen "started". */
    private fun collapse() {
        loadJob?.cancel()
        loadJob = null
        (_slot.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        _slot.value = NativeAdSlotState.Hidden
    }

    /** Destroy the held ad and cancel an in-flight load. Safe to call repeatedly. Slot resets to its idle state. */
    fun release() {
        screenStarted = false
        loadJob?.cancel()
        loadJob = null
        (_slot.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        _slotSize.value = loadNativeAd.sizeFor(placement)
        _slot.value = idleState()
    }

    private fun idleState(): NativeAdSlotState =
        if (loadNativeAd.isSlotEnabled(placement)) NativeAdSlotState.Loading else NativeAdSlotState.Hidden

    override fun onCleared() {
        release()
    }

    private companion object {
        /** One retry after a failed load, then stop until the next screen entry. */
        const val MAX_RETRIES = 1
        const val RETRY_DELAY_MS = 2_000L
    }
}

/**
 * The ONE persistent bottom native ad shared by every top-level tab (Store / Home / Sudoku / Settings), hosted by AppNavHost.
 * Remote switch: `level_home_native_ad_show`.
 */
@HiltViewModel
class LevelsHomeAdsViewModel @Inject constructor(
    loadNativeAd: LoadNativeAd,
    markStartFlowComplete: MarkStartFlowComplete,
    observeAdsRemoved: ObserveAdsRemoved,
    preloadGameNative: PreloadGameNativeAd,
    takeNativeAd: TakeGameNativeAd,
) : HomeAdsViewModel(
    AdPlacement.LEVELS_HOME, loadNativeAd, markStartFlowComplete, observeAdsRemoved,
    preloadGameNative, AdPlacement.LEVELS_GAME, takeNativeAd,
)
