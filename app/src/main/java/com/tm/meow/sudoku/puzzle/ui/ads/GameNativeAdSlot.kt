package com.tm.meow.sudoku.puzzle.ui.ads

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * Bottom ad row of both game screens (Levels + Sudoku). [size] (remote `*_game_native_ad_size`) picks the content: XSMALL (default) = the
 * compact two-row native (88dp: icon at start, Ad badge + headline over a full-width CTA pill), SMALL = the Home-style native (112dp),
 * BANNER = adaptive banner. FIXED height for the chosen size ([NativeAdSize.contentHeight]; the banner height is known before
 * its load), full width, so the board never resizes when the ad arrives, fails, or is hidden behind a dialog. The caller
 * applies the nav-bar inset and the clearance above the slot.
 *
 * [state] drives the content (owned by AdsViewModel, never destroyed here): Loading = shimmer skeleton, Loaded = the ad
 * (bound via [bind], shared with the Home bar), anything else = blank slot of the same height. An ad of the wrong kind for
 * [size] is never rendered (skeleton instead).
 * Policy: "Ad" badge always visible, AdChoices drawn by the SDK top-right (end padding keeps assets clear), icon / headline /
 * CTA registered with the NativeAdView, nothing overlaps an asset, CTA text is the advertiser's.
 */
/** Fixed height of the XSMALL slot (56dp icon + paddings; title row + 40dp CTA). Skeleton + blank states share it. */
val GAME_NATIVE_AD_HEIGHT: Dp = 88.dp

@Composable
fun GameNativeAdSlot(state: NativeAdSlotState, size: NativeAdSize = NativeAdSize.XSMALL, modifier: Modifier = Modifier) {
    val bannerHeight = rememberBannerHeight()
    // Loaded -> keyed on the handle (new ad = fresh view); Loading / Failed -> skeleton (also offline); Hidden -> blank, same
    // height (the caller passes Hidden only while a dialog covers the slot; the whole slot is dropped by nativeReserved = false).
    val phase: Any = when (state) {
        is NativeAdSlotState.Loaded -> if (adMatchesSize(state.ad, size)) state.ad else NativeAdSlotState.Loading
        NativeAdSlotState.Failed -> NativeAdSlotState.Loading
        else -> state
    }
    Crossfade(
        targetState = phase,
        modifier = modifier
            .fillMaxWidth()
            .height(size.contentHeight(bannerHeight))
            .background(GameColors.ScreenBackground),
        animationSpec = tween(durationMillis = 200),
        label = "gameNativeAdSlot",
    ) { p ->
        when {
            p is NativeAdHandle -> LoadedAdContent(p, size, bannerHeight)
            p is NativeAdSlotState.Loading -> GameNativeAdSkeleton(size)
            else -> Box(Modifier.fillMaxSize())
        }
    }
}

/** Loading placeholder: same container + background as the loaded row. Decorative only (no "Ad" badge, no text, not clickable, hidden from accessibility). */
@Composable
private fun GameNativeAdSkeleton(size: NativeAdSize) {
    Box(
        Modifier
            .fillMaxSize()
            .background(colorResource(R.color.native_ad_background))
            .clearAndSetSemantics { },
    ) { AdSkeletonContent(size) }
}
