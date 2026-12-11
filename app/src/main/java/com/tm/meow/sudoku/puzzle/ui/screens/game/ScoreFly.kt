package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Timing of the score fly-by. Pure constants + maths, unit tested. */
internal object ScoreFly {
    const val STARS = 5
    const val FLIGHT_MS = 520
    const val STAGGER_MS = 45
    const val TOTAL_MS = FLIGHT_MS + (STARS - 1) * STAGGER_MS

    /** Score label updates (count-up + pulse) when the FIRST star lands. */
    const val LAND_MS = FLIGHT_MS.toLong()

    /** Linear 0..1 flight progress of star [i] at overall linear clock [t] (0..1). */
    fun starProgress(t: Float, i: Int): Float =
        ((t * TOTAL_MS - i * STAGGER_MS) / FLIGHT_MS).coerceIn(0f, 1f)
}

/** One linear 0..1 clock for the whole fly-by. Token-gated like the other fx; read only in the draw phase. */
@Stable
internal class ScoreFlyFx {
    private val t = Animatable(0f)
    private var runToken by mutableIntStateOf(0)

    suspend fun run(token: Int) {
        t.snapTo(0f)
        runToken = token
        t.animateTo(1f, tween(ScoreFly.TOTAL_MS, easing = LinearEasing))
    }

    fun time(token: Int): Float = if (runToken == token) t.value else 0f
}

private val FlyGold = Color(0xFFFFD54F)
private val FlyCore = Color(0xFFFFF8E1)
private val FLY_COS = FloatArray(10) { cos(it * PI / 5 - PI / 2).toFloat() }
private val FLY_SIN = FloatArray(10) { sin(it * PI / 5 - PI / 2).toFloat() }

/**
 * Score fly-by: when a scoring cat lands, a few small stars burst out of its cell and fly (curved) to the HUD score label.
 * One Canvas over the game area, above the board, below dialogs; no pointer handling, so touches pass through. Cell position comes
 * from [boardGeo], target from [scoreBounds] (both root space, read in draw only). Plays once per new placement token; a token
 * present on first composition never plays; skipped when animations are off or the placement scored nothing (cat booster).
 */
@Composable
internal fun ScoreFlyOverlay(
    placement: CorrectPlacementUi?,
    boardGeo: State<BoardGeo?>,
    scoreBounds: State<Rect?>,
    modifier: Modifier = Modifier,
) {
    val animationsOn = rememberAnimationsEnabled(null)
    val fx = remember { ScoreFlyFx() }
    var done by remember { mutableIntStateOf(placement?.token ?: 0) }
    LaunchedEffect(placement?.token) {
        val p = placement ?: return@LaunchedEffect
        if (p.token == done) return@LaunchedEffect
        if (animationsOn && p.points > 0) fx.run(p.token)
        done = p.token
    }
    val p = placement
    val token = if (animationsOn && p != null && p.points > 0 && p.token != done) p.token else 0
    if (token == 0 || p == null) return
    val origin = remember { mutableStateOf(Offset.Zero) }
    val star = remember { Path() }
    val pos = remember { FloatArray(2) }
    Canvas(
        modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .onGloballyPositioned { origin.value = it.positionInRoot() },
    ) {
        val t = fx.time(token)
        if (t <= 0f || t >= 1f) return@Canvas
        val geo = boardGeo.value ?: return@Canvas
        val target = scoreBounds.value ?: return@Canvas
        val metrics = geo.metrics
        val cell = metrics.cellDp.dp.toPx()
        val pitch = cell + metrics.gapDp.dp.toPx()
        val pad = metrics.cardPaddingDp.dp.toPx()
        val x0 = geo.bounds.left - origin.value.x + pad + p.col * pitch + cell / 2f
        val y0 = geo.bounds.top - origin.value.y + pad + p.row * pitch + cell / 2f
        val x1 = target.center.x - origin.value.x
        val y1 = target.center.y - origin.value.y
        val burst = maxOf(cell * 1.1f, 28.dp.toPx())
        val r = 6.dp.toPx()
        for (i in 0 until ScoreFly.STARS) {
            val q = ScoreFly.starProgress(t, i)
            if (q <= 0f || q >= 1f) continue
            // Control point pushed out along this star's own ray (spread over the upper half-plane toward the score), so each star
            // first bursts away from the cell, then curves into the label.
            val ang = -PI / 2 + (i - (ScoreFly.STARS - 1) / 2f) * 0.9
            val cx = x0 + cos(ang).toFloat() * burst
            val cy = y0 + sin(ang).toFloat() * burst
            StarFlight.bezier(StarFlight.ease(q), x0, y0, cx, cy, x1, y1, pos)
            val fade = if (q > 0.85f) (1f - q) / 0.15f else 1f
            val s = r * (0.6f + 0.4f * minOf(1f, q * 4f)) * (1f - 0.35f * q)
            drawFlyStar(star, pos[0], pos[1], s, FlyGold.copy(alpha = fade))
            drawFlyStar(star, pos[0], pos[1], s * 0.5f, FlyCore.copy(alpha = fade))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlyStar(path: Path, cx: Float, cy: Float, r: Float, color: Color) {
    path.rewind()
    for (k in 0 until 10) {
        val rad = if (k % 2 == 0) r else r * 0.45f
        val x = cx + FLY_COS[k] * rad
        val y = cy + FLY_SIN[k] * rad
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}
