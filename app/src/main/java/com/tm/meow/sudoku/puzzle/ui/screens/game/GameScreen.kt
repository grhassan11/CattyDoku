package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.tm.meow.sudoku.puzzle.ui.components.StatusBarIconsEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.TopBarButtonSize
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.engine.IdleNudgePolicy
import com.tm.meow.sudoku.puzzle.domain.model.AnimalSet
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.model.PieceSkin
import com.tm.meow.sudoku.puzzle.domain.model.Pos
import com.tm.meow.sudoku.puzzle.ui.ads.GameNativeAdSlot
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.FishLife
import com.tm.meow.sudoku.puzzle.ui.components.HintBulb
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.MouseIcon
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.contentMaxWidth
import com.tm.meow.sudoku.puzzle.ui.components.drawXMark
import com.tm.meow.sudoku.puzzle.ui.components.rememberPressScale
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** Everything the game screen can ask for. Stateless: state in, lambdas out, no ViewModel here. */
@Composable
fun GameScreen(
    state: GameUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onCellTap: (Pos) -> Unit,
    onCellDoubleTap: (Pos) -> Unit,
    onDrag: (List<Pos>) -> Unit,
    onDragCross: () -> Unit = {},
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onCatBooster: () -> Unit,
    onMouseBooster: () -> Unit = {},
    onRetryLoad: () -> Unit,
    onNextLevel: () -> Unit,
    onLoseRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** Lose-screen HOME; defaults to the same pop-to-Home as [onBack]. GameRoute routes it through the interstitial. */
    onLoseHome: () -> Unit = onBack,
    /** Level Complete HOME icon; defaults to the same pop-to-Home as [onBack]. */
    onWinHome: () -> Unit = onBack,
    /** Win interstitial pending (shown at win time): Level Complete dialog stays hidden until it closes / fails. */
    winDialogHeld: Boolean = false,
    ads: GameAdsUi = GameAdsUi(),
    /** Booster whose "Need one?" rewarded dialog is open (null = closed). */
    boosterDialog: Booster? = null,
    /** Booster tapped while empty AND rewarded is allowed: open its dialog. */
    onEmptyBoosterTap: (Booster) -> Unit = {},
    onDismissBoosterDialog: () -> Unit = {},
    onWatchBoosterAd: (Booster) -> Unit = {},
    onRetryRewardedLoad: () -> Unit = {},
    /** Booster dialog "Get X in Store": the route opens the Shop on that booster section. */
    onOpenStore: (Booster) -> Unit = {},
    onWatchReviveAd: () -> Unit = {},
    /** Hint dim overlay closed (tap anywhere / Got it / back). */
    onHintOverlayDismiss: () -> Unit = {},
    /** Idle nudge on (read only inside the booster icon layers, so flipping it never recomposes the screen). */
    nudgeActive: () -> Boolean = { false },
    /** In-game Settings dialog (Sound & feel + Gameplay + Restart) open. */
    settingsVisible: Boolean = false,
    onDismissSettings: () -> Unit = {},
    onSettingChanged: (SettingToggle, Boolean) -> Unit = { _, _ -> },
    /** Mouse travel animation finished (run id): the ViewModel unblocks input. */
    onMouseAnimDone: (Int) -> Unit = {},
    /** Transient wrong-move cue (red flash + broken heart); the board plays each new token once. */
    wrongMove: WrongMoveUi? = null,
) {
    val surfaceLevel = state.surfaceLevel()
    val surface = remember(surfaceLevel) { GameSurfaceColors.forLevel(surfaceLevel) }
    if (surface.themed) StatusBarIconsEffect()
    CompositionLocalProvider(LocalGameSurface provides surface) {
    Box(modifier.fillMaxSize().background(surface.background)) {
        when (state) {
            is GameUiState.Loading -> CenterMessage {
                CircularProgressIndicator(color = GameColors.Primary)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.game_loading), color = surface.onSurface, fontSize = 16.sp)
            }
            is GameUiState.Failed -> CenterMessage {
                Text(
                    stringResource(R.string.game_load_failed),
                    color = if (surface.themed) surface.onSurface else GameColors.Title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                com.tm.meow.sudoku.puzzle.ui.components.PillButton(
                    text = stringResource(R.string.game_retry),
                    onClick = onRetryLoad,
                    textSize = 18.sp,
                    analyticsId = "retry_load",
                )
            }
            is GameUiState.Ready -> GameContent(
                content = state.content,
                onBack = onBack,
                onWinHome = onWinHome,
                winDialogHeld = winDialogHeld,
                onOpenSettings = onOpenSettings,
                onCellTap = onCellTap,
                onCellDoubleTap = onCellDoubleTap,
                onDrag = onDrag,
                onDragCross = onDragCross,
                onUndo = onUndo,
                onHint = onHint,
                onCatBooster = onCatBooster,
                onMouseBooster = onMouseBooster,
                onNextLevel = onNextLevel,
                onLoseRetry = onLoseRetry,
                onLoseHome = onLoseHome,
                ads = ads,
                boosterDialog = boosterDialog,
                onEmptyBoosterTap = onEmptyBoosterTap,
                onDismissBoosterDialog = onDismissBoosterDialog,
                onWatchBoosterAd = onWatchBoosterAd,
                onRetryRewardedLoad = onRetryRewardedLoad,
                onOpenStore = onOpenStore,
                onWatchReviveAd = onWatchReviveAd,
                onHintOverlayDismiss = onHintOverlayDismiss,
                nudgeActive = nudgeActive,
                settingsVisible = settingsVisible,
                onDismissSettings = onDismissSettings,
                onSettingChanged = onSettingChanged,
                onMouseAnimDone = onMouseAnimDone,
                wrongMove = wrongMove,
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }
    }
}

/** Level whose world themes the screen; 0 / null = default colours. */
private fun GameUiState.surfaceLevel(): Int? = when (this) {
    is GameUiState.Loading -> levelNumber
    is GameUiState.Failed -> levelNumber
    is GameUiState.Ready -> content.levelNumber
}

@Composable
private fun CenterMessage(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
private fun GameContent(
    content: GameContentUi,
    onBack: () -> Unit,
    onWinHome: () -> Unit,
    winDialogHeld: Boolean,
    onOpenSettings: () -> Unit,
    onCellTap: (Pos) -> Unit,
    onCellDoubleTap: (Pos) -> Unit,
    onDrag: (List<Pos>) -> Unit,
    onDragCross: () -> Unit = {},
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onCatBooster: () -> Unit,
    onMouseBooster: () -> Unit,
    onNextLevel: () -> Unit,
    onLoseRetry: () -> Unit,
    onLoseHome: () -> Unit,
    ads: GameAdsUi,
    boosterDialog: Booster?,
    onEmptyBoosterTap: (Booster) -> Unit,
    onDismissBoosterDialog: () -> Unit,
    onWatchBoosterAd: (Booster) -> Unit,
    onRetryRewardedLoad: () -> Unit,
    onOpenStore: (Booster) -> Unit,
    onWatchReviveAd: () -> Unit,
    onHintOverlayDismiss: () -> Unit,
    nudgeActive: () -> Boolean,
    settingsVisible: Boolean,
    onDismissSettings: () -> Unit,
    onSettingChanged: (SettingToggle, Boolean) -> Unit,
    onMouseAnimDone: (Int) -> Unit,
    wrongMove: WrongMoveUi? = null,
) {
    // Board bounds in root space for the hint spotlight. Written on layout, read in the overlay's draw phase only.
    val boardGeo = remember { mutableStateOf<BoardGeo?>(null) }
    // Mouse booster: button circle bounds (root space) = travel start / end. The X marks are already in the state;
    // the cells of the active run are drawn EMPTY until the mouse reaches them ([mouseRevealed] counts reached tiles).
    val mouseRun = content.mouseRun
    val mouseBtn = remember { mutableStateOf<Rect?>(null) }
    val mouseRevealed = remember(mouseRun?.id) { mutableIntStateOf(0) }
    val shownBoard = remember(content.board, mouseRun, mouseRevealed.intValue) {
        if (mouseRun == null) {
            content.board
        } else {
            val n = content.board.size
            val hidden = mouseRun.cells.drop(mouseRevealed.intValue).mapTo(HashSet()) { it.row * n + it.col }
            content.board.copy(
                cells = content.board.cells.mapIndexed { i, c ->
                    if (i in hidden && c.mark == CellMarkUi.X) c.copy(mark = CellMarkUi.EMPTY) else c
                },
            )
        }
    }
    // Region tab icon centres (root space), written on layout, read only in the shooting star's draw phase.
    val tabCenters = remember { mutableStateMapOf<Int, Offset>() }
    // Hint bulb bounce clock (0 = idle, 0..1 while playing). Plays when a hint overlay opens (not for one already open on first composition).
    val animationsOn = rememberAnimationsEnabled(null)
    // Score label bounds (root space) = fly-by target. Score shown in the HUD lags a scoring placement until the first star lands.
    val scoreBounds = remember { mutableStateOf<Rect?>(null) }
    var shownScore by remember { mutableIntStateOf(content.score) }
    var flownToken by remember { mutableIntStateOf(content.lastCorrectPlacement?.token ?: 0) }
    LaunchedEffect(content.score) {
        val lp = content.lastCorrectPlacement
        if (animationsOn && content.score > shownScore && lp != null && lp.token != flownToken && lp.points > 0) {
            flownToken = lp.token
            delay(ScoreFly.LAND_MS)
        }
        shownScore = content.score
    }
    val hintBounce = remember { Animatable(0f) }
    val overlayOpen = content.hintOverlay != null
    var overlaySeen by remember { mutableStateOf(overlayOpen) }
    LaunchedEffect(overlayOpen) {
        if (overlayOpen && !overlaySeen && animationsOn) {
            hintBounce.snapTo(0f)
            hintBounce.animateTo(1f, tween(HINT_BOUNCE_MS, easing = LinearEasing))
            hintBounce.snapTo(0f)
        }
        overlaySeen = overlayOpen
    }
    Box(Modifier.fillMaxSize()) {
        // Outer column owns the insets: native slot (full width) sits at the bottom, ABOVE the navigation bar.
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
        Column(
            Modifier
                .weight(1f)
                .align(Alignment.CenterHorizontally)
                .contentMaxWidth()
                .padding(horizontal = BOARD_SIDE_MARGIN),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Column margin is small so the board runs near edge to edge; the other rows keep the old 12dp inset.
            val chromePad = Modifier.padding(horizontal = 12.dp - BOARD_SIDE_MARGIN)
            Spacer(Modifier.height(4.dp))
            Box(chromePad) { TopBar(content, shownScore, scoreBounds, onBack, onOpenSettings) }
            Spacer(Modifier.height(4.dp))
            Box(chromePad) { LivesRow(content, animationsOn) }
            Spacer(Modifier.height(6.dp))
            Box(chromePad) { RulesStrip(content.pieceSkin) }
            // Fixed gap so the colour tab never touches the rules row on tight screens; the board box below shrinks to fit.
            Spacer(Modifier.height(6.dp))

            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val tabHeightDp = 44f
                // Boosters live inside this box (right under the board); reserve their height so the board takes ALL the rest.
                val boostersReserveDp = BOOSTERS_GAP_DP + BOOSTER_SLOT_DP + BOOSTER_SHADOW_ROOM_DP
                val avail = min(maxWidth.value, maxHeight.value - tabHeightDp - boostersReserveDp)
                val metrics = BoardLayoutCalc.metrics(avail, content.board.size, compact = true)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Leftover height splits equally above and below the board; boosters sit in a fixed slot at the bottom.
                    Spacer(Modifier.weight(1f))
                    // Tab + card = one silhouette: shared shadow, tab top radius == card outer radius, no gap.
                    val outerR = BoardLayoutCalc.cardCornerDp(content.board.size, metrics).dp
                    Column(
                        Modifier.tintedShadow(
                            3.dp,
                            RoundedCornerShape(topStart = outerR, topEnd = outerR, bottomStart = outerR, bottomEnd = outerR),
                            LocalGameSurface.current.shadowColor,
                            clip = false,
                        ),
                    ) {
                    RegionTab(
                        content.regions,
                        regionCleared = content.regionCleared,
                        tabCenters = tabCenters,
                        pieceSkin = content.pieceSkin,
                        cardWidthDp = metrics.cardSideDp(content.board.size),
                        topCornerDp = outerR.value,
                    )
                    BoardView(
                        ownShadow = false,
                        board = shownBoard,
                        patternMode = content.patternMode,
                        metrics = metrics,
                        enabled = content.outcome == null && mouseRun == null,
                        onTap = onCellTap,
                        onDoubleTap = onCellDoubleTap,
                        onDrag = onDrag,
                        onDragCross = onDragCross,
                        lastCorrectPlacement = content.lastCorrectPlacement,
                        wrongMove = wrongMove,
                        regionCleared = content.regionCleared,
                        pieceSkin = content.pieceSkin,
                        introKey = (if (content.isDaily) content.dailyEpochDay?.let { 1_000_000L + it } else content.levelNumber.toLong())
                            ?.let { it + content.restartCount * 10_000_000_000L },
                        modifier = Modifier.onGloballyPositioned { boardGeo.value = BoardGeo(it.boundsInRoot(), metrics) },
                    )
                    }
                    // No hint bar here any more: it resized the board. The explanation lives in the hint overlay's rule card.
                    Spacer(Modifier.weight(1f))
                    // Fixed-height slot (same height reserved in the board size maths); row centred in it.
                    Box(
                        Modifier.height((BOOSTERS_GAP_DP + BOOSTER_SLOT_DP + BOOSTER_SHADOW_ROOM_DP).dp).fillMaxWidth().then(chromePad),
                        contentAlignment = Alignment.Center,
                    ) {
                        BoostersRow(
                            content.boosters, content.pieceSkin, ads.rewardedSurface, onCatBooster, onHint, onMouseBooster, onEmptyBoosterTap,
                            canUndo = content.canUndo,
                            onUndo = onUndo,
                            nudgeActive = nudgeActive,
                            mouseAway = mouseRun != null,
                            onMouseBounds = { mouseBtn.value = it },
                            hintBounce = { hintBounce.value },
                        )
                    }
                }
                // Praise word at the top of the board area (clear of the native ad bar at the bottom). Plays once per new token.
                PraiseOverlay(
                    praise = content.praise,
                    voiceOn = content.settings.sfx && content.settings.voice,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }

            // Boosters moved into the board box above. Policy: keep clear space between the booster buttons (accidental-tap zone) and the native ad.
            Spacer(Modifier.height(if (ads.nativeReserved) NATIVE_AD_CLEARANCE else 16.dp))
        }
        if (ads.nativeReserved) GameNativeAdSlot(ads.nativeSlot, ads.nativeSize)
        }

        // Shooting star (region clear): above board + strip, below hint overlay / dialogs; never reaches the native ad bar.
        ShootingStarOverlay(
            regionCleared = content.regionCleared,
            boardGeo = boardGeo,
            tabCenters = tabCenters,
        )

        // Score fly-by (correct cat -> score label): above board, below dialogs; no pointer input.
        ScoreFlyOverlay(
            placement = content.lastCorrectPlacement,
            boardGeo = boardGeo,
            scoreBounds = scoreBounds,
        )

        if (mouseRun != null) {
            MouseTravelOverlay(
                run = mouseRun,
                boardSize = content.board.size,
                boardGeo = boardGeo,
                buttonBounds = mouseBtn,
                sfxOn = content.settings.sfx,
                onReveal = { mouseRevealed.intValue = it },
                onDone = onMouseAnimDone,
            )
        }

        // Hint dim: above the whole screen so the board layout never moves. Fades in; leaves instantly.
        val overlay = content.hintOverlay
        AnimatedVisibility(
            visible = overlay != null,
            enter = fadeIn(tween(160)),
            exit = ExitTransition.None,
        ) {
            if (overlay != null) {
                HintOverlay(
                    overlay = overlay,
                    boardGeo = boardGeo,
                    boardSize = content.board.size,
                    onDismiss = onHintOverlayDismiss,
                    pieceSkin = content.pieceSkin,
                    targets = remember(content.board) {
                        content.board.cells.indices.filterTo(HashSet()) { content.board.cells[it].hintRole == HintRole.TARGET }
                    },
                )
            }
        }

        OutcomeOverlay(
            outcome = if (winDialogHeld && content.outcome is OutcomeUi.Won) null else content.outcome,
            level = content.levelNumber,
            maxHearts = content.maxHearts,
            onNextLevel = onNextLevel, // Daily: GameRoute routes to Home after the win ad
            onRetry = onLoseRetry,
            onHome = onLoseHome, // Home: interstitial first (GameRoute), then pop-to-Home
            onWinHome = onWinHome,
            nativeReserved = ads.completeNativeReserved,
            nativeSlot = ads.completeNativeSlot,
            nativeSize = ads.completeNativeSize,
            daily = content.isDaily,
            pieceSkin = content.pieceSkin,
            onWatchRevive = if (ads.reviveSurface) onWatchReviveAd else null,
            rewardedLoad = ads.rewardedLoad,
            rewardedBusy = ads.rewardedBusy,
            onRetryRewardedLoad = onRetryRewardedLoad,
        )

        AnimatedVisibility(
            visible = boosterDialog != null,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)),
            exit = fadeOut(tween(120)),
        ) {
            // Keep the last booster while the exit fade runs.
            val shown = rememberLastBooster(boosterDialog)
            if (shown != null) {
                BoosterAdDialog(
                    booster = shown,
                    load = ads.rewardedLoad,
                    busy = ads.rewardedBusy,
                    pieceSkin = content.pieceSkin,
                    onWatch = { onWatchBoosterAd(shown) },
                    onRetryLoad = onRetryRewardedLoad,
                    onStore = { onOpenStore(shown) },
                    onDismiss = onDismissBoosterDialog,
                )
            }
        }

        AnimatedVisibility(
            visible = settingsVisible,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)),
            exit = fadeOut(tween(120)),
        ) {
            GameSettingsDialog(
                settings = content.settings,
                onSettingChanged = onSettingChanged,
                onDismiss = onDismissSettings,
            )
        }
    }
}

