package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdShowResult
import com.tm.meow.sudoku.puzzle.domain.ads.InterstitialSlot
import com.tm.meow.sudoku.puzzle.domain.ads.AdTrigger
import com.tm.meow.sudoku.puzzle.domain.ads.AdsRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentState
import com.tm.meow.sudoku.puzzle.domain.model.AppFlags
import com.tm.meow.sudoku.puzzle.ui.screens.game.FakeAppFlagsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shared call log so tests can assert ORDER across fakes. */
private class CallLog {
    val calls = mutableListOf<String>()
}

private class FakeConsent(
    private val log: CallLog,
    /** What state becomes after gatherConsent(). */
    private val afterGather: ConsentState,
    private val gatherThrows: Boolean = false,
) : ConsentRepository {
    private val _state = MutableStateFlow(ConsentState())
    override val state: StateFlow<ConsentState> = _state
    var privacyShown = 0
    var afterPrivacy: ConsentState? = null

    fun set(s: ConsentState) {
        _state.value = s
    }

    override suspend fun gatherConsent() {
        log.calls += "consent"
        if (gatherThrows) error("boom")
        _state.value = afterGather
    }

    override suspend fun showPrivacyOptions() {
        privacyShown++
        afterPrivacy?.let { _state.value = it }
    }
}

private class FakeAds(
    private val log: CallLog,
    var result: AdShowResult = AdShowResult.SHOWN,
    private val initThrows: Boolean = false,
) : AdsRepository {
    var initCalls = 0
    var showCalls = 0
    var preloadCalls = 0
    val preloadedSlots = mutableListOf<InterstitialSlot?>()
    val shownSlots = mutableListOf<InterstitialSlot>()

    override suspend fun initialize() {
        log.calls += "init"
        initCalls++
        if (initThrows) error("boom")
    }

    override fun preloadInterstitial(slot: InterstitialSlot?) {
        preloadCalls++
        preloadedSlots += slot
    }

    override suspend fun showIfReady(slot: InterstitialSlot): AdShowResult {
        showCalls++
        shownSlots += slot
        return result
    }
}

class AdsUseCasesTest {

    private val allow = ConsentState(canRequestAds = true, privacyOptionsRequired = true)
    private val deny = ConsentState(canRequestAds = false, privacyOptionsRequired = false)

    // ---------------------------------------------------------------- consent -> init order

    @Test
    fun consentIsGatheredBeforeAdsInitialise() = runTest {
        val log = CallLog()
        GatherConsentAndInitAds(FakeConsent(log, allow), FakeAds(log))()
        assertEquals(listOf("consent", "init"), log.calls)
    }

    @Test
    fun noConsentMeansAdsNeverInitialise() = runTest {
        val log = CallLog()
        val ads = FakeAds(log)
        GatherConsentAndInitAds(FakeConsent(log, deny), ads)()
        assertEquals(listOf("consent"), log.calls)
        assertEquals(0, ads.initCalls)
    }

    @Test
    fun consentErrorFailsOpenAndKeepsAdsOff() = runTest {
        val log = CallLog()
        val ads = FakeAds(log)
        // gather throws: use case returns normally, state stayed at the fail-closed default
        GatherConsentAndInitAds(FakeConsent(log, allow, gatherThrows = true), ads)()
        assertEquals(0, ads.initCalls)
    }

    @Test
    fun adInitErrorDoesNotPropagate() = runTest {
        val log = CallLog()
        GatherConsentAndInitAds(FakeConsent(log, allow), FakeAds(log, initThrows = true))()
        assertEquals(listOf("consent", "init"), log.calls)
    }

    // ---------------------------------------------------------------- restored-back-stack fallback (A-016)

    private class CountingRemoteConfig : com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository {
        var refreshes = 0
        override fun current() = com.tm.meow.sudoku.puzzle.domain.config.AppRemoteConfig()
        override fun refresh() {
            refreshes++
        }
    }

    @Test
    fun fallbackRunsConsentThenInitThenConfigFetchOnce() = runTest {
        val log = CallLog()
        val tracker = AdSessionTracker(FakeTimeProvider())
        val rc = CountingRemoteConfig()
        val gather = GatherConsentAndInitAds(FakeConsent(log, allow), FakeAds(log), tracker)
        val ensure = EnsureConsentAndAdsInit(gather, RefreshRemoteConfig(rc), tracker)
        assertTrue(ensure())
        assertEquals(listOf("consent", "init"), log.calls)
        assertEquals(1, rc.refreshes)
        assertFalse("second call is a no-op", ensure())
        assertEquals(listOf("consent", "init"), log.calls)
    }

