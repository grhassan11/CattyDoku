package com.tm.meow.sudoku.puzzle.ui.screens.home.worlds

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.ShadowedIcon
import com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick
import com.tm.meow.sudoku.puzzle.ui.preload.cachedImageBitmap
import com.tm.meow.sudoku.puzzle.ui.screens.game.rememberAnimationsEnabled
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily

// Node art: regular width 84dp (art aspect ~1.1-1.2 wide, so ~73dp tall). Current 1.2x, boss 1.15x, current boss 1.3x.
private val NodeBaseW = 84.dp
private const val CurrentScale = 1.2f
private const val BossScale = 1.15f
private const val BossCurrentScale = 1.3f

/** Layout footprint of one node cell (art centre = cell centre = the trail point). Width <= the 114dp lazy item. */
internal val NodeCellWidth = 112.dp
internal val NodeCellHeight = 96.dp

// Level pill: cream plate, world-accent (darkened) outline + bold "Level N", just below the art.
private val PillHeight = 26.dp
private val PillMinWidth = 36.dp
private val PillGap = 2.dp // space between the art's bottom edge and the pill's top edge
private val PillOutline = 2.5.dp
private val PillFill = Color(0xFFFFF3E0)
private val PillFillLocked =Color(0xFFE2DCD6)
private val PillInkLocked = Color(0xFF7D7289)

// Stars arc above won nodes: centre star highest, outer two 7dp lower and tilted +-15deg.
private val StarSize = 24.dp
private val StarDrop = 7.dp
private val StarGap = 2.dp
private const val StarTilt = 15f

// Locked: lock icon above the node, art desaturated + darkened.
private val LockSize = 28.dp
private val LockGap = 3.dp
private val LockBadgeSize = 42.dp // ~0.5x NodeBaseW
private const val LockGlyphRatio = 0.58f
private val LockBadgeFill = Color(0xFF3B2A1A).copy(alpha = 0.9f) // DarkInk
private val LockBadgeRim = Color.White.copy(alpha = 0.6f)
private val LockedFilter: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f) }.also { m ->
        m *= ColorMatrix(
            floatArrayOf(
                0.72f, 0f, 0f, 0f, 0f,
                0f, 0.72f, 0f, 0f, 0f,
                0f, 0f, 0.72f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    },
)

private val BossGlow = Color(0xFFFFC857)
private val PlayTagGap = 6.dp
private val DarkInk = Color(0xFF3B2A1A)

/** Node cell height (layout footprint) at [sizeScale]. */
internal fun nodeCellHeight(sizeScale: Float = 1f): Dp = NodeCellHeight * sizeScale

/**
 * Zero-size anchor: the child is measured freely and placed centred on the anchor with its bottom edge [dy] below the
 * anchor point (negative = above). Pair with `align(TopCenter)` (above the art) or `align(BottomCenter)` (pill).
 * Never affects the parent's layout.
 */
private fun Modifier.bottomAt(dy: Dp): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(
        constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Constraints.Infinity, maxHeight = Constraints.Infinity),
    )
    layout(0, 0) { p.place(-p.width / 2, dy.roundToPx() - p.height) }
}

/**
 * Level node: the world's node art ([WorldTheme.nodeRes]) with the level number in a cream pill below it (also tappable).
 * Done: full colour, 3 stars in a slight arc above (earned gold, rest grey), tappable via [onClick] (opens the
 * level sheet). Current: 1.2x, pulsing glow, bob, floating PLAY tag above, tappable. Locked (future): art
 * desaturated + dimmed, muted pill, lock icon above, tap = [onLockedClick] only (no press animation). [boss] = level 10 of a world: 1.15x with a warm halo.
 * Content description per state; the tappable art is always >= 48dp. [sizeScale] (0.7..1, from [mapScale]) shrinks art,
 * pill, stars and gaps together on narrow / short screens; 1 = design size. Art centre = cell centre (sits on the trail).
 */
