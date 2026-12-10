package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.GameNativeAdCache
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.Entitlement
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.ui.screens.game.FakeAppFlagsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Size parsing, per-placement defaults, banner-vs-native load routing, banner never preloaded, cache keyed by size. */
class NativeAdSizeTest {

    private class Handle : NativeAdHandle {
        var destroyed = false
        override fun destroy() {
            destroyed = true
        }
    }

    private class Repo : NativeAdRepository {
        var nativeLoads = 0
        var bannerLoads = 0
        val made = mutableListOf<Handle>()
        override suspend fun load(): NativeAdHandle? {
            nativeLoads++
            return Handle().also { made += it }
        }

        override suspend fun loadBanner(placement: AdPlacement): NativeAdHandle? {
            bannerLoads++
            return Handle().also { made += it }
        }
    }

    private class Consent : ConsentRepository {
        override val state = MutableStateFlow(ConsentState(canRequestAds = true))
        override suspend fun gatherConsent() = Unit
        override suspend fun showPrivacyOptions() = Unit
    }

    private class Removed : AdsRemovedRepository {
        override val adsRemoved = MutableStateFlow(false)
        override val entitlement: StateFlow<Entitlement> = MutableStateFlow(Entitlement.NONE)
        override suspend fun apply(entitlement: Entitlement) = Unit
    }

    private class Net : ConnectivityObserver {
        override val isOnline = MutableStateFlow(true)
    }