// ------------------------------------------------------------------ top area

@Composable
private fun CircleButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    analyticsId: String? = null,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    val loggedClick = com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick(onClick, analyticsId)
    // Outer box keeps a >=48dp touch target; visible circle = [size].
    Box(
        modifier
            .size(maxOf(size, 48.dp))
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = loggedClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .tintedShadow(2.dp, CircleShape, LocalGameSurface.current.shadowColor)
                .clip(CircleShape)
                .background(LocalGameSurface.current.buttonContainer)
                .indication(source, ripple()),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun TopBar(
    content: GameContentUi,
    shownScore: Int,
    scoreBounds: androidx.compose.runtime.MutableState<Rect?>,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        CircleButton(
            description = stringResource(R.string.game_back),
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
            size = TopBarButtonSize,
        ) {
            IconImage(R.drawable.ic_back, size = 18.dp, tint = LocalGameSurface.current.buttonContent)
        }
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
        ) {
            if (content.dailyEpochDay != null) {
                val dateText = remember(content.dailyEpochDay) {
                    LocalDate.ofEpochDay(content.dailyEpochDay)
                        .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
                }
                LabeledValue(stringResource(R.string.game_daily), dateText)
            } else {
                LabeledValue(stringResource(R.string.game_level), content.levelNumber.toString())
            }
            // Score counts up + pulses (draw phase); cosmetic combo chip floats off its top-right corner without affecting layout.
            Box {
                Column(
                    Modifier.onGloballyPositioned { scoreBounds.value = it.boundsInRoot() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val onSurface = LocalGameSurface.current.onSurface
                    Text(stringResource(R.string.game_score), color = onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    CountUpScoreText(shownScore, onSurface)
                }
                if (StreakLogic.comboVisible(content.comboStreak)) {
                    ComboChip(content.comboStreak, Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-2).dp))
                }
            }
        }
        CircleButton(
            description = stringResource(R.string.game_settings),
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.CenterEnd),
            size = TopBarButtonSize,
            analyticsId = "settings",
        ) {
            IconImage(R.drawable.ic_settings, size = 18.dp, tint = LocalGameSurface.current.buttonContent)
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val onSurface = LocalGameSurface.current.onSurface
        Text(label, color = onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = onSurface, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LivesRow(content: GameContentUi, animationsOn: Boolean) {
    val livesText = stringResource(R.string.game_lives, content.hearts, content.maxHearts)
    // Heart lost: a drawn paw swipes the lost fish (still shown alive until the paw crosses it), then it swaps to the bone + crumbs.
    // Triggered by the hearts count dropping (every heart loss is a wrong move), so a restored / rotated screen never replays it.
    val pawFx = remember { PawSwipeFx() }
    var prevHearts by remember { mutableIntStateOf(content.hearts) }
    var pawIdx by remember { mutableIntStateOf(-1) }
    var fishAlive by remember { mutableStateOf(false) }
    LaunchedEffect(content.hearts) {
        val prev = prevHearts
        prevHearts = content.hearts
        if (!animationsOn || content.hearts >= prev || content.hearts < 0) return@LaunchedEffect
        pawIdx = content.hearts
        fishAlive = true
        try {
            coroutineScope {
                launch {
                    delay((PawSwipeFx.DURATION_MS * PawSwipeFx.SWAP_AT).toLong())
                    fishAlive = false
                }
                pawFx.run()
            }
        } finally {
            pawIdx = -1
            fishAlive = false
        }
    }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .align(Alignment.Center)
                .tintedShadow(2.dp, CircleShape, LocalGameSurface.current.shadowColor)
                .background(LocalGameSurface.current.buttonContainer, CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp)
                .drawWithContent {
                    drawContent()
                    val i = pawIdx
                    if (i >= 0) {
                        val slot = LIFE_FISH_DP.dp.toPx()
                        translate(left = i * (slot + LIFE_GAP_DP.dp.toPx())) { drawPawSwipe(pawFx.t.value, slot) }
                    }
                }
                .semantics { contentDescription = livesText },
            horizontalArrangement = Arrangement.spacedBy(LIFE_GAP_DP.dp),
        ) {
            for (i in 0 until content.maxHearts) {
                FishLife(active = i < content.hearts || (i == pawIdx && fishAlive), size = LIFE_FISH_DP.dp)
            }
        }
    }
}

