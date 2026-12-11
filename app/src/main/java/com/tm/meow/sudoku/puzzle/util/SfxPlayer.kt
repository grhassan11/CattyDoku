package com.tm.meow.sudoku.puzzle.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.audio.AudioPolicy
import com.tm.meow.sudoku.puzzle.ui.screens.game.SfxKind

/**
 * Thin SoundPool wrapper for short one-shot cues. [SfxKind.AWARD] (7.6 s) is too long for SoundPool
 * and plays through a one-shot [MediaPlayer] instead. Owned by the app-wide AudioController (single instance; constructed on a background thread, played from main).
 * Silent no-op if a sample is missing, failed to load, or has not finished loading yet.
 * The sfx setting is checked by the ViewModel before emitting the event, not here.
 */
class SfxPlayer(context: Context) {
    private val pool: SoundPool? = runCatching {
        SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    }.getOrNull()

    private val appContext = context.applicationContext
    private val soundIds = HashMap<SfxKind, Int>()
    private val loaded = HashSet<Int>()
    private var awardPlayer: MediaPlayer? = null
    private var preparedAward: MediaPlayer? = null
    private var preparedReady = false
    private val catIds = ArrayList<Int>()
    private var lastCat = -1

    init {
        val p = pool
        if (p != null) {
            p.setOnLoadCompleteListener { _, id, status ->
                if (status == 0) synchronized(loaded) { loaded.add(id) }
            }
            // Missing raw resource is skipped so the app never crashes without the file.
            fun load(kind: SfxKind, resId: Int) {
                runCatching { p.load(context, resId, 1) }.getOrNull()?.takeIf { it > 0 }?.let { soundIds[kind] = it }
            }
            // One load per asset: sfx_meow doubles as the first random-cat sample, sfx_hint as the chime.
            val meowId = runCatching { p.load(context, R.raw.sfx_meow, 1) }.getOrNull()?.takeIf { it > 0 }
            meowId?.let { soundIds[SfxKind.MEOW] = it; catIds.add(it) }
            load(SfxKind.WRONG, R.raw.sfx_wrong_placement)
            load(SfxKind.HINT, R.raw.sfx_hint)
            soundIds[SfxKind.HINT]?.let { soundIds[SfxKind.CHIME] = it } // no dedicated chime asset: reuse the hint ding (played softer + higher, see play)
            load(SfxKind.WIN, R.raw.sfx_win)
            load(SfxKind.BLOCKED, R.raw.sfx_blocked)
            load(SfxKind.UI_TAP, R.raw.sfx_ui_tap)
            load(SfxKind.CROSS, R.raw.sfx_cross)
            load(SfxKind.MOUSE, R.raw.sfx_mouse)
            load(SfxKind.PRAISE_AWESOME, R.raw.praise_awesome)
            load(SfxKind.PRAISE_EXCELLENT, R.raw.praise_excellent)
            load(SfxKind.PRAISE_FABULOUS, R.raw.praise_fabulous)
            load(SfxKind.PRAISE_NICE, R.raw.praise_nice)
            load(SfxKind.PRAISE_SWIFT, R.raw.praise_swift)
            load(SfxKind.PRAISE_UNSTOPPABLE, R.raw.praise_unstoppable)
            load(SfxKind.PRAISE_WELL_DONE, R.raw.praise_well_done)
            load(SfxKind.PRAISE_WOW, R.raw.praise_wow)
            // Random cat meows layered on the correct-placement chime (see play).
            intArrayOf(
                R.raw.sfx_cat_2, R.raw.sfx_cat_3, R.raw.sfx_cat_4,
                R.raw.sfx_cat_5, R.raw.sfx_cat_6, R.raw.sfx_cat_7,
            ).forEach { res -> runCatching { p.load(context, res, 1) }.getOrNull()?.takeIf { it > 0 }?.let { catIds.add(it) } }
        }
    }

    /** Recent SoundPool stream ids so [stopAll] can silence in-flight cues (cues are short; 8 is plenty). */
    private val streams = ArrayDeque<Int>()