    @Test
    fun fallbackSkipsWhenSplashAlreadyStartedTheGather() = runTest {
        val log = CallLog()
        val tracker = AdSessionTracker(FakeTimeProvider())
        val gather = GatherConsentAndInitAds(FakeConsent(log, allow), FakeAds(log), tracker)
        gather() // what the splash does
        assertTrue(tracker.startupGatherStarted)
        log.calls.clear()
        val ensure = EnsureConsentAndAdsInit(gather, RefreshRemoteConfig(CountingRemoteConfig()), tracker)
        assertFalse(ensure())
        assertTrue(log.calls.isEmpty())
    }

    @Test
    fun fallbackFailsOpen() = runTest {
        val log = CallLog()
        val tracker = AdSessionTracker(FakeTimeProvider())
        val gather = GatherConsentAndInitAds(
            FakeConsent(log, allow, gatherThrows = true), FakeAds(log), tracker,
        )
        assertTrue(EnsureConsentAndAdsInit(gather, RefreshRemoteConfig(CountingRemoteConfig()), tracker)())
    }

    // ---------------------------------------------------------------- privacy options

    @Test
    fun privacyOptionsInitialisesAdsWhenItGrantsConsent() = runTest {
        val log = CallLog()
        val consent = FakeConsent(log, deny).apply { afterPrivacy = allow }
        val ads = FakeAds(log)
        ShowPrivacyOptions(consent, ads)()
        assertEquals(1, consent.privacyShown)
        assertEquals(1, ads.initCalls)
    }

    @Test
    fun privacyOptionsWithoutConsentDoesNotInitialise() = runTest {
        val log = CallLog()
        val consent = FakeConsent(log, deny)
        val ads = FakeAds(log)
        ShowPrivacyOptions(consent, ads)()
        assertEquals(0, ads.initCalls)
    }

    @Test
    fun observeConsentStateExposesRepoState() = runTest {
        val consent = FakeConsent(CallLog(), allow)
        consent.set(allow)
        assertTrue(ObserveConsentState(consent)().first().privacyOptionsRequired)
    }

    // ---------------------------------------------------------------- show use case

    private class Rig(
        consentState: ConsentState = ConsentState(canRequestAds = true),
        adResult: AdShowResult = AdShowResult.SHOWN,
        initialFlags: AppFlags = AppFlags(),
        config: AdPolicyConfig = AdPolicyConfig(),
    ) {
        // Session starts at t=1_000_000 (tracker built now); tests advance the shared clock afterwards.
        val time = FakeTimeProvider(now = 1_000_000L)
        val tracker = AdSessionTracker(time)
        val log = CallLog()
        val consent = FakeConsent(log, consentState).also { it.set(consentState) }
        val ads = FakeAds(log, adResult)
        val flags = FakeAppFlagsRepository(initialFlags)
        val show = ShowInterstitialIfAllowed(consent, ads, tracker, config)
    }

    /** Rig with wins recorded and the clock advanced (session age no longer matters to the policy). */
    private fun rig(
        consentState: ConsentState = ConsentState(canRequestAds = true),
        adResult: AdShowResult = AdShowResult.SHOWN,
        flags: AppFlags = AppFlags(),
        config: AdPolicyConfig = AdPolicyConfig(),
        wins: Int = 2,
        advanceMs: Long = 200_000L,
    ): Rig = Rig(consentState, adResult, flags, config).also {
        repeat(wins) { _ -> it.tracker.recordWin() }
        it.time.now += advanceMs
    }

