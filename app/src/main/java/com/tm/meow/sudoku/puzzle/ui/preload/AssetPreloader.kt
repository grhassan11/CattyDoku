package com.tm.meow.sudoku.puzzle.ui.preload

import android.content.Context
import android.content.res.Resources
import android.os.Process
import androidx.annotation.DrawableRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.createFontFamilyResolver
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.audio.AudioController
import com.tm.meow.sudoku.puzzle.di.IoDispatcher
import com.tm.meow.sudoku.puzzle.di.MainDispatcher
import com.tm.meow.sudoku.puzzle.domain.startup.WarmAssets
import com.tm.meow.sudoku.puzzle.ui.components.HeadingBanner
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.screens.home.worlds.WorldTheme
import com.tm.meow.sudoku.puzzle.ui.screens.home.worlds.WorldThemes
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Decodes screen art off the main thread into [ArtCache] (and warms the Fredoka font) so Home / Game open without first-use decodes.
 *
 * - Tier 1 ([warmCritical]): splash warm-up job. Current world backdrop + node, nav / heading art, trophy, yarn, mouse, font.
 *   Runs on every device. Low-RAM devices (see [PreloadPolicy.isLowRam]) get half-resolution backdrops in RGB_565 and nothing else.
 * - Tier 2 ([warmAfterHome]): neighbouring worlds (+-1), HUD icons, award cue pre-prepare. Normal devices only.
 * - Tier 3: remaining shop packs, remove-ads badge, language flags. Normal devices only, after a short idle delay.
 *
 * Idempotent (cached entries are skipped), cancellation-safe, OOM-safe (cache cleared, tier gives up after repeated OOM).
 * Never touches consent / ads. Icons stay ARGB_8888; RGB_565 only for the opaque world backdrops.
 */
