package com.tm.meow.sudoku.puzzle.ui.components

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val HeadingWidth = 170.dp

private val TitleOutline = Color(0xFF571C05)
private val TitleCream = Color(0xFFFFF0CC)

// Lettering, as fractions of the font size. Kept slim so the gaps inside and between letters stay open at small sizes.
private const val OUTLINE = 0.07f // dark outline around the glyphs
private const val DEPTH = 0.07f // how far the outline drops below the letters (3D edge)

/**
 * Banner art without lettering plus where the translated title goes on it. [textCenterY] and [textWidth] are fractions
 * of the art's height / width; [textSize] is the largest font size as a fraction of the drawn width (longer titles
 * shrink to fit one line).
 */
enum class HeadingBanner(
    @DrawableRes val res: Int,
    val textCenterY: Float,
    val textWidth: Float,
    val textSize: Float,
) {
    SUDOKU(R.drawable.sudoku_heading, textCenterY = 0.635f, textWidth = 0.73f, textSize = 0.175f),
    SETTINGS(R.drawable.settings_heading, textCenterY = 0.635f, textWidth = 0.73f, textSize = 0.175f),
    STREAK(R.drawable.streak_heading, textCenterY = 0.635f, textWidth = 0.75f, textSize = 0.18f),
    STORE(R.drawable.store_heading, textCenterY = 0.69f, textWidth = 0.55f, textSize = 0.17f),
}

private class TitleStyles(
    val outline: TextStyle,
    val depthEdge: TextStyle,
    val fill: TextStyle,
    val depth: Dp,
)

internal fun chunkyTextStyle(fontSize: TextUnit): TextStyle = TextStyle(
    fontFamily = FredokaFamily,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.02.em,
    fontSize = fontSize,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** Fills the parent art and centres the content on the point given as fractions of it; the content may be any size. */
internal fun Modifier.placeAtFraction(x: Float, y: Float): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(Constraints())
    layout(constraints.maxWidth, constraints.maxHeight) {
        content.place(
            x = (constraints.maxWidth * x - content.width / 2f).roundToInt(),
            y = (constraints.maxHeight * y - content.height / 2f).roundToInt(),
        )
    }
}

/**
 * One line of chunky game lettering: outlined, with a 3D lower edge. Drawn at [maxSize], shrunk if needed to fit [maxWidth].
 * Sizes are dp-based on purpose: it sits on fixed-size art, so it ignores the system font scale.
 */
@Composable
internal fun ChunkyText(
    text: String,
    color: Color,
    maxSize: Dp,
    maxWidth: Dp,
    modifier: Modifier = Modifier,
    outlineColor: Color = TitleOutline,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val styles = remember(text, color, maxSize, maxWidth, outlineColor, density) {
        with(density) {
            val style = chunkyTextStyle(maxSize.toSp())
            val measured = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
            val needed = measured + (maxSize * (OUTLINE * 2)).toPx()
            val size = maxSize * (maxWidth.toPx() / needed).coerceAtMost(1f)
            val (outline, fill) = outlinedTextStyles(
                base = style.copy(color = color, fontSize = size.toSp()),
                outlineWidthPx = (size * OUTLINE).toPx(),
                outlineColor = outlineColor,
            )
            TitleStyles(
                outline = outline,
                depthEdge = outline.copy(shadow = null),
                fill = fill,
                depth = size * DEPTH,
            )
        }
    }
    Box(modifier) {
        // Back to front: lowered copy of the outline (3D edge, casts the shadow), outline, letters.
        Text(text, style = styles.outline, softWrap = false, maxLines = 1, modifier = Modifier.offset(y = styles.depth))
        Text(text, style = styles.depthEdge, softWrap = false, maxLines = 1)
        Text(text, style = styles.fill, softWrap = false, maxLines = 1)
    }
}

/** Screen title: banner art with [title] (already translated) drawn on it. Read by accessibility as one heading. */
@Composable
fun HeadingImage(banner: HeadingBanner, title: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(HeadingWidth)
            .clearAndSetSemantics {
                contentDescription = title
                heading()
            },
    ) {
        Image(painterResource(banner.res), contentDescription = null, modifier = Modifier.fillMaxWidth())
        ChunkyText(
            title,
            color = TitleCream,
            maxSize = HeadingWidth * banner.textSize,
            maxWidth = HeadingWidth * banner.textWidth,
            modifier = Modifier.matchParentSize().placeAtFraction(0.5f, banner.textCenterY),
        )
    }
}

/** Strong references keep the decoded bitmaps in the framework drawable cache until the screens are first drawn. */
private val preloadedArt = mutableListOf<Drawable>()

/** Decodes the heading art, Store pack art, language flags and hint bulb off the main thread. Pass the application context. Safe to call more than once. */
suspend fun preloadScreenArt(context: Context) = withContext(Dispatchers.IO) {
    synchronized(preloadedArt) {
        if (preloadedArt.isEmpty()) {
            listOf(
                R.drawable.ic_hint,
                R.drawable.sudoku_heading, R.drawable.settings_heading, R.drawable.streak_heading, R.drawable.store_heading,
                R.drawable.shop_cat_5, R.drawable.shop_cat_20, R.drawable.shop_cat_50,
                R.drawable.shop_hint_5, R.drawable.shop_hint_20, R.drawable.shop_hint_50,
                R.drawable.shop_mouse_5, R.drawable.shop_mouse_20, R.drawable.shop_mouse_50,
                R.drawable.ic_remove_ads_badge,
                R.drawable.ic_flag_en, R.drawable.ic_flag_ja, R.drawable.ic_flag_zh_tw, R.drawable.ic_flag_nl,
                R.drawable.ic_flag_de, R.drawable.ic_flag_ko, R.drawable.ic_flag_it, R.drawable.ic_flag_es,
                R.drawable.ic_flag_fr, R.drawable.ic_flag_ru, R.drawable.ic_flag_tr, R.drawable.ic_flag_pt,
            ).mapNotNullTo(preloadedArt) { context.getDrawable(it) }
        }
    }
}
