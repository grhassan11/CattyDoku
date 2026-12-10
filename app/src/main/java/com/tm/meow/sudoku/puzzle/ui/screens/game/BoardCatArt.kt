package com.tm.meow.sudoku.puzzle.ui.screens.game

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.tm.meow.sudoku.puzzle.domain.engine.CatVariants
import com.tm.meow.sudoku.puzzle.domain.model.AnimalSet
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.preload.ArtCache
import com.tm.meow.sudoku.puzzle.ui.preload.ArtDecoder

/** Pure sampling math for downsampled cat decoding (unit tested). */
internal object CatBitmapSampling {
    /** Largest power-of-two sample size whose decoded edge is still >= [targetPx] (never below 1). */
    fun sampleSize(srcPx: Int, targetPx: Int): Int {
        if (srcPx <= 0 || targetPx <= 0) return 1
        var sample = 1
        while (srcPx / (sample * 2) >= targetPx) sample *= 2
        return sample
    }

    /** Distinct cat variants (0 until [CatVariants.UNIQUE]) used by [board], ascending. */
    fun variantsOf(board: BoardUi): List<Int> =
        board.cells.mapTo(sortedSetOf<Int>()) { it.catVariant.mod(CatVariants.UNIQUE) }.toList()
}

/**
 * Painters for ONLY the cat variants this board uses (a board has at most `size` regions), each decoded once at roughly
 * the on-screen cell size instead of the full 512 px source. Painter instances are stable between recompositions, so
 * unchanged cells can skip. Falls back to [painterResource] for a variant whose manual decode fails.
 * Result is indexed by variant (0 until [CatVariants.UNIQUE]); unused variants are null.
 */
@Composable
internal fun rememberBoardCatPainters(board: BoardUi, targetPx: Int): Array<Painter?> {
    val resources = LocalContext.current.resources
    val variants = remember(board) { CatBitmapSampling.variantsOf(board) }
    val decoded = remember(resources, variants, targetPx) {
        variants.map { v -> decodeDownsampledPainter(resources, IconArt.placedCatFor(v), targetPx) }
    }
    val out = arrayOfNulls<Painter>(CatVariants.UNIQUE)
    variants.forEachIndexed { i, v ->
        out[v] = decoded[i] ?: painterResource(IconArt.placedCatFor(v))
    }
    return out
}

private fun decodeDownsampledPainter(resources: Resources, @DrawableRes id: Int, targetPx: Int): Painter? = runCatching {
    // Same decode as before (shared in ArtDecoder), now reused across boards / sessions through ArtCache (key = id + targetPx).
    val bitmap = ArtCache.get(id, targetPx)
        ?: ArtDecoder.decodeDownsampled(resources, id, targetPx)?.also { ArtCache.putIfAbsent(id, targetPx, it) }
    bitmap?.let { BitmapPainter(it) }
}.getOrNull()

/**
 * Painters for boss-level [set], index-aligned with [IconArt.animalIcons]. Only the indices in [used] (the animals the
 * regions on this board show) are decoded, at ~[targetPx]; others are null. Falls back to [painterResource] on decode failure.
 */
@Composable
internal fun rememberAnimalPainters(set: AnimalSet, used: IntArray, targetPx: Int): Array<Painter?> {
    val resources = LocalContext.current.resources
    val icons = IconArt.animalIcons(set)
    val indices = remember(set, used.toList()) { used.map { it.mod(icons.size) }.distinct() }
    val decoded = remember(resources, set, indices, targetPx) {
        indices.map { decodeDownsampledPainter(resources, icons[it], targetPx) }
    }
    val out = arrayOfNulls<Painter>(icons.size)
    indices.forEachIndexed { i, idx -> out[idx] = decoded[i] ?: painterResource(icons[idx]) }
    return out
}
