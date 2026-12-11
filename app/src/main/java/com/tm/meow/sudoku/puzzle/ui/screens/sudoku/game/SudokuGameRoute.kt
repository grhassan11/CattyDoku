package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game

import android.widget.Toast
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.ui.ads.AdsUiEvent
import com.tm.meow.sudoku.puzzle.ui.ads.RewardedLoadingDialog
import com.tm.meow.sudoku.puzzle.ui.ads.AdsViewModel
import com.tm.meow.sudoku.puzzle.ui.components.LocalAudioController
import com.tm.meow.sudoku.puzzle.ui.screens.game.HapticKind

/**
 * The only place that touches [SudokuGameViewModel] / [AdsViewModel]: collects state + events, wires lifecycle, then hands
 * plain state and lambdas to the stateless [SudokuGameScreen].
 *
 * The tier comes from the nav arg through SavedStateHandle (the VM reads it); the VM resumes a save when there is one,
 * generates otherwise.
 * [onBack] pops to the Sudoku entry. [onOpenShop] opens the Shop on the matching pack section. [onOpenTutorial] opens the tutorial of the current board size ("?"; arg = SudokuSize.name).
 * Ads gating = the Queens one: AdsViewModel.surfaces uses the player's Queens level (this screen never sets a screen level).
 * Sound + haptic cues arrive as events already filtered by the settings; this route only performs them.
 */
