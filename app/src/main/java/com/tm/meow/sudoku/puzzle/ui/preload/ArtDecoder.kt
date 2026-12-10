package com.tm.meow.sudoku.puzzle.ui.preload

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.tm.meow.sudoku.puzzle.ui.screens.game.CatBitmapSampling

/** Blocking bitmap decodes for [ArtCache] entries. Call off the main thread (call-site fallbacks keep their own main-thread path). */
internal object ArtDecoder {
    /** Full-size decode (nodpi art: no density scaling), optionally halved / RGB_565. Null on failure. */
    fun decode(resources: Resources, @DrawableRes id: Int, sampleSize: Int = 1, rgb565: Boolean = false): ImageBitmap? {
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = sampleSize.coerceAtLeast(1)
            if (rgb565) inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeResource(resources, id, opts)?.asImageBitmap()
    }

    /** Power-of-two downsample to ~[targetPx] (shared with board cat art / small icons). Null on failure. */
    fun decodeDownsampled(resources: Resources, @DrawableRes id: Int, targetPx: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(resources, id, bounds)
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = CatBitmapSampling.sampleSize(bounds.outWidth, targetPx)
        }
        return BitmapFactory.decodeResource(resources, id, opts)?.asImageBitmap()
    }
}
