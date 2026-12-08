package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/** Layer above the screens AND the persistent bottom chrome. Rendered last by AppNavHost via [Layers]. */
@Stable
class OverlayHost {
    private val layers = mutableStateListOf<State<@Composable () -> Unit>>()

    internal fun add(layer: State<@Composable () -> Unit>) {
        layers.add(layer)
    }

    internal fun remove(layer: State<@Composable () -> Unit>) {
        layers.remove(layer)
    }

    @Composable
    fun Layers() {
        for (layer in layers) layer.value()
    }
}

/** Null (previews, tests) = no host: [AboveChrome] draws in place. */
val LocalOverlayHost = staticCompositionLocalOf<OverlayHost?> { null }

/**
 * Draws [content] in the [OverlayHost] instead of inside the calling screen, so a dialog scrim also covers the bottom nav
 * bar and ad, which are composed after the screens. State and BackHandler of the caller stay with the caller.
 */
@Composable
fun AboveChrome(content: @Composable () -> Unit) {
    val host = LocalOverlayHost.current
    if (host == null) {
        content()
        return
    }
    val latest = rememberUpdatedState(content)
    DisposableEffect(host) {
        host.add(latest)
        onDispose { host.remove(latest) }
    }
}
