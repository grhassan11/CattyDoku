package com.tm.meow.sudoku.puzzle.ui.ads

import app.cash.turbine.test
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.GameNativeAdCache
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadGameNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.TakeGameNativeAd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedResult
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeInventoryRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeTimeProvider
import com.tm.meow.sudoku.puzzle.domain.usecase.GatherConsentAndInitAds
import com.tm.meow.sudoku.puzzle.domain.usecase.GrantBoosterReward
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveInterstitialLoad
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadInterstitialAd
import com.tm.meow.sudoku.puzzle.domain.usecase.RetryAdsInit
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.LoadNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveAdSurfaces
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadRewardedAd
import com.tm.meow.sudoku.puzzle.domain.usecase.RecordLevelWon
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowInterstitialIfAllowed
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowRewardedAd
import com.tm.meow.sudoku.puzzle.ui.screens.game.FakeAppFlagsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class AvConsent : ConsentRepository {
    override val state: StateFlow<ConsentState> = MutableStateFlow(ConsentState(canRequestAds = true))
    override suspend fun gatherConsent() = Unit
    override suspend fun showPrivacyOptions() = Unit
}

private class AvSdk : AdsSdkStatus {
    override val isInitialized: StateFlow<Boolean> = MutableStateFlow(true)
}

private class AvInterstitial : AdsRepository {
    var showCalls = 0
    var preloadCalls = 0
    val loadState = MutableStateFlow(AdLoadState.IDLE)
    val preloadedSlots = mutableListOf<InterstitialSlot?>()
    override fun interstitialLoadState(slot: InterstitialSlot): StateFlow<AdLoadState> = loadState
    override fun preloadInterstitial(slot: InterstitialSlot?) {
        preloadCalls++
        preloadedSlots += slot
    }
    override suspend fun initialize() = Unit
    override suspend fun showIfReady(slot: InterstitialSlot): AdShowResult {
        showCalls++
        return AdShowResult.SHOWN
    }
}

private class AvRewarded(var result: RewardedResult = RewardedResult.EARNED) : RewardedAdRepository {
    override val isConfigured = true
    val state = MutableStateFlow(RewardedLoadState.READY)
    override val loadState: StateFlow<RewardedLoadState> = state
    var showCalls = 0
    var preloadCalls = 0

    /** When set, show() suspends until completed (simulates the ad being on screen). */
    var gate: CompletableDeferred<Unit>? = null

    override fun preload() {
        preloadCalls++
    }

    override suspend fun show(): RewardedResult {
        showCalls++
        gate?.await()
        return result
    }
}

private class AvNativeHandle : NativeAdHandle {
    var destroyed = false
    override fun destroy() {
        destroyed = true
    }
}

private class AvNative : NativeAdRepository {
    override val isConfigured = true
    var loadCalls = 0
    var fail = false
    var last: AvNativeHandle? = null
    override suspend fun load(): NativeAdHandle? {
        loadCalls++
        if (fail) return null
        return AvNativeHandle().also { last = it }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdsViewModelTest {

    private class Rig {
        val time = FakeTimeProvider(now = 1_000_000L)
        val tracker = AdSessionTracker(time)
        val consent = AvConsent()
        val sdk = AvSdk()
        val flags = FakeAppFlagsRepository()
        val inventory = FakeInventoryRepository()
        val interstitial = AvInterstitial()
        val rewarded = AvRewarded()
        val nativeAds = AvNative()
        val config = AdPolicyConfig()
        val loadNative = LoadNativeAd(consent, nativeAds, config)
        val cache = GameNativeAdCache(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val preloadGame = PreloadGameNativeAd(loadNative, cache, flags)

        fun viewModel() = AdsViewModel(
            recordLevelWon = RecordLevelWon(tracker),
            showInterstitial = ShowInterstitialIfAllowed(consent, interstitial, tracker, config),
            preloadInterstitial = PreloadInterstitialAd(consent, interstitial, config),
            observeInterstitialLoad = ObserveInterstitialLoad(interstitial),
            observeAdSurfaces = ObserveAdSurfaces(flags, consent, sdk, rewarded, nativeAds, config),
            preloadRewarded = PreloadRewardedAd(consent, sdk, rewarded, config),
            showRewarded = ShowRewardedAd(consent, sdk, rewarded, tracker, config),
            grantBoosterReward = GrantBoosterReward(inventory),
            loadNative = loadNative,
            takeGameNative = TakeGameNativeAd(loadNative, cache),
            preloadGameNative = preloadGame,
            retryAdsInit = RetryAdsInit(GatherConsentAndInitAds(consent, interstitial, tracker)),
        )
    }

    private fun adsTest(block: suspend kotlinx.coroutines.test.TestScope.(Rig, AdsViewModel) -> Unit) = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val rig = Rig()
            block(rig, rig.viewModel())
        } finally {
            Dispatchers.resetMain()
        }
    }

    // ---------------------------------------------------------------- rewarded: booster

    @Test
    fun boosterRewardGrantedOnlyOnEarned() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        var granted = 0
        vm.watchBoosterAd(Booster.CAT) { granted++ }
        advanceUntilIdle()
        assertEquals(1, granted)
        assertEquals(1, rig.inventory.get(Booster.CAT))
        assertEquals(0, rig.inventory.get(Booster.HINT))
        assertFalse(vm.rewardedBusy.value)
    }

