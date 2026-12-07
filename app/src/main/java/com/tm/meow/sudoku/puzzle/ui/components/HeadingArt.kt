package com.tm.meow.sudoku.puzzle.ui.components

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tm.meow.sudoku.puzzle.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val HeadingWidth = 170.dp

/** Screen title drawn as art. The text is baked into the image, so [description] must carry the screen title. */
@Composable
fun HeadingImage(@DrawableRes res: Int, description: String, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(res),
        contentDescription = description,
        modifier = modifier.width(HeadingWidth).semantics { heading() },
    )
}

/** Strong references keep the decoded bitmaps in the framework drawable cache until the screens are first drawn. */
private val preloadedHeadings = mutableListOf<Drawable>()

/** Decodes the heading art off the main thread. Pass the application context. Safe to call more than once. */
suspend fun preloadHeadingArt(context: Context) = withContext(Dispatchers.IO) {
    synchronized(preloadedHeadings) {
        if (preloadedHeadings.isEmpty()) {
            listOf(R.drawable.sudoku_heading, R.drawable.settings_heading, R.drawable.streak_heading, R.drawable.store_heading)
                .mapNotNullTo(preloadedHeadings) { context.getDrawable(it) }
        }
    }
}
