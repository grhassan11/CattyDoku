package com.tm.meow.sudoku.puzzle.ui.screens.splash

import app.cash.turbine.test
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.model.AppFlags
import com.tm.meow.sudoku.puzzle.domain.model.Puzzle
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.domain.repository.PuzzleRepository
import com.tm.meow.sudoku.puzzle.domain.startup.SplashTiming
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.GameNativeAdCache
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdHandle
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.LoadNativeAd
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadGameNativeAd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeAppOpenRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeSplashAppOpenRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.PreloadAppOpenAd
import com.tm.meow.sudoku.puzzle.domain.usecase.ShowAppOpenOnSplash
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeProgressRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.FakePuzzleRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeSavedGameRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeTimeProvider
import com.tm.meow.sudoku.puzzle.domain.usecase.GatherConsentAndInitAds
import com.tm.meow.sudoku.puzzle.domain.usecase.GetOrCreatePuzzle
import com.tm.meow.sudoku.puzzle.domain.usecase.IsConsentFormShowing
import com.tm.meow.sudoku.puzzle.domain.usecase.IsFirstSession
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveOnline
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveReturningLaunch
import com.tm.meow.sudoku.puzzle.domain.usecase.PrefetchLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.RefreshRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.usecase.ResolveStartLevel
import com.tm.meow.sudoku.puzzle.domain.usecase.StartLevel
import com.tm.meow.sudoku.puzzle.ui.screens.game.FakeAppFlagsRepository
import com.tm.meow.sudoku.puzzle.ui.screens.game.RecordingGenerator
import com.tm.meow.sudoku.puzzle.ui.screens.game.fixturePuzzle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

    /** Cache that never answers: models warm-up work that outlasts the warm-up cap. */
    private object HangingPuzzleRepository : PuzzleRepository {
        override suspend fun get(levelIndex: Int): Puzzle? = awaitCancellation()
        override suspend fun putIfAbsent(puzzle: Puzzle): Boolean = awaitCancellation()
    }

    private enum class ConsentMode { OK, THROWS, HANGS }

    private class FakeConsent(private val mode: ConsentMode, canRequestAds: Boolean = true) : ConsentRepository {
        var gathers = 0
        override val state: StateFlow<ConsentState> = MutableStateFlow(ConsentState(canRequestAds = canRequestAds))
        override suspend fun gatherConsent() {
            gathers++
            when (mode) {
                ConsentMode.OK -> Unit
                ConsentMode.THROWS -> error("ump down")
                ConsentMode.HANGS -> awaitCancellation()
            }
        }

        override suspend fun showPrivacyOptions() = Unit
    }

    private class FakeRemoteConfig(private val config: AppRemoteConfig = AppRemoteConfig()) : RemoteConfigRepository {
        var refreshes = 0
        override fun current() = config
        override fun refresh() {
            refreshes++
        }
    }

    private class CountingNativeRepository : NativeAdRepository {
        var loads = 0
        override suspend fun load(): NativeAdHandle? {
            loads++
            return object : NativeAdHandle {
                override fun destroy() = Unit
            }
        }
    }

    private class FakeAds(private val throws: Boolean = false) : AdsRepository {
        var inits = 0
        override suspend fun initialize() {
            inits++
            if (throws) error("ads down")
        }

        override suspend fun showIfReady(loadWaitTimeoutMs: Long) = AdShowResult.NOT_READY
    }

    private class Rig(
        flags: AppFlags = AppFlags(),
        hangWarm: Boolean = false,
        consentMode: ConsentMode = ConsentMode.OK,
        adsThrow: Boolean = false,
        canRequestAds: Boolean = true,
        /** Default: an ad is already held, so the splash ad step shows at once (no retry / wait noise in unrelated tests). */
        val splashAds: FakeSplashAppOpenRepository = FakeSplashAppOpenRepository(ageMs = 0L),
        config: AppRemoteConfig = AppRemoteConfig(),
        online: Boolean = true,
    ) {
        val flags = FakeAppFlagsRepository(flags)
        val puzzles = FakePuzzleRepository().apply { rows[1] = fixturePuzzle(1) }
        val generator = RecordingGenerator()
        private val cache: PuzzleRepository = if (hangWarm) HangingPuzzleRepository else puzzles
        val consent = FakeConsent(consentMode, canRequestAds)
        val remoteConfig = FakeRemoteConfig(config)
        val ads = FakeAds(adsThrow)
        val tracker = AdSessionTracker(FakeTimeProvider(today = 20_000L))
        private val sdk = object : AdsSdkStatus {
            override val isInitialized: StateFlow<Boolean> = MutableStateFlow(true)
        }
        private val connectivity = object : ConnectivityObserver {
            override val isOnline: StateFlow<Boolean> = MutableStateFlow(online)
        }
        val nativeRepo = CountingNativeRepository()
        private val preloadNative = PreloadGameNativeAd(
            LoadNativeAd(consent, nativeRepo, AdPolicyConfig()),
            GameNativeAdCache(FakeTimeProvider(today = 20_000L), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)),
            this.flags,
        )
        val innerAppOpen = FakeAppOpenRepository()
        private val preloadInner = PreloadAppOpenAd(consent, sdk, innerAppOpen, connectivity = connectivity, tracker = tracker)
        private val showAppOpen = ShowAppOpenOnSplash(
            splashAds = splashAds,
            consent = consent,
            sdk = sdk,
            tracker = tracker,
            preloadInner = preloadInner,
            connectivity = connectivity,
            remoteConfig = remoteConfig,
        )

        fun viewModel() = SplashViewModel(
            observeReturningLaunch = ObserveReturningLaunch(this.flags),
            isFirstSession = IsFirstSession(this.flags),
            resolveStartLevel = ResolveStartLevel(FakeSavedGameRepository(), this.flags, FakeProgressRepository()),
            prefetchLevel = PrefetchLevel(
                GetOrCreatePuzzle(cache, StartLevel(generator), dispatcher = Dispatchers.Unconfined),
            ),
            gather = GatherConsentAndInitAds(consent, ads, this.flags),
            isConsentFormShowing = IsConsentFormShowing(tracker),
            showAppOpenOnSplash = showAppOpen,
            preloadNative = preloadNative,
            refreshRemoteConfig = RefreshRemoteConfig(remoteConfig),
            observeOnline = ObserveOnline(connectivity),
        )
    }

    private fun vmTest(rig: Rig = Rig(), block: suspend TestScope.(Rig, SplashViewModel) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = rig.viewModel()
            vm.start()
            block(rig, vm)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun firstLaunchHoldsForMinimumThenFinishes() = vmTest { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS - 1)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            assertEquals(1, rig.consent.gathers)
            assertEquals(1, rig.ads.inits) // ads init ran after consent allowed it
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun returningLaunchSkipsTheLongWait() = vmTest(Rig(AppFlags(tutorialDone = true))) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_RETURNING_MS - 1)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun hungConsentIsCutOffAtTheHardCap() = vmTest(Rig(consentMode = ConsentMode.HANGS)) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MAX_MS - 1)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun consentFailureStillContinuesWithAdsOff() = vmTest(Rig(consentMode = ConsentMode.THROWS)) { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // GatherConsentAndInitAds swallows the failure; consent state still allows ads here, so init is attempted.
        assertEquals(1, rig.consent.gathers)
    }

    @Test
    fun adsInitFailureDoesNotBlock() = vmTest(Rig(adsThrow = true)) { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            assertEquals(1, rig.ads.inits)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun umpFormOnScreenPausesTheHardCap() = vmTest(Rig(consentMode = ConsentMode.HANGS)) { rig, vm ->
        rig.tracker.consentFormShowing = true
        vm.events.test {
            advanceTimeBy(SplashTiming.MAX_MS * 3)
            expectNoEvents() // user is reading the form: the clock did not run
            rig.tracker.consentFormShowing = false
            advanceTimeBy(SplashTiming.MAX_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun backgroundPausesTheSplashClock() = vmTest(Rig(AppFlags(tutorialDone = true))) { _, vm ->
        vm.onForeground(false) // app sent to the background right away
        vm.events.test {
            advanceTimeBy(SplashTiming.MAX_MS * 3)
            expectNoEvents() // nothing counted while in the background
            vm.onForeground(true)
            advanceTimeBy(SplashTiming.MIN_RETURNING_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun hungWarmUpIsAbandonedAfterItsCapOnceConsentIsDone() = vmTest(Rig(hangWarm = true)) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.WARM_CAP_MS - 1)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun startIsIdempotentSoConsentRunsOnce() = vmTest { rig, vm ->
        vm.start()
        vm.start()
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, rig.consent.gathers)
    }

    @Test
    fun warmUpPrefetchesTheStartLevelWhenNotCached() = vmTest { rig, vm ->
        rig.puzzles.rows.clear() // nothing cached: warm-up must generate level 1 (fake generator fails, but is asked)
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            assertTrue(rig.generator.levels.contains(1))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun remoteConfigFetchWaitsForConsentThenRunsOnce() = vmTest { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, rig.remoteConfig.refreshes)
    }

    @Test
    fun remoteConfigFetchRunsWhenConsentDenies() = vmTest(Rig(canRequestAds = false)) { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem()) // splash still completes
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, rig.remoteConfig.refreshes)
    }

    // Ordering, not gating: the splash fetches after the consent step returns.
    @Test
    fun remoteConfigFetchNotStartedWhileConsentIsPending() = vmTest(Rig(consentMode = ConsentMode.HANGS)) { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MAX_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, rig.remoteConfig.refreshes)
    }

    @Test
    fun finishedWaitsForAppOpenDismissal() {
        val dismissed = CompletableDeferred<AdShowResult>()
        val rig = Rig(splashAds = FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { dismissed.await() }))
        vmTest(rig) { r, vm ->
            vm.events.test {
                advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
                runCurrent()
                assertEquals(1, r.splashAds.shows)
                expectNoEvents() // ad on screen: no navigation
                dismissed.complete(AdShowResult.SHOWN)
                runCurrent()
                assertEquals(SplashEvent.Finished, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun splashAppOpenFlagOffSkipsLoadAndShowButFinishes() = vmTest(
        Rig(
            splashAds = FakeSplashAppOpenRepository(onLoad = { repo, _ -> repo.ageMs = 0L }),
            config = AppRemoteConfig(splashAppOpenAdShow = false),
        ),
    ) { r, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, r.splashAds.loads)
        assertEquals(0, r.splashAds.shows)
    }

    @Test
    fun splashAppOpenFlagOnLoadsAndShows() = vmTest(
        Rig(splashAds = FakeSplashAppOpenRepository(onLoad = { repo, _ -> repo.ageMs = 0L })),
    ) { r, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, r.splashAds.loads)
        assertEquals(1, r.splashAds.shows)
    }

    @Test
    fun appOpenShowFailureStillFinishes() = vmTest(
        Rig(splashAds = FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { AdShowResult.FAILED })),
    ) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun appOpenLoadStuckFirstLaunchFinishesAtFifteenSecondsFromSplashStart() = vmTest(
        Rig(splashAds = FakeSplashAppOpenRepository(loading = true)),
    ) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.APP_OPEN_WAIT_FIRST_MS - 100)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 6)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun appOpenLoadStuckReturningLaunchFinishesAtFifteenSecondsFromSplashStart() = vmTest(
        Rig(AppFlags(tutorialDone = true), splashAds = FakeSplashAppOpenRepository(loading = true)),
    ) { _, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.APP_OPEN_WAIT_FIRST_MS - 100)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 6)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun adLoadedMidWaitIsShownAtTheNextCheck() {
        val repo = FakeSplashAppOpenRepository(loading = true)
        vmTest(Rig(splashAds = repo)) { _, vm ->
            vm.events.test {
                advanceTimeBy(8_000)
                expectNoEvents()
                assertEquals(0, repo.shows)
                repo.ageMs = 0L
                repo.loading = false
                advanceTimeBy(SplashTiming.AD_CHECK_MS + SplashTiming.TICK_MS)
                runCurrent()
                assertEquals(1, repo.shows)
                assertEquals(SplashEvent.Finished, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun failedLoadGetsOneRetryThenFinishes() = vmTest(
        Rig(splashAds = FakeSplashAppOpenRepository(onLoad = { repo, _ -> repo.loading = false })),
    ) { r, vm ->
        vm.events.test {
            // gate done at MIN_FIRST_MS; retry 2 s into the wait; the no-fill is seen at the 3 s check.
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + 3_000 - 100)
            expectNoEvents()
            advanceTimeBy(SplashTiming.TICK_MS * 4)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, r.splashAds.loads)
        assertEquals(0, r.splashAds.shows)
    }

    @Test
    fun splashPreloadsBothHomeNativeAds() = vmTest { rig, vm ->
        vm.events.test {
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            assertEquals(2, rig.nativeRepo.loads)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- first vs later session ----

    private fun sessionTest(flags: AppFlags, expectFirst: Boolean) {
        val repo = FakeSplashAppOpenRepository(onLoad = { r, _ -> r.ageMs = 0L })
        vmTest(Rig(flags, splashAds = repo)) { _, vm ->
            vm.events.test {
                advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
                runCurrent()
                assertEquals(SplashEvent.Finished, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf(expectFirst), repo.loadSessions)
        }
    }

    @Test
    fun freshInstallUsesFirstSessionUnit() = sessionTest(AppFlags(), expectFirst = true)

    @Test
    fun upgradedInstallWithProgressUsesLaterSessionUnit() = sessionTest(AppFlags(tutorialDone = true), expectFirst = false)

    @Test
    fun homeReachedUsesLaterSessionUnit() = sessionTest(AppFlags(homeReached = true), expectFirst = false)

    @Test
    fun storedHomeNotReachedStaysFirstSession() = sessionTest(AppFlags(homeReached = false, tutorialDone = true), expectFirst = true)

    // ---- splash gate / offline ----

    @Test
    fun splashActiveWhileRunningAndClearedAfterFinish() {
        val dismissed = CompletableDeferred<AdShowResult>()
        val rig = Rig(splashAds = FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { dismissed.await() }))
        vmTest(rig) { r, vm ->
            vm.events.test {
                runCurrent()
                assertTrue(r.tracker.splashActive)
                advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 4)
                runCurrent()
                assertTrue("still active while the splash ad is on screen", r.tracker.splashActive)
                assertEquals("resume ad not preloaded during the splash", 0, r.innerAppOpen.preloads)
                dismissed.complete(AdShowResult.SHOWN)
                runCurrent()
                assertEquals(SplashEvent.Finished, awaitItem())
                assertFalse(r.tracker.splashActive)
                assertEquals(1, r.splashAds.abandons) // late splash ads can no longer show
                assertEquals("splash end preloads the resume ad", 1, r.innerAppOpen.preloads)
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun offlineShowsToastEventAndSkipsTheAdAtOnce() = vmTest(Rig(online = false)) { r, vm ->
        vm.events.test {
            runCurrent()
            assertEquals(SplashEvent.Offline, awaitItem())
            advanceTimeBy(SplashTiming.MIN_FIRST_MS + SplashTiming.TICK_MS * 2)
            runCurrent()
            assertEquals(SplashEvent.Finished, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, r.splashAds.shows)
    }

    @Test
    fun appOpenWaitBudget() {
        assertEquals(14_650L, SplashTiming.appOpenWaitMs(returning = true, elapsedMs = 350))
        assertEquals(13_800L, SplashTiming.appOpenWaitMs(returning = false, elapsedMs = 1_200))
        // late consent: never below the returning wait
        assertEquals(SplashTiming.APP_OPEN_WAIT_MS, SplashTiming.appOpenWaitMs(returning = false, elapsedMs = 10_000))
    }
}