    private class Rig(config: AdPolicyConfig = AdPolicyConfig()) {
        val repo = Repo()
        val removed = Removed()
        val cache = GameNativeAdCache(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), removed)
        val flags = FakeAppFlagsRepository(com.tm.meow.sudoku.puzzle.domain.model.AppFlags(lastPlayedLevel = 50))
        val loadNative = LoadNativeAd(Consent(), repo, config, removed, Net())
        val preload = PreloadGameNativeAd(loadNative, cache, flags)
        val take = TakeGameNativeAd(loadNative, cache)
    }

    @Test
    fun parseIsCaseInsensitiveTrimmedAndFallsBack() {
        val d = NativeAdSize.XSMALL
        assertEquals(NativeAdSize.SMALL, NativeAdSize.parse("small", d))
        assertEquals(NativeAdSize.SMALL, NativeAdSize.parse("  SMALL ", d))
        assertEquals(NativeAdSize.XSMALL, NativeAdSize.parse("XSmall", NativeAdSize.SMALL))
        assertEquals(NativeAdSize.BANNER, NativeAdSize.parse("Banner", d))
        for (bad in listOf(null, "", "  ", "large", "x-small", "banner2", "0")) {
            assertEquals("'$bad'", d, NativeAdSize.parse(bad, d))
        }
    }

    @Test
    fun shippedDefaultsMatchWhatEachPlacementRendersToday() {
        val c = AdPolicyConfig()
        assertEquals(NativeAdSize.SMALL, c.nativeSizeFor(AdPlacement.LEVELS_HOME))
        assertEquals(NativeAdSize.XSMALL, c.nativeSizeFor(AdPlacement.LEVELS_GAME))
        assertEquals(NativeAdSize.XSMALL, c.nativeSizeFor(AdPlacement.SUDOKU_GAME))
        assertEquals(NativeAdSize.SMALL, c.nativeSizeFor(AdPlacement.LEVELS_COMPLETE))
        assertEquals(NativeAdSize.SMALL, c.nativeSizeFor(AdPlacement.SUDOKU_COMPLETE))
        AdPlacement.entries.forEach { assertTrue(c.nativeSizeFor(it) != NativeAdSize.BANNER) } // default is never banner
    }

    @Test
    fun sizeForFollowsConfigPerPlacement() {
        val rig = Rig(AdPolicyConfig(sudokuGameNativeSize = NativeAdSize.BANNER, levelsHomeNativeSize = NativeAdSize.XSMALL))
        assertEquals(NativeAdSize.BANNER, rig.loadNative.sizeFor(AdPlacement.SUDOKU_GAME))
        assertEquals(NativeAdSize.XSMALL, rig.loadNative.sizeFor(AdPlacement.LEVELS_HOME))
        assertEquals(NativeAdSize.XSMALL, rig.loadNative.sizeFor(AdPlacement.LEVELS_GAME))
    }

    @Test
    fun bannerSizeLoadsBannerUnitNotNative() = runTest {
        val rig = Rig(AdPolicyConfig(levelsGameNativeSize = NativeAdSize.BANNER))
        assertNotNull(rig.loadNative(AdPlacement.LEVELS_GAME))
        assertEquals(1, rig.repo.bannerLoads)
        assertEquals(0, rig.repo.nativeLoads)
    }

    @Test
    fun nativeSizesLoadNativeUnit() = runTest {
        val rig = Rig()
        assertNotNull(rig.loadNative(AdPlacement.LEVELS_GAME, size = NativeAdSize.SMALL))
        assertNotNull(rig.loadNative(AdPlacement.LEVELS_GAME, size = NativeAdSize.XSMALL))
        assertEquals(2, rig.repo.nativeLoads)
        assertEquals(0, rig.repo.bannerLoads)
    }

    @Test
    fun bannerIsNeverPreloadedOrTakenFromCache() = runTest {
        val rig = Rig(AdPolicyConfig(sudokuGameNativeSize = NativeAdSize.BANNER))
        rig.preload(AdPlacement.SUDOKU_GAME)
        assertEquals(0, rig.repo.nativeLoads)
        assertEquals("banner request goes out on the showing screen only", 0, rig.repo.bannerLoads)
        assertNull(rig.take(AdPlacement.SUDOKU_GAME, playerLevel = 50))
    }

    @Test
    fun bannerStillHonoursEverySlotGate() = runTest {
        val off = Rig(AdPolicyConfig(levelsGameNativeShow = false, levelsGameNativeSize = NativeAdSize.BANNER))
        assertNull(off.loadNative(AdPlacement.LEVELS_GAME))
        assertEquals(0, off.repo.bannerLoads)
        val removed = Rig(AdPolicyConfig(levelsGameNativeSize = NativeAdSize.BANNER))
        removed.removed.adsRemoved.value = true
        assertNull(removed.loadNative(AdPlacement.LEVELS_GAME))
        assertEquals(0, removed.repo.bannerLoads)
        assertFalse(removed.loadNative.isSlotEnabled(AdPlacement.LEVELS_GAME))
    }

    @Test
    fun cacheIsKeyedBySizeSoAMismatchedAdIsNeverHandedOver() = runTest {
        val rig = Rig()
        rig.preload(AdPlacement.LEVELS_GAME, NativeAdSize.XSMALL)
        assertEquals(1, rig.repo.nativeLoads)
        // RC flipped to small: the held xsmall ad is not reused (and is destroyed), a fresh preload is made.
        assertNull(rig.take(AdPlacement.LEVELS_GAME, playerLevel = 50, size = NativeAdSize.SMALL))
        assertTrue(rig.repo.made[0].destroyed)
        rig.preload(AdPlacement.LEVELS_GAME, NativeAdSize.SMALL)
        assertEquals(2, rig.repo.nativeLoads)
        assertSame(rig.repo.made[1], rig.take(AdPlacement.LEVELS_GAME, playerLevel = 50, size = NativeAdSize.SMALL))
    }

    @Test
    fun preloadOfNewSizeDestroysStaleSizeEntry() = runTest {
        val rig = Rig()
        rig.preload(AdPlacement.SUDOKU_GAME, NativeAdSize.XSMALL)
        rig.preload(AdPlacement.SUDOKU_GAME, NativeAdSize.SMALL)
        assertTrue("stale xsmall ad destroyed", rig.repo.made[0].destroyed)
        assertNull(rig.take(AdPlacement.SUDOKU_GAME, playerLevel = 50, size = NativeAdSize.XSMALL))
        assertNotNull(rig.take(AdPlacement.SUDOKU_GAME, playerLevel = 50, size = NativeAdSize.SMALL))
    }
}
