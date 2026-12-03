package com.tm.meow.sudoku.puzzle.ui.screens.home.worlds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily

private val TailDiameter = 72.dp
private val TailGap = 4.dp

/**
 * End of the trail: not a level, just a "more worlds coming" teaser (dashed seal with a paw + label). Not tappable.
 * Place it so the circle centre sits on the trail: offset by -[TailRadius] from the trail y. The label hangs below.
 */
@Composable
internal fun TailNode(theme: WorldTheme, modifier: Modifier = Modifier, sizeScale: Float = 1f) {
    val label = stringResource(R.string.world_tail_title)
    val description = stringResource(R.string.world_tail_description)
    // Muted seal derived from the world's ink (opaque), so it reads on every backdrop.
    val ink = theme.starPlate.copy(alpha = 1f)
    val top = lerp(ink, Color.White, 0.35f)
    val bottom = lerp(ink, Color.White, 0.15f)
    val lip = lerp(ink, Color.Black, 0.25f)
    Column(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(TailDiameter * sizeScale)) {
            val lipPx = 4.dp.toPx()
            val r = this.size.minDimension / 2f - lipPx / 2f
            drawCircle(lip, r, Offset(center.x, center.y + lipPx))
            drawCircle(Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = this.size.height), r, center)
            drawCircle(
                Color.White.copy(alpha = 0.8f), r * 0.78f, center,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
            drawPaw(Offset(center.x, center.y + r * 0.05f), r * 0.55f, Color.White.copy(alpha = 0.85f))
        }
        Spacer(Modifier.height(TailGap))
        Text(
            label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFamily,
            textAlign = TextAlign.Center,
            maxLines = 3,
            modifier = Modifier
                .width(112.dp * sizeScale)
                .background(theme.starPlate, RoundedCornerShape(12.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .clearAndSetSemantics { },
        )
    }
}

/** Layout footprint above the tail circle's centre / below it, for vertical placement. */
internal val TailRadius: Dp = TailDiameter / 2


/** Cat paw glyph centred at [c], [s] = half-width of the main pad. */
private fun DrawScope.drawPaw(c: Offset, s: Float, color: Color) {
    drawOval(color, Offset(c.x - s * 0.5f, c.y - s * 0.05f), Size(s, s * 0.6f))
    drawCircle(color, s * 0.14f, Offset(c.x - 0.5f * s, c.y - 0.25f * s))
    drawCircle(color, s * 0.14f, Offset(c.x - 0.18f * s, c.y - 0.5f * s))
    drawCircle(color, s * 0.14f, Offset(c.x + 0.18f * s, c.y - 0.5f * s))
    drawCircle(color, s * 0.14f, Offset(c.x + 0.5f * s, c.y - 0.25f * s))
}
