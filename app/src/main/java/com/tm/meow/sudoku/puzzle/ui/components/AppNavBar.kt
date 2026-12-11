package com.tm.meow.sudoku.puzzle.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.tm.meow.sudoku.puzzle.ui.preload.cachedPainterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.engine.DailyRules
import com.tm.meow.sudoku.puzzle.ui.screens.home.DailyUi
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import kotlinx.coroutines.launch

/** Tab shown as selected in [AppNavBar]. The Streak tab opens a screen without bar, so it is never selected. */
enum class NavTab { STORE, STREAK, HOME, SUDOKU, SETTINGS }

/** What each bar / daily-card tap does. [onStreak] opens the streak screen. */
@Immutable
class NavBarActions(
    val onStore: () -> Unit,
    val onStreak: () -> Unit,
    val onHome: () -> Unit,
    val onSudoku: () -> Unit,
    val onSettings: () -> Unit,
)

/**
 * Bottom nav bar: Store, Streak (yarn ball + day count), Home, Sudoku, Settings. Full-colour bitmap art, no tint, icons only (the
 * text label is the TalkBack description). [selected] gets the coral dot + slight scale; tapping it is a no-op. The Home icon is
 * larger and protrudes [HomeOverhang] above the card (the card is a separate background layer so nothing clips the overhang;
 * the overhang height is reserved at the top of this composable). The Streak tab shows a coral
 * dot when a streak reward is ready (the day count is in its TalkBack description); it is selected while the Streak screen is open (tapping it again is a no-op). Stateless: state + lambdas only.
 */
@Composable
fun AppNavBar(
    selected: NavTab,
    streak: NavStreakUi,
    onStore: () -> Unit,
    onStreak: () -> Unit,
    onHome: () -> Unit,
    onSudoku: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val streakDescription = if (streak.rewardPending) {
        stringResource(R.string.home_streak_open_reward_description, streak.count)
    } else {
        stringResource(R.string.home_streak_open_description, streak.count)
    }
    val noop = {}
    val isStore = selected == NavTab.STORE
    val isStreak = selected == NavTab.STREAK
    val isHome = selected == NavTab.HOME
    val isSudoku = selected == NavTab.SUDOKU
    val isSettings = selected == NavTab.SETTINGS
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = HomeOverhang, bottom = 6.dp),
    ) {
        // Card layer: shadow() clips to the shape, so it lives on its own sibling and the Row (with the raised Home icon) is never clipped.
        Box(
            Modifier
                .matchParentSize()
                .shadow(3.dp, shape)
                .background(GameColors.Card.copy(alpha = 0.92f), shape),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            // Slots are touch-sized (48dp sides, 70dp Home); the arrangement spaces the VISIBLE icons evenly (see [VisibleGapArrangement]).
            horizontalArrangement = NavIconArrangement,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(R.drawable.nav_store, stringResource(R.string.home_shop), isStore, 1f, false, if (isStore) noop else onStore, Modifier.width(SideSlot), analyticsId = "nav_store")
            NavItem(
                R.drawable.nav_streak, streakDescription, isStreak, 1f, false, if (isStreak) noop else onStreak, Modifier.width(SideSlot),
                badgeDot = streak.rewardPending, analyticsId = "nav_streak",
            )
            NavItem(R.drawable.nav_home, stringResource(R.string.home_nav_home), isHome, 1f, false, if (isHome) noop else onHome, Modifier.width(HomeIconSize), raised = true)
            NavItem(R.drawable.nav_sudoku, stringResource(R.string.home_tab_sudoku), isSudoku, 1f, false, if (isSudoku) noop else onSudoku, Modifier.width(SideSlot))
            NavItem(R.drawable.nav_settings, stringResource(R.string.home_settings), isSettings, 1f, false, if (isSettings) noop else onSettings, Modifier.width(SideSlot), iconSize = SettingsIconSize, analyticsId = "nav_settings")
        }
    }
}

/** Headroom reserved above the card for the raised Home icon (icon top sits ~[HomeOverhang] above the card edge). */
private val HomeOverhang = 18.dp
private val IconSize = 46.dp
/** Store / Streak / Sudoku icons: 10% smaller than the old 46dp (46 * 0.9 = 41.4). Slot height stays [IconSize]. */
private val SideIconSize = 41.4.dp
/** Settings icon: 10% smaller than the old 39dp (39 * 0.9 = 35.1). */
private val SettingsIconSize = 35.1.dp
/** Visible icon widths in bar order (Store, Streak, Home, Sudoku, Settings); must match the item order in [AppNavBar]. */
// lazy: top-level Dp vals below are initialised in file order, so building this eagerly could read HomeIconSize before it is set.
private val NavIconArrangement by lazy { VisibleGapArrangement(listOf(SideIconSize, SideIconSize, HomeIconSize, SideIconSize, SettingsIconSize)) }

