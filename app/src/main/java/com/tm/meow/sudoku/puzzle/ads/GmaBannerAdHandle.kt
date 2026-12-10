package com.tm.meow.sudoku.puzzle.ads

import android.content.Context
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle

/**
 * Loaded GMA Next-Gen anchored adaptive banner, carried through the same opaque [NativeAdHandle] the native slots use (a
 * slot whose RC size is "banner" loads this instead of a native ad). Neutral `ads` package like [GmaNativeAdHandle].
 * The ui adapter hosts [ad]'s view; [heightDp] is the adaptive height it was requested with.
 */
class GmaBannerAdHandle(val ad: BannerAd, val heightDp: Int) : NativeAdHandle {
    @Volatile private var destroyed = false

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        try {
            ad.destroy()
        } catch (t: Throwable) {
            // already gone
        }
    }
}

/**
 * ONE place that decides the adaptive banner size, used by BOTH the loader (data) and the slot layout (ui), so the height a
 * slot reserves before the load is exactly the height of the ad that arrives (board never resizes on arrival / failure).
 * Width = full display width in dp (app is portrait, edge-to-edge slots); anchored adaptive, current orientation.
 */
object BannerSizing {
    private const val MIN_WIDTH_DP = 320
    private const val FALLBACK_HEIGHT_DP = 50

    fun adSize(context: Context): AdSize {
        val dm = context.applicationContext.resources.displayMetrics
        val widthDp = (dm.widthPixels / dm.density).toInt().coerceAtLeast(MIN_WIDTH_DP)
        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context.applicationContext, widthDp)
    }

    /** Reserved height in dp for a banner slot (>= 1). Falls back to the standard 50dp if the SDK size call throws. */
    fun heightDp(context: Context): Int = try {
        adSize(context).height.coerceAtLeast(1)
    } catch (t: Throwable) {
        FALLBACK_HEIGHT_DP
    }
}