@Composable
fun LevelNode(
    level: Int,
    state: NodeState,
    stars: Int,
    theme: WorldTheme,
    boss: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeScale: Float = 1f,
    onLockedClick: () -> Unit = {},
) {
    val current = state == NodeState.Current
    val locked = state == NodeState.Locked
    val animate = rememberAnimationsEnabled(null)
    val factor = when {
        boss && current -> BossCurrentScale
        current -> CurrentScale
        boss -> BossScale
        else -> 1f
    }
    val bitmap = cachedImageBitmap(theme.nodeRes)
    val painter = remember(bitmap) { BitmapPainter(bitmap, filterQuality = FilterQuality.High) }
    val ratio = if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height else 1.15f
    val artW = NodeBaseW * sizeScale * factor
    val artH = artW / ratio
    val description = when (state) {
        NodeState.Done -> stringResource(R.string.world_node_done, level, stars)
        NodeState.Current -> stringResource(R.string.world_node_current, level)
        NodeState.Locked -> stringResource(R.string.world_node_locked, level)
    }
    val tap = rememberTapClick(if (locked) onLockedClick else onClick, if (locked) "level_node_locked" else null) // unlocked tap logs level_N_island_tapped in HomeViewModel
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press = animateFloatAsState(
        targetValue = if (pressed && !locked) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessHigh),
        label = "nodePress",
    )
    val bobAnim = if (current && animate) {
        rememberInfiniteTransition(label = "nodeBob").animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bob",
        )
    } else {
        null
    }

    Box(
        modifier.size(width = NodeCellWidth * sizeScale, height = NodeCellHeight * sizeScale),
        contentAlignment = Alignment.Center,
    ) {
        if (boss && !locked) BossHalo(artW * 1.35f)
        if (current) GlowRing(artW * 1.2f, theme.accent, animate)
        Box(
            Modifier
                .requiredSize(artW, artH)
                .graphicsLayer {
                    translationY = ((bobAnim?.value ?: 0f) * 3.dp.toPx()) + press.value * 3.dp.toPx()
                    val sc = 1f - 0.05f * press.value
                    scaleX = sc
                    scaleY = sc
                }
                .semantics(mergeDescendants = true) { contentDescription = description },
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                colorFilter = if (locked) LockedFilter else null,
            )
            // Tap target = the whole art box (>= 48dp). The pill below forwards to the same action.
            // Locked: same target, but it only reports [onLockedClick] (host shows a hint); never opens the level sheet.
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = tap),
            )
            NumberPill(
                level = level,
                locked = locked,
                theme = theme,
                sizeScale = sizeScale,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .bottomAt((PillHeight + PillGap) * sizeScale)
                    .clearAndSetSemantics { } // the art above is the accessible button
                    .clickable(interactionSource = source, indication = null, onClick = tap),
            )
            when (state) {
                NodeState.Done -> NodeStars(
                    earned = stars,
                    starSize = StarSize * sizeScale,
                    drop = StarDrop * sizeScale,
                    modifier = Modifier.align(Alignment.TopCenter).bottomAt(-StarGap * sizeScale),
                )
                NodeState.Locked -> {
                    val badge = LockBadgeSize * sizeScale
                    // Badge center stays where the old bare lock sat: LockGap + LockSize/2 + 2dp above the art top.
                    val centerAbove = (LockGap + LockSize / 2 + 2.dp) * sizeScale
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .bottomAt(-(centerAbove - badge / 2))
                            .size(badge)
                            .background(LockBadgeFill, CircleShape)
                            .border(1.dp, LockBadgeRim, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconImage(R.drawable.ic_lock, size = badge * LockGlyphRatio, tint = Color.White)
                    }
                }
                NodeState.Current -> Unit
            }
        }
        if (current) {
            // Floating PLAY tag, hovering above the node.
            val lift = artH / 2 + PlayTagGap * sizeScale
            PlayTag(
                accent = theme.accent,
                animate = animate,
                modifier = Modifier
                    .align(Alignment.Center)
                    .layout { measurable, constraints ->
                        val p = measurable.measure(
                            constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Constraints.Infinity, maxHeight = Constraints.Infinity),
                        )
                        // zero-size anchor at the cell centre; the tag is placed up from there, never affecting layout
                        layout(0, 0) { p.place(-p.width / 2, -p.height - lift.roundToPx()) }
                    },
            )
        }
    }
}

/**
 * Cream rounded plate with a dark-purple outline and "Level N" (Fredoka bold, dark purple). Fixed height,
 * min width, grows with the text. Muted when [locked]. Decorative: the node description already carries the number.
 */
