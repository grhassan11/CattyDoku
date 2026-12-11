package com.tm.meow.sudoku.puzzle.ui.ads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.ads.AdLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.AdSurfaces
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
import com.tm.meow.sudoku.puzzle.domain.ads.AdTrigger
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedResult
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.usecase.GrantBoosterReward
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.LoadNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveAdSurfaces
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveInterstitialLoad
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveOnline
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadInterstitialAd
import com.tm.meow.sudoku.puzzle.domain.usecase.RetryAdsInit
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowInterstitialIfAllowed
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowRewardedAd
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One-shot messages for the game screen (snackbar text is resolved in the UI). */
sealed interface AdsUiEvent {
    /**
     * The reward callback itself threw after an ad failure (rare). Ad failures otherwise GRANT the reward (no event, no toast).
     */
    data object RewardedUnavailable : AdsUiEvent

    /** Ad was closed before the reward was earned. Nothing was granted. */
    data object RewardNotEarned : AdsUiEvent
}

/**
 * Ad boundary for the game screen. Use cases only; the Activity-bound show happens in the data layer.
 * [afterWin] / [beforeRetry] ALWAYS call [onDone] exactly once, ad or no ad (fail open). One full-screen ad action at a
 * time: [busy] ignores taps while an interstitial or rewarded request is in flight (no double navigation / double grant).
 * Rewarded (4 units, one per [RewardedPlacement]): NO unit is ever requested ahead of time. Boosters and revive are REQUESTED
 * once, on the "Watch" / "Watch Ad to Continue" tap. Every watch ([watchBoosterAd] / [watchSudokuHintAd] / [watchReviveAd] /
 * [watchSudokuReviveAd]) shows the loading dialog ([rewardedLoading]) while the unit loads, shows the ad as soon as it is loaded
 * and calls its callback once on the earned-reward result OR when the ad cannot be loaded / shown (shipped policy: a failed ad
 * still grants the reward and closes the dialog, no toast), never on a plain dismiss.
 * Game native slot (banner-sized compact native, replaces the old banner): held here (survives recomposition / dialogs /
 * Activity recreation), destroyed when the surface turns off or the VM clears. Natives are requested live on the screen / moment
 * the sheet says (never warmed ahead of time).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdsViewModel @Inject constructor(
    private val showInterstitial: ShowInterstitialIfAllowed,
    private val preloadInterstitial: PreloadInterstitialAd,
    private val observeInterstitialLoad: ObserveInterstitialLoad,
    observeAdSurfaces: ObserveAdSurfaces,
    private val showRewarded: ShowRewardedAd,
    private val grantBoosterReward: GrantBoosterReward,
    private val loadNative: LoadNativeAd,
    private val retryAdsInit: RetryAdsInit,
    observeOnline: ObserveOnline = ObserveOnline(AlwaysOnline),
    private val analytics: AnalyticsLogger = NoopAnalyticsLogger,
) : ViewModel() {

    private val busy = AtomicBoolean(false)

    /** Live internet state (true until the first platform callback). Rewarded CTAs show a helper text and stay disabled while false. */
    val isOnline: StateFlow<Boolean> = observeOnline()

    /** Interstitial slot the screen asked to keep loaded (null until the first [preloadInterstitialAd]). Only this slot is retried / observed. */
    private val interstitialSlot = MutableStateFlow<InterstitialSlot?>(null)
    init {
        // Offline interstitial preload is skipped (retry parked, not spent): when the network is back, re-ask once so the next
        // boundary finds an ad ready. Rewarded is never re-asked here (on-demand on tap only).
        viewModelScope.launch {
            isOnline.collect { online ->
                if (!online) return@collect
                interstitialSlot.value?.let { preloadInterstitialAd(it) }
            }
        }
    }

    private var interstitialRetriesUsed = 0
    private var interstitialRetryJob: Job? = null
    private fun scheduleInterstitialRetry() {
        val slot = interstitialSlot.value ?: return
        if (interstitialRetriesUsed >= PRELOAD_MAX_RETRIES) return
        interstitialRetryJob?.cancel()
        interstitialRetryJob = viewModelScope.launch {
            delay(PRELOAD_RETRY_DELAY_MS)
            // Still failed (not reloaded / cached meanwhile), same slot, and online; the use case re-checks consent / SDK / Remove Ads.
            if (!isOnline.value) return@launch
            if (interstitialSlot.value != slot) return@launch
            if (observeInterstitialLoad(slot).first() != AdLoadState.FAILED) return@launch
            interstitialRetriesUsed++
            preloadInterstitial(slot)
        }
    }

    private val _rewardedBusy = MutableStateFlow(false)

    /** True while a rewarded request / ad is in flight (UI disables the CTAs). */
    val rewardedBusy: StateFlow<Boolean> = _rewardedBusy.asStateFlow()

    private val _rewardedLoading = MutableStateFlow(false)

    /** True only while a tapped rewarded ad (revive / booster) is loading: UI shows the "Warming up your rewards" / "Loading ad..." dialog. False once loaded / failed / cancelled. */
    val rewardedLoading: StateFlow<Boolean> = _rewardedLoading.asStateFlow()

    private val screenLevel = MutableStateFlow(0)

    /** Level on screen (0 = daily / loading). Combined with persisted progress for the ad-free rule. */
    fun setScreenLevel(level: Int) {
        screenLevel.value = level
    }

    /** Live ad surfaces (rewarded / game native slots) after kill switches, ad-free levels, consent and SDK state. */
    val surfaces: StateFlow<AdSurfaces> = observeAdSurfaces(screenLevel)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdSurfaces())

    // Declared after [surfaces] and the retry fields: the first collection may run inline (Main.immediate).
    init {
        // One delayed retry per failed interstitial load, then stop until the next trigger (same pattern as the native slot).
        viewModelScope.launch {
            interstitialSlot.filterNotNull().flatMapLatest { observeInterstitialLoad(it) }.distinctUntilChanged().collect { state ->
                when (state) {
                    AdLoadState.READY -> {
                        interstitialRetriesUsed = 0
                        interstitialRetryJob?.cancel()
                    }
                    AdLoadState.FAILED -> scheduleInterstitialRetry()
                    AdLoadState.IDLE -> interstitialRetryJob?.cancel()
                    AdLoadState.LOADING -> Unit // a retry attempt in flight: keep the counter
                }
            }
        }
    }

    private val _events = Channel<AdsUiEvent>(Channel.BUFFERED)
    val events: Flow<AdsUiEvent> = _events.receiveAsFlow()

    private var initRetryJob: Job? = null

    /** Game screen entry: re-try a failed SDK init. No-op if already up, consent not granted, or a retry is running. */
    fun retryAdsInitOnEntry() {
        if (initRetryJob?.isActive == true) return
        initRetryJob = viewModelScope.launch { retryAdsInit() }
    }

    // ------------------------------------------------------------ interstitial

    /**
     * Keep the interstitial of [slot] loaded for the next boundary (Levels: [InterstitialSlot.forLevel] of the level on screen;
     * Sudoku: [InterstitialSlot.forTier]). Only this slot stays loaded. Call on game-screen entry (and again once ads state is
     * known). Idempotent; policy in the use case. One retry after a failed load, per trigger.
     */
    fun preloadInterstitialAd(slot: InterstitialSlot) {
        if (interstitialSlot.value != slot) interstitialRetryJob?.cancel() // retry belongs to the old slot
        interstitialSlot.value = slot
        interstitialRetriesUsed = 0 // fresh trigger / screen entry: the single retry is available again
        preloadInterstitial(slot)
    }

    /**
     * Win interstitial, fired at the moment the last cat is placed (LevelWon event); [onDone] releases the held Level Complete dialog.
     * [onDone] runs whether or not an ad showed.
     */
    fun afterWin(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean =
        run(AdTrigger.LEVEL_WON_CONTINUE, level, isDaily, onDone)

    /**
     * Lose dialog Retry: maybe an interstitial (remote `levels_game_restarted_interstitial_ad_show`, default on) BEFORE [onDone].
     * Every Retry tap is eligible (no per-level limit). The caller re-requests the level's interstitial after the restart
     * ([preloadInterstitialAd]).
     */
    fun beforeRetry(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean =
        run(AdTrigger.LOSE_RETRY, level, isDaily, onDone)

    /** Lose screen Home / system back: same gating + RC switch as [beforeRetry], BEFORE [onDone] (navigates Home). */
    fun beforeLoseHome(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean =
        run(AdTrigger.LOSE_HOME, level, isDaily, onDone)

    /**
     * Levels / Daily gameplay BACK (top-bar icon or system back): maybe the preloaded interstitial (remote
     * `levels_gameplay_back_button_interstitial_ad_show`) BEFORE [onDone] (navigates). Caller must check progress first. No load wait.
     */
    fun beforeGameBack(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean =
        run(AdTrigger.LEVELS_GAME_BACK, level, isDaily, onDone)

    /** Returns false (and never calls [onDone]) when another full-screen ad action is in flight. */
    private fun run(
        trigger: AdTrigger,
        level: Int,
        isDaily: Boolean,
        onDone: () -> Unit,
    ): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        viewModelScope.launch {
            try {
                showInterstitial(trigger, level, isDaily)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // fail open
            } finally {
                busy.set(false)
            }
            onDone()
        }
        return true
    }

    // ------------------------------------------------------------ rewarded

    /** Levels booster dialog "Watch Video": on EARNED (or ad failure) grant +1 [booster] to inventory, then [onGranted] (game refreshes charges). */
    fun watchBoosterAd(booster: Booster, onGranted: () -> Unit) =
        watchBooster(booster, RewardedPlacement.LEVELS_BOOSTERS, onGranted)

    /** Sudoku out-of-hints dialog "Watch": on EARNED (or ad failure) grant +1 hint, then [onGranted]. Gated by the Sudoku boosters switch. */
    fun watchSudokuHintAd(onGranted: () -> Unit) =
        watchBooster(Booster.HINT, RewardedPlacement.SUDOKU_BOOSTERS, onGranted)

    private fun watchBooster(booster: Booster, rewardedPlacement: RewardedPlacement, onGranted: () -> Unit) {
        watch(placement = "booster_${booster.name.lowercase()}", rewardedPlacement = rewardedPlacement, onEarned = {
            grantBoosterReward(booster)
            analytics.log(AnalyticsEvent.RewardedEarned("booster_${booster.name.lowercase()}"))
            onGranted()
        })
    }

    /** Levels lose dialog "Watch Ad to Continue": request the ad now, on EARNED (or ad failure) call [onGranted] (game revives with +1 life and continues). */
    fun watchReviveAd(onGranted: () -> Unit) = watchRevive(RewardedPlacement.LEVELS_REVIVE, onGranted)

    /** Sudoku game-over "Watch Ad": on EARNED (or ad failure) call [onGranted] (game revives). Gated by the Sudoku revive switch. */
    fun watchSudokuReviveAd(onGranted: () -> Unit) = watchRevive(RewardedPlacement.SUDOKU_REVIVE, onGranted)

    private fun watchRevive(rewardedPlacement: RewardedPlacement, onGranted: () -> Unit) {
        watch(placement = "revive", rewardedPlacement = rewardedPlacement, onEarned = {
            analytics.log(AnalyticsEvent.RewardedEarned("revive"))
            onGranted()
        })
    }

    private var watchJob: Job? = null
    @Volatile private var waitingForLoad = false

    /** Revive dialog closed / loading dialog dismissed / screen left: drop a pending load-then-show intent. A running ad is never cancelled. */
    fun cancelPendingRewarded() {
        if (waitingForLoad) watchJob?.cancel()
    }

    private fun watch(
        placement: String,
        rewardedPlacement: RewardedPlacement,
        onEarned: suspend () -> Unit,
    ) {
        if (!isOnline.value) return // offline: the CTA is disabled and shows a helper text; never attempt a load
        if (!busy.compareAndSet(false, true)) return
        _rewardedBusy.value = true
        watchJob = viewModelScope.launch {
            // Reward is granted exactly once per tap: EARNED, or the ad could not be loaded / shown (shipped policy: a failed ad
            // never blocks the reward, no toast). A user dismiss before the reward is earned grants nothing.
            var granted = false
            suspend fun grantOnce() {
                if (granted) return
                granted = true // set BEFORE the callback: an exception inside it can never lead to a second grant
                onEarned()
            }
            try {
                // Loading dialog ("Warming up your rewards" / "Loading ad...") while the unit loads; hidden as soon as it is ready or failed.
                waitingForLoad = true
                _rewardedLoading.value = true
                val ready = try {
                    showRewarded.awaitReady(rewardedPlacement)
                } finally {
                    waitingForLoad = false
                    _rewardedLoading.value = false
                }
                if (!ready) {
                    analytics.log(AnalyticsEvent.RewardedFailed(placement))
                    grantOnce() // load failed / timed out: grant + close, nothing else shown
                    return@launch
                }
                when (showRewarded(surfaces.value.playerLevel.coerceAtLeast(screenLevel.value), rewardedPlacement)) {
                    RewardedResult.EARNED -> grantOnce()
                    RewardedResult.DISMISSED -> _events.trySend(AdsUiEvent.RewardNotEarned)
                    RewardedResult.NOT_READY, RewardedResult.FAILED -> {
                        analytics.log(AnalyticsEvent.RewardedFailed(placement))
                        grantOnce() // show failure: reward anyway
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                analytics.log(AnalyticsEvent.RewardedFailed(placement))
                if (!granted) {
                    try {
                        grantOnce()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t2: Throwable) {
                        _events.trySend(AdsUiEvent.RewardedUnavailable)
                    }
                }
            } finally {
                busy.set(false)
                _rewardedBusy.value = false
                _rewardedLoading.value = false
                // No re-request here: every rewarded unit is requested only by the next tap.
            }
        }
    }

    // ------------------------------------------------------------ game native slot (was banner)

    private val _gameNative = MutableStateFlow<NativeAdSlotState>(NativeAdSlotState.Hidden)

    /**
     * Compact game-screen native slot. [NativeAdSlotState.Loading] while a request is in flight (UI shows the skeleton),
     * [NativeAdSlotState.Loaded] when ready, [NativeAdSlotState.Failed] on no fill / timeout (UI keeps the skeleton),
     * [NativeAdSlotState.Hidden] before the first request / after [releaseGameNative] (UI: blank, same height).
     */
    val gameNative: StateFlow<NativeAdSlotState> = _gameNative.asStateFlow()

    private var gameNativeJob: Job? = null
    private var gameNativeRetriesUsed = 0

    /** Size the held / loading game ad was requested for (null = none yet). A different size on the next request drops it first. */
    private var gameNativeSize: NativeAdSize? = null

    /**
     * Load the ad for [placement] ([AdPlacement.LEVELS_GAME] or [AdPlacement.SUDOKU_GAME]) at [size] (RC; BANNER = adaptive banner
     * loaded live on this screen, SMALL / XSMALL = the placement's native unit). No-op when one of that size is held,
     * loading, or the single retry after a failed load is already spent (it resets on success and on [releaseGameNative] / [showGameNativeSkeleton], i.e. the next screen entry).
     * A held / loading ad of ANOTHER size is dropped and re-requested.
     */
    fun requestGameNative(placement: AdPlacement, size: NativeAdSize = loadNative.sizeFor(placement)) {
        if (gameNativeSize != null && gameNativeSize != size) {
            gameNativeJob?.cancel()
            gameNativeJob = null
            (_gameNative.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
            gameNativeRetriesUsed = 0
            _gameNative.value = NativeAdSlotState.Hidden
        }
        gameNativeSize = size
        if (_gameNative.value is NativeAdSlotState.Loaded || gameNativeJob?.isActive == true) return
        if (_gameNative.value is NativeAdSlotState.Failed && gameNativeRetriesUsed >= NATIVE_MAX_RETRIES) {
            // Retry spent: no request until the next screen entry; the slot stays a skeleton.
            return
        }
        _gameNative.value = NativeAdSlotState.Loading
        gameNativeJob = viewModelScope.launch {
            val level = surfaces.value.playerLevel.coerceAtLeast(screenLevel.value)
            // Requested live, the moment the gameplay screen opens (sheet): no warm-up, no cache.
            suspend fun attempt(): NativeAdHandle? = try {
                loadNative(placement, level, size)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null
            }
            var handle = attempt()
            if (handle == null && isActive && gameNativeRetriesUsed < NATIVE_MAX_RETRIES) {
                gameNativeRetriesUsed++
                delay(NATIVE_RETRY_DELAY_MS)
                if (isActive) handle = attempt()
            }
            if (!isActive) {
                handle?.destroy() // released / cleared while loading
                return@launch
            }
            if (handle == null) {
                _gameNative.value = NativeAdSlotState.Failed
            } else {
                gameNativeRetriesUsed = 0
                _gameNative.value = NativeAdSlotState.Loaded(handle)
            }
        }
    }

    /**
     * Slot is on but a request is not allowed (offline / no consent / SDK not ready): cancel any load, drop a held ad and show
     * the skeleton. NO request is made (no retry spent). The caller re-runs [requestGameNative] when allowed again.
     */
    fun showGameNativeSkeleton() {
        gameNativeJob?.cancel()
        gameNativeJob = null
        (_gameNative.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        gameNativeRetriesUsed = 0 // offline is not a failed load: the reconnect request gets its full retry
        _gameNative.value = NativeAdSlotState.Loading
    }

    /** Destroy the held native ad and cancel an in-flight load (surface turned off / screen left). */
    fun releaseGameNative() {
        gameNativeJob?.cancel()
        gameNativeJob = null
        (_gameNative.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        gameNativeRetriesUsed = 0 // next screen entry starts fresh
        gameNativeSize = null
        _gameNative.value = NativeAdSlotState.Hidden
    }

    // ------------------------------------------------------------ Level Completed native (levels_game_completed_native_ad_show)

    private val _completeNative = MutableStateFlow<NativeAdSlotState>(NativeAdSlotState.Hidden)

    /** Native for the Level Completed / Puzzle solved screen's sticky bottom slot (placement per caller). Separate from [gameNative] (a native view binds once). */
    val completeNative: StateFlow<NativeAdSlotState> = _completeNative.asStateFlow()

    private var completeNativeJob: Job? = null

    /**
     * Request the completion-screen native (banner when RC size = "banner"). The game screens call it when the SECOND-LAST correct
     * cat / number is placed (sheet), so it is loading / loaded by the time the win screen shows; the win moment calls it again as a
     * fallback (resumed game already past that point), which is a no-op while one is held / loading. Gated or no fill = Failed (UI
     * keeps the skeleton only if the slot is reserved; Remove Ads / switch off reserve nothing).
     */
    fun requestCompleteNative(
        placement: AdPlacement = AdPlacement.LEVELS_COMPLETE,
        size: NativeAdSize = loadNative.sizeFor(placement),
    ) {
        if (_completeNative.value is NativeAdSlotState.Loaded || completeNativeJob?.isActive == true) return
        _completeNative.value = NativeAdSlotState.Loading
        completeNativeJob = viewModelScope.launch {
            val level = surfaces.value.playerLevel.coerceAtLeast(screenLevel.value)
            val handle = try {
                loadNative(placement, level, size)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null
            }
            if (!isActive) {
                handle?.destroy()
                return@launch
            }
            _completeNative.value = if (handle == null) NativeAdSlotState.Failed else NativeAdSlotState.Loaded(handle)
        }
    }

    /** Next level / leaving the win screen: destroy the held ad and cancel a load; next win requests a fresh one. */
    fun releaseCompleteNative() {
        completeNativeJob?.cancel()
        completeNativeJob = null
        (_completeNative.value as? NativeAdSlotState.Loaded)?.ad?.destroy()
        _completeNative.value = NativeAdSlotState.Hidden
    }

    override fun onCleared() {
        releaseCompleteNative()
        releaseGameNative()
    }

    private companion object {
        /** One retry after a failed native load, then stop until the next screen entry. */
        const val NATIVE_MAX_RETRIES = 1
        const val NATIVE_RETRY_DELAY_MS = 2_000L

        /** One retry, 2 s after a failed interstitial / rewarded preload, then stop until the next trigger. */
        const val PRELOAD_MAX_RETRIES = 1
        const val PRELOAD_RETRY_DELAY_MS = 2_000L
    }
}
