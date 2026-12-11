package com.tm.meow.sudoku.puzzle.domain.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialPolicyTest {

    private val cfg = AdPolicyConfig()

    /** A context that satisfies EVERY rule (no frequency capping: every boundary shows); each test breaks exactly one. */
    private fun ok(
        trigger: AdTrigger = AdTrigger.LEVEL_WON_CONTINUE,
        canRequestAds: Boolean = true,
        level: Int = 20,
        isDaily: Boolean = false,
        inTutorial: Boolean = false,
    ) = InterstitialContext(
        trigger = trigger,
        canRequestAds = canRequestAds,
        level = level,
        isDaily = isDaily,
        inTutorial = inTutorial,
    )

    private fun skip(reason: AdSkipReason) = AdDecision.Skip(reason)

    private fun winAt(level: Int, config: AdPolicyConfig) =
        InterstitialPolicy.decide(ok(level = level), config)

    @Test
    fun allRulesMetShows() {
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(), cfg))
    }

    @Test
    fun defaultsAreTheDocumentedValues() {
        assertTrue(cfg.levelsWinInterstitialShow && cfg.sudokuWinInterstitialShow)
        assertTrue(cfg.levelsRestartInterstitialShow && cfg.sudokuRestartInterstitialShow)
    }

    @Test
    fun sudokuTriggersIgnoreQueensPacingButKeepConsentSwitchAndRemoveAds() {
        for (t in listOf(AdTrigger.SUDOKU_WON_CONTINUE, AdTrigger.SUDOKU_RESTART)) {
            // Queens ad-free level, level-already-had-ad does not apply
            assertEquals("$t", AdDecision.Show, InterstitialPolicy.decide(ok(trigger = t, level = 0), cfg))
            assertEquals("$t", AdDecision.Show, InterstitialPolicy.decide(ok(trigger = t, level = 7), cfg))
            assertEquals("$t", skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(trigger = t, canRequestAds = false), cfg))
        }
    }

    @Test
    fun sudokuHomeSharesRestartSwitchAndIsNotPaced() {
        val off = cfg.copy(sudokuRestartInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME), cfg))
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME, canRequestAds = false), cfg))
        assertEquals(skip(AdSkipReason.ADS_REMOVED), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME).copy(adsRemoved = true), cfg))
        assertEquals(skip(AdSkipReason.OFFLINE), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME).copy(online = false), cfg))
        assertEquals(skip(AdSkipReason.TUTORIAL), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_HOME, inTutorial = true), cfg))
    }

    @Test
    fun sudokuWinSwitchGatesOnlySudokuWin() {
        val off = cfg.copy(sudokuWinInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_WON_CONTINUE), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_RESTART), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LEVEL_WON_CONTINUE), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY), off))
    }

    @Test
    fun sudokuRestartSwitchGatesOnlySudokuRestart() {
        val off = cfg.copy(sudokuRestartInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_RESTART), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_WON_CONTINUE), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LEVEL_WON_CONTINUE), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY), off))
    }

    @Test
    fun levelsWinSwitchGatesOnlyLevelsWin() {
        val off = cfg.copy(levelsWinInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.LEVEL_WON_CONTINUE), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_WON_CONTINUE), off))
    }

    @Test
    fun loseHomeSharesRetrySwitchAndGates() {
        val off = cfg.copy(levelsRestartInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_HOME), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_HOME, level = 1), cfg))
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_HOME, canRequestAds = false), cfg))
    }

    @Test
    fun levelsRetrySwitchGatesOnlyRetry() {
        val off = cfg.copy(levelsRestartInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY), off))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LEVEL_WON_CONTINUE), off))
    }

    @Test
    fun allInterstitialSwitchesOffDisablesEveryBoundaryAndDisablesPreload() {
        val off = cfg.copy(
            levelsWinInterstitialShow = false, sudokuWinInterstitialShow = false,
            levelsRestartInterstitialShow = false, sudokuRestartInterstitialShow = false,
            levelsBackInterstitialShow = false, sudokuBackInterstitialShow = false,
        )
        for (t in listOf(AdTrigger.LEVEL_WON_CONTINUE, AdTrigger.SUDOKU_WON_CONTINUE, AdTrigger.SUDOKU_RESTART, AdTrigger.LOSE_RETRY, AdTrigger.LEVELS_GAME_BACK, AdTrigger.SUDOKU_GAME_BACK)) {
            assertEquals("$t", skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = t), off))
        }
        assertEquals(false, off.anyInterstitialShow)
        assertEquals(true, cfg.anyInterstitialShow)
        assertEquals(true, cfg.copy(levelsWinInterstitialShow = false, sudokuWinInterstitialShow = false, levelsRestartInterstitialShow = false).anyInterstitialShow)
        // other switches do not affect interstitial
        val others = cfg.copy(
            levelsBoostersRewardedShow = false, sudokuBoostersRewardedShow = false, levelsReviveRewardedShow = false,
            sudokuReviveRewardedShow = false, levelsGameNativeShow = false, levelsHomeNativeShow = false,
        )
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(), others))
    }

    private fun back(
        trigger: AdTrigger = AdTrigger.LEVELS_GAME_BACK,
        level: Int = 20,
        isDaily: Boolean = false,
        canRequestAds: Boolean = true,
        online: Boolean = true,
        adsRemoved: Boolean = false,
    ) = InterstitialContext(
        trigger = trigger, canRequestAds = canRequestAds, level = level, isDaily = isDaily,
        adsRemoved = adsRemoved, online = online,
    )

    @Test
    fun backDefaultsOnAndShowsWhenAllGatesPass() {
        assertTrue(cfg.levelsBackInterstitialShow && cfg.sudokuBackInterstitialShow)
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(AdTrigger.SUDOKU_GAME_BACK, level = 0), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(level = 0, isDaily = true), cfg))
    }

    @Test
    fun backSwitchesAreIndependent() {
        val levelsOff = cfg.copy(levelsBackInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(back(), levelsOff))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(AdTrigger.SUDOKU_GAME_BACK), levelsOff))
        val sudokuOff = cfg.copy(sudokuBackInterstitialShow = false)
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(back(AdTrigger.SUDOKU_GAME_BACK), sudokuOff))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(), sudokuOff))
        assertEquals(true, cfg.copy(
            levelsWinInterstitialShow = false, sudokuWinInterstitialShow = false,
            levelsRestartInterstitialShow = false, sudokuRestartInterstitialShow = false,
        ).anyInterstitialShow)
    }

    @Test
    fun backKeepsRemoveAdsOfflineConsentGates() {
        assertEquals(skip(AdSkipReason.ADS_REMOVED), InterstitialPolicy.decide(back(adsRemoved = true), cfg))
        assertEquals(skip(AdSkipReason.OFFLINE), InterstitialPolicy.decide(back(online = false), cfg))
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(back(canRequestAds = false), cfg))
    }

    @Test
    fun noFrequencyCappingBackAdsShowBackToBack() {
        repeat(5) {
            assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(), cfg))
            assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(AdTrigger.SUDOKU_GAME_BACK), cfg))
        }
    }

    @Test
    fun backHasNoLevelExemption() {
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(level = 1), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(level = 2), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(back(AdTrigger.SUDOKU_GAME_BACK, level = 0), cfg))
    }

    @Test
    fun noConsentNeverShows() {
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(canRequestAds = false), cfg))
    }

    @Test
    fun loseRetryIgnoresAdFreeLevelsAndShowsFromLevelOne() {
        for (l in 1..10) {
            assertEquals("L$l", AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY, level = l), cfg))
        }
    }

    @Test
    fun levelsWinEarlyLevelKeepsOtherGates() {
        assertEquals(AdDecision.Show, winAt(6, cfg))
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(level = 6, canRequestAds = false), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(level = 5, isDaily = true), cfg))
        assertEquals(skip(AdSkipReason.TUTORIAL), InterstitialPolicy.decide(ok(level = 6, inTutorial = true), cfg))
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(level = 6), cfg.copy(levelsWinInterstitialShow = false)))
    }

    @Test
    fun everyLevelWinShows() {
        for (l in 1..40) assertEquals("L$l", AdDecision.Show, winAt(l, cfg))
    }

    @Test
    fun tutorialNeverShows() {
        assertEquals(skip(AdSkipReason.TUTORIAL), InterstitialPolicy.decide(ok(inTutorial = true), cfg))
        assertEquals(skip(AdSkipReason.TUTORIAL), InterstitialPolicy.decide(ok(trigger = AdTrigger.TUTORIAL), cfg))
    }

    @Test
    fun dailyWinAndRetryShow() {
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(isDaily = true), cfg))
        assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY, isDaily = true), cfg))
    }

    @Test
    fun nonBoundaryTriggersNeverShowEvenWhenEverythingElseAllows() {
        for (t in listOf(AdTrigger.DAILY_START, AdTrigger.APP_LAUNCH, AdTrigger.APP_RESUME, AdTrigger.MID_GAMEPLAY)) {
            assertEquals("$t", skip(AdSkipReason.NOT_A_BOUNDARY), InterstitialPolicy.decide(ok(trigger = t), cfg))
        }
    }

    @Test
    fun sudokuWinShowsEveryWin() {
        repeat(12) { assertEquals(AdDecision.Show, InterstitialPolicy.decide(ok(trigger = AdTrigger.SUDOKU_WON_CONTINUE, level = 0), cfg)) }
    }

    @Test
    fun loseRetryKeepsConsentAndSwitch() {
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY, canRequestAds = false), cfg))
        assertEquals(skip(AdSkipReason.DISABLED), InterstitialPolicy.decide(ok(trigger = AdTrigger.LOSE_RETRY, level = 1), AdPolicyConfig(levelsRestartInterstitialShow = false)))
    }

    @Test
    fun consentCheckedBeforeAnythingElseThatWouldAlsoSkip() {
        // level 1 + no consent: consent reason wins (ads must never even be considered without it)
        assertEquals(skip(AdSkipReason.NO_CONSENT), InterstitialPolicy.decide(ok(canRequestAds = false, level = 1), cfg))
    }

    @Test
    fun matrixShowsOnlyWhenEveryRuleHolds() {
        var shows = 0
        for (consent in listOf(true, false)) for (tutorial in listOf(true, false)) for (daily in listOf(true, false)) {
            for (level in listOf(1, 3, 9, 10, 11, 15, 40)) {
                val d = InterstitialPolicy.decide(
                    ok(canRequestAds = consent, inTutorial = tutorial, isDaily = daily, level = level), cfg,
                )
                val expected = consent && !tutorial
                assertEquals("c=$consent t=$tutorial d=$daily l=$level", expected, d == AdDecision.Show)
                if (d == AdDecision.Show) shows++
            }
        }
        assertTrue(shows > 0)
    }
}