private const val BOUNCE_SCALE = 0.22f
private val BounceGlow = Color(0xFFFFD54F)
private const val LIFE_FISH_DP = 28f
private const val LIFE_GAP_DP = 4f
private const val HINT_BOUNCE_MS = 600

// ------------------------------------------------------------------ rules strip

private enum class RuleKind { REGION, LINE, TOUCH }

/** Rule diagrams show the black tuxedo cat (placed-cat variant 9 = ic_cat_10). */
private const val RULE_CAT_VARIANT = 9

@Composable
private fun RulesStrip(pieceSkin: PieceSkin) {
    val word = pieceSkin.word()
    Row(
        Modifier
            .fillMaxWidth()
            .tintedShadow(2.dp, RoundedCornerShape(16.dp), LocalGameSurface.current.shadowColor)
            .background(LocalGameSurface.current.ruleStrip, RoundedCornerShape(16.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RuleCard(RuleKind.REGION, stringResource(PieceWording.rulePerColor(word)), pieceSkin, Modifier.weight(1f))
        RuleDivider()
        RuleCard(RuleKind.LINE, stringResource(PieceWording.rulePerLine(word)), pieceSkin, Modifier.weight(1f))
        RuleDivider()
        RuleCard(RuleKind.TOUCH, stringResource(PieceWording.ruleNoTouch(word)), pieceSkin, Modifier.weight(1f))
    }
}

/** Thin vertical separator between rules: ~60% of the 46dp rule height, 1dp, onSurface at 15%. */
@Composable
private fun RuleDivider() {
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(28.dp)
            .background(LocalGameSurface.current.onSurface.copy(alpha = 0.15f)),
    )
}

@Composable
private fun RuleCard(kind: RuleKind, text: String, pieceSkin: PieceSkin, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(46.dp)
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        RuleDiagram(kind, pieceSkin)
        Text(text, color = LocalGameSurface.current.onSurface, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = 0.sp, maxLines = 3)
    }
}

