package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.model.PieceSkin
import com.tm.meow.sudoku.puzzle.ui.ads.GameNativeAdSlot
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.UiScreenScope
import com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick
import com.tm.meow.sudoku.puzzle.ui.screens.game.BoosterAdDialog
import com.tm.meow.sudoku.puzzle.ui.screens.game.rememberAnimationsEnabled
import com.tm.meow.sudoku.puzzle.ui.screens.game.rememberBoardIntro
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.labelRes
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val ContentMaxWidth = 600.dp

/** Digits start this long after their cell along the intro wave (see [SudokuBoard]). */
internal const val SUDOKU_DIGIT_LAG_MS = 150f

/** Minimum gap between every block AND between the number pad and the native ad slot (AdMob accidental-click policy: >= 8dp; slot also has inner padding). */
private val MIN_GAP = 10.dp

/** Side padding for top bar / stats / tools / pad; the board alone extends to [BOARD_SIDE_MARGIN] (near edge-to-edge). */
private val SIDE_PAD = 8.dp
private val BOARD_SIDE_MARGIN = 4.dp

/** Number pad key height: base (board shrinks before it does) and the cap it may grow to with spare height. */
private val PAD_KEY_BASE = 68.dp
private val PAD_KEY_MAX = 76.dp

/**
 * Lays out exactly 5 children (top bar, stats, board, tools, pad) top-down with 5 EQUAL gaps: 4 between blocks + 1 between pad and the
 * ad zone below. Order of claims: blocks at natural size, board = min(width, space left) square (shrinks first on small screens), spare
 * height grows the pad keys up to [PAD_KEY_MAX], remainder is split into the 5 gaps (each >= [MIN_GAP]).
 */
@Composable
private fun GameBlocks(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val gapMin = MIN_GAP.roundToPx()
        val padBase = PAD_KEY_BASE.roundToPx()
        val padMax = PAD_KEY_MAX.roundToPx()
        val inner = (w - 2 * SIDE_PAD.roundToPx()).coerceAtLeast(0)
        val loose = Constraints(maxWidth = inner)
        val top = measurables[0].measure(loose)
        val stats = measurables[1].measure(loose)
        val tools = measurables[3].measure(loose)
        val avail = h - top.height - stats.height - tools.height - padBase - 5 * gapMin
        val side = minOf((w - 2 * BOARD_SIDE_MARGIN.roundToPx()).coerceAtLeast(0), avail).coerceAtLeast(0)
        val spare = (avail - side).coerceAtLeast(0)
        val padH = padBase + minOf(spare, padMax - padBase)
        val gap = gapMin + (spare - (padH - padBase)) / 5
        val board = measurables[2].measure(Constraints.fixed(side, side))
        val pad = measurables[4].measure(Constraints(maxWidth = inner, minHeight = padH, maxHeight = padH))
        layout(w, h) {
            var y = 0
            for (p in listOf(top, stats, board, tools, pad)) {
                p.placeRelative((w - p.width) / 2, y)
                y += p.height + gap
            }
        }
    }
}

/**
 * Sudoku game screen. Stateless: state + lambdas only ([SudokuGameRoute] owns the ViewModel).
 * [timeText] is a separate parameter because it changes every second while [state] does not.
 * Dialogs (restart / win / game over / out of hints) are drawn here from [SudokuGameUiState.dialog].
 */