@Singleton
class AssetPreloader @Inject constructor(
    @ApplicationContext context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
    @MainDispatcher private val main: CoroutineDispatcher,
    private val audio: AudioController,
) : WarmAssets {

    private val appContext: Context = context.applicationContext
    private val resources: Resources = appContext.resources
    private val density: Float = resources.displayMetrics.density
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val secondaryStarted = AtomicBoolean(false)

    @Volatile private var startLevel = 1

    init {
        ArtCache.init(appContext)
    }

    /** One cache entry to fill. [variant] 0 = full decode, N > 0 = downsampled to N px. */
    private class Art(
        @DrawableRes val id: Int,
        val variant: Int = 0,
        val halvable: Boolean = false,
        val opaque: Boolean = false,
    )

    private fun px(dp: Int): Int = (dp * density).roundToInt()

    private fun worldArt(theme: WorldTheme): List<Art> =
        listOf(Art(theme.bgRes, halvable = true, opaque = true), Art(theme.nodeRes))

    override suspend fun warmCritical(startLevel: Int) {
        val level = startLevel.coerceAtLeast(1)
        this.startLevel = level
        withContext(io) {
            coroutineScope {
                launch { warmFont() }
                warmAll(tier1(level))
            }
        }
    }

    override fun warmAfterHome() {
        if (!PreloadPolicy.runSecondaryTiers(ArtCache.isLowRam)) return
        if (!secondaryStarted.compareAndSet(false, true)) return
        scope.launch {
            try {
                warmAll(tier2(startLevel), background = true)
                prewarmAwardCue()
                delay(TIER3_IDLE_MS)
                warmAll(tier3(), background = true)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // best effort
            }
        }
    }

    private fun tier1(level: Int): List<Art> {
        val out = ArrayList<Art>(24)
        out += worldArt(WorldThemes.forThemeIndex(PreloadPolicy.currentThemeIndex(level)))
        out += listOf(R.drawable.nav_home, R.drawable.nav_sudoku, R.drawable.nav_streak, R.drawable.nav_store, R.drawable.nav_settings).map { Art(it) }
        out += HeadingBanner.values().map { Art(it.res) }
        out += Art(IconArt.Trophy, variant = px(40))
        out += Art(IconArt.Trophy, variant = px(64))
        out += Art(R.drawable.ic_yarn_ball)
        out += Art(IconArt.Mouse)
        return out
    }

    private fun tier2(level: Int): List<Art> {
        val out = ArrayList<Art>(12)
        PreloadPolicy.neighbourThemeIndices(level).forEach { out += worldArt(WorldThemes.forThemeIndex(it)) }
        out += Art(IconArt.FishLife, variant = px(HUD_FISH_DP))
        out += Art(IconArt.FishBone, variant = px(HUD_FISH_DP))
        out += Art(IconArt.MouseLocked)
        out += Art(R.drawable.ic_hint)
        return out
    }

    private fun tier3(): List<Art> = listOf(
        R.drawable.shop_cat_5, R.drawable.shop_cat_20, R.drawable.shop_cat_50,
        R.drawable.shop_hint_5, R.drawable.shop_hint_20, R.drawable.shop_hint_50,
        R.drawable.shop_mouse_5, R.drawable.shop_mouse_20, R.drawable.shop_mouse_50,
        R.drawable.ic_remove_ads_badge,
        R.drawable.ic_flag_en, R.drawable.ic_flag_ja, R.drawable.ic_flag_zh_tw, R.drawable.ic_flag_nl,
        R.drawable.ic_flag_de, R.drawable.ic_flag_ko, R.drawable.ic_flag_it, R.drawable.ic_flag_es,
        R.drawable.ic_flag_fr, R.drawable.ic_flag_ru, R.drawable.ic_flag_tr, R.drawable.ic_flag_pt,
    ).map { Art(it) }

    /** Decodes [list] in order. Two OOMs in one tier abort the rest of it (cache already cleared each time). */
    private suspend fun warmAll(list: List<Art>, background: Boolean = false) {
        val lowRam = ArtCache.isLowRam
        var oom = 0
        for (art in list) {
            currentCoroutineContext().ensureActive()
            if (ArtCache.contains(art.id, art.variant)) continue
            try {
                val bitmap = if (background) atBackgroundPriority { decode(art, lowRam) } else decode(art, lowRam)
                if (bitmap != null) ArtCache.putIfAbsent(art.id, art.variant, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                ArtCache.clear()
                if (++oom >= MAX_OOM_PER_TIER) return
            } catch (t: Throwable) {
                // missing / undecodable asset: the call site decodes it itself
            }
        }
    }

    private fun decode(art: Art, lowRam: Boolean) =
        if (art.variant > 0) {
            ArtDecoder.decodeDownsampled(resources, art.id, art.variant)
        } else {
            ArtDecoder.decode(
                resources,
                art.id,
                sampleSize = PreloadPolicy.sampleSize(lowRam, art.halvable),
                rgb565 = PreloadPolicy.useRgb565(lowRam, art.opaque),
            )
        }

    /** Runs a blocking decode at background thread priority, then restores the pooled thread's priority. */
    private inline fun <T> atBackgroundPriority(block: () -> T): T {
        val old = try {
            Process.getThreadPriority(0)
        } catch (t: Throwable) {
            Process.THREAD_PRIORITY_DEFAULT
        }
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        } catch (t: Throwable) {
            // keep going at the current priority
        }
        try {
            return block()
        } finally {
            try {
                Process.setThreadPriority(old)
            } catch (t: Throwable) {
                // ignore
            }
        }
    }

    /**
     * Loads the Fredoka family into Compose's shared typeface caches (the resolver defaults to the global caches, so the first
     * Text on screen finds it ready).
     */
    @OptIn(ExperimentalTextApi::class)
    private suspend fun warmFont() {
        try {
            createFontFamilyResolver(appContext).preload(FredokaFamily)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // text falls back to loading the font on first use
        }
    }

    /** Pre-prepares the 7.6 s award cue. MediaPlayer calls stay on the main thread (the player is main-thread-owned). */
    private suspend fun prewarmAwardCue() {
        try {
            withContext(main) { audio.prewarmAward() }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // cue prepares itself on first play
        }
    }

    private companion object {
        const val HUD_FISH_DP = 28 // GameScreen LIFE_FISH_DP
        const val TIER3_IDLE_MS = 1_500L
        const val MAX_OOM_PER_TIER = 2
    }
}
