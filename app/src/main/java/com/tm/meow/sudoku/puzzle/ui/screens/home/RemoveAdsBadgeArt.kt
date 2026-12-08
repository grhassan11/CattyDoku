package com.tm.meow.sudoku.puzzle.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyText
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.chunkyTextStyle
import com.tm.meow.sudoku.puzzle.ui.components.placeAtFraction
import kotlin.math.roundToInt

internal val RemoveAdsBadgeHeight = 56.dp

private val BadgeOutline = Color(0xFF6B0B06)
private val FirstLineColor = Color.White
private val SecondLineColor = Color(0xFFFFD21F)
private val FirstLineSize = 15.dp
private val SecondLineSize = 19.dp

// Positions on the 320x150 badge art, in art pixels. The art is stretched sideways between the two slice columns only, so the
// cat icon (left) and the paw and rounded end (right) keep their shape.
private const val ART_WIDTH = 320
private const val ART_HEIGHT = 150
private const val SLICE_START = 180
private const val SLICE_END = 250
private const val TEXT_LEFT = 146
private const val TEXT_RIGHT_INSET = 24
private const val PAW_RESERVE = 46 // room the paw takes from the lower line

private val ArtPixel = RemoveAdsBadgeHeight / ART_HEIGHT.toFloat()

/** Two balanced lines (split at a space); one line when the title has no space. */
internal fun splitBadgeTitle(title: String): Pair<String, String?> {
    val cut = title.indices.filter { title[it] == ' ' }.minByOrNull { maxOf(it, title.length - it - 1) }
        ?: return title to null
    return title.substring(0, cut) to title.substring(cut + 1)
}

/** Badge [width] for one translated title and the lettering widths that go with it. */
@Immutable
internal data class RemoveAdsBadgeLayout(
    val first: String,
    val second: String?,
    val width: Dp,
    val textWidth: Dp,
)

/**
 * Sizes the badge to its translated [title]: as narrow as the original art for short titles, wider for long ones, never beyond
 * [maxWidth] (the lettering shrinks only then).
 */
@Composable
internal fun rememberRemoveAdsBadgeLayout(title: String, maxWidth: Dp): RemoveAdsBadgeLayout {
    val locale = LocalConfiguration.current.locales[0]
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(title, locale, density, maxWidth) {
        val (first, second) = splitBadgeTitle(title.uppercase(locale))
        with(density) {
            // Width of a line at its full size, including the outline.
            fun needed(line: String, size: Dp): Dp =
                measurer.measure(line, chunkyTextStyle(size.toSp()), softWrap = false, maxLines = 1).size.width.toDp() + size * 0.16f

            val pawRoom = ArtPixel * PAW_RESERVE.toFloat()
            val textNeeded = if (second == null) {
                needed(first, SecondLineSize) + pawRoom
            } else {
                max(needed(first, FirstLineSize), needed(second, SecondLineSize) + pawRoom)
            }
            val frame = ArtPixel * (TEXT_LEFT + TEXT_RIGHT_INSET).toFloat()
            val narrowest = ArtPixel * ART_WIDTH.toFloat()
            val width = (frame + textNeeded).coerceIn(narrowest, max(narrowest, maxWidth))
            RemoveAdsBadgeLayout(first, second, width, textWidth = width - frame)
        }
    }
}

/** Remove Ads badge art with the translated title drawn on it. Silent for accessibility: the button names itself. */
@Composable
internal fun RemoveAdsBadgeArt(layout: RemoveAdsBadgeLayout, modifier: Modifier = Modifier) {
    val art = ImageBitmap.imageResource(IconArt.RemoveAds)
    val textLeft = ArtPixel * TEXT_LEFT.toFloat()
    // The paw sits level with the lower line (and reaches into a single line), so those stop short of it.
    val besidePaw = layout.textWidth - ArtPixel * PAW_RESERVE.toFloat()
    fun centerX(lineWidth: Dp): Float = (textLeft + lineWidth / 2f) / layout.width

    Box(modifier.size(layout.width, RemoveAdsBadgeHeight).clearAndSetSemantics { }) {
        Canvas(Modifier.matchParentSize()) {
            val scale = size.height / ART_HEIGHT
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()
            val left = (SLICE_START * scale).roundToInt()
            val right = ((ART_WIDTH - SLICE_END) * scale).roundToInt()
            fun slice(from: Int, to: Int, at: Int, drawnWidth: Int) = drawImage(
                art,
                srcOffset = IntOffset(from, 0),
                srcSize = IntSize(to - from, ART_HEIGHT),
                dstOffset = IntOffset(at, 0),
                dstSize = IntSize(drawnWidth, height),
                filterQuality = FilterQuality.Medium,
            )
            slice(0, SLICE_START, at = 0, drawnWidth = left)
            slice(SLICE_START, SLICE_END, at = left, drawnWidth = width - left - right)
            slice(SLICE_END, ART_WIDTH, at = width - right, drawnWidth = right)
        }
        val oneLine = layout.second == null
        val firstWidth = if (oneLine) besidePaw else layout.textWidth
        ChunkyText(
            layout.first,
            color = FirstLineColor,
            maxSize = if (oneLine) SecondLineSize else FirstLineSize,
            maxWidth = firstWidth,
            outlineColor = BadgeOutline,
            modifier = Modifier.matchParentSize().placeAtFraction(centerX(firstWidth), if (oneLine) 0.52f else 0.38f),
        )
        layout.second?.let {
            ChunkyText(
                it,
                color = SecondLineColor,
                maxSize = SecondLineSize,
                maxWidth = besidePaw,
                outlineColor = BadgeOutline,
                modifier = Modifier.matchParentSize().placeAtFraction(centerX(besidePaw), 0.66f),
            )
        }
    }
}