@Composable
fun SudokuGameRoute(
    onBack: () -> Unit,
    onOpenShop: (Booster) -> Unit,
    onOpenTutorial: (sizeId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SudokuGameViewModel = hiltViewModel(),
    adsViewModel: AdsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val timeText by viewModel.timeText.collectAsStateWithLifecycle()
    val surfaces by adsViewModel.surfaces.collectAsStateWithLifecycle()
    val rewardedBusy by adsViewModel.rewardedBusy.collectAsStateWithLifecycle()
    val gameNative by adsViewModel.gameNative.collectAsStateWithLifecycle()
    // First composition: re-try a failed ads SDK init (no-op when up / no consent).
    LaunchedEffect(Unit) { adsViewModel.retryAdsInitOnEntry() }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    // App-wide audio (silenced during full-screen ads): provided in MainActivity. Sound / haptics settings are applied in the VM.
    val audio = LocalAudioController.current

    val noHintText = stringResource(R.string.booster_no_hint)
    val adUnavailableText = stringResource(R.string.reward_ad_unavailable)
    val rewardNotEarnedText = stringResource(R.string.reward_not_earned)
    val lockedText = stringResource(R.string.sudoku_game_locked)
    val failedText = stringResource(R.string.sudoku_game_failed)
    val rewardedAllowed by rememberUpdatedState(surfaces.sudokuBoosters)
    val rewardedBusyLatest by rememberUpdatedState(rewardedBusy)
    val onBackLatest by rememberUpdatedState(onBack)

    // PAUSE / RESUME (not STOP / START): a full-screen ad pauses the Activity without stopping it, so the clock holds then too.
    // `resumed` lets the exit wait for RESUMED after the back interstitial, so popBackStack (popIfResumed) is not dropped.
    var resumed by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        resumed = false
        viewModel.onAppStopped()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumed = true
        viewModel.onAppStarted()
    }

    // Keep an interstitial loaded for the win / restart boundary (no level gate). Idempotent; re-kicks when consent / SDK state changes.
    // introKey changes on every fresh board (new puzzle, Restart dialog restart, game-over Retry): the tier's interstitial is requested again then.
    LaunchedEffect(surfaces, state.loading, state.tier, state.introKey) { if (!state.loading) adsViewModel.preloadInterstitialAd(InterstitialSlot.forTier(state.tier)) }

    // Booster (hint) rewarded unit: NO early request. It is requested once, on the "Watch" tap (AdsViewModel.watchSudokuHintAd).
    val hintDialogOpen = state.dialog == SudokuDialogUi.HintNeeded
    val gameOverOpen = state.dialog is SudokuDialogUi.GameOver
    // Game-over dialog closed: drop a pending revive load-then-show (a running ad is untouched).
    LaunchedEffect(gameOverOpen) { if (!gameOverOpen) adsViewModel.cancelPendingRewarded() }
    // Hint rewarded turned off underneath the open dialog (consent revoked etc): close it.
    LaunchedEffect(surfaces.sudokuBoosters, hintDialogOpen) {
        if (!surfaces.sudokuBoosters && hintDialogOpen) viewModel.onHintDialog(false)
    }

    // Compact native slot (Sudoku placement, no level gate; driven by sudoku_game_native_ad_show): load when allowed, destroy when the surface turns off or on leave.
    // Slot shown whenever the RC switch is on (skeleton while offline / no consent / SDK not ready: no request then).
    LaunchedEffect(surfaces.sudokuGameNativeSlot, surfaces.sudokuGameNative, surfaces.sudokuGameNativeSize) {
        when {
            !surfaces.sudokuGameNativeSlot -> adsViewModel.releaseGameNative()
            surfaces.sudokuGameNative -> adsViewModel.requestGameNative(AdPlacement.SUDOKU_GAME, surfaces.sudokuGameNativeSize)
            else -> adsViewModel.showGameNativeSkeleton()
        }
    }
    DisposableEffect(adsViewModel) {
        onDispose {
            adsViewModel.releaseGameNative()
            adsViewModel.releaseCompleteNative()
        }
    }

    // Puzzle solved sticky native (sudoku_game_completed_native_ad_show, Home-style 112dp). Requested when the SECOND-LAST correct
    // number is placed (one cell left to solve), never earlier; the win moment requests again as a fallback (no-op while held /
    // loading); fresh per win; released on leave.
    val completeNative by adsViewModel.completeNative.collectAsStateWithLifecycle()
    val wonShown = state.dialog is SudokuDialogUi.Won
    // Cells still to be placed correctly (sum of the number-pad "remaining" counts): 1 = the second-last number was just placed.
    val oneNumberToGo = !state.loading && state.padKeys.isNotEmpty() && state.padKeys.sumOf { it.remaining } == 1
    LaunchedEffect(wonShown) {
        if (wonShown) {
            adsViewModel.requestCompleteNative(AdPlacement.SUDOKU_COMPLETE, surfaces.sudokuCompleteNativeSize)
        } else {
            adsViewModel.releaseCompleteNative()
        }
    }
    LaunchedEffect(oneNumberToGo, surfaces.sudokuCompleteNative, surfaces.sudokuCompleteNativeSize) {
        if (oneNumberToGo && surfaces.sudokuCompleteNative) {
            adsViewModel.requestCompleteNative(AdPlacement.SUDOKU_COMPLETE, surfaces.sudokuCompleteNativeSize)
        }
    }
    // No native ad under dialogs (restart / win / game over / out of hints): slot stays reserved, ad view detaches. Pause does NOT affect it.
    val nativeVisible = state.dialog == SudokuDialogUi.None && !state.loading

    val rewardedLoading by adsViewModel.rewardedLoading.collectAsStateWithLifecycle()
    RewardedLoadingDialog(visible = rewardedLoading, onCancel = adsViewModel::cancelPendingRewarded)

    LaunchedEffect(adsViewModel) {
        adsViewModel.events.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                when (event) {
                    AdsUiEvent.RewardedUnavailable -> adUnavailableText
                    AdsUiEvent.RewardNotEarned -> rewardNotEarnedText
                },
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                // Out of hints + rewarded allowed: ALWAYS show the out-of-hints dialog (same as Levels). The dialog's
                // Watch button runs the ad when READY (+1 hint ONLY on the earned-reward result); loading / failed / Shop live there too.
                SudokuGameEvent.NoHintCharge -> if (rewardedAllowed) {
                    if (!rewardedBusyLatest) viewModel.onHintDialog(true) // ad request already in flight: ignore the extra tap
                } else {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(noHintText)
                }
                is SudokuGameEvent.Sfx -> audio?.playSfx(event.kind)
                is SudokuGameEvent.Haptic -> haptics.performHapticFeedback(
                    when (event.kind) {
                        HapticKind.TICK -> HapticFeedbackType.TextHandleMove
                        HapticKind.CORRECT, HapticKind.PLACE, HapticKind.WRONG, HapticKind.WIN, HapticKind.LOSE -> HapticFeedbackType.LongPress
                    },
                )
                is SudokuGameEvent.Exit -> {
                    when (event.reason) {
                        SudokuExitReason.LOCKED -> Toast.makeText(context, lockedText, Toast.LENGTH_SHORT).show()
                        SudokuExitReason.FAILED -> Toast.makeText(context, failedText, Toast.LENGTH_SHORT).show()
                        SudokuExitReason.NONE -> Unit
                    }
                    // Back from a full-screen ad: wait for RESUMED (+ one frame) so the pop is not dropped.
                    snapshotFlow { resumed }.first { it }
                    withFrameNanos { }
                    onBackLatest()
                }
            }
        }
    }

    SudokuGameScreen(
        state = state,
        timeText = timeText,
        snackbarHostState = snackbarHostState,
        rewardedLoad = surfaces.sudokuBoostersLoad,
        rewardedBusy = rewardedBusy,
        onBack = viewModel::onBack,
        // "?" opens the tutorial: hold the clock + save first (same as the Store hop); ON_RESUME on return restarts it.
        onHelp = {
            viewModel.onAppStopped()
            onOpenTutorial(state.tier.size.name)
        },
        onRestartClick = viewModel::onRestartClick,
        onPauseToggle = viewModel::onPauseToggle,
        onCellTap = viewModel::onCellTap,
        onDigit = viewModel::onDigit,
        onUndo = viewModel::onUndo,
        onToggleNotes = viewModel::onToggleNotes,
        onErase = viewModel::onErase,
        onHint = viewModel::onHint,
        onConfirmRestart = viewModel::onRestart,
        onDismissDialog = viewModel::onDismissDialog,
        onRestart = viewModel::onRestart,
        onQuit = viewModel::onQuit,
        onWinNext = viewModel::onWinNext,
        onWinDone = viewModel::onWinDone,
        // Reward lands in inventory ONLY on the earned-reward result; the hint badge follows the inventory flow.
        onWatchHintAd = {
            adsViewModel.watchSudokuHintAd { viewModel.onHintDialog(false) }
        },
        // Game-over continue: +1 heart and resume, ONLY on the earned-reward result. null hides the CTA (rewarded not allowed).
        onWatchRevive = if (surfaces.sudokuRevive) {
            { adsViewModel.watchSudokuReviveAd(onGranted = viewModel::onRevive) }
        } else {
            null
        },
        onRetryRewardedLoad = {}, // no early/retry request: the Watch tap itself loads
        // Shop opens on the HINT section. Dialog closes, clock holds + saves; the badge refreshes from the inventory flow on return.
        onOpenStore = {
            viewModel.onHintDialog(false)
            viewModel.onAppStopped()
            onOpenShop(Booster.HINT)
        },
        modifier = modifier,
        nativeReserved = surfaces.sudokuGameNativeSlot,
        nativeSlot = if (nativeVisible) gameNative else NativeAdSlotState.Hidden,
        completeNativeReserved = surfaces.sudokuCompleteNativeSlot,
        completeNativeSlot = completeNative,
        nativeSize = surfaces.sudokuGameNativeSize,
        completeNativeSize = surfaces.sudokuCompleteNativeSize,
    )
}
