package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.ads.AdFormat
import com.tm.meow.sudoku.puzzle.domain.ads.AdFreePolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicySource
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.GameNativeAdCache
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.repository.AppFlagsRepository
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.NoAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * Screens that host a native ad; each has its own remote switch.
 * [LEVELS_GAME] / [SUDOKU_GAME] = the compact native slot on the game screens. Each has its own
 * switch (remote keys `levels_game_native_ad_show` / `sudoku_game_native_ad_show` -> AdPolicyConfig.levelsGameNativeShow /
 * sudokuGameNativeShow). Neither has a level gate ([LEVELS_GAME] shows from Level 1).
 */
enum class AdPlacement { LEVELS_HOME, LEVELS_GAME, SUDOKU_GAME, LEVELS_COMPLETE, SUDOKU_COMPLETE }

/** Load the native ad for an [AdPlacement] if policy + consent allow. Null = show nothing. Never throws. */
class LoadNativeAd(
    private val consent: ConsentRepository,
    private val repository: NativeAdRepository,
    private val config: AdPolicySource,
    private val adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
) {
    /**
     * Slot gate: true = the slot (skeleton or ad) is shown. False ONLY for the remote kill switch or a Remove Ads purchase.
     * Offline / no consent / SDK not ready do NOT hide the slot (skeleton stays); they only block the request ([isAllowed]).
     */
    fun isSlotEnabled(placement: AdPlacement): Boolean {
        val cfg = config.current()
        val unitOn = when (placement) {
            AdPlacement.LEVELS_HOME -> cfg.levelsHomeNativeShow
            AdPlacement.LEVELS_GAME -> cfg.levelsGameNativeShow
            AdPlacement.SUDOKU_GAME -> cfg.sudokuGameNativeShow
            AdPlacement.LEVELS_COMPLETE -> cfg.levelsCompleteNativeShow
            AdPlacement.SUDOKU_COMPLETE -> cfg.sudokuCompleteNativeShow
        }
        if (!unitOn) return false
        val format = when (placement) {
            AdPlacement.LEVELS_HOME -> AdFormat.NATIVE_HOME
            AdPlacement.LEVELS_GAME, AdPlacement.SUDOKU_GAME,
            AdPlacement.LEVELS_COMPLETE, AdPlacement.SUDOKU_COMPLETE -> AdFormat.NATIVE_GAME
        }
        return !AdFreePolicy.isSuppressedByPurchase(format, adsRemoved.adsRemoved.value)
    }

    /** Request gate: false = never request (slot disabled, Remove Ads, offline, no consent, SDK off / placeholder ID). The slot may still show its skeleton. */
    fun isAllowed(placement: AdPlacement): Boolean {
        if (!isSlotEnabled(placement)) return false
        if (!connectivity.isOnline.value) return false
        if (!consent.state.value.canRequestAds) return false
        return repository.isConfigured
    }

    /** [isAllowed] re-evaluated when consent, Remove Ads, SDK init or connectivity change (so a late SDK init still gets an ad). */
    fun allowedChanges(placement: AdPlacement): Flow<Boolean> =
        combine(consent.state, adsRemoved.adsRemoved, repository.configuredChanges, connectivity.isOnline) { _, _, _, _ -> isAllowed(placement) }
            .distinctUntilChanged()

    /** RC slot size of [placement] right now (small / xsmall / banner). Read once per decision. */
    fun sizeFor(placement: AdPlacement): NativeAdSize = config.current().nativeSizeFor(placement)

    /**
     * [playerLevel] is ignored (native ads have no level gate; kept for call-site compatibility).
     * [size] = the slot size the caller is rendering: BANNER loads the banner unit, SMALL / XSMALL load the placement's native unit.
     */
    suspend operator fun invoke(
        placement: AdPlacement,
        playerLevel: Int = Int.MAX_VALUE,
        size: NativeAdSize = sizeFor(placement),
    ): NativeAdHandle? {
        if (!isAllowedAt(placement, playerLevel)) return null
        return try {
            if (size == NativeAdSize.BANNER) repository.loadBanner(placement) else repository.load(placement)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Same rule [invoke] applies. No level gate for any placement: the Levels game native shows from Level 1
     * ([playerLevel] is kept for call-site compatibility only and is ignored).
     */
    @Suppress("UNUSED_PARAMETER")
    fun isAllowedAt(placement: AdPlacement, playerLevel: Int = Int.MAX_VALUE): Boolean = isAllowed(placement)
}

/**
 * Preload the native ad for any [AdPlacement] (Home placements from Splash, game placements from Home) into
 * [GameNativeAdCache]. Same gates as [LoadNativeAd] run BEFORE any request (consent, Remove Ads, remote switch, offline,
 * SDK; no level gate); gated = nothing requested. Idempotent, never throws.
 */
class PreloadGameNativeAd(
    private val loadNative: LoadNativeAd,
    private val cache: GameNativeAdCache,
    private val flags: AppFlagsRepository,
) {
    operator fun invoke(placement: AdPlacement, size: NativeAdSize = loadNative.sizeFor(placement)) {
        // Banner rule: the request is sent on the screen that shows it (never warmed from Splash / Home). Nothing to preload.
        if (size == NativeAdSize.BANNER) return
        if (!loadNative.isAllowed(placement)) return // cheap gate: no coroutine, no flags read
        cache.preload(placement, size) {
            loadNative(placement, size = size) // re-checks every gate right before the request
        }
    }
}

/**
 * Home / game-screen entry: hand over the cached native ad if the gates still allow it (waits briefly for a preload that is
 * still in flight instead of racing it with a second request). Null = caller falls back to [LoadNativeAd].
 */
class TakeGameNativeAd(
    private val loadNative: LoadNativeAd,
    private val cache: GameNativeAdCache,
) {
    suspend operator fun invoke(
        placement: AdPlacement,
        playerLevel: Int,
        size: NativeAdSize = loadNative.sizeFor(placement),
    ): NativeAdHandle? {
        if (size == NativeAdSize.BANNER) return null // banners are never cached: caller loads live on this screen
        if (!loadNative.isAllowedAt(placement, playerLevel)) return null
        cache.take(placement, size)?.let { return it }
        cache.awaitPreload(placement, size) // no timeout: ends when the in-flight preload (load + its single retry) ends
        return cache.take(placement, size)
    }
}

/** Navigation reports whether the current screen blocks app-open (Settings + sub-screens). Read on each foreground only. */
class SetAppOpenScreenSuppressed(private val tracker: AdSessionTracker) {
    operator fun invoke(suppressed: Boolean) {
        tracker.appOpenSuppressedScreen = suppressed
    }
}

/**
 * The app is about to open an external target on purpose (feedback / rate-us email, privacy policy, store listing). The
 * return to the app may then show an app-open ad even on Settings. Default no-op for tests / previews.
 */
fun interface ExternalLaunchMarker {
    fun mark()

    companion object {
        val Noop = ExternalLaunchMarker { }
    }
}

/** Home reached: the start flow (Splash with consent, Tutorial) is over, app-open may now fire. */
class MarkStartFlowComplete(
    private val tracker: AdSessionTracker,
    private val flags: AppFlagsRepository? = null,
) {
    operator fun invoke() {
        tracker.startFlowComplete = true
    }

    /**
     * Persist "Home reached" once (from now on every launch is a later session for the splash app-open ad). Idempotent: writes
     * only while not yet stored as true. Never throws.
     */
    suspend fun persistHomeReached() {
        val repo = flags ?: return
        try {
            if (repo.flags.first().homeReached != true) repo.update { it.copy(homeReached = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // best effort: the next Home entry writes it
        }
    }
}
