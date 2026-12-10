package com.tm.meow.sudoku.puzzle.ui.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ads.BannerSizing
import com.tm.meow.sudoku.puzzle.ads.GmaBannerAdHandle
import com.tm.meow.sudoku.puzzle.ads.GmaNativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize

/** Home-style native content height (res/layout/admob_native_hundred.xml). */
internal val SMALL_NATIVE_AD_HEIGHT: Dp = 112.dp

/**
 * Content height of a slot of [size]. [bannerHeight] = the adaptive banner height ([rememberBannerHeight]); it is known BEFORE
 * the banner loads, so every layer of the slot (skeleton, ad, blank) has the same fixed height and nothing resizes on arrival / failure.
 */
internal fun NativeAdSize.contentHeight(bannerHeight: Dp): Dp = when (this) {
    NativeAdSize.SMALL -> SMALL_NATIVE_AD_HEIGHT
    NativeAdSize.XSMALL -> GAME_NATIVE_AD_HEIGHT
    NativeAdSize.BANNER -> bannerHeight
}

/** Adaptive banner height for this device width (same [BannerSizing] the loader uses). */
@Composable
internal fun rememberBannerHeight(): Dp {
    val context = LocalContext.current
    return remember(context) { BannerSizing.heightDp(context).dp }
}

/** Skeleton / blank / loaded layer of a slot: which layer shows for [ad] at [size]. Mismatching ad kinds never render (skeleton instead). */
internal fun adMatchesSize(ad: NativeAdHandle?, size: NativeAdSize): Boolean = when (ad) {
    is GmaBannerAdHandle -> size == NativeAdSize.BANNER
    is GmaNativeAdHandle -> size != NativeAdSize.BANNER
    else -> false
}

/** Loaded ad of the right kind for [size]: banner view or the 112dp / 88dp native layout. Fills the slot's fixed content height. */
@Composable
internal fun LoadedAdContent(ad: NativeAdHandle, size: NativeAdSize, bannerHeight: Dp) {
    when {
        ad is GmaBannerAdHandle && size == NativeAdSize.BANNER -> AdBannerView(ad, bannerHeight)
        ad is GmaNativeAdHandle && size == NativeAdSize.SMALL -> key(ad) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(SMALL_NATIVE_AD_HEIGHT),
                factory = { context ->
                    LayoutInflater.from(context).inflate(R.layout.admob_native_hundred, null, false) as NativeAdView
                },
                update = { view -> bind(view, ad.ad) },
            )
        }
        ad is GmaNativeAdHandle && size == NativeAdSize.XSMALL -> key(ad) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(GAME_NATIVE_AD_HEIGHT),
                factory = { context ->
                    LayoutInflater.from(context).inflate(R.layout.admob_native_banner, null, false) as NativeAdView
                },
                update = { view -> bind(view, ad.ad) },
            )
        }
        else -> Box(Modifier.fillMaxWidth().height(size.contentHeight(bannerHeight)))
    }
}

/**
 * Hosts the loaded banner's view (Compose has no banner composable). The ad is owned by its ViewModel and may be re-hosted after a
 * dialog / recomposition, so the view is detached from any previous parent first. Fixed [height] = reserved height.
 */
@Composable
private fun AdBannerView(handle: GmaBannerAdHandle, height: Dp) {
    val activity = LocalContext.current.findActivity() ?: return
    key(handle) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(height),
            factory = { context ->
                FrameLayout(context).apply {
                    val view = handle.ad.getView(activity)
                    (view.parent as? ViewGroup)?.removeView(view)
                    addView(
                        view,
                        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER),
                    )
                }
            },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Decorative loading placeholder for a slot of [size] (fills a parent that already has the fixed content height): top stroke +
 * shimmer blocks mimicking the layout of that size. No "Ad" badge, no text, not clickable (the caller clears semantics).
 */
@Composable
internal fun AdSkeletonContent(adSize: NativeAdSize) {
    val progress = rememberShimmerProgress("adSkeletonShimmer")
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colorResource(R.color.native_ad_top_stroke)))
        when (adSize) {
            NativeAdSize.SMALL -> Box(Modifier.fillMaxSize().padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 4.dp)) {
                ShimmerBlock(progress, Modifier.size(50.dp), 8.dp)
                ShimmerBlock(progress, Modifier.padding(start = 66.dp, top = 6.dp).fillMaxWidth(0.55f).height(16.dp), 8.dp)
                ShimmerBlock(progress, Modifier.padding(start = 66.dp, top = 35.dp).fillMaxWidth(0.8f).height(10.dp), 5.dp)
                ShimmerBlock(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp), 22.dp)
            }
            NativeAdSize.XSMALL -> Row(
                Modifier.fillMaxSize().padding(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShimmerBlock(progress, Modifier.size(50.dp), 10.dp)
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Row(Modifier.fillMaxWidth().height(24.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShimmerBlock(progress, Modifier.size(width = 22.dp, height = 20.dp), 4.dp)
                        ShimmerBlock(progress, Modifier.padding(start = 6.dp).weight(1f).height(14.dp), 7.dp)
                    }
                    ShimmerBlock(progress, Modifier.padding(top = 4.dp).fillMaxWidth().height(40.dp), 20.dp)
                }
            }
            NativeAdSize.BANNER -> Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
                ShimmerBlock(progress, Modifier.fillMaxSize(), 8.dp)
            }
        }
    }
}