    @Test
    fun showsWhenPolicyAllowsAndRecordsEverything() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
        assertEquals(1, r.ads.showCalls)
        assertEquals(0, r.tracker.winsSinceLastAd)
        assertEquals(r.time.now, r.tracker.lastAdShownMs)
    }

    @Test
    fun policyDenialNeverTouchesTheSdk() = runTest {
        val r = rig(wins = 1, config = AdPolicyConfig(levelsWinInterstitialShow = false))
        assertFalse(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 16))
        assertEquals(0, r.ads.showCalls)
    }

    @Test
    fun loseRetryShowsByDefault() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.LOSE_RETRY, level = 11)) // no cadence
        assertEquals(1, r.ads.showCalls)
    }

    @Test
    fun loseRetrySwitchOffNeverTouchesTheSdk() = runTest {
        val r = rig(config = AdPolicyConfig(levelsRestartInterstitialShow = false))
        assertFalse(r.show(AdTrigger.LOSE_RETRY, level = 20))
        assertEquals(0, r.ads.showCalls)
    }

    @Test
    fun noConsentNeverTouchesTheSdk() = runTest {
        val r = rig(consentState = ConsentState(canRequestAds = false))
        assertFalse(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
        assertEquals(0, r.ads.showCalls)
    }

    @Test
    fun dailyWinAndRetryShow() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 0, isDaily = true))
        assertTrue(r.show(AdTrigger.LOSE_RETRY, level = 0, isDaily = true))
        assertEquals(2, r.ads.showCalls)
    }

    @Test
    fun launchResumeMidGameDailyStartNeverShow() = runTest {
        val r = rig()
        for (t in listOf(AdTrigger.APP_LAUNCH, AdTrigger.APP_RESUME, AdTrigger.MID_GAMEPLAY, AdTrigger.DAILY_START, AdTrigger.TUTORIAL)) {
            assertFalse("$t", r.show(t, level = 20))
        }
        assertEquals(0, r.ads.showCalls)
    }

    @Test
    fun notReadyOrFailedDoesNotRecordAndKeepsWinCount() = runTest {
        for (res in listOf(AdShowResult.NOT_READY, AdShowResult.FAILED)) {
            val r = rig(adResult = res)
            assertFalse("$res", r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
            assertEquals(1, r.ads.showCalls)
            assertEquals(2, r.tracker.winsSinceLastAd)
        }
    }

    @Test
    fun backToBackAdsAllowedNoCooldownNoSessionAgeNoCap() = runTest {
        val r = rig(advanceMs = 0L)
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
        r.tracker.recordWin(); r.tracker.recordWin()
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 25))
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 30))
    }

    @Test
    fun repoThrowingFailsOpen() = runTest {
        val r = rig()
        val throwing = object : AdsRepository {
            override suspend fun initialize() = Unit
            override suspend fun showIfReady(slot: InterstitialSlot): AdShowResult = error("sdk boom")
        }
        val uc = ShowInterstitialIfAllowed(r.consent, throwing, r.tracker, AdPolicyConfig())
        assertFalse(uc(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
    }

    @Test
    fun recordLevelWonIgnoresDaily() {
        val tracker = AdSessionTracker(FakeTimeProvider())
        val record = RecordLevelWon(tracker)
        record(isDaily = true)
        assertEquals(0, tracker.winsSinceLastAd)
        record(isDaily = false)
        record(isDaily = false)
        assertEquals(2, tracker.winsSinceLastAd)
    }

    @Test
    fun loseRetryIgnoresAdFreeLevels() = runTest {
        for (level in 1..10) {
            val r = rig()
            assertTrue("L$level", r.show(AdTrigger.LOSE_RETRY, level = level))
            assertEquals("L$level", 1, r.ads.showCalls)
        }
    }

    @Test
    fun levelsWinShowsEveryLevelNoCadence() = runTest {
        for (level in listOf(1, 3, 6, 11, 13)) {
            val r = rig()
            assertTrue("L$level", r.show(AdTrigger.LEVEL_WON_CONTINUE, level = level))
            assertEquals("L$level", 1, r.ads.showCalls)
        }
    }

    @Test
    fun backAdUsesReadyAdOnlyAndNeverCapped() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.LEVELS_GAME_BACK, level = 20))
        assertTrue("second back right away", r.show(AdTrigger.LEVELS_GAME_BACK, level = 20))
        assertTrue("win right after a back ad", r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
    }

    @Test
    fun backAdNotCappedAfterOtherFullScreenAdsButKeepsSwitchReadyConsent() = runTest {
        val afterWin = rig()
        assertTrue(afterWin.show(AdTrigger.LEVEL_WON_CONTINUE, level = 20))
        assertTrue("back right after a win ad", afterWin.show(AdTrigger.LEVELS_GAME_BACK, level = 20))
        afterWin.tracker.recordRewardedShown()
        assertTrue(afterWin.show(AdTrigger.SUDOKU_GAME_BACK, level = 0))
        assertFalse(rig(config = AdPolicyConfig(levelsBackInterstitialShow = false)).show(AdTrigger.LEVELS_GAME_BACK, level = 20))
        assertFalse(rig(adResult = AdShowResult.NOT_READY).show(AdTrigger.LEVELS_GAME_BACK, level = 20))
        assertFalse(rig(consentState = ConsentState(canRequestAds = false)).show(AdTrigger.LEVELS_GAME_BACK, level = 20))
    }

    @Test
    fun levelWinUsesTheSlotOfTheLevelPlayed() = runTest {
        val r = rig()
        for (level in listOf(1, 5, 10, 11, 30)) assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = level))
        assertEquals(
            listOf(InterstitialSlot.LEVEL_1, InterstitialSlot.LEVEL_5, InterstitialSlot.LEVEL_10, InterstitialSlot.LEVEL_11_PLUS, InterstitialSlot.LEVEL_11_PLUS),
            r.ads.shownSlots,
        )
    }

    @Test
    fun levelRetryHomeBackAndDailyUseLevelSlots() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.LOSE_RETRY, level = 3))
        assertTrue(r.show(AdTrigger.LOSE_HOME, level = 4))
        assertTrue(r.show(AdTrigger.LEVELS_GAME_BACK, level = 7))
        assertTrue(r.show(AdTrigger.LEVEL_WON_CONTINUE, level = 0, isDaily = true)) // daily = level 0 = catch-all unit
        assertEquals(
            listOf(InterstitialSlot.LEVEL_3, InterstitialSlot.LEVEL_4, InterstitialSlot.LEVEL_7, InterstitialSlot.LEVEL_11_PLUS),
            r.ads.shownSlots,
        )
    }

    @Test
    fun sudokuTriggersShowOnlyWithATierSlot() = runTest {
        val r = rig()
        assertTrue(r.show(AdTrigger.SUDOKU_RESTART, level = 0, slot = InterstitialSlot.SUDOKU_HARD))
        assertTrue(r.show(AdTrigger.SUDOKU_GAME_BACK, level = 0, slot = InterstitialSlot.SUDOKU_EXTREME))
        assertEquals(listOf(InterstitialSlot.SUDOKU_HARD, InterstitialSlot.SUDOKU_EXTREME), r.ads.shownSlots)
        // no slot: never fall back to a Levels unit for a Sudoku boundary
        assertFalse(r.show(AdTrigger.SUDOKU_RESTART, level = 0))
        assertEquals(2, r.ads.showCalls)
    }

    @Test
    fun sudokuWinCadenceAppliesOnTotalWinsThroughTheUseCase() = runTest {
        val r = rig(config = AdPolicyConfig(sudokuWinInterstitialFrequency = 2))
        val slot = InterstitialSlot.SUDOKU_MASTER
        assertFalse(r.show(AdTrigger.SUDOKU_WON_CONTINUE, level = 0, slot = slot, sudokuTotalWins = 1))
        assertTrue(r.show(AdTrigger.SUDOKU_WON_CONTINUE, level = 0, slot = slot, sudokuTotalWins = 2))
        assertFalse(r.show(AdTrigger.SUDOKU_WON_CONTINUE, level = 0, slot = InterstitialSlot.SUDOKU_HARD, sudokuTotalWins = 3))
        assertTrue(r.show(AdTrigger.SUDOKU_WON_CONTINUE, level = 0, slot = InterstitialSlot.SUDOKU_HARD, sudokuTotalWins = 4))
        assertEquals(listOf(slot, InterstitialSlot.SUDOKU_HARD), r.ads.shownSlots) // skipped wins never reach the SDK
    }

    @Test
    fun preloadPassesTheRequestedSlot() {
        val log = CallLog()
        val ads = FakeAds(log, AdShowResult.SHOWN)
        val consent = ConsentState(canRequestAds = true)
        val uc = PreloadInterstitialAd(FakeConsent(log, consent).also { it.set(consent) }, ads, AdPolicyConfig())
        uc(InterstitialSlot.LEVEL_4)
        uc(InterstitialSlot.SUDOKU_EXPERT)
        uc() // reconnect recovery: repo re-kicks its last slot
        assertEquals(listOf<InterstitialSlot?>(InterstitialSlot.LEVEL_4, InterstitialSlot.SUDOKU_EXPERT, null), ads.preloadedSlots)
    }

    @Test
    fun preloadInterstitialRespectsGates() {
        fun preloads(consent: ConsentState = ConsentState(canRequestAds = true), config: AdPolicyConfig = AdPolicyConfig()): Int {
            val log = CallLog()
            val ads = FakeAds(log, AdShowResult.SHOWN)
            PreloadInterstitialAd(FakeConsent(log, consent).also { it.set(consent) }, ads, config)()
            return ads.preloadCalls
        }
        assertEquals("default", 1, preloads())
        assertEquals("only back on", 1, preloads(config = AdPolicyConfig(levelsWinInterstitialShow = false, levelsRestartInterstitialShow = false)))
        assertEquals("no consent", 0, preloads(ConsentState(canRequestAds = false)))
        assertEquals("all switches off", 0, preloads(config = AdPolicyConfig(
            levelsWinInterstitialShow = false, sudokuWinInterstitialShow = false,
            levelsRestartInterstitialShow = false, sudokuRestartInterstitialShow = false,
            levelsBackInterstitialShow = false, sudokuBackInterstitialShow = false,
        )))
    }
}