/** Own 3x3 diagram: tinted = region, X = excluded, cat head = the cat. */
@Composable
private fun RuleDiagram(kind: RuleKind, pieceSkin: PieceSkin) {
    val marks = when (kind) {
        RuleKind.REGION -> listOf("XC.", "XX.", "...")
        RuleKind.LINE -> listOf(".X.", "XCX", ".X.")
        RuleKind.TOUCH -> listOf("XXX", "XCX", "XXX")
    }
    // Boss level: the level's booster animal replaces the cat head.
    val catPainter = painterResource(
        pieceSkin.set?.let { IconArt.animalFor(it, pieceSkin.boosterIndex) } ?: IconArt.placedCatFor(RULE_CAT_VARIANT),
    )
    Canvas(Modifier.size(36.dp)) {
        val cell = this.size.minDimension / 3f
        val gap = 1.5f
        for (r in 0 until 3) for (c in 0 until 3) {
            val tl = Offset(c * cell + gap, r * cell + gap)
            drawRoundRect(
                color = when {
                    marks[r][c] == 'X' ->
                        if (kind == RuleKind.REGION) GameColors.RuleCellGreenDeep else GameColors.RuleCellPurple // white cross on top
                    kind == RuleKind.REGION && r < 2 && c < 2 -> GameColors.RuleCellGreen
                    else -> GameColors.RuleCellFill
                },
                topLeft = tl,
                size = Size(cell - 2 * gap, cell - 2 * gap),
                cornerRadius = CornerRadius(3f),
            )
            when (marks[r][c]) {
                'X' -> {
                    // Blocked cell: white X on a dark block.
                    val side = cell - 2 * gap
                    val inset = side * 0.28f
                    val sw = side * 0.13f
                    val red = GameColors.RuleCross
                    drawLine(red, Offset(tl.x + inset, tl.y + inset), Offset(tl.x + side - inset, tl.y + side - inset), sw, StrokeCap.Round)
                    drawLine(red, Offset(tl.x + side - inset, tl.y + inset), Offset(tl.x + inset, tl.y + side - inset), sw, StrokeCap.Round)
                }
                'C' -> {
                    val side = cell - 2 * gap
                    val pad = side * 0.06f
                    translate(left = tl.x + pad, top = tl.y + pad) {
                        with(catPainter) { draw(Size(side - 2 * pad, side - 2 * pad)) }
                    }
                }
                else -> Unit
            }
        }
    }
}

