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
private val preloadedArt = mutableListOf<Drawable>()

/** Decodes the heading art, Store pack art and hint bulb off the main thread. Pass the application context. Safe to call more than once. */
suspend fun preloadScreenArt(context: Context) = withContext(Dispatchers.IO) {
    synchronized(preloadedArt) {
        if (preloadedArt.isEmpty()) {
            listOf(
                R.drawable.ic_hint,
                R.drawable.sudoku_heading, R.drawable.settings_heading, R.drawable.streak_heading, R.drawable.store_heading,
                R.drawable.shop_cat_5, R.drawable.shop_cat_20, R.drawable.shop_cat_50,
                R.drawable.shop_hint_5, R.drawable.shop_hint_20, R.drawable.shop_hint_50,
                R.drawable.shop_mouse_5, R.drawable.shop_mouse_20, R.drawable.shop_mouse_50,
            ).mapNotNullTo(preloadedArt) { context.getDrawable(it) }
        }
    }
}
