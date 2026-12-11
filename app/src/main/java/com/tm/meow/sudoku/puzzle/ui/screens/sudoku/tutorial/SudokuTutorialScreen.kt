package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.sudoku.tutorial.SudokuTutorialPhase
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyDialog
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyDialogBlue
import com.tm.meow.sudoku.puzzle.ui.components.DownsampledIconImage
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.PillButton
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.CellHighlight
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.CircleButton
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.TopBarButtonSize
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.cardIconRes
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.DialogBody
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.DialogTitle
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.SudokuBoard
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.SudokuCellUi
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.LocalSudokuTierTheme
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.SudokuColors
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.sudokuTierTheme
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import kotlinx.coroutines.delay

private val ContentMaxWidth = 480.dp
private val InstructionCardHeight = 216.dp // fits ~10 lines of the longest Russian steps at 14sp/18sp on ~360dp width
private const val DIM_ALPHA = 0.74f
private const val MARK_FILL_ALPHA = 0.16f
private val BoardShape = RoundedCornerShape(14.dp)
private val FingerWidth = 64.dp
private val FingerHeight = 71.dp // paw art aspect 0.9
/** Paw tip (top of white toes) as a fraction of the icon size. */
private const val PawTipX = 0.5f
private const val PawTipY = 0.22f

/** Tier whose (blue) palette themes every tutorial lesson. Reuses the existing MEDIUM tier theme, no new colours. */
private val TutorialTheme = SudokuTier.MEDIUM

/**
 * Sudoku tutorial screen (2 lessons, one fixed board per size: 4x4, 6x6, 8x8, 9x9). Stateless: state + lambdas only
 * ([SudokuTutorialRoute] owns the VM). Looks like gameplay: it provides the gameplay theme (colours + ink) via
 * [LocalSudokuTierTheme]. Reuses [SudokuBoard], the game dialog card and [PillButton]; adds a dim / x-mark overlay and a
 * hand cue on top. Always the blue theme (= [sudokuTierTheme] of [TutorialTheme], the MEDIUM tier palette) for every
 * lesson and size; [SudokuTutorialUiState.themeTier] only picks the header icon.
 * [onExit] = Skip, the top-left back and system back (the flag is saved either way).
 */
@Composable
fun SudokuTutorialScreen(
    state: SudokuTutorialUiState,
    onExit: () -> Unit,
    onStartLesson: () -> Unit,
    onCellTap: (Int) -> Unit,
    onDigit: (Int) -> Unit,
    onNextLesson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onExit)
    var toast by remember { mutableStateOf(false) }
    LaunchedEffect(state.solved) {
        if (state.solved > 0) {
            toast = true
            delay(1100)
            toast = false
        }
    }

    val theme = remember { sudokuTierTheme(TutorialTheme) }
    CompositionLocalProvider(LocalSudokuTierTheme provides theme) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .widthIn(max = ContentMaxWidth)
                .systemBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopRow(state.lesson, state.themeTier, onExit)
            Spacer(Modifier.height(12.dp))
            InstructionCard(state)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side: Dp = minOf(maxWidth, maxHeight)
                TutorialBoard(state, side, onCellTap)
                if (toast) SuccessPill(Modifier.align(Alignment.TopCenter))
            }
            Spacer(Modifier.height(8.dp))
            TutorialPad(state, onDigit)
        }

        when (state.phase) {
            SudokuTutorialPhase.INTRO -> IntroDialog(onStart = onStartLesson, onSkip = onExit)
            SudokuTutorialPhase.LESSON_COMPLETE -> CompleteDialog(state.lesson, state.size.n, onNext = onNextLesson, onFinish = onExit)
            SudokuTutorialPhase.TAP_CELL, SudokuTutorialPhase.ENTER_DIGIT -> Unit
        }
    }
    }
}

// ------------------------------------------------------------------ frame

