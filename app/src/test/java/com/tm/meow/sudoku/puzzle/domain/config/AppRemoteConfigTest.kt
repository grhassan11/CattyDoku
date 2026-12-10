package com.tm.meow.sudoku.puzzle.domain.config

import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRemoteConfigTest {

    private fun parse(vararg pairs: Pair<String, String>): AppRemoteConfig {
        val m = mapOf(*pairs)
        return RemoteConfigParser.parse { m[it] }
    }

    private val boolAdKeys = mapOf(
        RemoteConfigKeys.HOME_NATIVE_AD_SHOW to "home_native_ad_show",
        RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SHOW to "levels_game_native_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SHOW to "sudoku_game_native_ad_show",
        RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SHOW to "levels_game_completed_native_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SHOW to "sudoku_game_completed_native_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_SHOW to "sudoku_game_completed_interstitial_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_RESTARTED_INTERSTITIAL_AD_SHOW to "sudoku_game_restarted_interstitial_ad_show",
        RemoteConfigKeys.LEVELS_GAME_RESTARTED_INTERSTITIAL_AD_SHOW to "levels_game_restarted_interstitial_ad_show",
        RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW to "levels_gameplay_back_button_interstitial_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_BACK_INTERSTITIAL_AD_SHOW to "sudoku_game_back_interstitial_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_BOOSTERS_REWARDED_AD_SHOW to "sudoku_game_boosters_rewarded_ad_show",
        RemoteConfigKeys.LEVELS_GAME_BOOSTERS_REWARDED_AD_SHOW to "levels_game_boosters_rewarded_ad_show",
        RemoteConfigKeys.LEVELS_GAME_REVIVE_REWARDED_AD_SHOW to "levels_game_revive_rewarded_ad_show",
        RemoteConfigKeys.SUDOKU_GAME_REVIVE_REWARDED_AD_SHOW to "sudoku_game_revive_rewarded_ad_show",
    )

    @Test
    fun emptyAndBlankGiveInAppDefaults() {
        assertEquals(AppRemoteConfig(), parse())
        assertEquals(
            AppRemoteConfig(),
            parse(
                RemoteConfigKeys.LEVELS_SINGLE_COLORED_BLOCK to "  ",
                RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW to " ",
            ),
        )
    }

    @Test
    fun defaultsEqualShippedAdPolicy() {
        val c = AppRemoteConfig()
        assertEquals(AdPolicyConfig(), c.toAdPolicyConfig())
        assertTrue(c.levelsGameCompletedInterstitialAdShow)
    }

    @Test
    fun defaultsMapRoundTripsToDefaults() {
        val d = RemoteConfigParser.defaults()
        assertEquals(AppRemoteConfig(), RemoteConfigParser.parse { d[it] })
    }

    @Test
    fun adKeysAreStableAndBoolDefaultsTrue() {
        val defaults = RemoteConfigParser.defaults()
        boolAdKeys.forEach { (const, literal) ->
            assertEquals(literal, const)
            assertEquals(literal, "true", defaults[const])
        }
        assertEquals("levels_game_completed_interstitial_ad_show", RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW)
        assertEquals("true", defaults[RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW])
    }

    @Test
    fun removedKeysAreGone() {
        val defaults = RemoteConfigParser.defaults().keys
        listOf(
            "ads_show", "interstitial_show", "rewarded_show", "app_open_show", "levels_home_native_ad_show",
            "level_home_native_ad_show", "splash_first_session_app_open_ad_show", "interstitial_every_nth_win",
            "interstitial_min_interval_sec", "ad_free_through_level", "sudoku_home_native_ad_show",
        ).forEach { assertFalse(it, it in defaults) }
    }

    @Test
    fun everyBoolAdKeyFalseTurnsOffExactlyItsField() {
        boolAdKeys.keys.forEach { key ->
            val c = parse(key to "false")
            val offCount = listOf(
                c.homeNativeAdShow, c.levelsGameNativeAdShow,
                c.sudokuGameNativeAdShow, c.levelsCompleteNativeAdShow, c.sudokuCompleteNativeAdShow, c.sudokuGameCompletedInterstitialAdShow,
                c.sudokuGameRestartedInterstitialAdShow, c.levelsGameRestartedInterstitialAdShow,
                c.levelsGameplayBackButtonInterstitialAdShow, c.sudokuGameBackInterstitialAdShow,
                c.sudokuGameBoostersRewardedAdShow, c.levelsGameBoostersRewardedAdShow,
                c.levelsGameReviveRewardedAdShow, c.sudokuGameReviveRewardedAdShow,
            ).count { !it }
            assertEquals(key, 1, offCount)
        }
    }

    @Test
    fun validOverridesApply() {
        val c = parse(
            RemoteConfigKeys.HOME_NATIVE_AD_SHOW to "FALSE",
            RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SHOW to "0",
        )
        assertFalse(c.homeNativeAdShow)
        assertFalse(c.levelsGameNativeAdShow)
    }

    @Test
    fun malformedAndOutOfRangeFallBackToDefault() {
        val c = parse(
            RemoteConfigKeys.LEVELS_SINGLE_COLORED_BLOCK to "9999",
        )
        assertEquals(AppRemoteConfig(), c)
    }

    @Test
    fun singleColoredBlockKeyDefaultAndBounds() {
        val k = RemoteConfigKeys.LEVELS_SINGLE_COLORED_BLOCK
        assertEquals("levels_single_colored_block", k)
        assertEquals("50", RemoteConfigParser.defaults()[k])
        assertEquals(50, AppRemoteConfig().levelsSingleColoredBlock)
        assertEquals(0, parse(k to "0").levelsSingleColoredBlock)
        assertEquals(30, parse(k to "30").levelsSingleColoredBlock)
        assertEquals(500, parse(k to "500").levelsSingleColoredBlock)
        for (bad in listOf("-1", "501", "abc", "2.5", "")) {
            assertEquals(bad, 50, parse(k to bad).levelsSingleColoredBlock)
        }
    }

    @Test
    fun eachUnitSwitchBlocksOnlyItsUnit() {
        fun p(key: String) = parse(key to "false").toAdPolicyConfig()
        val d = AdPolicyConfig()
        assertEquals(d.copy(levelsHomeNativeShow = false), p(RemoteConfigKeys.HOME_NATIVE_AD_SHOW))
        assertEquals(d.copy(levelsGameNativeShow = false), p(RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SHOW))
        assertEquals(d.copy(sudokuGameNativeShow = false), p(RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SHOW))
        assertEquals(d.copy(levelsCompleteNativeShow = false), p(RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SHOW))
        assertEquals(d.copy(sudokuCompleteNativeShow = false), p(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SHOW))
        assertEquals(d.copy(sudokuWinInterstitialShow = false), p(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_SHOW))
        assertEquals(d.copy(sudokuRestartInterstitialShow = false), p(RemoteConfigKeys.SUDOKU_GAME_RESTARTED_INTERSTITIAL_AD_SHOW))
        assertEquals(d.copy(levelsRestartInterstitialShow = false), p(RemoteConfigKeys.LEVELS_GAME_RESTARTED_INTERSTITIAL_AD_SHOW))
        assertEquals(d.copy(levelsBackInterstitialShow = false), p(RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW))
        assertEquals(d.copy(sudokuBackInterstitialShow = false), p(RemoteConfigKeys.SUDOKU_GAME_BACK_INTERSTITIAL_AD_SHOW))
        assertEquals(d.copy(sudokuBoostersRewardedShow = false), p(RemoteConfigKeys.SUDOKU_GAME_BOOSTERS_REWARDED_AD_SHOW))
        assertEquals(d.copy(levelsBoostersRewardedShow = false), p(RemoteConfigKeys.LEVELS_GAME_BOOSTERS_REWARDED_AD_SHOW))
        assertEquals(d.copy(levelsReviveRewardedShow = false), p(RemoteConfigKeys.LEVELS_GAME_REVIVE_REWARDED_AD_SHOW))
        assertEquals(d.copy(sudokuReviveRewardedShow = false), p(RemoteConfigKeys.SUDOKU_GAME_REVIVE_REWARDED_AD_SHOW))
    }

    @Test
    fun levelsWinShowKeyIsTheSwitch() {
        val k = RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW
        assertTrue(parse().toAdPolicyConfig().levelsWinInterstitialShow)
        assertFalse(parse(k to "false").toAdPolicyConfig().levelsWinInterstitialShow)
        assertEquals(AdPolicyConfig().copy(levelsWinInterstitialShow = false), parse(k to "false").toAdPolicyConfig())
    }

    @Test
    fun oldBackKeyIsGone() {
        val keys = RemoteConfigParser.defaults().keys
        assertFalse("levels_game_back_interstitial_ad_show" in keys)
        assertEquals("levels_gameplay_back_button_interstitial_ad_show", RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW])
    }

    @Test
    fun streakRewardsDefaultOnAndKeyIsStable() {
        assertTrue(AppRemoteConfig().streakRewardsEnabled)
        assertTrue(parse().streakRewardsEnabled)
        assertEquals("streak_rewards_enabled", RemoteConfigKeys.STREAK_REWARDS_ENABLED)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.STREAK_REWARDS_ENABLED])
    }

    @Test
    fun streakReminderDefaultOnAndKeyIsStable() {
        assertTrue(AppRemoteConfig().streakReminderEnabled)
        assertTrue(parse().streakReminderEnabled)
        assertFalse(parse(RemoteConfigKeys.STREAK_REMINDER_ENABLED to "false").streakReminderEnabled)
        assertEquals("streak_reminder_enabled", RemoteConfigKeys.STREAK_REMINDER_ENABLED)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.STREAK_REMINDER_ENABLED])
    }

    @Test
    fun dailyReminderDefaultOnAndKeyIsStable() {
        assertTrue(AppRemoteConfig().dailyReminderEnabled)
        assertFalse(parse(RemoteConfigKeys.DAILY_REMINDER_ENABLED to "false").dailyReminderEnabled)
        assertEquals("daily_reminder_enabled", RemoteConfigKeys.DAILY_REMINDER_ENABLED)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.DAILY_REMINDER_ENABLED])
    }

    @Test
    fun splashAppOpenDefaultOnAndKeyIsStable() {
        assertTrue(AppRemoteConfig().splashAppOpenAdShow)
        assertTrue(parse().splashAppOpenAdShow)
        assertFalse(parse(RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW to "false").splashAppOpenAdShow)
        assertTrue(parse(RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW to "garbage").splashAppOpenAdShow)
        assertEquals("splash_app_open_ad_show", RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW])
        assertEquals(AdPolicyConfig(), parse(RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW to "false").toAdPolicyConfig())
    }

    @Test
    fun splashFlagsPerLaunchTypeAndInnerAppOpenSwitch() {
        assertEquals("splash_later_session_app_open_ad_show", RemoteConfigKeys.SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW)
        assertEquals("app_open_ad_show", RemoteConfigKeys.APP_OPEN_AD_SHOW)
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW])
        assertEquals("true", RemoteConfigParser.defaults()[RemoteConfigKeys.APP_OPEN_AD_SHOW])
        val d = AppRemoteConfig()
        assertTrue(d.splashAppOpenEnabled(firstSession = true))
        assertTrue(d.splashAppOpenEnabled(firstSession = false))
        val firstOff = parse(RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW to "false")
        assertFalse(firstOff.splashAppOpenEnabled(firstSession = true))
        assertTrue(firstOff.splashAppOpenEnabled(firstSession = false))
        val laterOff = parse(RemoteConfigKeys.SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW to "false")
        assertTrue(laterOff.splashAppOpenEnabled(firstSession = true))
        assertFalse(laterOff.splashAppOpenEnabled(firstSession = false))
        val innerOff = parse(RemoteConfigKeys.APP_OPEN_AD_SHOW to "false")
        assertFalse(innerOff.appOpenAdShow)
        assertTrue(innerOff.splashAppOpenEnabled(firstSession = true))
        assertTrue(innerOff.splashAppOpenEnabled(firstSession = false))
        assertEquals(AdPolicyConfig(), firstOff.toAdPolicyConfig())
    }

    @Test
    fun levelsInterstitialCadenceKeysAndRule() {
        val f = RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY
        val l = RemoteConfigKeys.LEVELS_GAME_FIRST_10_LEVELS_COMPLETED_INTERSTITIAL_AD_FREQUENCY
        assertEquals("levels_game_completed_interstitial_ad_frequency", f)
        assertEquals("levels_game_first_10_levels_completed_interstitial_ad_frequency", l)
        assertEquals("sudoku_game_completed_interstitial_ad_frequency", RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY)
        assertEquals("1", RemoteConfigParser.defaults()[f])
        assertEquals("2,4,6,8,10", RemoteConfigParser.defaults()[l])
        val dflt = AppRemoteConfig().toAdPolicyConfig()
        assertTrue(dflt.levelsWinCadenceAllows(2))
        assertFalse(dflt.levelsWinCadenceAllows(3))
        assertTrue(dflt.levelsWinCadenceAllows(11))
        assertTrue(dflt.levelsWinCadenceAllows(12))
        val c = parse(f to "10", l to "1,2,3,4,5,6,7,8,9,10").toAdPolicyConfig()
        assertTrue(c.levelsWinCadenceAllows(1))
        assertTrue(c.levelsWinCadenceAllows(9))
        assertFalse(c.levelsWinCadenceAllows(15))
        assertTrue(c.levelsWinCadenceAllows(20))
        assertEquals(1, parse(f to "0").levelsWinInterstitialFrequency)
        assertEquals(AppRemoteConfig().levelsFirst10WinInterstitialLevels, parse(l to " ").levelsFirst10WinInterstitialLevels)
    }

    @Test
    fun sudokuWinFrequencyParsesAndFallsBackToDefault() {
        val k = RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY
        assertEquals("1", RemoteConfigParser.defaults()[k])
        assertEquals(3, parse(k to "3").toAdPolicyConfig().sudokuWinInterstitialFrequency)
        for (bad in listOf("0", "-2", "abc", "", " ", "1.5", "99999")) {
            assertEquals("'$bad'", 1, parse(k to bad).toAdPolicyConfig().sudokuWinInterstitialFrequency)
        }
    }

    @Test
    fun streakRewardsKillSwitchOnlyAffectsItself() {
        val c = parse(RemoteConfigKeys.STREAK_REWARDS_ENABLED to "false")
        assertFalse(c.streakRewardsEnabled)
        assertEquals(AppRemoteConfig().copy(streakRewardsEnabled = false), c)
        assertEquals(AdPolicyConfig(), c.toAdPolicyConfig())
    }

    @Test
    fun streakRewardsMalformedFallsBackToOn() {
        assertTrue(parse(RemoteConfigKeys.STREAK_REWARDS_ENABLED to "maybe").streakRewardsEnabled)
        assertTrue(parse(RemoteConfigKeys.STREAK_REWARDS_ENABLED to "").streakRewardsEnabled)
        assertFalse(parse(RemoteConfigKeys.STREAK_REWARDS_ENABLED to "0").streakRewardsEnabled)
    }

    private val sizeKeys = listOf(
        "home_native_ad_size", "levels_game_completed_native_ad_size", "levels_game_native_ad_size",
        "sudoku_game_completed_native_ad_size", "sudoku_game_native_ad_size",
    )

    @Test
    fun sizeKeysAreStable() {
        assertEquals(sizeKeys[0], RemoteConfigKeys.HOME_NATIVE_AD_SIZE)
        assertEquals(sizeKeys[1], RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE)
        assertEquals(sizeKeys[2], RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE)
        assertEquals(sizeKeys[3], RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE)
        assertEquals(sizeKeys[4], RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE)
    }

    @Test
    fun sizeDefaultsMapMatchesPerPlacementShippedSizes() {
        val d = RemoteConfigParser.defaults()
        assertEquals("small", d[RemoteConfigKeys.HOME_NATIVE_AD_SIZE])
        assertEquals("xsmall", d[RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE])
        assertEquals("xsmall", d[RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE])
        assertEquals("small", d[RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE])
        assertEquals("small", d[RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE])
        sizeKeys.forEach { assertTrue(it, it in d) }
    }

    @Test
    fun sizeValuesParseCaseInsensitiveAndTrimmed() {
        val c = parse(
            RemoteConfigKeys.HOME_NATIVE_AD_SIZE to " BANNER ",
            RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE to "Small",
            RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE to "banner",
            RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE to "XSMALL",
            RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE to "banner",
        )
        assertEquals(NativeAdSize.BANNER, c.homeNativeAdSize)
        assertEquals(NativeAdSize.SMALL, c.levelsGameNativeAdSize)
        assertEquals(NativeAdSize.BANNER, c.sudokuGameNativeAdSize)
        assertEquals(NativeAdSize.XSMALL, c.levelsCompleteNativeAdSize)
        assertEquals(NativeAdSize.BANNER, c.sudokuCompleteNativeAdSize)
        val p = c.toAdPolicyConfig()
        assertEquals(NativeAdSize.BANNER, p.levelsHomeNativeSize)
        assertEquals(NativeAdSize.SMALL, p.levelsGameNativeSize)
        assertEquals(NativeAdSize.BANNER, p.sudokuGameNativeSize)
        assertEquals(NativeAdSize.XSMALL, p.levelsCompleteNativeSize)
        assertEquals(NativeAdSize.BANNER, p.sudokuCompleteNativeSize)
    }

    @Test
    fun blankOrUnknownSizeFallsBackToThatPlacementsDefault() {
        for (bad in listOf("", "  ", "large", "x small", "bannerr", "true", "1")) {
            val c = RemoteConfigParser.parse { if (it in sizeKeys) bad else null }
            assertEquals("'$bad'", AppRemoteConfig(), c)
        }
    }

    @Test
    fun oneSizeKeyChangesOnlyItsOwnPlacement() {
        val d = AdPolicyConfig()
        fun p(key: String) = parse(key to "banner").toAdPolicyConfig()
        assertEquals(d.copy(levelsHomeNativeSize = NativeAdSize.BANNER), p(RemoteConfigKeys.HOME_NATIVE_AD_SIZE))
        assertEquals(d.copy(levelsGameNativeSize = NativeAdSize.BANNER), p(RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE))
        assertEquals(d.copy(sudokuGameNativeSize = NativeAdSize.BANNER), p(RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE))
        assertEquals(d.copy(levelsCompleteNativeSize = NativeAdSize.BANNER), p(RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE))
        assertEquals(d.copy(sudokuCompleteNativeSize = NativeAdSize.BANNER), p(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE))
    }

    @Test
    fun keysAreSnakeCase() {
        val snake = Regex("^[a-z][a-z0-9_]*$")
        assertTrue(RemoteConfigParser.defaults().keys.all { snake.matches(it) })
    }
}
