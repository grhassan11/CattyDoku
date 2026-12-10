package com.tm.meow.sudoku.puzzle.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.layout.onSizeChanged
import com.tm.meow.sudoku.puzzle.ui.components.NavStreakUi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.ui.ads.NativeAdSlot
import com.tm.meow.sudoku.puzzle.ui.components.AppNavBar
import com.tm.meow.sudoku.puzzle.ui.components.NavBarActions
import com.tm.meow.sudoku.puzzle.ui.components.NavTab
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import androidx.compose.foundation.background

/**
 * Persistent bottom chrome: [AppNavBar] + the one shared native ad slot. Lives OUTSIDE the NavHost (see AppNavHost), so a tab
 * switch only swaps the content above; this composable stays in the same composition position (not recreated, ad not
 * reloaded). Stateless: state + lambdas only. Owns the bottom system-bar inset: with an ad slot (skeleton / ad) the slot
 * runs behind the navigation bar, otherwise the bar clears it.
 */
@Composable
internal fun AppBottomChrome(
    selected: NavTab,
    streak: NavStreakUi,
    onNavBarHeight: (Int) -> Unit,
    adSlot: NativeAdSlotState,
    actions: NavBarActions,
    modifier: Modifier = Modifier,
    adSize: NativeAdSize = NativeAdSize.SMALL,
) {
    val barInsets = if (adSlot.reservesSlot) {
        WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
    } else {
        WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    }
    // Every chrome screen draws its own background under the bar (down to the ad's top edge), so the strip behind the bar is transparent.
    Column(modifier) {
        AppNavBar(
            selected = selected,
            streak = streak,
            onStore = actions.onStore,
            onStreak = actions.onStreak,
            onHome = actions.onHome,
            onSudoku = actions.onSudoku,
            onSettings = actions.onSettings,
            modifier = Modifier.onSizeChanged { onNavBarHeight(it.height) }.windowInsetsPadding(barInsets),
        )
        Box(Modifier.background(GameColors.ScreenBackground)) { NativeAdSlot(adSlot, adSize) }
    }
}
