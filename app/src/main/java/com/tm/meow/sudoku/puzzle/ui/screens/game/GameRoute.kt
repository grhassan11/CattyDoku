package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.engine.IdleNudgePolicy
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.ui.ads.AdsUiEvent
import com.tm.meow.sudoku.puzzle.ui.ads.RewardedLoadingDialog
import com.tm.meow.sudoku.puzzle.ui.ads.AdsViewModel
import com.tm.meow.sudoku.puzzle.domain.analytics.QuitReason
import com.tm.meow.sudoku.puzzle.ui.components.LocalAudioController
import com.tm.meow.sudoku.puzzle.ui.screens.rate.RateUsHost
import com.tm.meow.sudoku.puzzle.ui.screens.rate.RateUsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The only place that touches the ViewModel: collects state + events, wires lifecycle, then hands
 * plain state and lambdas to the stateless [GameScreen].
 */
@Composable
fun GameRoute(
    onBack: () -> Unit,
    onOpenShop: (Booster) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GameViewModel = hiltViewModel(),
    adsViewModel: AdsViewModel = hiltViewModel(),
    rateUsViewModel: RateUsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val surfaces by adsViewModel.surfaces.collectAsStateWithLifecycle()
    val rewardedBusy by adsViewModel.rewardedBusy.collectAsStateWithLifecycle()
    val gameNative by adsViewModel.gameNative.collectAsStateWithLifecycle()
    // Current level / mode for the ad boundary (daily never shows an interstitial).
    val content = (state as? GameUiState.Ready)?.content
    val adLevel = content?.levelNumber ?: 0
    val adIsDaily = content?.isDaily ?: false
    // First composition: re-try a failed ads SDK init (no-op when up / no consent).
    LaunchedEffect(Unit) { adsViewModel.retryAdsInitOnEntry() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val noCatText by rememberUpdatedState(stringResource(PieceWording.boosterNone(content?.pieceSkin.word())))
    val noHintText = stringResource(R.string.booster_no_hint)
    val noMouseText = stringResource(R.string.booster_no_mouse)
    val mouseNoTargetText = stringResource(R.string.mouse_cannot_use_here)
    val adUnavailableText = stringResource(R.string.reward_ad_unavailable)
    val rewardNotEarnedText = stringResource(R.string.reward_not_earned)
    val context = LocalContext.current
    // "Need one?" rewarded dialog for an EMPTY booster (null = closed).
    var boosterDialog by rememberSaveable { mutableStateOf<Booster?>(null) }
    // Set when the Shop was opened from here: on return the game re-reads inventory (packs may have been bought).
    var shopOpened by rememberSaveable { mutableStateOf(false) }
    // In-game Settings dialog (overlay on this screen, not a navigation). Open = clock paused.
    var settingsVisible by rememberSaveable { mutableStateOf(false) }
    // "Next level" action waiting for the Rate us dialog to close (not saved: lost on process death, then the player taps again).
    var pendingNextLevel by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Transient wrong-move cue (animation only; not saved, so rotation / process death never replays it).
    var wrongMove by remember { mutableStateOf<WrongMoveUi?>(null) }
    var wrongMoveSeq by remember { mutableIntStateOf(0) }
    val latestBoard = rememberUpdatedState(content?.board)

    // Idle nudge: screen resumed flag (paused for Settings / Shop / ads / app stop) + press/release clock.
    var resumed by remember { mutableStateOf(true) }
    val interactionClock = remember { InteractionClock() }
    val nudgeEligible = IdleNudgePolicy.screenEligible(
        playable = content != null && content.outcome == null,
        overlayOpen = content?.hintOverlay != null || boosterDialog != null || settingsVisible,
        resumed = resumed,
    )
    val nudging = rememberIdleNudge(nudgeEligible, interactionClock)

    // Win interstitial fires at WIN TIME (LevelWon event below), not on Home / Next taps. The win is already persisted by the
    // ViewModel; this flag only holds the Level Complete dialog back until the ad is dismissed / failed / skipped (always released).
    val wonShown = content?.outcome is OutcomeUi.Won
    var winDialogHeld by remember { mutableStateOf(false) }
    LaunchedEffect(wonShown) {
        if (!wonShown) {
            winDialogHeld = false
            adsViewModel.releaseCompleteNative() // leaving the win screen: next win requests a fresh completion native
        }
    }
    val completeNative by adsViewModel.completeNative.collectAsStateWithLifecycle()
    // Completion-screen native (sheet): requested when the SECOND-LAST correct cat is placed (one region left to solve), never earlier.
    // Declared after the release effect above so a resume already at that point releases first, then requests.
    val oneCatToGo = content != null && content.outcome == null &&
        content.regions.isNotEmpty() && content.regions.count { it.solved } == content.regions.size - 1
    LaunchedEffect(oneCatToGo, surfaces.levelsCompleteNative, surfaces.levelsCompleteNativeSize) {
        if (oneCatToGo && surfaces.levelsCompleteNative) {
            adsViewModel.requestCompleteNative(AdPlacement.LEVELS_COMPLETE, surfaces.levelsCompleteNativeSize)
        }
    }

    // Lose-screen Home interstitial, exactly once per lose screen, for Home tap AND system back (same pattern as the win ad):
    // 0 = not yet, 1 = ad in flight (further taps ignored), 2 = done. Reset when the lose dialog goes (retry / revive).
    val loseShown = content?.outcome is OutcomeUi.Lost
    var loseAdState by remember { mutableIntStateOf(0) }
    LaunchedEffect(loseShown) { if (!loseShown) loseAdState = 0 }
    // Lose dialog closed: drop a pending revive load-then-show (a running ad is untouched).
    LaunchedEffect(loseShown) { if (!loseShown) adsViewModel.cancelPendingRewarded() }
    val loseHome: () -> Unit = {
        val leave = {
            viewModel.onUserLeft(QuitReason.TOP_BAR_BACK)
            onBack()
        }
        when (loseAdState) {
            1 -> Unit
            2 -> leave()
            else -> {
                loseAdState = 1
                val started = adsViewModel.beforeLoseHome(adLevel, adIsDaily) {
                    loseAdState = 2
                    scope.launch {
                        // Back from a full-screen ad: wait for RESUMED so popBackStack (popIfResumed) is not dropped.
                        snapshotFlow { resumed }.first { it }
                        withFrameNanos { }
                        leave()
                    }
                }
                if (!started) loseAdState = 0 // another ad action in flight: let the player tap again
            }
        }
    }
    // System back on the Lose screen = Home button (interstitial first). Disabled while rewarded revive is in flight.
    BackHandler(enabled = loseShown && !rewardedBusy) { loseHome() }

    // Gameplay BACK (top-bar icon AND system back while playing): the preloaded interstitial first (if loaded), then leave. No progress
    // requirement; levels_gameplay_back_button_interstitial_ad_show + the policy gates decide. 0 = idle, 1 = ad in flight (further taps ignored). Win / lose dialogs never come here.
    var backAdInFlight by remember { mutableStateOf(false) }
    val gameBack: (String) -> Unit = { reason ->
        if (!backAdInFlight) {
            val leave = {
                viewModel.onUserLeft(reason)
                onBack()
            }
            backAdInFlight = true
            val started = adsViewModel.beforeGameBack(adLevel, adIsDaily) {
                scope.launch {
                    // Back from a full-screen ad: wait for RESUMED so popBackStack (popIfResumed) is not dropped.
                    snapshotFlow { resumed }.first { it }
                    withFrameNanos { }
                    backAdInFlight = false
                    leave()
                }
            }
            if (!started) { // another ad action in flight: no back ad, just leave
                backAdInFlight = false
                leave()
            }
        }
    }
    val playing = content != null && content.outcome == null
    BackHandler(enabled = playing && !rewardedBusy) { gameBack(QuitReason.SYSTEM_BACK) }

    // App-wide audio (music + SFX, silenced during full-screen ads): provided in MainActivity.
    val audio = LocalAudioController.current
    // Idle meow: same eligibility as the nudge, minus a running mouse flight. Sound toggle + ad silence live in the controller.
    RememberIdleMeow(nudgeEligible && content?.mouseRun == null, interactionClock) { audio?.playIdleMeow() }

    // ---- ads wiring: all policy lives in domain; `surfaces` already folds in ad-free levels, consent, kill switches ----
    LaunchedEffect(adLevel) { adsViewModel.setScreenLevel(adLevel) }
    // Keep an interstitial loaded for the win / retry boundary: on entry and whenever level / consent / SDK state changes.
    // Idempotent (no double-load); ad-free levels, consent, SDK, Remove Ads are gated in the use case.
    // adLevel is 0 while the level is loading and for daily: never request a unit then (0 would resolve to the 11+ slot).
    LaunchedEffect(adLevel, adIsDaily, surfaces) { if (adLevel >= 1 && !adIsDaily) adsViewModel.preloadInterstitialAd(InterstitialSlot.forLevel(adLevel)) }

    // Booster rewarded unit: NO early request. It is requested once, on the "Watch ad" tap (AdsViewModel.watchBoosterAd).
    // Boosters rewarded turned off underneath an open dialog (e.g. consent revoked): close it.
    LaunchedEffect(surfaces.levelsBoosters) { if (!surfaces.levelsBoosters) boosterDialog = null }

    // Compact native slot (driven by levels_game_native_ad_show): load when allowed, destroy when the surface turns off.
    // Slot shown whenever the RC switch is on (skeleton while offline / no consent / SDK not ready: no request then).
    LaunchedEffect(surfaces.levelsGameNativeSlot, surfaces.levelsGameNative, surfaces.levelsGameNativeSize) {
        when {
            !surfaces.levelsGameNativeSlot -> adsViewModel.releaseGameNative()
            surfaces.levelsGameNative -> adsViewModel.requestGameNative(AdPlacement.LEVELS_GAME, surfaces.levelsGameNativeSize)
            else -> adsViewModel.showGameNativeSkeleton()
        }
    }
    // No native ad under dialogs (win / lose / booster): the slot stays reserved, the ad view detaches.
    val nativeVisible = content?.outcome == null && boosterDialog == null && !settingsVisible
    val adsUi = GameAdsUi(
        rewardedSurface = surfaces.levelsBoosters,
        reviveSurface = surfaces.levelsRevive,
        rewardedLoad = surfaces.levelsBoostersLoad,
        rewardedBusy = rewardedBusy,
        nativeReserved = surfaces.levelsGameNativeSlot,
        nativeSlot = if (nativeVisible) gameNative else NativeAdSlotState.Hidden,
        completeNativeReserved = surfaces.levelsCompleteNativeSlot,
        completeNativeSlot = completeNative,
        nativeSize = surfaces.levelsGameNativeSize,
        completeNativeSize = surfaces.levelsCompleteNativeSize,
    )

    val rewardedLoading by adsViewModel.rewardedLoading.collectAsStateWithLifecycle()
    RewardedLoadingDialog(visible = rewardedLoading, onCancel = adsViewModel::cancelPendingRewarded)

    LaunchedEffect(adsViewModel) {
        adsViewModel.events.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            launch {
                snackbarHostState.showSnackbar(
                    when (event) {
                        AdsUiEvent.RewardedUnavailable -> adUnavailableText
                        AdsUiEvent.RewardNotEarned -> rewardNotEarnedText
                    },
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is GameUiEvent.Haptic -> haptics.performHapticFeedback(
                    when (event.kind) {
                        // Distinct feel per outcome. Confirm / Reject use the platform constants on API 30+; Compose falls
                        // back to a plain click on older devices. Whole thing is skipped when the haptics setting is off
                        // (the ViewModel never emits Haptic then).
                        HapticKind.TICK -> HapticFeedbackType.TextHandleMove
                        HapticKind.CORRECT -> HapticFeedbackType.Confirm
                        HapticKind.PLACE -> HapticFeedbackType.ContextClick
                        HapticKind.WRONG, HapticKind.LOSE -> HapticFeedbackType.Reject
                        HapticKind.WIN -> HapticFeedbackType.LongPress
                    },
                )
                is GameUiEvent.Sfx -> audio?.playSfx(event.kind, event.rate)
                is GameUiEvent.NoCharges -> scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        when (event.booster) {
                            Booster.CAT -> noCatText
                            Booster.HINT -> noHintText
                            Booster.MOUSE -> noMouseText
                        },
                    )
                }
                GameUiEvent.MouseNoTarget -> scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(mouseNoTargetText)
                }
                // Win: count it once, then run the (unchanged) eligibility rules right now. Eligible = ad shows at once and the
                // Level Complete dialog waits for its close; not eligible / offline / not ready / failed = dialog at once.
                is GameUiEvent.LevelWon -> {
                    val daily = event.level <= 0
                    winDialogHeld = true
                    // Normally already requested at the second-last cat (no-op then); fallback for a resume past that point. Gated / off = nothing reserved on screen.
                    adsViewModel.requestCompleteNative(AdPlacement.LEVELS_COMPLETE, surfaces.levelsCompleteNativeSize)
                    val started = adsViewModel.afterWin(if (daily) 0 else event.level, daily) { winDialogHeld = false }
                    if (!started) winDialogHeld = false // another ad action in flight: no win ad, show the dialog
                }
                is GameUiEvent.LevelLost -> Unit // dialogs render from state.outcome
                // Visual-only: hand the transient cue to the board (it plays once per token, skips if animations are off).
                // Touching violation: cats in the 8-neighbourhood of the wrong cell (read from the board the UI already shows) shake
                // and pulse red too. No partners = plain wrong move, unchanged.
                is GameUiEvent.WrongMove -> {
                    val board = latestBoard.value
                    val partners = if (board != null && event.cells.size == 1) {
                        WrongMoveLogic.touchingCats(board.size, event.cells.first()) { board.cells[it].mark == CellMarkUi.CAT }
                    } else {
                        emptySet()
                    }
                    wrongMove = WrongMoveUi(++wrongMoveSeq, event.cells, partners)
                }
            }
        }
    }

    // PAUSE / RESUME (not STOP / START): a full-screen ad (rewarded, interstitial, app-open) pauses the Activity without
    // stopping it, so the game clock now stops while any ad is on screen.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        resumed = false
        viewModel.onAppStopped()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumed = true
        // Settings dialog still open (e.g. back from an ad / app switch): clock stays paused until it closes.
        if (!settingsVisible) viewModel.onAppStarted()
        if (shopOpened) {
            shopOpened = false
            viewModel.onBoosterRewardGranted() // mirrors the persisted inventory into the running game
        }
    }

    // System back on the Win dialog = Home icon (no ad here any more). Ignored while the win ad is still pending (dialog hidden).
    // Rate-us dialog has its own BackHandler on top.
    BackHandler(enabled = wonShown) {
        if (!winDialogHeld) {
            audio?.stopSfx()
            onBack()
        }
    }
    Box(modifier.fillMaxSize().trackInteractions(interactionClock)) {
    GameScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        // Top-bar back: back interstitial (if eligible) then leave; logs a quit if an attempt is still open.
        onBack = { gameBack(QuitReason.TOP_BAR_BACK) },
        onWinHome = {
            audio?.stopSfx() // silence the win / award cue before leaving
            onBack()
        },
        winDialogHeld = winDialogHeld,
        settingsVisible = settingsVisible,
        onOpenSettings = {
            // Toggle: pause + save while the dialog is open, resume on close.
            if (settingsVisible) {
                settingsVisible = false
                resumed = true
                viewModel.onAppStarted()
            } else {
                settingsVisible = true
                resumed = false
                viewModel.onAppStopped()
            }
        },
        onDismissSettings = {
            settingsVisible = false
            resumed = true
            viewModel.onAppStarted()
        },
        onSettingChanged = viewModel::onSettingChanged,
        onCellTap = viewModel::onCellTap,
        onCellDoubleTap = viewModel::onCellDoubleTap,
        onDrag = viewModel::onDrag,
        onDragCross = viewModel::onDragCross,
        onUndo = viewModel::onUndo,
        onHint = viewModel::onHint,
        onHintOverlayDismiss = viewModel::onHintOverlayDismiss,
        nudgeActive = { nudging.value },
        onCatBooster = viewModel::onCatBooster,
        onMouseBooster = viewModel::onMouseBooster,
        onMouseAnimDone = viewModel::onMouseAnimDone,
        wrongMove = wrongMove,
        onRetryLoad = viewModel::onRetryLoad,
        // No interstitial here (it ran at win time). The one-time Rate us dialog (after Lv 5 is won) goes FIRST, then next level.
        onNextLevel = {
            audio?.stopSfx() // silence the win / award cue now, before the rate dialog or next level starts
            if (adIsDaily) {
                onBack() // Daily "Back to Home"
            } else {
                val proceed = { viewModel.onNextLevel() }
                scope.launch {
                    if (rateUsViewModel.tryShow()) pendingNextLevel = proceed else proceed()
                }
            }
        },
        // Retry boundary: interstitial gated by levels_game_restarted_interstitial_ad_show (default on), every tap. The level's
        // interstitial is requested again right after the restart. Revive is a separate rewarded CTA.
        onLoseHome = loseHome,
        onLoseRetry = {
            adsViewModel.beforeRetry(adLevel, adIsDaily) {
                viewModel.onRestart()
                if (adLevel >= 1 && !adIsDaily) adsViewModel.preloadInterstitialAd(InterstitialSlot.forLevel(adLevel))
            }
        },
        modifier = Modifier.fillMaxSize(),
        ads = adsUi,
        boosterDialog = boosterDialog,
        onEmptyBoosterTap = { b -> boosterDialog = b },
        onDismissBoosterDialog = { boosterDialog = null },
        // Reward lands in inventory ONLY on the earned-reward result; then the game mirrors the new stock.
        onWatchBoosterAd = { booster ->
            adsViewModel.watchBoosterAd(booster) {
                boosterDialog = null
                viewModel.onBoosterRewardGranted()
            }
        },
        onRetryRewardedLoad = {}, // no early/retry request: the Watch tap itself loads
        // Shop opens on the matching pack section. The dialog closes so it is not waiting on return. The game timer
        // pauses with the screen (ON_PAUSE above, plus the explicit pause below) and the board state stays in the ViewModel.
        onOpenStore = { booster ->
            boosterDialog = null
            shopOpened = true
            // Pause + save explicitly: the game screen can leave composition before its ON_PAUSE reaches the effect above.
            resumed = false
            viewModel.onAppStopped()
            onOpenShop(booster)
        },
        // Revive: +1 life and continue the same level, only after the earned-reward result.
        onWatchReviveAd = { adsViewModel.watchReviveAd(onGranted = viewModel::onRevive) },
    )
    // Rate us dialog on top of the win dialog; closing it (submit / Not now / back) continues to the next level.
    RateUsHost(
        viewModel = rateUsViewModel,
        snackbarHostState = snackbarHostState,
        onClosed = {
            pendingNextLevel?.let { next ->
                pendingNextLevel = null
                next()
            }
        },
    )
    }
}