@Composable
private fun TopRow(lesson: Int, tier: SudokuTier, onExit: () -> Unit) {
    val theme = LocalSudokuTierTheme.current
    val name = stringResource(if (lesson == 1) R.string.sudoku_tut_lesson_1_name else R.string.sudoku_tut_lesson_2_name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CircleButton(stringResource(R.string.sudoku_back), onExit, size = TopBarButtonSize) {
            IconImage(R.drawable.ic_back, size = 18.dp, tint = theme.ink)
        }
        Row(
            Modifier.weight(1f).padding(start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconImage(tier.cardIconRes(), size = 28.dp)
            Box(Modifier.width(8.dp))
            Text(
                stringResource(R.string.sudoku_tut_lesson_title, lesson, name),
                modifier = Modifier.weight(1f, fill = false).semantics { heading() }
                    .basicMarquee(iterations = Int.MAX_VALUE),
                color = theme.title,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FredokaFamily,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onExit)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.sudoku_tut_skip), color = theme.inkSoft, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun InstructionCard(state: SudokuTutorialUiState) {
    val theme = LocalSudokuTierTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(theme.accent.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .border(2.dp, theme.accent, RoundedCornerShape(20.dp))
            .height(InstructionCardHeight) // fixed: text length per step must never resize the card (board would shift)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.segments.forEach { seg ->
                Box(
                    Modifier
                        .size(width = 30.dp, height = 6.dp)
                        .background(
                            when (seg) {
                                TutorialSegment.DONE -> theme.accentStrong
                                TutorialSegment.CURRENT -> theme.accent
                                TutorialSegment.TODO -> GameColors.Disabled
                            },
                            CircleShape,
                        ),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // Text centered in remaining space; min height = available height so short text centers, long text scrolls from the top (no clipping).
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val minH = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minH)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(state.textRes, *state.textArgs.toTypedArray()),
                    color = theme.ink,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SuccessPill(modifier: Modifier = Modifier) {
    val theme = LocalSudokuTierTheme.current
    Row(
        modifier
            .padding(top = 8.dp)
            .shadow(2.dp, CircleShape)
            .background(theme.accentStrong, CircleShape)
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.sudoku_tut_success), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FredokaFamily)
        IconImage(R.drawable.ic_paw, size = 18.dp, tint = Color.White)
    }
}

// ------------------------------------------------------------------ board

@Composable
private fun TutorialBoard(state: SudokuTutorialUiState, side: Dp, onCellTap: (Int) -> Unit) {
    val n = state.size.n
    val theme = LocalSudokuTierTheme.current
    val cellDp = side / n
    val boardCells = remember(state.cells) {
        state.cells.map {
            SudokuCellUi(
                value = it.value,
                notes = 0,
                given = true,
                wrong = false,
                highlight = if (it.target) CellHighlight.SELECTED else CellHighlight.NONE,
            )
        }
    }
    Box(Modifier.size(side)) {
        SudokuBoard(
            cells = boardCells,
            n = n,
            boxRows = state.size.box.rows,
            boxCols = state.size.box.cols,
            selected = -1,
            inputEnabled = state.phase == SudokuTutorialPhase.TAP_CELL,
            onCellTap = onCellTap,
            size = side,
        )
        // Draw-only layer (no pointer handling): taps reach the board underneath.
        val dimColor = theme.ink.copy(alpha = DIM_ALPHA)
        val markFill = theme.unitFlash.copy(alpha = MARK_FILL_ALPHA)
        val markInk = theme.accentStrong
        Canvas(Modifier.matchParentSize().clip(BoardShape)) {
            val px = size.width / n
            val stroke = 2.dp.toPx()
            state.cells.forEachIndexed { i, c ->
                val topLeft = Offset((i % n) * px, (i / n) * px)
                if (c.mark) {
                    drawRect(markFill, topLeft, Size(px, px))
                    val inset = px * 0.3f
                    drawLine(markInk, topLeft + Offset(inset, inset), topLeft + Offset(px - inset, px - inset), stroke, StrokeCap.Round)
                    drawLine(markInk, topLeft + Offset(px - inset, inset), topLeft + Offset(inset, px - inset), stroke, StrokeCap.Round)
                }
                if (c.dim) drawRect(dimColor, topLeft, Size(px, px))
            }
        }
        val questionCell = state.cells.indexOfFirst { it.question }
        if (questionCell >= 0) {
            val digitSp = with(LocalDensity.current) { (cellDp * 0.58f).toSp() }
            Box(
                Modifier
                    .offset(x = cellDp * (questionCell % n), y = cellDp * (questionCell / n))
                    .size(cellDp),
                contentAlignment = Alignment.Center,
            ) {
                Text("?", color = theme.accentStrong, fontSize = digitSp, fontWeight = FontWeight.Bold, fontFamily = FredokaFamily, maxLines = 1)
            }
        }
        if (state.pointerCell >= 0) {
            val pulse = rememberPulse()
            Image(
                painter = painterResource(R.drawable.ic_paw_tutorial),
                contentDescription = null,
                modifier = Modifier
                    .offset(
                        x = cellDp * ((state.pointerCell % n) + 0.5f) - FingerWidth * PawTipX,
                        y = cellDp * ((state.pointerCell / n) + 0.5f) - FingerHeight * PawTipY,
                    )
                    .size(FingerWidth, FingerHeight)
                    .graphicsLayer {
                        scaleX = pulse.value
                        scaleY = pulse.value
                        transformOrigin = TransformOrigin(PawTipX, PawTipY)
                    },
            )
        }
    }
}

@Composable
private fun rememberPulse(): androidx.compose.runtime.State<Float> {
    val transition = rememberInfiniteTransition(label = "sudokuTutorialPulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "sudokuTutorialPulseT",
    )
}

// ------------------------------------------------------------------ pad

/** Digits 1..n in the game pad style (tier pad fill + border); only the one the step asks for is enabled (highlighted, with the hand on it). */
@Composable
private fun TutorialPad(state: SudokuTutorialUiState, onDigit: (Int) -> Unit) {
    val theme = LocalSudokuTierTheme.current
    val n = state.size.n
    val shape = RoundedCornerShape(14.dp)
    val keyFillOff = lerp(theme.padFill, theme.ink, 0.10f)
    val keyBorderOff = lerp(theme.padBorder, theme.padFill, 0.5f)
    val digitOff = lerp(SudokuColors.PlayerDigit, theme.padFill, 0.6f)
    Row(
        Modifier.fillMaxWidth().widthIn(max = (n * 72).dp),
        horizontalArrangement = Arrangement.spacedBy(if (n > 6) 4.dp else 8.dp),
    ) {
        for (d in 1..n) {
            val enabled = state.enabledDigit == d
            Box(Modifier.weight(1f).height(60.dp)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // Disabled = opaque muted colors (no alpha) so shadow/background never show through.
                        .shadow(1.dp, shape)
                        .clip(shape)
                        .background(if (enabled) theme.padFill else keyFillOff)
                        .then(if (enabled) Modifier.background(theme.accent.copy(alpha = 0.3f)) else Modifier)
                        .then(
                            if (theme.padBorderWidthDp > 0f) {
                                Modifier.border(theme.padBorderWidthDp.dp, if (enabled) theme.padBorder else keyBorderOff, shape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable(enabled = enabled, role = Role.Button) { onDigit(d) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        d.toString(),
                        color = if (enabled) SudokuColors.PlayerDigit else digitOff,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FredokaFamily,
                        maxLines = 1,
                    )
                }
                if (enabled) {
                    val pulse = rememberPulse()
                    Image(
                        painter = painterResource(R.drawable.ic_paw_tutorial),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(x = (-4).dp, y = 29.dp)
                            .size(54.dp, 60.dp)
                            .graphicsLayer {
                                scaleX = pulse.value
                                scaleY = pulse.value
                                transformOrigin = TransformOrigin(PawTipX, PawTipY)
                            },
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ dialogs

/** Tutorial dialogs: blue chunky border + darker-blue ledge (ButtonStyle.Blue lip, 35% toward black for ledge). */
private val TutDialogBorder: Color = ButtonStyle.Blue.lip
private val TutDialogLedge: Color = ChunkyDialogBlue.Ledge
private val TutDialogHeader: Color = ChunkyDialogBlue.Header
private val TutDialogHeaderDivider: Color = ChunkyDialogBlue.HeaderDivider
private val TutDialogSurface: Color = ChunkyDialogBlue.Surface
private val TutDialogDarkBlue: Color = ChunkyDialogBlue.DarkBlue
private val TutDialogBlack: Color = ChunkyDialogBlue.Black
private val TutDialogLink: Color = Color(0xFF1C78BE)

@Composable
private fun IntroDialog(onStart: () -> Unit, onSkip: () -> Unit) {
    ChunkyDialog(
        title = stringResource(R.string.sudoku_tut_lesson_1_name),
        onDismiss = onSkip,
        analyticsName = OverlayNames.SUDOKU_TUTORIAL_INTRO,
        analyticsLogDismiss = false, // skip / close ends the tutorial: sudoku_tutorial_end logs it
        borderColor = TutDialogBorder,
        ledgeColor = TutDialogLedge,
        headerColor = TutDialogHeader,
        headerDividerColor = TutDialogHeaderDivider,
        surfaceColor = TutDialogSurface,
        titleColor = TutDialogDarkBlue,
        closeIconColor = TutDialogDarkBlue,
        closeDescription = stringResource(R.string.reward_dialog_close),
        actions = {
            PillButton(
                text = stringResource(R.string.sudoku_tut_start_lesson),
                onClick = onStart,
                style = ButtonStyle.Blue,
                textSize = 18.sp,
                horizontalPadding = 16.dp,
                modifier = Modifier.fillMaxWidth(),
                analyticsId = "start_lesson",
            )
            Spacer(Modifier.height(6.dp))
            LinkText(stringResource(R.string.sudoku_tut_skip_all), onSkip)
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CatIcon(size = 72.dp)
            Spacer(Modifier.height(10.dp))
            DialogTitle(stringResource(R.string.sudoku_tut_intro_title_1), TutDialogBlack)
            Spacer(Modifier.height(6.dp))
            DialogBody(stringResource(R.string.sudoku_tut_intro_body_1), TutDialogBlack)
        }
    }
}

@Composable
private fun CompleteDialog(lesson: Int, n: Int, onNext: () -> Unit, onFinish: () -> Unit) {
    val first = lesson == 1
    val title = stringResource(if (first) R.string.sudoku_tut_done_title_1 else R.string.sudoku_tut_done_title_2)
    ChunkyDialog(
        title = stringResource(if (first) R.string.sudoku_tut_lesson_1_name else R.string.sudoku_tut_lesson_2_name),
        onDismiss = onFinish,
        analyticsName = OverlayNames.SUDOKU_TUTORIAL_COMPLETE,
        analyticsLogDismiss = false, // buttons advance / end the tutorial: sudoku_tutorial_step / _end log them
        borderColor = TutDialogBorder,
        ledgeColor = TutDialogLedge,
        headerColor = TutDialogHeader,
        headerDividerColor = TutDialogHeaderDivider,
        surfaceColor = TutDialogSurface,
        titleColor = TutDialogDarkBlue,
        closeIconColor = TutDialogDarkBlue,
        closeDescription = stringResource(R.string.reward_dialog_close),
        actions = {
            if (first) {
                PillButton(
                    text = stringResource(R.string.sudoku_tut_next_tricks),
                    onClick = onNext,
                    style = ButtonStyle.Blue,
                    textSize = 18.sp,
                    horizontalPadding = 16.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            }
            PillButton(
                text = stringResource(R.string.sudoku_tut_start_playing),
                style = ButtonStyle.Green,
                onClick = onFinish,
                textSize = 18.sp,
                horizontalPadding = 16.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DownsampledIconImage(IconArt.Trophy, size = 64.dp)
            Spacer(Modifier.height(10.dp))
            DialogTitle(title, TutDialogBlack)
            Spacer(Modifier.height(8.dp))
            DialogBody(stringResource(if (first) R.string.sudoku_tut_done_body_1 else R.string.sudoku_tut_done_body_2, n), TutDialogBlack)
        }
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = TutDialogLink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline,
            textAlign = TextAlign.Center,
        )
    }
}
