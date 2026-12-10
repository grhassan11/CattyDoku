package com.tm.meow.sudoku.puzzle.ui.screens.home.worlds

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.tm.meow.sudoku.puzzle.domain.model.WorldRules
import com.tm.meow.sudoku.puzzle.ui.preload.cachedImageBitmap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** White wash drawn over every world's backdrop (after the calm wash) to mute its colors. 0 = off, higher = fainter art. */
private const val BG_FADE_ALPHA = 0.40f

/**
 * Pan fraction (0..1) of world [world]'s backdrop for a viewport centred on fractional node [p] (node 0 = level 1):
 * progress from the world's first node to its last (9 node gaps), clamped.
 */
internal fun worldPanFraction(p: Float, world: Int): Float =
    ((p - WorldRules.LEVELS_PER_WORLD * world) / (WorldRules.LEVELS_PER_WORLD - 1)).coerceIn(0f, 1f)

/**
 * One world's full-bleed scenery: the theme's square bitmap, scaled "cover" by height (width = height, wider than a
 * portrait screen) and panned horizontally by [pan] (0..1) across the spare width, then the flat [WorldTheme.calm]
 * wash so nodes / stars / trail stay readable. The bitmap is decoded once per resource (remember inside
 * [cachedImageBitmap]; pre-decoded off the main thread by AssetPreloader when warmed); [pan] is read in the draw phase only, so scrolling never recomposes.
 */
@Composable
internal fun WorldBackdrop(theme: WorldTheme, pan: () -> Float, modifier: Modifier = Modifier) {
    val bitmap = cachedImageBitmap(theme.bgRes)
    val calm = theme.calm
    Box(
        modifier.drawBehind {
            val bw = bitmap.width
            val bh = bitmap.height
            if (bw <= 0 || bh <= 0 || size.width <= 0f || size.height <= 0f) return@drawBehind
            val s = max(size.height / bh, size.width / bw)
            val dw = bw * s
            val dh = bh * s
            val x = -(dw - size.width).coerceAtLeast(0f) * pan().coerceIn(0f, 1f)
            val y = (size.height - dh) / 2f
            drawImage(
                image = bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bw, bh),
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize(ceil(dw).toInt(), ceil(dh).toInt()),
                filterQuality = FilterQuality.High,
            )
            drawRect(calm)
            drawRect(Color.White.copy(alpha = BG_FADE_ALPHA))
        },
    )
}