/**
 * Row arrangement that makes the gaps between the VISIBLE icons equal, including the gap from the first / last icon to the card
 * edge: gap = (total - sum(icon widths)) / (n + 1). Each slot (>= the icon width, for touch targets) is placed so its icon, centred
 * in the slot, lands at the computed spot. [iconWidths] must have one entry per child. Gap is clamped at 0 on very narrow widths
 * (icons then pack tight and the outer slots may overflow the card slightly). Mirrors for RTL.
 */
private class VisibleGapArrangement(private val iconWidths: List<Dp>) : Arrangement.Horizontal {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        val n = sizes.size
        val icons = IntArray(n) { i -> iconWidths.getOrNull(i)?.roundToPx()?.coerceAtMost(sizes[i]) ?: sizes[i] }
        val gap = maxOf(0, (totalSize - icons.sum()) / (n + 1))
        var x = gap // left edge of the next visible icon, LTR
        for (i in 0 until n) {
            val slotLeft = x - (sizes[i] - icons[i]) / 2
            outPositions[i] = if (layoutDirection == LayoutDirection.Ltr) slotLeft else totalSize - slotLeft - sizes[i]
            x += icons[i] + gap
        }
    }
}

/** Width of a side tab's slot: >= 48dp touch target, icon centred inside. */
private val SideSlot = 48.dp
private val HomeIconSize = 70.dp

private val GreyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun NavItem(
    @DrawableRes icon: Int,
    description: String,
    selected: Boolean,
    iconAlpha: Float,
    grey: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    raised: Boolean = false,
    iconSize: Dp = SideIconSize,
    badgeDot: Boolean = false,
    analyticsId: String? = null,
) {
    val tapClick = rememberTapClick(onClick, analyticsId, OverlayNames.NAV_BAR)
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source)
    val selScale = if (selected) 1.08f else 1f
    Column(
        modifier
            .defaultMinSize(minHeight = 56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            }
            .clickable(interactionSource = source, indication = ripple(bounded = false), role = Role.Tab, onClick = tapClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Layout slot is always IconSize; the raised Home icon is larger, centred in the slot and lifted so it overhangs the card.
        // Slot height is always IconSize so icons of different sizes share one vertical centre line.
        Box(Modifier.fillMaxWidth().height(IconSize), contentAlignment = Alignment.Center) {
            val size = if (raised) HomeIconSize else iconSize
            Image(
                cachedPainterResource(icon),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alpha = iconAlpha,
                colorFilter = if (grey) GreyFilter else null,
                modifier = Modifier
                    .requiredSize(size)
                    .offset(y = if (raised) (-8).dp else 0.dp)
                    .graphicsLayer { scaleX = press * selScale; scaleY = press * selScale },
            )
            if (badgeDot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-1).dp)
                        .size(14.dp)
                        .background(GameColors.Coral, CircleShape)
                        .border(2.dp, GameColors.Card, CircleShape)
                        .clearAndSetSemantics { },
                )
            }
        }
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(width = 14.dp, height = 4.dp)
                .background(if (selected) GameColors.Coral else Color.Transparent, CircleShape),
        )
    }
}

/**
 * Daily tap handler shared by every bar host (Home + the other screens): Available -> [onPlayDaily]; Locked / Done -> the
 * lock / done snackbar on [snackbarHostState].
 */
@Composable
fun rememberDailyTap(daily: DailyUi, snackbarHostState: SnackbarHostState, onPlayDaily: () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val requiredLevel = (daily as? DailyUi.Locked)?.requiredLevel ?: DailyRules.UNLOCK_LEVEL
    val lockedText = stringResource(R.string.home_daily_locked_snackbar, requiredLevel)
    val doneText = stringResource(R.string.home_daily_done_snackbar)
    return {
        when (daily) {
            DailyUi.Available -> onPlayDaily()
            is DailyUi.Locked, DailyUi.Done -> scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(if (daily == DailyUi.Done) doneText else lockedText)
            }
        }
    }
}

