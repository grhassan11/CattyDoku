package com.tm.meow.sudoku.puzzle.ui.ads

import androidx.lifecycle.SavedStateHandle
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
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadGameNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadInterstitialAd
import com.tm.meow.sudoku.puzzle.domain.usecase.TakeGameNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadRewardedAd
import com.tm.meow.sudoku.puzzle.domain.usecase.RecordLevelWon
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
     * Revive: the ad could not be loaded / shown (fail, timeout, offline, policy). Nothing was granted. Also fired when a booster
     * reward callback itself threw after an ad failure (rare); booster ad failures otherwise GRANT the reward (no event).
     */
    data object RewardedUnavailable : AdsUiEvent

    /** Ad was closed before the reward was earned. Nothing was granted. */
    data object RewardNotEarned : AdsUiEvent
}

/**
 * Ad boundary for the game screen. Use cases only; the Activity-bound show happens in the data layer.
 * [afterWin] / [beforeRetry] ALWAYS call [onDone] exactly once, ad or no ad (fail open). One full-screen ad action at a
 * time: [busy] ignores taps while an interstitial or rewarded request is in flight (no double navigation / double grant).
 * Rewarded: [watchBoosterAd] calls its callback once on the earned-reward result OR when the ad fails (reward anyway), never on dismiss.
 * [watchReviveAd] / [watchSudokuReviveAd] REQUEST the ad on tap ([rewardedLoading] = loading dialog), show it when loaded and call
 * their callback ONLY on the earned-reward result; load failure / timeout / show failure = [AdsUiEvent.RewardedUnavailable], no grant.
 * Game native slot (banner-sized compact native, replaces the old banner): held here (survives recomposition / dialogs /
 * Activity recreation), destroyed when the surface turns off or the VM clears.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdsViewModel @Inject constructor(
    private val recordLevelWon: RecordLevelWon,
    private val showInterstitial: ShowInterstitialIfAllowed,
    private val preloadInterstitial: PreloadInterstitialAd,
    private val observeInterstitialLoad: ObserveInterstitialLoad,
    observeAdSurfaces: ObserveAdSurfaces,
    private val preloadRewarded: PreloadRewardedAd,
    private val showRewarded: ShowRewardedAd,
    private val grantBoosterReward: GrantBoosterReward,
    private val loadNative: LoadNativeAd,
    private val takeGameNative: TakeGameNativeAd,
    private val preloadGameNative: PreloadGameNativeAd,
    private val retryAdsInit: RetryAdsInit,
    observeOnline: ObserveOnline = ObserveOnline(AlwaysOnline),
    private val analytics: AnalyticsLogger = NoopAnalyticsLogger,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val busy = AtomicBoolean(false)

    /** Live internet state (true until the first platform callback). Rewarded CTAs show a helper text and stay disabled while false. */
    val isOnline: StateFlow<Boolean> = observeOnline()

    /** Interstitial slot the screen asked to keep loaded (null until the first [preloadInterstitialAd]). Only this slot is retried / observed. */
    private val interstitialSlot = MutableStateFlow<InterstitialSlot?>(null)
    private var rewardedPreloadRequested = false

    init {
        // Offline preloads are skipped by the use cases (and the interstitial retry is parked, not spent): when the network is
        // back, re-ask once so the next boundary finds an ad ready.
        viewModelScope.launch {
            isOnline.collect { online ->
                if (!online) return@collect
                interstitialSlot.value?.let { preloadInterstitialAd(it) }
                if (rewardedPreloadRequested) preloadRewardedAd()
            }
        }
    }

    private var interstitialRetriesUsed = 0
    private var interstitialRetryJob: Job? = null
    private var rewardedRetriesUsed = 0
    private var rewardedRetryJob: Job? = null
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

    private fun scheduleRewardedRetry() {
        if (!rewardedPreloadRequested || rewardedRetriesUsed >= PRELOAD_MAX_RETRIES) return
        rewardedRetryJob?.cancel()
        rewardedRetryJob = viewModelScope.launch {
            delay(PRELOAD_RETRY_DELAY_MS)
            // surfaces.rewardedLoad is OFFLINE while offline, so FAILED here also means online.
            if (surfaces.value.rewardedLoad != RewardedLoadState.FAILED) return@launch
            rewardedRetriesUsed++
            preloadRewarded(surfaces.value.playerLevel.coerceAtLeast(screenLevel.value))
        }
    }

    private val _rewardedBusy = MutableStateFlow(false)

    /** True while a rewarded request / ad is in flight (UI disables the CTAs). */
    val rewardedBusy: StateFlow<Boolean> = _rewardedBusy.asStateFlow()

    private val _rewardedLoading = MutableStateFlow(false)

    /** True only while a request-on-tap (revive) ad is loading: UI shows the "Warming up your rewards" dialog. False once loaded / failed / cancelled. */
    val rewardedLoading: StateFlow<Boolean> = _rewardedLoading.asStateFlow()

    private val screenLevel = MutableStateFlow(0)

    /** Level on screen (0 = daily / loading). Combined with persisted progress for the ad-free rule. */
    fun setScreenLevel(level: Int) {
        // A different real level on screen: its first Retry may show the ad again. Level 0 (loading / daily) never clears (process-death restore).
        if (level > 0 && retryAdLevel != null && retryAdLevel != level) setRetryAdLevel(null)
        screenLevel.value = level
    }

    /** Live ad surfaces (rewarded / game native slots) after kill switches, ad-free levels, consent and SDK state. */
    val surfaces: StateFlow<AdSurfaces> = observeAdSurfaces(screenLevel)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdSurfaces())

    // Declared after [surfaces] and the retry fields: the first collection may run inline (Main.immediate).
    init {
        // One delayed retry per failed interstitial / rewarded load, then stop until the next trigger (same pattern as the native slot).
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
        viewModelScope.launch {
            surfaces.map { it.rewardedLoad }.distinctUntilChanged().collect { state ->
                when (state) {
                    RewardedLoadState.READY -> {
                        rewardedRetriesUsed = 0
                        rewardedRetryJob?.cancel()
                    }
                    RewardedLoadState.FAILED -> scheduleRewardedRetry()
                    else -> Unit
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
     * Level whose Retry interstitial was already SHOWN (null = none). Survives process death (SavedStateHandle). Cleared on a win
     * and when the screen moves to a different level; a skipped / failed / not-ready ad does not consume it.
     */
    private var retryAdLevel: Int? = savedState.get<Int>(KEY_RETRY_AD_LEVEL)

    private fun setRetryAdLevel(level: Int?) {
        retryAdLevel = level
        savedState[KEY_RETRY_AD_LEVEL] = level
    }

    /**
     * Call when a level is WON (diagnostic win counter). Daily wins are ignored. Also re-arms the Retry ad for the next failure.
     * Not idempotent for the counter: call exactly once per win (the LevelWon event does).
     */
    fun onLevelWon(isDaily: Boolean) {
        setRetryAdLevel(null)
        recordLevelWon(isDaily)
    }

    /**
     * Win interstitial, fired at the moment the last cat is placed (LevelWon event); [onDone] releases the held Level Complete dialog.
     * Cadence (levels frequency / first-10 list) is decided in the policy; [onDone] runs whether or not an ad showed.
     */
    fun afterWin(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean =
        run(AdTrigger.LEVEL_WON_CONTINUE, level, isDaily, onDone)

    /**
     * Lose dialog Retry: maybe an interstitial (remote `levels_game_restarted_interstitial_ad_show`, default on) BEFORE [onDone].
     * At most once per failed level: a second Retry on the same level skips the ad (just [onDone]).
     */
    fun beforeRetry(level: Int, isDaily: Boolean, onDone: () -> Unit): Boolean {
        val already = retryAdLevel == level
        return run(AdTrigger.LOSE_RETRY, level, isDaily, onDone, skipAd = already) { shown ->
            if (shown) setRetryAdLevel(level)
        }
    }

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
        skipAd: Boolean = false,
        onResult: (shown: Boolean) -> Unit = {},
    ): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        viewModelScope.launch {
            try {
                if (!skipAd) onResult(showInterstitial(trigger, level, isDaily))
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

    /**
     * Keep a rewarded ad loaded for BOOSTERS. Call when any booster is empty (request on booster reaching zero). Revive never preloads: it requests on tap.
     * Policy (ad-free levels, consent, SDK) is decided in the use case; the preloader refills itself after each show.
     */
    fun preloadRewardedAd() {
        rewardedPreloadRequested = true
        rewardedRetriesUsed = 0 // fresh trigger: the single retry is available again
        preloadRewarded(surfaces.value.playerLevel.coerceAtLeast(screenLevel.value))
    }

    /** Levels booster dialog "Watch Video": on EARNED grant +1 [booster] to inventory, then [onGranted] (game refreshes charges). */
    fun watchBoosterAd(booster: Booster, onGranted: () -> Unit) =
        watchBooster(booster, RewardedPlacement.LEVELS_BOOSTERS, onGranted)

    /** Sudoku out-of-hints dialog "Watch": on EARNED grant +1 hint, then [onGranted]. Gated by the Sudoku boosters switch. */
    fun watchSudokuHintAd(onGranted: () -> Unit) =
        watchBooster(Booster.HINT, RewardedPlacement.SUDOKU_BOOSTERS, onGranted)

    private fun watchBooster(booster: Booster, rewardedPlacement: RewardedPlacement, onGranted: () -> Unit) {
        watch(placement = "booster_${booster.name.lowercase()}", rewardedPlacement = rewardedPlacement, onEarned = {
            grantBoosterReward(booster)
            analytics.log(AnalyticsEvent.RewardedEarned("booster_${booster.name.lowercase()}"))
            onGranted()
        })
    }

    /** Levels lose dialog "Watch Ad to Continue": request the ad now, on EARNED only call [onGranted] (game revives with +1 life and continues). */
    fun watchReviveAd(onGranted: () -> Unit) = watchRevive(RewardedPlacement.LEVELS_REVIVE, onGranted)

    /** Sudoku game-over "Watch Ad": on EARNED call [onGranted] (game revives). Gated by the Sudoku revive switch. */
    fun watchSudokuReviveAd(onGranted: () -> Unit) = watchRevive(RewardedPlacement.SUDOKU_REVIVE, onGranted)

    private fun watchRevive(rewardedPlacement: RewardedPlacement, onGranted: () -> Unit) {
        watch(placement = "revive", rewardedPlacement = rewardedPlacement, requestOnTap = true, onEarned = {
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
        requestOnTap: Boolean = false,
        onEarned: suspend () -> Unit,
    ) {
        if (!isOnline.value) return // offline: the CTA is disabled and shows a helper text; never attempt a load
        if (!busy.compareAndSet(false, true)) return
        _rewardedBusy.value = true
        watchJob = viewModelScope.launch {
            // Booster: reward is granted exactly once per tap: EARNED, or the ad FAILED (load fail / not ready / show fail / error).
            // Revive ([requestOnTap]): EARNED only; any failure = RewardedUnavailable event, no grant.
            // A user dismiss before the reward is earned grants nothing.
            var granted = false
            suspend fun grantOnce() {
                if (granted) return
                granted = true // set BEFORE the callback: an exception inside it can never lead to a second grant
                onEarned()
            }
            try {
                if (requestOnTap) {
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
                        _events.trySend(AdsUiEvent.RewardedUnavailable) // no reward without an earned-reward callback
                        return@launch
                    }
                }
                when (showRewarded(surfaces.value.playerLevel.coerceAtLeast(screenLevel.value), rewardedPlacement)) {
                    RewardedResult.EARNED -> grantOnce()
                    RewardedResult.DISMISSED -> _events.trySend(AdsUiEvent.RewardNotEarned)
                    RewardedResult.NOT_READY, RewardedResult.FAILED -> {
                        analytics.log(AnalyticsEvent.RewardedFailed(placement))
                        if (requestOnTap) _events.trySend(AdsUiEvent.RewardedUnavailable) else grantOnce() // booster: reward anyway
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                analytics.log(AnalyticsEvent.RewardedFailed(placement))
                if (requestOnTap) {
                    if (!granted) _events.trySend(AdsUiEvent.RewardedUnavailable)
                } else if (!granted) {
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
                // Boosters: warm the next one (request-on-boosters-empty). Revive is request-on-tap only: no preload afterwards.
                if (!requestOnTap) preloadRewardedAd()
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
            // Preloaded ad first (instant bind); fall back to a live request when the cache has nothing.
            suspend fun attempt(): NativeAdHandle? = try {
                takeGameNative(placement, level, size) ?: loadNative(placement, level, size)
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
                preloadGameNative(placement, size) // next game of this mode (no-op when gated / already cached / loading / banner)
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

    /** Warm the cache while the level is played so the win screen binds instantly. No-op when gated (use case checks every gate). */
    fun preloadCompleteNative(
        placement: AdPlacement = AdPlacement.LEVELS_COMPLETE,
        size: NativeAdSize = loadNative.sizeFor(placement),
    ) {
        preloadGameNative(placement, size) // banner = no-op (loaded live at win time)
    }

    /**
     * Win time: take the preloaded ad (or load live) for the completion screen. No-op when one is held / loading. Gated or no
     * fill = Failed (UI keeps the skeleton only if the slot is reserved; Remove Ads / switch off reserve nothing).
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
                takeGameNative(placement, level, size) ?: loadNative(placement, level, size)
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
        const val KEY_RETRY_AD_LEVEL = "retry_ad_level"

        /** One retry after a failed native load, then stop until the next screen entry. */
        const val NATIVE_MAX_RETRIES = 1
        const val NATIVE_RETRY_DELAY_MS = 2_000L

        /** One retry, 2 s after a failed interstitial / rewarded preload, then stop until the next trigger. */
        const val PRELOAD_MAX_RETRIES = 1
        const val PRELOAD_RETRY_DELAY_MS = 2_000L
    }
}