    /** [rate] = pitch/speed multiplier on top of the cue's own rate (streak rise); clamped so the final rate stays inside SoundPool's 0.5..2. */
    fun play(kind: SfxKind, rate: Float = 1f) {
        if (kind == SfxKind.AWARD) {
            playAward()
            return
        }
        val p = pool ?: return
        val id = soundIds[if (kind == SfxKind.CHIME_SOLO) SfxKind.CHIME else kind] ?: return
        if (!synchronized(loaded) { id in loaded }) return
        val soft = kind == SfxKind.CHIME || kind == SfxKind.CHIME_SOLO
        val vol = if (soft) CHIME_VOLUME else 1f
        val mult = rate.coerceIn(MIN_MULT, MAX_MULT)
        val playRate = ((if (soft) CHIME_RATE else 1f) * mult).coerceIn(0.5f, 2f)
        track(runCatching { p.play(id, vol, vol, 1, 0, playRate) }.getOrDefault(0))
        if (kind == SfxKind.CHIME) playRandomCat(p, mult)
    }

    private fun track(streamId: Int) {
        if (streamId != 0) {
            streams.addLast(streamId)
            if (streams.size > 8) streams.removeFirst()
        }
    }

    /** One random cat meow (never the same twice in a row). Silent if none loaded. */
    private fun playRandomCat(p: SoundPool, mult: Float = 1f) {
        if (catIds.isEmpty()) return
        val i = AudioPolicy.nextCatSfx(lastCat, catIds.size, kotlin.random.Random.nextInt())
        val id = catIds[i]
        if (!synchronized(loaded) { id in loaded }) return
        lastCat = i
        track(runCatching { p.play(id, 1f, 1f, 1, 0, mult) }.getOrDefault(0))
    }

    /** Silence everything in flight (SoundPool streams + award cue). Used while a full-screen ad is showing. */
    fun stopAll() {
        stopAward()
        val p = pool ?: return
        while (streams.isNotEmpty()) {
            val s = streams.removeFirst()
            runCatching { p.stop(s) }
        }
    }

    /** One-shot award cue. Async prepare (no main-thread prepare); a stopAward() before it is ready cancels it. Uses the pre-prepared player when ready. */
    private fun playAward() {
        stopAward()
        val warm = preparedAward
        if (warm != null && preparedReady) {
            preparedAward = null
            preparedReady = false
            awardPlayer = warm
            if (runCatching { warm.start() }.isFailure) stopAward()
            return
        }
        val mp = newAwardPlayer() ?: return
        mp.setOnPreparedListener { m ->
            if (awardPlayer !== m) {
                runCatching { m.release() }
            } else {
                runCatching { m.start() }.onFailure { stopAward() }
            }
        }
        awardPlayer = mp
        if (runCatching { mp.prepareAsync() }.isFailure) {
            if (awardPlayer === mp) awardPlayer = null
            runCatching { mp.release() }
        }
    }

    /** Pre-prepares the award cue (idle, async) so the first [SfxKind.AWARD] starts without the prepare delay. One-shot; no-op if one is pending / playing. Main thread. */
    fun prewarmAward() {
        if (preparedAward != null || awardPlayer != null) return
        val mp = newAwardPlayer() ?: return
        mp.setOnPreparedListener { m ->
            if (preparedAward === m) preparedReady = true else runCatching { m.release() }
        }
        preparedAward = mp
        preparedReady = false
        if (runCatching { mp.prepareAsync() }.isFailure) {
            if (preparedAward === mp) preparedAward = null
            runCatching { mp.release() }
        }
    }

    /** Configured (not yet prepared) award player with completion / error cleanup for both the playing and the pre-prepared slot; null on failure. */
    private fun newAwardPlayer(): MediaPlayer? {
        val mp = MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            appContext.resources.openRawResourceFd(R.raw.sfx_award).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setOnCompletionListener {
                runCatching { it.release() }
                if (awardPlayer === it) awardPlayer = null
            }
            mp.setOnErrorListener { m, _, _ ->
                runCatching { m.release() }
                if (awardPlayer === m) awardPlayer = null
                if (preparedAward === m) {
                    preparedAward = null
                    preparedReady = false
                }
                true
            }
        }.isSuccess
        if (!ok) {
            runCatching { mp.release() }
            return null
        }
        return mp
    }

    private fun stopAward() {
        awardPlayer?.let {
            runCatching { it.setOnPreparedListener(null) }
            runCatching { it.release() }
        }
        awardPlayer = null
    }

    private companion object {
        const val CHIME_VOLUME = 0.55f
        const val CHIME_RATE = 1.35f
        const val MIN_MULT = 1.0f
        const val MAX_MULT = 1.35f
    }

    fun release() {
        stopAward()
        preparedAward?.let { runCatching { it.release() } }
        preparedAward = null
        preparedReady = false
        pool?.release()
        soundIds.clear()
        catIds.clear()
        synchronized(loaded) { loaded.clear() }
    }
}
