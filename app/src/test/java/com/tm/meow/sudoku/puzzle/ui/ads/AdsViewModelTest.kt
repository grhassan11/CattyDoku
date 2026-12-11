package com.tm.meow.sudoku.puzzle.ui.ads

import app.cash.turbine.test
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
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
    override fun loadState(placement: RewardedPlacement): StateFlow<RewardedLoadState> = state
    var showCalls = 0
    var preloadCalls = 0
    val preloadedPlacements = mutableListOf<RewardedPlacement>()
    val shownPlacements = mutableListOf<RewardedPlacement>()

    /** When set, show() suspends until completed (simulates the ad being on screen). */
    var gate: CompletableDeferred<Unit>? = null

    override fun preload(placement: RewardedPlacement) {
        preloadCalls++
        preloadedPlacements += placement
    }

    override suspend fun show(placement: RewardedPlacement): RewardedResult {
        showCalls++
        shownPlacements += placement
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

        fun viewModel() = AdsViewModel(
            showInterstitial = ShowInterstitialIfAllowed(consent, interstitial, tracker, config),
            preloadInterstitial = PreloadInterstitialAd(consent, interstitial, config),
            observeInterstitialLoad = ObserveInterstitialLoad(interstitial),
            observeAdSurfaces = ObserveAdSurfaces(flags, consent, sdk, rewarded, nativeAds, config),
            showRewarded = ShowRewardedAd(consent, sdk, rewarded, tracker, config),
            grantBoosterReward = GrantBoosterReward(inventory),
            loadNative = loadNative,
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
    fun reviveLoadTimeoutGrantsRewardAndClosesDialogWithoutToast() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        var revived = 0
        vm.events.test {
            vm.watchReviveAd { revived++ }
            assertTrue(vm.rewardedLoading.value)
            advanceTimeBy(ShowRewardedAd.LOAD_TIMEOUT_MS + 1)
            expectNoEvents() // no "ad unavailable" toast
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("failed load = reward granted (shipped policy)", 1, revived)
        assertEquals("nothing to show", 0, rig.rewarded.showCalls)
        assertFalse(vm.rewardedLoading.value)
        assertFalse(vm.rewardedBusy.value)
    }

    @Test
    fun reviveLoadFailureGrantsRewardAndClosesDialogWithoutToast() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.IDLE // request is gated / no-op in the fake: cannot load
        var revived = 0
        vm.events.test {
            vm.watchReviveAd { revived++ }
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, revived)
        assertFalse(vm.rewardedLoading.value)
    }

    @Test
    fun reviveShowFailureGrantsRewardLikeBoosters() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.result = RewardedResult.FAILED
        var revived = 0
        vm.events.test {
            vm.watchSudokuReviveAd { revived++ }
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, revived)
    }

    @Test
    fun reviveAndBoostersUseTheirOwnRewardedUnit() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        vm.watchReviveAd { }
        advanceUntilIdle()
        vm.watchBoosterAd(Booster.CAT) { }
        advanceUntilIdle()
        vm.watchSudokuReviveAd { }
        advanceUntilIdle()
        vm.watchSudokuHintAd { }
        advanceUntilIdle()
        assertEquals(
            listOf(RewardedPlacement.LEVELS_REVIVE, RewardedPlacement.LEVELS_BOOSTERS, RewardedPlacement.SUDOKU_REVIVE, RewardedPlacement.SUDOKU_BOOSTERS),
            rig.rewarded.shownPlacements,
        )
    }

    @Test
    fun boosterTapShowsLoadingDialogWhileUnitLoadsThenShowsAndGrants() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        rig.rewarded.state.value = RewardedLoadState.LOADING
        var granted = 0
        vm.watchBoosterAd(Booster.HINT) { granted++ }
        assertTrue("loading dialog while the booster unit loads", vm.rewardedLoading.value)
        assertEquals(0, rig.rewarded.showCalls)
        rig.rewarded.state.value = RewardedLoadState.READY
        advanceUntilIdle()
        assertFalse(vm.rewardedLoading.value)
        assertEquals(1, rig.rewarded.showCalls)
        assertEquals(1, granted)
    }

    @Test
    fun boosterWatchNeverPreloadsEarly() = adsTest { rig, vm ->
        vm.setScreenLevel(15)
        assertEquals("no early request", 0, rig.rewarded.preloadCalls)
        vm.watchSudokuHintAd { }
        advanceUntilIdle()
        assertEquals("the tap loads via awaitReady/retryNow, never preload", 0, rig.rewarded.preloadCalls)
        assertEquals(listOf(RewardedPlacement.SUDOKU_BOOSTERS), rig.rewarded.shownPlacements)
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
        rig.time.now += 200_000L
        var done = 0
        vm.afterWin(level = 12, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        assertEquals("every level shows", 1, rig.interstitial.showCalls)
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
    fun retryAdShowsOnEveryRetryTapAndAlwaysContinues() = adsTest { rig, vm ->
        var done = 0
        repeat(3) {
            vm.beforeRetry(level = 5, isDaily = false) { done++ }
            advanceUntilIdle()
        }
        assertEquals(3, done)
        assertEquals("no per-level limit: every Retry tap is eligible", 3, rig.interstitial.showCalls)
    }

    @Test
    fun beforeGameBackAlwaysContinuesAndShowsEveryTime() = adsTest { rig, vm ->
        rig.time.now += 200_000L
        var done = 0
        vm.beforeGameBack(level = 12, isDaily = false) { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        assertEquals(1, rig.interstitial.showCalls)
        vm.beforeGameBack(level = 12, isDaily = false) { done++ } // no cool-down (no frequency capping)
        advanceUntilIdle()
        assertEquals(2, done)
        assertEquals(2, rig.interstitial.showCalls)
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
    fun sudokuGameNativeHasNoLevelGateAndNeverWarmsTheNextGame() = adsTest { rig, vm ->
        vm.requestGameNative(AdPlacement.SUDOKU_GAME)
        advanceUntilIdle()
        assertEquals("one live request on screen open, no next-game warm-up", 1, rig.nativeAds.loadCalls)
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
    fun completeNativeIsRequestedOnlyWhenAskedAndLoadsLive() = adsTest { rig, vm ->
        assertEquals("nothing requested at game start", 0, rig.nativeAds.loadCalls)
        vm.requestCompleteNative(AdPlacement.LEVELS_COMPLETE) // what the second-last cat triggers
        advanceUntilIdle()
        assertEquals(1, rig.nativeAds.loadCalls)
        assertTrue(vm.completeNative.value is NativeAdSlotState.Loaded)
        vm.requestCompleteNative(AdPlacement.LEVELS_COMPLETE) // win-time fallback: already held
        assertEquals(1, rig.nativeAds.loadCalls)
        val held = rig.nativeAds.last!!
        vm.releaseCompleteNative()
        assertTrue(held.destroyed)
        assertEquals(NativeAdSlotState.Hidden, vm.completeNative.value)
    }
}
