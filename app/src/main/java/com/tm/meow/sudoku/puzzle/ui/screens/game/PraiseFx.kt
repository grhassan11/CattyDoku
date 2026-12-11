package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.LocalAudioController
import com.tm.meow.sudoku.puzzle.ui.components.OutlinedShadowText
import com.tm.meow.sudoku.puzzle.ui.components.playCue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@StringRes
internal fun PraiseKind.stringRes(): Int = when (this) {
    PraiseKind.NICE -> R.string.praise_nice
    PraiseKind.PURRFECT -> R.string.praise_purrfect
    PraiseKind.MEOWVELOUS -> R.string.praise_meowvelous
    PraiseKind.CLAWSOME -> R.string.praise_clawsome
    PraiseKind.CLEAR -> R.string.praise_clear
    PraiseKind.PERFECT -> R.string.praise_perfect
    PraiseKind.EXCELLENT -> R.string.praise_excellent
    PraiseKind.FABULOUS -> R.string.praise_fabulous
    PraiseKind.SWIFT -> R.string.praise_swift
    PraiseKind.AWESOME -> R.string.praise_awesome
    PraiseKind.UNSTOPPABLE -> R.string.praise_unstoppable
    PraiseKind.WELL_DONE -> R.string.praise_well_done
    PraiseKind.WOW -> R.string.praise_wow
}

/** One linear 0..1 clock for the praise word. Same token-gated pattern as [PlacementFx] / [WrongMoveFx]. */
@Stable
internal class PraiseFx {
    private val t = Animatable(0f)
    private var runToken by mutableIntStateOf(0)

    suspend fun run(token: Int) {
        t.snapTo(0f)
        runToken = token
        t.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
    }

    fun time(token: Int): Float = if (runToken == token) t.value else 0f

    companion object {
        const val DURATION_MS = 900
    }
}

private val PraiseColor = Color(0xFFFFB300)
private const val VOICE_DELAY_MS = 280L

/**
 * Short praise word near the top of the board. [token] is the placement token the [praise] belongs to: each NEW token plays once
 * (900 ms: scale-in with overshoot, hold, fade out), a token already present at first composition never plays (rotation /
 * re-entry). Skipped when system animations are off. The envelope is read in graphicsLayer, so playing never recomposes the screen.
 */
@Composable
internal fun PraiseOverlay(praise: PraiseUi?, voiceOn: Boolean, modifier: Modifier = Modifier) {
    val animationsOn = rememberAnimationsEnabled(null)
    val audio = LocalAudioController.current
    val token = praise?.token ?: 0
    val fx = remember { PraiseFx() }
    var doneToken by remember { mutableIntStateOf(token) }
    var shown by remember { mutableStateOf<PraiseKind?>(null) }
    LaunchedEffect(token) {
        if (praise == null || token == doneToken) return@LaunchedEffect
        coroutineScope {
            // Voice clip (when the word has one) trails the placement chime / meow a little so they never stack. Sound + Voice settings.
            val voice = PraisePicker.voiceSfx(praise.kind)
            if (voiceOn && voice != null) {
                launch {
                    delay(VOICE_DELAY_MS)
                    audio.playCue(voice)
                }
            }
            if (animationsOn) {
                shown = praise.kind
                fx.run(token)
            }
        }
        doneToken = token
    }
    val kind = shown ?: return
    Box(modifier) {
        OutlinedShadowText(
            text = stringResource(kind.stringRes()),
            color = PraiseColor,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            outlineWidth = 3.dp,
            modifier = Modifier.graphicsLayer {
                val p = fx.time(token)
                if (p <= 0f || p >= 1f) {
                    alpha = 0f
                } else {
                    alpha = when {
                        p < 0.15f -> p / 0.15f
                        p < 0.65f -> 1f
                        else -> 1f - (p - 0.65f) / 0.35f
                    }
                    // Scale-in 0.6 -> 1.12 -> 1.0 over the first 30 %, then a slow drift up.
                    val s = when {
                        p < 0.2f -> 0.6f + 0.52f * (p / 0.2f)
                        p < 0.3f -> 1.12f - 0.12f * ((p - 0.2f) / 0.1f)
                        else -> 1f
                    }
                    scaleX = s
                    scaleY = s
                    translationY = -p * 14.dp.toPx()
                }
            },
        )
    }
}
