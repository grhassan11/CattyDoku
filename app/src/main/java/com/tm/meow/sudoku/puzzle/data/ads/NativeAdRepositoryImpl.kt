package com.tm.meow.sudoku.puzzle.data.ads

import android.content.Context
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdChoicesPlacement
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.tm.meow.sudoku.puzzle.ads.BannerSizing
import com.tm.meow.sudoku.puzzle.ads.GmaBannerAdHandle
import dagger.hilt.android.qualifiers.ApplicationContext
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.common.VideoOptions
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoaderCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest
import com.tm.meow.sudoku.puzzle.BuildConfig
import com.tm.meow.sudoku.puzzle.ads.GmaNativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFormat
import com.tm.meow.sudoku.puzzle.domain.analytics.AdFunnelTracker
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * GMA Next-Gen native loader (com.google.android.libraries.ads.mobile.sdk.nativead). One ad per [load]; the caller owns
 * and destroys it. Needs [AdsSdkStatus.isInitialized] (UMP allowed ads). A placeholder unit ID = ads off; all build types currently use Google TEST ids.
 */
@Singleton
class NativeAdRepositoryImpl @Inject constructor(
    private val status: AdsSdkStatus,
    private val tracker: AdSessionTracker,
    private val consent: ConsentRepository,
    @ApplicationContext private val context: Context,
    private val crash: CrashReporter = NoopCrashReporter,
    analytics: AnalyticsLogger = NoopAnalyticsLogger,
) : NativeAdRepository {

    private val funnel = AdFunnelTracker(analytics, crash)

    override val isConfigured: Boolean
        get() = status.isInitialized.value && !BuildConfig.ADMOB_NATIVE_ID.contains(PLACEHOLDER_MARK)

    override val configuredChanges: Flow<Boolean> = status.isInitialized.map { isConfigured }

    override suspend fun load(): NativeAdHandle? = load(AdPlacement.LEVELS_HOME)

    override suspend fun load(placement: AdPlacement): NativeAdHandle? {
        if (!isConfigured || !consent.state.value.canRequestAds) return null
        return try {
            withContext(Dispatchers.Main.immediate) { request(unitIdFor(placement)) } // no app-side timeout: the SDK callback ends it
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            crash.recordNonFatal(t, "native.load")
            null
        }
    }

    /**
     * Anchored adaptive banner (banner unit, [BannerSizing] width / height) for a placement whose RC size is "banner". Same gates as
     * [load] plus a placeholder check on the banner unit. Main thread; no app-side timeout (the SDK callback ends it).
     */
    override suspend fun loadBanner(placement: AdPlacement): NativeAdHandle? {
        if (!isConfigured || BuildConfig.ADMOB_BANNER_ID.contains(PLACEHOLDER_MARK) || !consent.state.value.canRequestAds) return null
        return try {
            withContext(Dispatchers.Main.immediate) { requestBanner() }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            crash.recordNonFatal(t, "banner.load")
            null
        }
    }

    private suspend fun requestBanner(): NativeAdHandle? = suspendCancellableCoroutine { cont ->
        val startMs = tracker.now()
        funnel.requested(AdFormat.BANNER)
        val size = BannerSizing.adSize(context)
        BannerAd.load(
            BannerAdRequest.Builder(BuildConfig.ADMOB_BANNER_ID, size).build(),
            object : AdLoadCallback<BannerAd> {
                override fun onAdLoaded(ad: BannerAd) {
                    ad.adEventCallback = object : BannerAdEventCallback {
                        // Click-out: the matching foreground must not trigger an app-open ad.
                        override fun onAdClicked() {
                            tracker.markAdClicked()
                            funnel.clicked(AdFormat.BANNER)
                        }

                        override fun onAdImpression() = funnel.shown(AdFormat.BANNER)
                    }
                    funnel.loaded(AdFormat.BANNER, tracker.now() - startMs)
                    val handle = GmaBannerAdHandle(ad, size.height.coerceAtLeast(1))
                    if (cont.isActive) cont.resume(handle) else handle.destroy() // cancelled meanwhile
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    funnel.failed(AdFormat.BANNER, adError.code.toString(), tracker.now() - startMs)
                    if (cont.isActive) cont.resume(null)
                }
            },
        )
    }

    private suspend fun request(unitId: String): NativeAdHandle? = suspendCancellableCoroutine { cont ->
        val startMs = tracker.now()
        funnel.requested(AdFormat.NATIVE)
        val request = NativeAdRequest.Builder(unitId, listOf(NativeAd.NativeAdType.NATIVE))
            .setVideoOptions(VideoOptions.Builder().setStartMuted(true).build())
            // Top-right: admob_native_hundred.xml keeps that corner clear (headline row ends 20dp from the edge; "Ad" badge sits left of the headline; icon is top-left).
            .setAdChoicesPlacement(AdChoicesPlacement.TOP_RIGHT)
            .build()
        NativeAdLoader.load(
            request,
            object : NativeAdLoaderCallback {
                override fun onNativeAdLoaded(nativeAd: NativeAd) {
                    nativeAd.adEventCallback = object : NativeAdEventCallback {
                        // Click-out (browser / store): the matching foreground must not trigger an app-open ad.
                        override fun onAdClicked() {
                            tracker.markAdClicked()
                            funnel.clicked(AdFormat.NATIVE)
                        }

                        override fun onAdImpression() = funnel.shown(AdFormat.NATIVE)
                    }
                    funnel.loaded(AdFormat.NATIVE, tracker.now() - startMs)
                    val handle = GmaNativeAdHandle(nativeAd)
                    if (cont.isActive) cont.resume(handle) else handle.destroy() // cancelled meanwhile
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    funnel.failed(AdFormat.NATIVE, adError.code.toString(), tracker.now() - startMs)
                    if (cont.isActive) cont.resume(null)
                }
            },
        )
    }

    private fun unitIdFor(placement: AdPlacement): String = when (placement) {
        AdPlacement.LEVELS_HOME -> BuildConfig.ADMOB_NATIVE_ID
        AdPlacement.LEVELS_GAME -> BuildConfig.ADMOB_NATIVE_LEVELS_GAME_ID
        AdPlacement.SUDOKU_GAME -> BuildConfig.ADMOB_NATIVE_SUDOKU_GAME_ID
        AdPlacement.LEVELS_COMPLETE -> BuildConfig.ADMOB_NATIVE_LEVELS_COMPLETE_ID
        AdPlacement.SUDOKU_COMPLETE -> BuildConfig.ADMOB_NATIVE_SUDOKU_COMPLETE_ID
    }

    private companion object {
        /** Release placeholder IDs contain this (see app/build.gradle.kts). */
        const val PLACEHOLDER_MARK = "0000000000000000"
    }
}