@Composable
fun SudokuGameScreen(
    state: SudokuGameUiState,
    timeText: String,
    snackbarHostState: SnackbarHostState,
    rewardedLoad: RewardedLoadState,
    rewardedBusy: Boolean,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onRestartClick: () -> Unit,
    onPauseToggle: () -> Unit,
    onCellTap: (Int) -> Unit,
    onDigit: (Int) -> Unit,
    onUndo: () -> Unit,
    onToggleNotes: () -> Unit,
    onErase: () -> Unit,
    onHint: () -> Unit,
    onConfirmRestart: () -> Unit,
    onDismissDialog: () -> Unit,
    onRestart: () -> Unit,
    onQuit: () -> Unit,
    onWinNext: () -> Unit,
    onWinDone: () -> Unit,
    onWatchHintAd: () -> Unit,
    onWatchRevive: (() -> Unit)?,
    onRetryRewardedLoad: () -> Unit,
    onOpenStore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Native slot is allowed (reserve its banner-sized height + clearance). False = no space reserved. */
    nativeReserved: Boolean = false,
    /** Native slot content: Loading = skeleton, Loaded = ad, Hidden / Failed = blank (also under a dialog: the slot stays reserved, the view detaches). */
    nativeSlot: NativeAdSlotState = NativeAdSlotState.Hidden,
    /** Puzzle solved screen sticky bottom native (remote `sudoku_game_completed_native_ad_show`): slot reserved + its content. */
    completeNativeReserved: Boolean = false,
    completeNativeSlot: NativeAdSlotState = NativeAdSlotState.Hidden,
    /** RC slot sizes (xsmall / small native or adaptive banner) of the game slot and the Puzzle solved slot. */
    nativeSize: NativeAdSize = NativeAdSize.XSMALL,
    completeNativeSize: NativeAdSize = NativeAdSize.SMALL,
) {
    BackHandler(onBack = onBack)
    val theme = remember(state.tier) { sudokuTierTheme(state.tier) }
    // Board intro wave. Held HERE (not in SudokuBoard) so the pause overlay, which removes the board from composition, never replays it.
    val intro = rememberBoardIntro(
        introKey = state.introKey.takeIf { it != 0L && !state.loading },
        animationsOn = rememberAnimationsEnabled(null),
        totalMs = 1300f,
        cellMs = 450f,
        tailMs = SUDOKU_DIGIT_LAG_MS,
    )
    CompositionLocalProvider(LocalSudokuTierTheme provides theme) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom))),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Outer column owns the insets: native slot (full width) sits at the bottom, ABOVE the navigation bar.
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxHeight()
                .widthIn(max = ContentMaxWidth)
                // Only side + top insets here; the pad-to-ad clearance is the last of the 5 equal gaps inside [GameBlocks].
                // Side padding is applied inside [GameBlocks] (board gets a smaller margin than the other blocks).
                .padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.loading) {
                Box(Modifier.fillMaxWidth().padding(horizontal = SIDE_PAD)) {
                    SudokuTopBar(state.tier, state.n, onBack = onBack, onHelp = {}, onRestart = {})
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = theme.accentStrong)
                }
            } else {
                GameBlocks(Modifier.weight(1f).fillMaxWidth()) {
                    SudokuTopBar(state.tier, state.n, onBack = onBack, onHelp = onHelp, onRestart = onRestartClick)
                    SudokuStatsRow(
                        score = state.score,
                        timeText = timeText,
                        paused = state.paused,
                        canPause = state.paused || state.inputEnabled,
                        hearts = state.hearts,
                        maxHearts = state.maxHearts,
                        onPauseToggle = onPauseToggle,
                    )
                    // Board gets an exact square (side) from GameBlocks.
                    BoxWithConstraints(Modifier, contentAlignment = Alignment.Center) {
                        val side: Dp = minOf(maxWidth, maxHeight)
                        if (state.paused) {
                            PausePanel(onResume = onPauseToggle, modifier = Modifier.size(side))
                        } else {
                            SudokuBoard(
                                cells = state.cells,
                                n = state.n,
                                boxRows = state.boxRows,
                                boxCols = state.boxCols,
                                selected = state.selected,
                                inputEnabled = state.inputEnabled,
                                onCellTap = onCellTap,
                                size = side,
                                intro = intro,
                            )
                        }
                    }
                    SudokuActionRow(
                        inputEnabled = state.inputEnabled,
                        canUndo = state.canUndo,
                        canErase = state.canErase,
                        notesMode = state.notesMode,
                        hintCharges = state.hintCharges,
                        onUndo = onUndo,
                        onToggleNotes = onToggleNotes,
                        onErase = onErase,
                        onHint = onHint,
                    )
                    SudokuNumberPad(state.padKeys, state.inputEnabled, onDigit)
                }
            }
        }
        }
        if (nativeReserved) GameNativeAdSlot(nativeSlot, nativeSize)
        }

        when (val dialog = state.dialog) {
            SudokuDialogUi.None -> Unit
            SudokuDialogUi.ConfirmRestart -> SudokuRestartDialog(
                tier = state.tier,
                tierName = stringResource(state.tier.labelRes()),
                onConfirm = onConfirmRestart,
                onDismiss = onDismissDialog,
            )
            SudokuDialogUi.HintNeeded -> BoosterAdDialog(
                booster = Booster.HINT,
                load = rewardedLoad,
                busy = rewardedBusy,
                pieceSkin = PieceSkin.cats(),
                onWatch = onWatchHintAd,
                onRetryLoad = onRetryRewardedLoad,
                onStore = onOpenStore,
                onDismiss = onDismissDialog,
            )
            // Win ad pending (it fires at the winning move): dialog stays hidden until it closes / fails; the win is already saved.
            is SudokuDialogUi.Won -> if (!state.winAdHeld) {
                UiScreenScope(OverlayNames.SUDOKU_WIN_DIALOG) {
                    SudokuWinDialog(
                        dialog.win,
                        onNext = onWinNext,
                        onDone = onWinDone,
                        nativeReserved = completeNativeReserved,
                        nativeSlot = completeNativeSlot,
                        nativeSize = completeNativeSize,
                    )
                }
            } else {
                Unit
            }
            is SudokuDialogUi.GameOver -> UiScreenScope(OverlayNames.SUDOKU_GAME_OVER_DIALOG) {
                SudokuGameOverDialog(
                    dialog.mistakes,
                    onRestart = onRestart,
                    onQuit = onQuit,
                    onWatchRevive = onWatchRevive,
                    rewardedLoad = rewardedLoad,
                    rewardedBusy = rewardedBusy,
                    onRetryRewardedLoad = onRetryRewardedLoad,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp),
        )
    }
    }
}

/** Pause state: the board is replaced (digits are not readable while the clock is stopped). Tap anywhere to resume. */
@Composable
private fun PausePanel(onResume: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.sudoku_paused_description)
    val theme = LocalSudokuTierTheme.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GameColors.Card)
            .clickable(role = Role.Button, onClick = rememberLoggedClick(onResume, "pause_panel_resume"))
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(72.dp).background(GameColors.Primary, CircleShape), contentAlignment = Alignment.Center) {
            IconImage(R.drawable.ic_play, size = 32.dp, tint = Color.White)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.sudoku_paused),
            color = theme.ink,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFamily,
        )
        Text(stringResource(R.string.sudoku_tap_to_resume), color = theme.inkSoft, fontSize = 15.sp)
    }
}