    @Test
    fun dismissWithoutRewardGrantsNothingAndTellsTheUser() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.result = RewardedResult.DISMISSED
        var granted = 0
        vm.events.test {
            vm.watchBoosterAd(Booster.HINT) { granted++ }
            assertEquals(AdsUiEvent.RewardNotEarned, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, granted)
        assertEquals(0, rig.inventory.get(Booster.HINT))
    }

    @Test
    fun notReadyOrFailedStillGrantsTheRewardExactlyOnce() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        var total = 0
        for (res in listOf(RewardedResult.NOT_READY, RewardedResult.FAILED)) {
            rig.rewarded.result = res
            var granted = 0
            vm.watchBoosterAd(Booster.CAT) { granted++ }
            advanceUntilIdle()
            assertEquals("$res", 1, granted)
            total++
        }
        assertEquals(total, rig.inventory.get(Booster.CAT))
    }

    @Test
    fun earlyLevelNoLongerGatesRewardedAd() = adsTest { rig, vm ->
        vm.setScreenLevel(2)
        var granted = 0
        vm.watchBoosterAd(Booster.CAT) { granted++ }
        advanceUntilIdle()
        assertEquals(1, rig.rewarded.showCalls)
        assertEquals(1, granted)
        assertEquals(1, rig.inventory.get(Booster.CAT))
    }

    @Test
    fun secondTapWhileAdIsOnScreenIsIgnored() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        val gate = CompletableDeferred<Unit>()
        rig.rewarded.gate = gate
        var granted = 0
        vm.watchBoosterAd(Booster.CAT) { granted++ }
        assertTrue(vm.rewardedBusy.value)
        vm.watchBoosterAd(Booster.CAT) { granted++ }
        vm.watchReviveAd { granted++ }
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, rig.rewarded.showCalls)
        assertEquals(1, granted)
        assertEquals(1, rig.inventory.get(Booster.CAT))
        assertFalse(vm.rewardedBusy.value)
    }

    // ---------------------------------------------------------------- rewarded: revive

    @Test
    fun reviveCallbackOnlyOnEarned() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        var revived = 0
        rig.rewarded.result = RewardedResult.DISMISSED
        vm.watchReviveAd { revived++ }
        advanceUntilIdle()
        assertEquals(0, revived)
        rig.rewarded.result = RewardedResult.EARNED
        vm.watchReviveAd { revived++ }
        advanceUntilIdle()
        assertEquals(1, revived)
    }

    @Test
    fun reviveShowsLoadingWhileRequestInFlightThenShowsAdAndGrantsOnEarned() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        var revived = 0
        vm.watchReviveAd { revived++ }
        assertTrue("loading dialog state", vm.rewardedLoading.value)
        assertEquals("not shown before loaded", 0, rig.rewarded.showCalls)
        rig.rewarded.state.value = RewardedLoadState.READY
        advanceUntilIdle()
        assertFalse(vm.rewardedLoading.value)
        assertEquals(1, rig.rewarded.showCalls)
        assertEquals(1, revived)
        assertEquals("revive never preloads (request on tap only)", 0, rig.rewarded.preloadCalls)
    }

    @Test
    fun reviveLoadTimeoutGrantsNothingAndEmitsUnavailable() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        var revived = 0
        vm.events.test {
            vm.watchReviveAd { revived++ }
            assertTrue(vm.rewardedLoading.value)
            advanceTimeBy(ShowRewardedAd.LOAD_TIMEOUT_MS + 1)
            assertEquals(AdsUiEvent.RewardedUnavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, revived)
        assertEquals(0, rig.rewarded.showCalls)
        assertFalse(vm.rewardedLoading.value)
        assertFalse(vm.rewardedBusy.value)
    }

    @Test
    fun reviveLoadFailureGrantsNothingAndEmitsUnavailable() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.IDLE // request is gated / no-op in the fake: cannot load
        var revived = 0
        vm.events.test {
            vm.watchReviveAd { revived++ }
            assertEquals(AdsUiEvent.RewardedUnavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, revived)
        assertFalse(vm.rewardedLoading.value)
    }

    @Test
    fun reviveShowFailureGrantsNothingUnlikeBoosters() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.result = RewardedResult.FAILED
        var revived = 0
        vm.events.test {
            vm.watchSudokuReviveAd { revived++ }
            assertEquals(AdsUiEvent.RewardedUnavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, revived)
    }

    @Test
    fun cancellingPendingReviveClosesLoadingAndNeverShowsOrGrants() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        var revived = 0
        vm.watchReviveAd { revived++ }
        assertTrue(vm.rewardedLoading.value)
        vm.cancelPendingRewarded()
        advanceUntilIdle()
        rig.rewarded.state.value = RewardedLoadState.READY
        advanceUntilIdle()
        assertFalse(vm.rewardedLoading.value)
        assertFalse(vm.rewardedBusy.value)
        assertEquals(0, rig.rewarded.showCalls)
        assertEquals(0, revived)
    }

    @Test
    fun rewardedShowUpdatesSharedFullScreenCooldown() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        assertNull(rig.tracker.lastAdShownMs)
        vm.watchReviveAd { }
        advanceUntilIdle()
        assertNotNull(rig.tracker.lastAdShownMs)
    }

    // ---------------------------------------------------------------- interstitial boundary

    @Test
    fun afterWinAlwaysContinuesAndShowsEveryLevelIncludingDaily() = adsTest { rig, vm ->
        repeat(2) { vm.onLevelWon(isDaily = false) }
        rig.time.now += 200_000L
        var done = 0
        vm.afterWin(level = 12, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        assertEquals("default frequency 1: every level above 10 shows", 1, rig.interstitial.showCalls)
        vm.afterWin(level = 13, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(2, done)
        assertEquals(2, rig.interstitial.showCalls)
        vm.afterWin(level = 0, isDaily = true) { done++ }
        advanceUntilIdle()
        assertEquals(3, done)
        assertEquals("daily win shows too", 3, rig.interstitial.showCalls)
    }

    @Test
    fun retryAdShowsAtMostOncePerFailedLevelAlwaysContinues() = adsTest { rig, vm ->
        var done = 0
        vm.beforeRetry(level = 5, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        assertEquals(1, rig.interstitial.showCalls)
        vm.beforeRetry(level = 5, isDaily = false) { done++ } // same failed level: no second ad, still restarts
        advanceUntilIdle()
        assertEquals(2, done)
        assertEquals(1, rig.interstitial.showCalls)
        vm.beforeRetry(level = 6, isDaily = false) { done++ } // different level: allowed again
        advanceUntilIdle()
        assertEquals(3, done)
        assertEquals(2, rig.interstitial.showCalls)
    }

    @Test
    fun retryAdAllowanceResetsOnWinAndOnLevelChange() = adsTest { rig, vm ->
        vm.setScreenLevel(5)
        vm.beforeRetry(level = 5, isDaily = false) { }
        advanceUntilIdle()
        assertEquals(1, rig.interstitial.showCalls)
        vm.onLevelWon(isDaily = false) // win clears the mark
        vm.beforeRetry(level = 5, isDaily = false) { }
        advanceUntilIdle()
        assertEquals(2, rig.interstitial.showCalls)
        vm.setScreenLevel(0) // loading: must not clear
        vm.beforeRetry(level = 5, isDaily = false) { }
        advanceUntilIdle()
        assertEquals(2, rig.interstitial.showCalls)
        vm.setScreenLevel(6) // another level on screen: re-armed
        vm.setScreenLevel(5)
        vm.beforeRetry(level = 5, isDaily = false) { }
        advanceUntilIdle()
        assertEquals(3, rig.interstitial.showCalls)
    }

    @Test
    fun retryAdMarkSurvivesProcessDeathThroughSavedState() = adsTest { rig, vm ->
        val saved = androidx.lifecycle.SavedStateHandle()
        fun vmWith() = AdsViewModel(
            recordLevelWon = RecordLevelWon(rig.tracker),
            showInterstitial = ShowInterstitialIfAllowed(rig.consent, rig.interstitial, rig.tracker, rig.config),
            preloadInterstitial = PreloadInterstitialAd(rig.consent, rig.interstitial, rig.config),
            observeInterstitialLoad = ObserveInterstitialLoad(rig.interstitial),
            observeAdSurfaces = ObserveAdSurfaces(rig.flags, rig.consent, rig.sdk, rig.rewarded, rig.nativeAds, rig.config),
            preloadRewarded = PreloadRewardedAd(rig.consent, rig.sdk, rig.rewarded, rig.config),
            showRewarded = ShowRewardedAd(rig.consent, rig.sdk, rig.rewarded, rig.tracker, rig.config),
            grantBoosterReward = GrantBoosterReward(rig.inventory),
            loadNative = rig.loadNative,
            takeGameNative = TakeGameNativeAd(rig.loadNative, rig.cache),
            preloadGameNative = rig.preloadGame,
            retryAdsInit = RetryAdsInit(GatherConsentAndInitAds(rig.consent, rig.interstitial, rig.tracker)),
            savedState = saved,
        )
        vmWith().beforeRetry(level = 5, isDaily = false) { }
        advanceUntilIdle()
        assertEquals(1, rig.interstitial.showCalls)
        vmWith().beforeRetry(level = 5, isDaily = false) { } // recreated VM, same saved state
        advanceUntilIdle()
        assertEquals(1, rig.interstitial.showCalls)
    }

    @Test
    fun beforeGameBackAlwaysContinuesShowsOnceThenCoolsDown() = adsTest { rig, vm ->
        rig.time.now += 200_000L
        var done = 0
        vm.beforeGameBack(level = 12, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        assertEquals(1, rig.interstitial.showCalls)
        vm.beforeGameBack(level = 12, isDaily = false) { done++ } // inside the cool-down: no ad, still continues
        advanceUntilIdle()
        assertEquals(2, done)
        assertEquals(1, rig.interstitial.showCalls)
    }

    // ---------------------------------------------------------------- game native slot

    @Test
    fun gameNativeLoadsFromLevelOneAndIsDestroyedOnRelease() = adsTest { rig, vm ->
        vm.setScreenLevel(1)
        vm.requestGameNative(AdPlacement.LEVELS_GAME)
        advanceUntilIdle()
        assertEquals(1, rig.nativeAds.loadCalls)
        assertTrue(vm.gameNative.value is NativeAdSlotState.Loaded)
        vm.requestGameNative(AdPlacement.LEVELS_GAME) // already held
        assertEquals(1, rig.nativeAds.loadCalls)

        val held = rig.nativeAds.last!!
        vm.releaseGameNative()
        assertTrue(held.destroyed)
        assertEquals(NativeAdSlotState.Hidden, vm.gameNative.value)
    }

    @Test
    fun sudokuGameNativeHasNoLevelGateAndPreloadsTheNextOne() = adsTest { rig, vm ->
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertEquals("live request + preload of the next game", 2, rig.nativeAds.loadCalls)
        assertTrue(vm.gameNative.value is NativeAdSlotState.Loaded)
        vm.releaseGameNative()
    }

    @Test
    fun failedGameNativeLoadRetriesOnceThenStops() = adsTest { rig, vm ->
        rig.nativeAds.fail = true
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertEquals(NativeAdSlotState.Failed, vm.gameNative.value)
        assertEquals("first load + the single retry", 2, rig.nativeAds.loadCalls)
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertEquals("retry spent: no more requests until the next screen entry", 2, rig.nativeAds.loadCalls)
    }

    @Test
    fun failedInterstitialPreloadRetriesOnceAfterTwoSecondsThenStops() = adsTest { rig, vm ->
        vm.preloadInterstitialAd(InterstitialSlot.LEVEL_1)
        assertEquals(1, rig.interstitial.preloadCalls)
        rig.interstitial.loadState.value = AdLoadState.FAILED
        advanceTimeBy(1_999L)
        assertEquals("no retry before the delay", 1, rig.interstitial.preloadCalls)
        advanceTimeBy(2L)
        assertEquals("single retry", 2, rig.interstitial.preloadCalls)
        rig.interstitial.loadState.value = AdLoadState.LOADING
        rig.interstitial.loadState.value = AdLoadState.FAILED
        advanceTimeBy(10_000L)
        assertEquals("retry spent until the next trigger", 2, rig.interstitial.preloadCalls)
        vm.preloadInterstitialAd(InterstitialSlot.LEVEL_1) // fresh trigger
        assertEquals(3, rig.interstitial.preloadCalls)
        rig.interstitial.loadState.value = AdLoadState.LOADING
        rig.interstitial.loadState.value = AdLoadState.FAILED
        advanceTimeBy(2_001L)
        assertEquals("fresh trigger gets a fresh retry", 4, rig.interstitial.preloadCalls)
    }

    @Test
    fun interstitialPreloadAndRetryTargetTheRequestedSlot() = adsTest { rig, vm ->
        vm.preloadInterstitialAd(InterstitialSlot.SUDOKU_HARD)
        rig.interstitial.loadState.value = AdLoadState.FAILED
        advanceTimeBy(2_001L)
        assertEquals(listOf<InterstitialSlot?>(InterstitialSlot.SUDOKU_HARD, InterstitialSlot.SUDOKU_HARD), rig.interstitial.preloadedSlots)
        vm.preloadInterstitialAd(InterstitialSlot.LEVEL_4) // next screen: its slot, not the old one
        assertEquals(InterstitialSlot.LEVEL_4, rig.interstitial.preloadedSlots.last())
    }

    @Test
    fun interstitialRetrySkippedWhenLoadedMeanwhileOrNeverRequested() = adsTest { rig, vm ->
        rig.interstitial.loadState.value = AdLoadState.FAILED // nobody asked for a preload on this screen
        advanceTimeBy(5_000L)
        assertEquals(0, rig.interstitial.preloadCalls)
        vm.preloadInterstitialAd(InterstitialSlot.LEVEL_1)
        rig.interstitial.loadState.value = AdLoadState.READY
        rig.interstitial.loadState.value = AdLoadState.FAILED
        rig.interstitial.loadState.value = AdLoadState.READY // loaded again inside the delay
        advanceTimeBy(5_000L)
        assertEquals(1, rig.interstitial.preloadCalls)
    }

    @Test
    fun failedRewardedPreloadRetriesOnceAfterTwoSecondsThenStops() = adsTest { rig, vm ->
        vm.preloadRewardedAd()
        val base = rig.rewarded.preloadCalls
        rig.rewarded.state.value = RewardedLoadState.FAILED
        advanceTimeBy(1_999L)
        assertEquals(base, rig.rewarded.preloadCalls)
        advanceTimeBy(2L)
        assertEquals("single retry", base + 1, rig.rewarded.preloadCalls)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        rig.rewarded.state.value = RewardedLoadState.FAILED
        advanceTimeBy(10_000L)
        assertEquals("retry spent until the next trigger", base + 1, rig.rewarded.preloadCalls)
    }

    @Test
    fun skeletonWithoutRequestWhenRequestNotAllowed() = adsTest { rig, vm ->
        vm.showGameNativeSkeleton()
        advanceUntilIdle()
        assertEquals(NativeAdSlotState.Loading, vm.gameNative.value)
        assertEquals("no request spent", 0, rig.nativeAds.loadCalls)
    }

    @Test
    fun nextScreenEntryAfterFailureGetsAFreshRetryBudget() = adsTest { rig, vm ->
        rig.nativeAds.fail = true
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertEquals(2, rig.nativeAds.loadCalls)
        vm.releaseGameNative() // screen left: counter reset
        vm.requestGameNative(AdPlacement.SUDOKU_GAME) // new entry
        advanceUntilIdle()
        assertEquals(4, rig.nativeAds.loadCalls)
        assertEquals(NativeAdSlotState.Failed, vm.gameNative.value)
    }

    @Test
    fun preloadedGameNativeIsBoundWithoutALiveRequestAndTakenOnce() = adsTest { rig, vm ->
        rig.preloadGame(AdPlacement.SUDOKU_GAME) // what Sudoku entry does
        assertEquals(1, rig.nativeAds.loadCalls)
        val preloaded = rig.nativeAds.last!!

        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        val loaded = vm.gameNative.value as NativeAdSlotState.Loaded
        assertTrue("bound the preloaded ad", loaded.ad === preloaded)
        assertEquals("only the next-game preload hit the SDK", 2, rig.nativeAds.loadCalls)

        // The preloaded ad left the cache: releasing destroys it, the cache still holds only the NEXT one.
        vm.releaseGameNative()
        assertTrue(preloaded.destroyed)
        assertFalse(rig.nativeAds.last!!.destroyed)
        assertTrue("next ad available", rig.cache.take(AdPlacement.SUDOKU_GAME) != null)
        assertNull("take-once", rig.cache.take(AdPlacement.SUDOKU_GAME))
    }

    @Test
    fun expiredPreloadIsDestroyedAndReplacedByALiveRequest() = adsTest { rig, vm ->
        rig.preloadGame(AdPlacement.SUDOKU_GAME)
        val stale = rig.nativeAds.last!!
        rig.time.now += 56 * 60 * 1000L
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertTrue("expired ad destroyed, never bound", stale.destroyed)
        val loaded = vm.gameNative.value as NativeAdSlotState.Loaded
        assertFalse(loaded.ad === stale)
        vm.releaseGameNative()
    }
}
