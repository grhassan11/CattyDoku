package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenContext
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenDecision
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenPolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AppOpenSkipReason
import com.tm.meow.sudoku.puzzle.domain.ads.SplashAppOpenAdRepository
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.Entitlement
import com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.domain.startup.SplashTiming
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake resume ("inner") app-open repo. */
class FakeAppOpenRepository(
    var ageMs: Long? = null,
    var loading: Boolean = false,
    var showBlock: suspend () -> AdShowResult = { AdShowResult.SHOWN },
    private val onPreload: (FakeAppOpenRepository) -> Unit = {},
) : AppOpenAdRepository {
    var preloads = 0
    var shows = 0
    override fun preload() {
        preloads++
        onPreload(this)
    }

    override fun isLoading() = loading
    override fun readyAdAgeMs() = ageMs
    override fun discard() {
        ageMs = null
    }

    override suspend fun show(): AdShowResult {
        shows++
        val r = showBlock()
        ageMs = null
        return r
    }
}

/** Fake splash app-open slot, shared with SplashViewModelTest. [abandon] releases a pending show with [abandonResult]. */
class FakeSplashAppOpenRepository(
    var ageMs: Long? = null,
    var loading: Boolean = false,
    var showBlock: suspend () -> AdShowResult = { AdShowResult.SHOWN },
    var abandonResult: AdShowResult = AdShowResult.SHOWN,
    private val onLoad: (FakeSplashAppOpenRepository, Boolean) -> Unit = { _, _ -> },
) : SplashAppOpenAdRepository {
    val loadSessions = mutableListOf<Boolean>()
    val loads get() = loadSessions.size
    var shows = 0
    var abandons = 0
    private var pending: CompletableDeferred<AdShowResult>? = null

    override fun load(firstSession: Boolean) {
        loadSessions += firstSession
        onLoad(this, firstSession)
    }

    override fun isLoading() = loading
    override fun readyAdAgeMs() = ageMs

    override suspend fun show(): AdShowResult {
        shows++
        ageMs = null
        val p = CompletableDeferred<AdShowResult>()
        pending = p
        return coroutineScope {
            val job = launch { p.complete(showBlock()) }
            try {
                p.await()
            } finally {
                job.cancel()
                pending = null
            }
        }
    }

    override fun abandon() {
        abandons++
        ageMs = null
        loading = false
        pending?.complete(abandonResult)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShowAppOpenOnSplashTest {

    private class Consent(allow: Boolean = true) : ConsentRepository {
        override val state: StateFlow<ConsentState> = MutableStateFlow(ConsentState(canRequestAds = allow))
        override suspend fun gatherConsent() = Unit
        override suspend fun showPrivacyOptions() = Unit
    }

    private class Sdk(ready: Boolean = true) : AdsSdkStatus {
        override val isInitialized: StateFlow<Boolean> = MutableStateFlow(ready)
    }

    private class Net(online: Boolean) : ConnectivityObserver {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(online)
    }

    private class Removed(removed: Boolean) : AdsRemovedRepository {
        override val adsRemoved: StateFlow<Boolean> = MutableStateFlow(removed)
        override val entitlement: StateFlow<Entitlement> = MutableStateFlow(Entitlement.NONE)
        override suspend fun apply(entitlement: Entitlement) = Unit
    }

    private class Rig(
        val splash: FakeSplashAppOpenRepository = FakeSplashAppOpenRepository(),
        allow: Boolean = true,
        ready: Boolean = true,
        online: Boolean = true,
        removed: Boolean = false,
        config: AppRemoteConfig = AppRemoteConfig(),
    ) {
        val tracker = AdSessionTracker(FakeTimeProvider(today = 20_000L))
        val inner = FakeAppOpenRepository()
        private val consent = Consent(allow)
        private val sdk = Sdk(ready)
        val preloadInner = PreloadAppOpenAd(consent, sdk, inner, tracker = tracker)
        val uc = ShowAppOpenOnSplash(
            splashAds = splash,
            consent = consent,
            sdk = sdk,
            tracker = tracker,
            preloadInner = preloadInner,
            adsRemoved = Removed(removed),
            connectivity = Net(online),
            remoteConfig = FakeRemoteConfigRepository(config),
        )
        val showInner = ShowAppOpenIfAllowed(consent, sdk, inner, tracker, preloadInner)
    }

    private val wait = 5_000L

    // ---- remote flags ----

    @Test
    fun masterKillSwitchOffSkipsEverythingImmediately() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L), config = AppRemoteConfig(splashAppOpenAdShow = false))
        assertFalse(r.uc.isEnabled(firstSession = true))
        assertTrue(r.uc.isEnabled(firstSession = false)) // later sessions have their own flag
        r.uc.preload(firstSession = true)
        assertEquals(SplashAdOutcome.FLAG_OFF, r.uc(wait, firstSession = true))
        assertEquals(0L, currentTime)
        assertEquals(0, r.splash.loads)
        assertEquals(0, r.splash.shows)
    }

    @Test
    fun firstSessionFlagOnlyAffectsFirstSessions() = runTest {
        val cfg = AppRemoteConfig(splashAppOpenAdShow = false)
        val first = Rig(FakeSplashAppOpenRepository(ageMs = 0L), config = cfg)
        assertEquals(SplashAdOutcome.FLAG_OFF, first.uc(wait, firstSession = true))
        assertEquals(0, first.splash.shows)
        val later = Rig(FakeSplashAppOpenRepository(ageMs = 0L), config = cfg)
        assertEquals(SplashAdOutcome.SHOWN, later.uc(wait, firstSession = false))
    }

    @Test
    fun laterSessionFlagOnlyAffectsLaterSessions() = runTest {
        val cfg = AppRemoteConfig(splashLaterSessionAppOpenAdShow = false)
        assertEquals(SplashAdOutcome.FLAG_OFF, Rig(FakeSplashAppOpenRepository(ageMs = 0L), config = cfg).uc(wait, false))
        assertEquals(SplashAdOutcome.SHOWN, Rig(FakeSplashAppOpenRepository(ageMs = 0L), config = cfg).uc(wait, true))
    }

    @Test
    fun loadUsesTheLaunchTypeUnit() = runTest {
        val first = Rig()
        first.uc.preload(firstSession = true)
        assertEquals(listOf(true), first.splash.loadSessions)
        val later = Rig()
        later.uc.preload(firstSession = false)
        assertEquals(listOf(false), later.splash.loadSessions)
    }

    // ---- gates: skip at once ----

    @Test
    fun offlineSkipsAtOnceWithoutRequest() = runTest {
        val r = Rig(online = false)
        r.uc.preload(true)
        assertEquals(SplashAdOutcome.UNAVAILABLE, r.uc(wait, true))
        assertEquals(0L, currentTime)
        assertEquals(0, r.splash.loads)
    }

    @Test
    fun offlineAtTheWaitDecisionRequestsNothingEvenWithoutPreload() = runTest {
        val r = Rig(online = false)
        assertEquals(SplashAdOutcome.UNAVAILABLE, r.uc(SplashTiming.MAX_MS, true))
        assertEquals(0L, currentTime)
        assertEquals(0, r.splash.loads)
    }

    @Test
    fun fullTwelveSecondBudgetIsUsedWhenNothingLoads() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(loading = true))
        assertEquals(SplashAdOutcome.TIMED_OUT, r.uc(SplashTiming.MAX_MS, true))
        assertEquals(SplashTiming.MAX_MS, currentTime)
    }

    @Test
    fun noConsentOrSdkNotReadySkips() = runTest {
        assertEquals(SplashAdOutcome.UNAVAILABLE, Rig(FakeSplashAppOpenRepository(ageMs = 0L), allow = false).uc(wait, true))
        assertEquals(SplashAdOutcome.UNAVAILABLE, Rig(FakeSplashAppOpenRepository(ageMs = 0L), ready = false).uc(wait, true))
        assertEquals(0L, currentTime)
    }

    @Test
    fun removeAdsSkips() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L), removed = true)
        assertEquals(SplashAdOutcome.ADS_REMOVED, r.uc(wait, true))
        assertEquals(0, r.splash.shows)
    }

    // ---- wait / show ----

    @Test
    fun readyAdShowsAtOnceAndRecordsLastShown() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L))
        assertEquals(SplashAdOutcome.SHOWN, r.uc(wait, true))
        assertEquals(0L, currentTime)
        assertEquals(1, r.splash.shows)
        assertNotNull(r.tracker.lastAdShownMs)
        assertFalse(r.tracker.fullScreenAdShowing)
    }

    @Test
    fun loadingAdIsShownAtTheNextOneSecondCheck() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(loading = true))
        val finisher = launch {
            delay(1_500)
            r.splash.ageMs = 0L
            r.splash.loading = false
        }
        assertEquals(SplashAdOutcome.SHOWN, r.uc(SplashTiming.MAX_MS, true))
        finisher.join()
        assertEquals(2_000L, currentTime)
        assertEquals(1, r.splash.shows)
    }

    @Test
    fun loadNeverFinishingTimesOutAtTheBudget() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(loading = true))
        assertEquals(SplashAdOutcome.TIMED_OUT, r.uc(wait, true))
        assertEquals(wait, currentTime)
        assertEquals(0, r.splash.shows)
    }

    @Test
    fun budgetNotOnACheckBoundaryStillEndsOnTheBudget() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(loading = true))
        assertEquals(SplashAdOutcome.TIMED_OUT, r.uc(2_500L, true))
        assertEquals(2_500L, currentTime)
    }

    @Test
    fun failedLoadIsRetriedExactlyOnceAfterTwoSeconds() = runTest {
        // Every load fails at once (no fill): first load + ONE retry 2 s later, then the wait ends at the next check.
        val r = Rig(FakeSplashAppOpenRepository(onLoad = { repo, _ -> repo.loading = false }))
        r.uc.preload(true)
        assertEquals(SplashAdOutcome.NO_FILL, r.uc(SplashTiming.MAX_MS, true))
        assertEquals(2, r.splash.loads)
        assertEquals(3_000L, currentTime) // retry at 2 s, failure seen at the 3 s check
    }

    @Test
    fun retryThatFillsIsShown() = runTest {
        var calls = 0
        val r = Rig(
            FakeSplashAppOpenRepository(onLoad = { repo, _ ->
                calls++
                repo.loading = false
                if (calls == 2) repo.ageMs = 0L // retry fills
            }),
        )
        r.uc.preload(true)
        assertEquals(SplashAdOutcome.SHOWN, r.uc(SplashTiming.MAX_MS, true))
        assertEquals(2, r.splash.loads)
        assertEquals(1, r.splash.shows)
    }

    @Test
    fun retryIsSkippedWhenOfflineMeanwhile() = runTest {
        val net = MutableStateFlow(true)
        val splash = FakeSplashAppOpenRepository(onLoad = { repo, _ -> repo.loading = false })
        val tracker = AdSessionTracker(FakeTimeProvider(today = 20_000L))
        val uc = ShowAppOpenOnSplash(
            splashAds = splash,
            consent = Consent(true),
            sdk = Sdk(true),
            tracker = tracker,
            connectivity = object : ConnectivityObserver {
                override val isOnline: StateFlow<Boolean> = net
            },
        )
        launch {
            delay(500)
            net.value = false
        }
        assertEquals(SplashAdOutcome.UNAVAILABLE, uc(SplashTiming.MAX_MS, true))
        assertEquals(1, splash.loads)
    }

    @Test
    fun backgroundPausesTheWait() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(loading = true))
        val fg = MutableStateFlow(true)
        launch {
            delay(450)
            fg.value = false // 400 ms counted so far
            delay(10_000)
            fg.value = true // back at 10 450
        }
        assertEquals(SplashAdOutcome.TIMED_OUT, r.uc(3_000L, true, fg))
        // 400 ms counted before; nothing while in the background; 2 600 more after the return at 10 450 (checks 11 450, 12 450,
        // then the budget itself at 13 050).
        assertEquals(13_050L, currentTime)
    }

    @Test
    fun lostCloseCallbackIsRecoveredOneSecondAfterReturn() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { awaitCancellation() }))
        val fg = MutableStateFlow(true)
        launch {
            delay(100)
            fg.value = false // ad activity on top
            delay(5_000)
            fg.value = true // back, but no dismiss callback ever
        }
        assertEquals(SplashAdOutcome.SHOWN, r.uc(wait, true, fg))
        assertEquals(6_100L, currentTime)
        assertEquals(1, r.splash.abandons)
        assertFalse(r.tracker.fullScreenAdShowing)
    }

    @Test
    fun normalDismissDoesNotTriggerRecovery() = runTest {
        val dismissed = CompletableDeferred<AdShowResult>()
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { dismissed.await() }))
        val fg = MutableStateFlow(true)
        launch {
            delay(100)
            fg.value = false
            delay(5_000)
            dismissed.complete(AdShowResult.SHOWN) // dismiss arrives
            fg.value = true
        }
        assertEquals(SplashAdOutcome.SHOWN, r.uc(wait, true, fg))
        assertEquals(5_100L, currentTime)
        assertEquals(0, r.splash.abandons)
    }

    @Test
    fun showFailureIsReported() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L, showBlock = { AdShowResult.FAILED }))
        assertEquals(SplashAdOutcome.SHOW_FAILED, r.uc(wait, true))
        assertFalse(r.tracker.fullScreenAdShowing)
        assertNull(r.tracker.lastAdShownMs)
    }

    @Test
    fun otherFullScreenAdShowingBlocksSplashAd() = runTest {
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L))
        r.tracker.fullScreenAdShowing = true
        assertEquals(SplashAdOutcome.SHOW_FAILED, r.uc(wait, true))
        assertEquals(0, r.splash.shows)
    }

    // ---- splashActive gate ----

    @Test
    fun splashStartAndEndToggleTheGateAndEndAbandonsAndPreloadsResumeAd() = runTest {
        val r = Rig()
        r.uc.onSplashStart()
        assertTrue(r.tracker.splashActive)
        r.preloadInner()
        assertEquals("resume ad not preloaded during splash", 0, r.inner.preloads)
        r.uc.onSplashEnd()
        assertFalse(r.tracker.splashActive)
        assertEquals(1, r.splash.abandons)
        assertEquals(1, r.inner.preloads)
    }

    @Test
    fun resumeAppOpenNeverShowsWhileSplashActive() = runTest {
        val r = Rig()
        r.inner.ageMs = 0L
        r.uc.onSplashStart()
        assertFalse(r.showInner(coldStart = false))
        assertEquals(0, r.inner.shows)
        assertEquals(0, r.inner.preloads)
        r.uc.onSplashEnd()
        assertTrue(r.showInner(coldStart = false))
        assertEquals(1, r.inner.shows)
    }

    @Test
    fun neverASecondFullScreenAdInOneSplash() = runTest {
        // e.g. warm relaunch: the resume ad was decided before the gate was set and is shown while the splash runs.
        val r = Rig(FakeSplashAppOpenRepository(ageMs = 0L))
        r.uc.onSplashStart()
        r.tracker.recordAppOpenShown()
        assertEquals(SplashAdOutcome.ALREADY_SHOWN, r.uc(wait, true))
        assertEquals(0, r.splash.shows)
    }

    // ---- policy ----

    private fun ctx(coldStart: Boolean, fromSplash: Boolean) = AppOpenContext(
        coldStart = coldStart, fromSplash = fromSplash, canRequestAds = true, sdkInitialized = true,
        fullScreenAdShowing = false, consentFormShowing = false, adAgeMs = 0L,
    )

    @Test
    fun splashActiveSkipsNonSplashAppOpenOnly() {
        assertEquals(
            AppOpenDecision.Skip(AppOpenSkipReason.SPLASH_ACTIVE),
            AppOpenPolicy.decide(ctx(false, false).copy(splashActive = true)),
        )
        assertEquals(AppOpenDecision.Show, AppOpenPolicy.decide(ctx(true, true).copy(splashActive = true)))
    }

    @Test
    fun coldStartStillSkipsOnLifecyclePath() {
        assertEquals(AppOpenDecision.Skip(AppOpenSkipReason.COLD_START), AppOpenPolicy.decide(ctx(true, false)))
    }

    @Test
    fun splashLiftsColdStartSkip() {
        assertEquals(AppOpenDecision.Show, AppOpenPolicy.decide(ctx(true, true)))
    }

    @Test
    fun splashDoesNotLiftOtherGates() {
        assertEquals(
            AppOpenDecision.Skip(AppOpenSkipReason.ADS_REMOVED),
            AppOpenPolicy.decide(ctx(true, true).copy(adsRemoved = true)),
        )
        assertEquals(
            AppOpenDecision.Skip(AppOpenSkipReason.OFFLINE),
            AppOpenPolicy.decide(ctx(true, true).copy(online = false)),
        )
    }

    @Test
    fun adClickReturnSkipsPolicyOnce() {
        assertEquals(
            AppOpenDecision.Skip(AppOpenSkipReason.AD_CLICK_RETURN),
            AppOpenPolicy.decide(ctx(false, false).copy(returnFromAdClick = true)),
        )
    }

    @Test
    fun suppressedScreenSkipsPolicy() {
        assertEquals(
            AppOpenDecision.Skip(AppOpenSkipReason.SUPPRESSED_SCREEN),
            AppOpenPolicy.decide(ctx(false, false).copy(suppressedScreen = true)),
        )
    }

    @Test
    fun adClickReturnSkipsOneForegroundThenShowsAgain() = runTest {
        val repo = FakeAppOpenRepository(ageMs = 0L)
        val t = AdSessionTracker(FakeTimeProvider(today = 20_000L))
        val consent = Consent(true)
        val sdk = Sdk(true)
        val preload = PreloadAppOpenAd(consent, sdk, repo)
        val show = ShowAppOpenIfAllowed(consent, sdk, repo, t, preload)
        t.markAdClicked()
        assertFalse(show(coldStart = false))
        assertEquals(0, repo.shows)
        assertTrue(show(coldStart = false))
        assertEquals(1, repo.shows)
    }
}