@Composable
private fun NumberPill(level: Int, locked: Boolean, theme: WorldTheme, sizeScale: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    // Unlocked: stroke + digits = the world accent, darkened (WorldTheme.numberInk). Locked keeps its muted grey (no world colour on locked nodes).
    val ink = if (locked) PillInkLocked else remember(theme) { theme.numberInk(PillFill) }
    val density = LocalDensity.current
    val fontSize = with(density) { (14f * sizeScale).dp.toSp() } // dp-based: pill height is fixed, ignore font scale
    Box(
        modifier
            .height(PillHeight * sizeScale)
            .widthIn(min = PillMinWidth * sizeScale)
            .background(if (locked) PillFillLocked else PillFill, shape)
            .border(PillOutline * sizeScale, ink, shape)
            .padding(horizontal = 9.dp * sizeScale)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.level_sheet_title, level), // "Level 12", translated
            color = ink,
            fontFamily = FredokaFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}

/**
 * Small rounded "PLAY" pill with a pointer triangle underneath, in the world accent. Bobs forever via a
 * graphicsLayer lambda reading the animated value (no recomposition per frame); static when [animate] is false.
 * Decorative: the node description already says "current level".
 */
@Composable
private fun PlayTag(accent: Color, animate: Boolean, modifier: Modifier = Modifier) {
    val bob: State<Float> = if (animate) {
        rememberInfiniteTransition(label = "playTagBob").animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "tagBob",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val ink = if (accent.luminance() > 0.55f) DarkInk else Color.White
    val pill = RoundedCornerShape(50)
    Column(
        modifier
            .graphicsLayer { translationY = bob.value * 3.dp.toPx() }
            .clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_node_play_tag),
            color = ink,
            fontFamily = FredokaFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            modifier = Modifier
                .background(accent, pill)
                .border(2.dp, Color.White, pill)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Canvas(Modifier.offset(y = (-1).dp).size(width = 14.dp, height = 8.dp)) {
            val tri = Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close()
            }
            drawPath(tri, accent)
        }
    }
}

/**
 * Won-node stars: ic_star_island x3 with drop shadow in a slight arc (centre highest, outer two [drop] lower and tilted
 * +-15deg). Earned = gold, rest greyed (left to right). Decorative (the node description carries the count).
 */
@Composable
private fun NodeStars(earned: Int, starSize: Dp, drop: Dp, modifier: Modifier = Modifier, total: Int = 3) {
    val step = starSize * 0.95f
    Box(modifier.size(width = step * (total - 1) + starSize, height = starSize + drop).clearAndSetSemantics { }) {
        for (i in 0 until total) {
            val outer = i != total / 2
            ShadowedIcon(
                res = IconArt.StarIsland,
                size = starSize,
                greyed = i >= earned,
                modifier = Modifier
                    .offset(x = step * i, y = if (outer) drop else 0.dp)
                    .graphicsLayer {
                        rotationZ = when {
                            i < total / 2 -> -StarTilt
                            i > total / 2 -> StarTilt
                            else -> 0f
                        }
                    },
            )
        }
    }
}

/** Soft warm halo behind a boss node (static; no animation cost). */
@Composable
private fun BossHalo(diameter: Dp) {
    Canvas(Modifier.requiredSize(diameter)) {
        val r = this.size.minDimension / 2f
        drawCircle(
            Brush.radialGradient(listOf(BossGlow.copy(alpha = 0.55f), BossGlow.copy(alpha = 0.18f), Color.Transparent), center = center, radius = r),
            r,
        )
        drawCircle(BossGlow.copy(alpha = 0.45f), r * 0.78f, style = Stroke(width = 2.dp.toPx()))
    }
}

@Composable
private fun GlowRing(diameter: Dp, color: Color, animate: Boolean) {
    val pulse: State<Float> = if (animate) {
        rememberInfiniteTransition(label = "nodeGlow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearOutSlowInEasing), RepeatMode.Restart),
            label = "pulse",
        )
    } else {
        remember { mutableFloatStateOf(0.3f) }
    }
    Canvas(Modifier.requiredSize(diameter)) {
        val p = pulse.value
        val half = this.size.minDimension / 2f
        val a = (1f - p) * 0.6f
        val r = half * (0.62f + 0.38f * p)
        drawCircle(color.copy(alpha = 0.18f), half * 0.62f)
        drawCircle(color.copy(alpha = a * 0.35f), r)
        drawCircle(color.copy(alpha = a), r, style = Stroke(width = 5.dp.toPx()))
    }
}
