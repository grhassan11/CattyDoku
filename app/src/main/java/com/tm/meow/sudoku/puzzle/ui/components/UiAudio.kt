package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.tm.meow.sudoku.puzzle.audio.AudioController
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.ui.screens.game.SfxKind

/** App-wide audio facade, provided once in MainActivity. Null in previews / tests = silent. */
val LocalAudioController = staticCompositionLocalOf<AudioController?> { null }

/**
 * Wraps [onClick] so the shared UI tap cue plays first (Sound setting + ad gating handled by the controller).
 * [analyticsId] != null also logs `btn_click` (screen = [analyticsScreen] or the ambient [LocalUiScreen]). Pass null for taps that
 * already log their own event or are per-move game taps.
 */
@Composable
fun rememberTapClick(onClick: () -> Unit, analyticsId: String? = null, analyticsScreen: String? = null): () -> Unit {
    val audio = LocalAudioController.current
    val analytics = LocalAnalyticsLogger.current
    val screen = analyticsScreen ?: LocalUiScreen.current
    return remember(audio, onClick, analytics, analyticsId, screen) {
        {
            audio?.playUiTap()
            if (analyticsId != null) analytics.log(AnalyticsEvent.BtnClick(screen, analyticsId))
            onClick()
        }
    }
}

/** Logs `btn_click` for a clickable that has no audio cue (close X, scrim dismiss, ...). Null [analyticsId] = no-op wrapper. */
@Composable
fun rememberLoggedClick(onClick: () -> Unit, analyticsId: String?, analyticsScreen: String? = null): () -> Unit {
    val analytics = LocalAnalyticsLogger.current
    val screen = analyticsScreen ?: LocalUiScreen.current
    return remember(onClick, analytics, analyticsId, screen) {
        {
            if (analyticsId != null) analytics.log(AnalyticsEvent.BtnClick(screen, analyticsId))
            onClick()
        }
    }
}

/** Plays an in-game cue through the app-wide controller (null-safe). */
fun AudioController?.playCue(kind: SfxKind) {
    this?.playSfx(kind)
}