// ------------------------------------------------------------------ board tab

@Composable
private fun RegionTab(
    regions: List<RegionStatusUi>,
    pieceSkin: PieceSkin = PieceSkin.cats(),
    cardWidthDp: Float? = null,
    /** Top corner radius; matches the board card's outer radius so tab + card read as one piece. */
    topCornerDp: Float = 20f,
    regionCleared: RegionClearedUi? = null,
    /** Receives each region icon's centre in root space (the shooting star's landing spot). */
    tabCenters: SnapshotStateMap<Int, Offset>? = null,
) {
    // Cleared region: icon springs in + colour dot flashes. Same token pattern as the board (rotation / re-entry never replays).
    val animationsOn = rememberAnimationsEnabled(null)
    val tabFx = remember { TabClearFx() }
    var tabDone by remember { mutableIntStateOf(regionCleared?.token ?: 0) }
    LaunchedEffect(regionCleared?.token) {
        val rc = regionCleared ?: return@LaunchedEffect
        if (rc.token == tabDone) return@LaunchedEffect
        if (animationsOn) {
            // The shooting star lands on the icon: spring in on arrival (no star when the placement point is unknown).
            if (rc.row >= 0) delay(STAR_ARRIVE_DELAY_MS)
            tabFx.run(rc.token)
        }
        tabDone = rc.token
    }
    val tabToken = if (animationsOn && regionCleared != null && regionCleared.token != tabDone) regionCleared.token else 0
    val solved = regions.count { it.solved }
    val text = stringResource(R.string.region_row_description, solved, regions.size)
    // Fixed width (9x9): exactly the board card width; icons shrink to fit, spread evenly.
    val fixed = cardWidthDp != null
    val iconDp = if (cardWidthDp != null) minOf(32f, (cardWidthDp - 16f) / regions.size.coerceAtLeast(1)) else 32f
    Row(
        Modifier
            .then(if (cardWidthDp != null) Modifier.width(cardWidthDp.dp) else Modifier)
            .height(44.dp)
            .background(LocalGameSurface.current.boardCard, RoundedCornerShape(topStart = topCornerDp.dp, topEnd = topCornerDp.dp))
            .then(if (fixed) Modifier else Modifier.padding(horizontal = 14.dp))
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (fixed) Arrangement.SpaceEvenly else Arrangement.spacedBy(4.dp),
    ) {
        for (region in regions) {
            val clearing = tabToken != 0 && regionCleared != null && region.region == regionCleared.region
            Box(
                Modifier
                    .size(iconDp.dp)
                    .onGloballyPositioned { coords ->
                        if (tabCenters != null) {
                            val c = coords.boundsInRoot().center
                            if (tabCenters[region.region] != c) tabCenters[region.region] = c
                        }
                    }
                    .clearIconPop(tabFx, tabToken, clearing),
            ) {
                val set = pieceSkin.set
                if (set != null) {
                    // Boss level. Solved = the region's animal. Unsolved: Dogs = flat dog (like the cat), else a colour dot.
                    if (region.solved) {
                        IconImage(IconArt.animalFor(set, pieceSkin.regionIndex(region.region)), size = iconDp.dp)
                    } else if (set == AnimalSet.DOGS) {
                        IconImage(
                            IconArt.DogSilhouette,
                            size = iconDp.dp,
                            tint = GameColors.region(region.region).copy(alpha = 0.45f),
                        )
                    } else {
                        Box(Modifier.size(iconDp.dp).background(GameColors.region(region.region), CircleShape))
                    }
                } else if (region.solved) {
                    CatIcon(size = iconDp.dp, variant = region.catVariant)
                } else {
                    CatIcon(size = iconDp.dp, silhouetteTint = GameColors.region(region.region).copy(alpha = 0.45f))
                }
                if (region.solved) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(11.dp)
                            .clearDotFlash(tabFx, tabToken, clearing)
                            .background(GameColors.region(region.region), CircleShape),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ hint + boosters

@Composable
private fun BoostersRow(
    boosters: BoostersUi,
    pieceSkin: PieceSkin,
    rewardedSurface: Boolean,
    onCatBooster: () -> Unit,
    onHint: () -> Unit,
    onMouseBooster: () -> Unit,
    onEmptyBoosterTap: (Booster) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    nudgeActive: () -> Boolean = { false },
    /** Mouse sprite is travelling: the button's own icon is hidden (the overlay sprite is the same icon). */
    mouseAway: Boolean = false,
    onMouseBounds: (Rect) -> Unit = {},
    /** Hint bulb bounce clock (0 = idle, 0..1 while playing). Read in the button's layer / draw phase only. */
    hintBounce: () -> Float = { 0f },
) {
    // Empty booster + rewarded allowed (ad-free levels / consent / kill switch already folded in): badge shows a play
    // icon and the tap opens the "Need one?" dialog instead of the no-charge snackbar.
    val catWatch = rewardedSurface && boosters.catCharges == 0
    val hintWatch = rewardedSurface && boosters.hintCharges == 0
    val mouseWatch = rewardedSurface && boosters.mouseCharges == 0
    // Empty-booster taps open the "Need one?" dialog and have no event of their own (a used booster logs booster_used / hint_used).
    val emptyCatTap = com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick({ onEmptyBoosterTap(Booster.CAT) }, "booster_cat_empty")
    val emptyHintTap = com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick({ onEmptyBoosterTap(Booster.HINT) }, "booster_hint_empty")
    val emptyMouseTap = com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick({ onEmptyBoosterTap(Booster.MOUSE) }, "booster_mouse_empty")
    Row(
        Modifier.fillMaxWidth(),
        // 4 slots of 64dp: SpaceEvenly keeps equal gaps and never overflows (>=10dp gaps at 320dp width).
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoosterButton(
            description = if (catWatch) {
                stringResource(PieceWording.boosterWatch(pieceSkin.word()))
            } else {
                stringResource(PieceWording.boosterPlace(pieceSkin.word()), boosters.catCharges)
            },
            count = boosters.catCharges,
            onClick = if (catWatch) emptyCatTap else onCatBooster,
            showPlay = catWatch,
            nudge = { nudgeActive() && IdleNudgePolicy.boosterEligible(boosters.catCharges) },
        ) {
            // Boss level: one animal of the level's set replaces the cat head (behaviour unchanged).
            val set = pieceSkin.set
            if (set != null) IconImage(IconArt.animalFor(set, pieceSkin.boosterIndex), size = BOOSTER_ICON_DP.dp)
            else CatIcon(size = BOOSTER_ICON_DP.dp)
        }
        BoosterButton(
            description = if (hintWatch) {
                stringResource(R.string.booster_hint_watch)
            } else {
                stringResource(R.string.booster_hint, boosters.hintCharges)
            },
            count = boosters.hintCharges,
            onClick = if (hintWatch) emptyHintTap else onHint,
            showPlay = hintWatch,
            nudge = { nudgeActive() && IdleNudgePolicy.boosterEligible(boosters.hintCharges) },
            softNudge = true,
            bounce = hintBounce,
        ) { HintBulb(size = BOOSTER_ICON_DP.dp) }
        // Third slot: mouse booster. Locked (below Lv.11, and in the daily) keeps the locked look.
        if (boosters.thirdLocked) {
            LockedBooster(boosters)
        } else {
            BoosterButton(
                description = if (mouseWatch) {
                    stringResource(R.string.booster_mouse_watch)
                } else {
                    stringResource(R.string.booster_mouse, boosters.mouseCharges)
                },
                count = boosters.mouseCharges,
                onClick = if (mouseWatch) emptyMouseTap else onMouseBooster,
                showPlay = mouseWatch,
                onCircleBounds = onMouseBounds,
                nudge = { nudgeActive() && !mouseAway && IdleNudgePolicy.boosterEligible(boosters.mouseCharges) },
            ) { MouseIcon(Modifier.alpha(if (mouseAway) 0f else 1f), size = BOOSTER_ICON_DP.dp) }
        }
        // Fourth slot: undo. No count / ad badge, no ad gating. Disabled (dimmed, not clickable) when nothing to undo.
        val undoTapClick = com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick(onUndo)
        BoosterButton(
            description = stringResource(R.string.game_undo),
            count = 0,
            onClick = undoTapClick,
            enabled = canUndo,
        ) {
            IconImage(
                R.drawable.ic_booster_undo,
                size = BOOSTER_UNDO_ICON_DP.dp,
            )
        }
    }
}

private const val BOOSTER_UNDO_ICON_DP = 34f

/** Booster sizes (dp). Was slot 76 / circle 68 / icon 44 / badge 24. Circle 56 stays above the 48dp touch minimum. */
internal const val BOOSTER_SLOT_DP = 64f
internal const val BOOSTER_BUTTON_DP = 56f
internal const val BOOSTER_ICON_DP = 36f
internal const val BOOSTER_SHADOW_ROOM_DP = 8f

/** Shared drop shadow for every booster circle (cat, hint, mouse, locked slot). Apply before clip/background. */
private fun Modifier.boosterCircleShadow(color: Color): Modifier = tintedShadow(3.dp, CircleShape, color)

/** Gap kept between the booster buttons and the native ad slot (AdMob accidental-click policy). */
private val NATIVE_AD_CLEARANCE = 4.dp

/** Screen-edge margin around the board card (was 12dp); other rows are re-inset to 12dp inside GameScreen. */
private val BOARD_SIDE_MARGIN = 4.dp

/** Gap between the board card and the booster row (dp, plain float: used in the board size maths). */
private const val BOOSTERS_GAP_DP = 8f

private class LastBooster {
    var value: Booster? = null
}

/** Keeps the last dialog booster so the exit fade still has something to draw. */
@Composable
private fun rememberLastBooster(current: Booster?): Booster? {
    val last = remember { LastBooster() }
    if (current != null) last.value = current
    return current ?: last.value
}

@Composable
internal fun BoosterButton(
    description: String,
    count: Int,
    onClick: () -> Unit,
    showPlay: Boolean = false,
    /** Idle nudge flag, read only inside [NudgeIcon]. Null = this button never nudges (tutorial). */
    nudge: (() -> Boolean)? = null,
    /** Circle bounds in root space, reported on layout (mouse travel animation anchor). */
    onCircleBounds: ((Rect) -> Unit)? = null,
    /** Idle nudge is a gentle pulse only (hint bulb) instead of wiggle + pulse. */
    softNudge: Boolean = false,
    /** Use bounce 0..1 (0 = idle): short bounce + gold halo. Read in draw / layer phase only. Null = none. */
    bounce: (() -> Float)? = null,
    /** False = dimmed and not clickable (undo with nothing to undo). */
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    val shadowColor = LocalGameSurface.current.shadowColor
    // Extra height below the circle = room for its drop shadow, so ancestors cannot clip it at the slot edge.
    Box(Modifier.size(width = BOOSTER_SLOT_DP.dp, height = (BOOSTER_SLOT_DP + BOOSTER_SHADOW_ROOM_DP).dp)) {
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(top = (BOOSTER_SLOT_DP - BOOSTER_BUTTON_DP).dp)
                .graphicsLayer {
                    val b = bounce?.invoke() ?: 0f
                    val k = if (b > 0f && b < 1f) 1f + BOUNCE_SCALE * sin(PI.toFloat() * b) else 1f
                    scaleX = scale * k
                    scaleY = scale * k
                    // No layer alpha: it made the faint shadow render as a polygon. Dim via shadow colour, face and icon instead.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .size(BOOSTER_BUTTON_DP.dp)
                .then(
                    if (bounce != null) {
                        Modifier.drawBehind {
                            val b = bounce()
                            if (b > 0f && b < 1f) {
                                drawCircle(
                                    BounceGlow.copy(alpha = 0.6f * (1f - b)),
                                    radius = size.minDimension / 2f * (1f + 0.55f * b),
                                )
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (onCircleBounds != null) Modifier.onGloballyPositioned { onCircleBounds(it.boundsInRoot()) } else Modifier,
                )
                .boosterCircleShadow(if (enabled) shadowColor else shadowColor.copy(alpha = shadowColor.alpha * 0.5f))
                .clip(CircleShape)
                .background(if (enabled) GameColors.Card else GameColors.Disabled)
                .semantics { contentDescription = description }
                .clickable(interactionSource = source, indication = ripple(), enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.4f },
                contentAlignment = Alignment.Center,
            ) {
                if (nudge != null) NudgeIcon(nudge, softNudge, icon) else icon()
            }
        }
        // Empty and no rewarded surface: no badge at all (never a grey 0). Tap still routes to the no-charges snackbar.
        if (count > 0 || showPlay) CountBadge(count, Modifier.align(Alignment.TopEnd), showPlay = showPlay)
    }
}

/** Stock badge. [showPlay] (empty + rewarded allowed): red (Coral) badge with a white play icon instead of the number. */
@Composable
internal fun CountBadge(count: Int, modifier: Modifier = Modifier, showPlay: Boolean = false) {
    Box(
        modifier
            .size(20.dp)
            .background(GameColors.Coral, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (showPlay) {
            IconImage(R.drawable.ic_watch_ad, size = 12.dp, tint = Color.White)
        } else {
            // Centered digit: no font padding, line box = font size, trimmed both sides so ascent/descent
            // metrics (Fredoka sits high/low in its line box) cannot push the glyph off-centre.
            Text(
                count.toString(),
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = BadgeDigitStyle,
            )
        }
    }
}

private val BadgeDigitStyle = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
)

@Composable
private fun LockedBooster(boosters: BoostersUi) {
    val description = stringResource(R.string.booster_locked, boosters.thirdUnlockLevel)
    Box(Modifier.size(width = BOOSTER_SLOT_DP.dp, height = (BOOSTER_SLOT_DP + BOOSTER_SHADOW_ROOM_DP).dp)) {
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(top = (BOOSTER_SLOT_DP - BOOSTER_BUTTON_DP).dp)
                .size(BOOSTER_BUTTON_DP.dp)
                .boosterCircleShadow(LocalGameSurface.current.shadowColor)
                .clip(CircleShape)
                .background(GameColors.Card)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconImage(IconArt.MouseLocked, size = 28.dp)
                if (boosters.thirdLocked) {
                    Text(
                        stringResource(R.string.booster_locked_label, boosters.thirdUnlockLevel),
                        color = GameColors.Body,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        if (boosters.thirdLocked) {
            // Dark-grey badge (same 20dp footprint as CountBadge) with the white lock inside.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .background(GameColors.LockedBadge, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                IconImage(R.drawable.ic_lock, size = 12.dp, tint = Color.White)
            }
        }
    }
}
