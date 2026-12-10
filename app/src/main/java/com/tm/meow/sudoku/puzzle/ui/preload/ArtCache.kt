package com.tm.meow.sudoku.puzzle.ui.preload

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import java.util.concurrent.atomic.AtomicReference

/**
 * Process-wide decoded-art cache, filled off the main thread by [AssetPreloader] and read by composables.
 * Key = resource id + variant: variant 0 = the resource as the screen draws it; variant N > 0 = downsampled to N target px
 * (see [ArtDecoder.decodeDownsampled]). Misses are normal: callers fall back to their own decode. Holds no Context.
 */
object ArtCache {
    private class State(val cache: SizedLruCache<Long, ImageBitmap>, val lowRam: Boolean)

    private val state = AtomicReference<State?>(null)

    /** Idempotent. Reads heap class / low-RAM flag once and sizes the budget from them. */
    fun init(context: Context) {
        if (state.get() != null) return
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClass = am?.memoryClass ?: PreloadPolicy.LOW_MEMORY_CLASS_MB
        val lowRam = PreloadPolicy.isLowRam(am?.isLowRamDevice == true, memoryClass)
        val cache = SizedLruCache<Long, ImageBitmap>(PreloadPolicy.cacheBudgetBytes(memoryClass)) { it.asAndroidBitmap().allocationByteCount }
        state.compareAndSet(null, State(cache, lowRam))
    }

    /** False until [init] ran. */
    val isReady: Boolean get() = state.get() != null

    val isLowRam: Boolean get() = state.get()?.lowRam ?: false

    private fun key(id: Int, variant: Int): Long = (variant.toLong() shl 32) or (id.toLong() and 0xFFFFFFFFL)

    fun contains(@DrawableRes id: Int, variant: Int = 0): Boolean = state.get()?.cache?.containsKey(key(id, variant)) == true

    fun get(@DrawableRes id: Int, variant: Int = 0): ImageBitmap? = state.get()?.cache?.get(key(id, variant))

    /** Keeps the first stored bitmap for the key. */
    fun putIfAbsent(@DrawableRes id: Int, variant: Int, bitmap: ImageBitmap) {
        state.get()?.cache?.putIfAbsent(key(id, variant), bitmap)
    }

    fun clear() {
        state.get()?.cache?.clear()
    }

    /** Memory-trim hook (Application.onTrimMemory). Bitmaps still drawn by a screen stay alive through the composition. */
    fun onTrimMemory(level: Int) {
        val s = state.get() ?: return
        when (PreloadPolicy.trimAction(level, s.lowRam)) {
            TrimAction.NONE -> Unit
            TrimAction.HALF -> s.cache.trimTo(s.cache.maxSize / 2)
            TrimAction.CLEAR -> s.cache.clear()
        }
    }
}

/**
 * Cached [ImageBitmap] for [id] (variant 0); on a miss falls back to [ImageBitmap.imageResource] (same decode as before) and
 * remembers the result for later users. Never null.
 */
@Composable
fun cachedImageBitmap(@DrawableRes id: Int): ImageBitmap {
    val hit = remember(id) { ArtCache.get(id) }
    if (hit != null) return hit
    val decoded = ImageBitmap.imageResource(id)
    remember(id, decoded) { ArtCache.putIfAbsent(id, 0, decoded) }
    return decoded
}

/** [painterResource] with a cache lookup in front: bitmap art warmed by the preloader skips the main-thread decode. Vectors / misses use [painterResource]. */
@Composable
fun cachedPainterResource(@DrawableRes id: Int): Painter {
    val hit = remember(id) { ArtCache.get(id) }
    return if (hit != null) remember(hit) { BitmapPainter(hit) } else painterResource(id)
}
