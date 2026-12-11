package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger

/** App-wide analytics sink for the shared UI helpers (provided once in MainActivity). Noop in previews / tests. */
val LocalAnalyticsLogger = staticCompositionLocalOf<AnalyticsLogger> { NoopAnalyticsLogger }

/**
 * Stable snake_case name of the screen / dialog / sheet the composition is in. Route screens: set by AppNavHost (same names as
 * `screen_view`). Overlays: set by [UiScreenScope] / ChunkyDialog. Becomes the `screen` param of `btn_click`.
 */
val LocalUiScreen = staticCompositionLocalOf { "" }

/** Stable names of dialogs / sheets / overlays for `screen_view` (route screens live in ScreenNames.kt). Never rename, only add. */
object OverlayNames {
    const val EXIT_SHEET = "sheet_exit"
    const val LEVEL_SHEET = "sheet_level"
    const val PROFILE_SHEET = "sheet_profile"
    const val EDIT_NAME_DIALOG = "dialog_edit_name"
    const val LANGUAGE_DIALOG = "dialog_language"
    const val RATE_DIALOG = "dialog_rate_us"
    const val STREAK_REWARD_DIALOG = "dialog_streak_reward"
    const val GAME_SETTINGS_DIALOG = "dialog_game_settings"
    const val BOOSTER_AD_DIALOG = "dialog_booster_ad"
    const val GAME_WIN_DIALOG = "dialog_game_win"
    const val GAME_LOSE_DIALOG = "dialog_game_lose"
    const val HINT_OVERLAY = "overlay_hint"
    const val REWARDED_LOADING = "dialog_rewarded_loading"
    const val SUDOKU_CONFIRM_NEW_GAME = "dialog_sudoku_new_game"
    const val SUDOKU_RESTART_DIALOG = "dialog_sudoku_restart"
    const val SUDOKU_WIN_DIALOG = "dialog_sudoku_win"
    const val SUDOKU_GAME_OVER_DIALOG = "dialog_sudoku_game_over"
    const val SUDOKU_TUTORIAL_INTRO = "dialog_sudoku_tut_intro"
    const val SUDOKU_TUTORIAL_COMPLETE = "dialog_sudoku_tut_done"
    const val NAV_BAR = "nav_bar"
}

/** Logs `screen_view` with [name] once each time this call enters the composition (dialogs, sheets, overlays). */
@Composable
fun TrackOverlay(name: String) {
    val analytics = LocalAnalyticsLogger.current
    LaunchedEffect(name) { analytics.log(AnalyticsEvent.ScreenView(name)) }
}

/** [TrackOverlay] + makes [name] the `screen` of every `btn_click` logged inside [content]. */
@Composable
fun UiScreenScope(name: String, content: @Composable () -> Unit) {
    TrackOverlay(name)
    CompositionLocalProvider(LocalUiScreen provides name, content = content)
}
