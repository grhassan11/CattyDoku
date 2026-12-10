package com.tm.meow.sudoku.puzzle.domain.config

import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicyConfig
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.engine.DifficultyCurve

/** Remote Config key names. STABLE: they are the contract with the Firebase console. */
object RemoteConfigKeys {
    /** Native under the bottom navigation (Store, Home, Streak, Sudoku, Settings). Replaces `level_home_native_ad_show` (removed from v2.1). */
    const val HOME_NATIVE_AD_SHOW = "home_native_ad_show"
    const val LEVELS_GAME_NATIVE_AD_SHOW = "levels_game_native_ad_show"
    const val SUDOKU_GAME_NATIVE_AD_SHOW = "sudoku_game_native_ad_show"
    const val LEVELS_GAME_COMPLETED_NATIVE_AD_SHOW = "levels_game_completed_native_ad_show"
    const val SUDOKU_GAME_COMPLETED_NATIVE_AD_SHOW = "sudoku_game_completed_native_ad_show"
    const val SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_SHOW = "sudoku_game_completed_interstitial_ad_show"
    const val LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW = "levels_game_completed_interstitial_ad_show"
    const val SUDOKU_GAME_RESTARTED_INTERSTITIAL_AD_SHOW ="sudoku_game_restarted_interstitial_ad_show"
    const val LEVELS_GAME_RESTARTED_INTERSTITIAL_AD_SHOW = "levels_game_restarted_interstitial_ad_show"
    const val LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW = "levels_gameplay_back_button_interstitial_ad_show"
    const val SUDOKU_GAME_BACK_INTERSTITIAL_AD_SHOW = "sudoku_game_back_interstitial_ad_show"
    const val SUDOKU_GAME_BOOSTERS_REWARDED_AD_SHOW = "sudoku_game_boosters_rewarded_ad_show"
    const val LEVELS_GAME_BOOSTERS_REWARDED_AD_SHOW = "levels_game_boosters_rewarded_ad_show"
    const val LEVELS_GAME_REVIVE_REWARDED_AD_SHOW = "levels_game_revive_rewarded_ad_show"
    const val SUDOKU_GAME_REVIVE_REWARDED_AD_SHOW = "sudoku_game_revive_rewarded_ad_show"

    /** Kill switch for streak milestone rewards (amounts are hardcoded, never remote). */
    const val STREAK_REWARDS_ENABLED = "streak_rewards_enabled"

    /** Kill switch for the evening streak-at-risk notification. */
    const val STREAK_REMINDER_ENABLED = "streak_reminder_enabled"

    /** Kill switch for the daily 20:00 notification. */
    const val DAILY_REMINDER_ENABLED = "daily_reminder_enabled"

    /** App-wide inner (resume) app-open kill switch. Splash app-open is unaffected. */
    const val APP_OPEN_AD_SHOW = "app_open_ad_show"

    /** Kill switch for the FIRST-session splash app-open (Home never reached yet). Later launches use [SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW]. */
    const val SPLASH_APP_OPEN_AD_SHOW = "splash_app_open_ad_show"

    /** Kill switch for the splash app-open on every LATER-session launch (Home reached before). */
    const val SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW = "splash_later_session_app_open_ad_show"

    /** Levels win interstitial from Level 11 on: N = show on levels divisible by N (1 = every level). Number, default 1. */
    const val LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY = "levels_game_completed_interstitial_ad_frequency"

    /** Levels 1..10 win interstitial: comma-separated level numbers that show an ad, e.g. "2,4,6,8,10". String. */
    const val LEVELS_GAME_FIRST_10_LEVELS_COMPLETED_INTERSTITIAL_AD_FREQUENCY =
        "levels_game_first_10_levels_completed_interstitial_ad_frequency"

    /** Sudoku win interstitial cadence N (1 = every win). Number, default 1. Parsed only: Sudoku has no level number to apply it to yet. */
    const val SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY = "sudoku_game_completed_interstitial_ad_frequency"

    /** Levels 1..N get one forced 1-cell region (single colored block). 0 = off. Applies to levels not yet generated. */
    const val LEVELS_SINGLE_COLORED_BLOCK = "levels_single_colored_block"

    /**
     * Native placement slot SIZE. String: "small" (112dp native) | "xsmall" (88dp native) | "banner" (Adaptive Banner unit).
     * Case-insensitive; blank / unknown = that placement's shipped size (see [AdPolicyConfig]).
     */
    const val HOME_NATIVE_AD_SIZE = "home_native_ad_size"
    const val LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE = "levels_game_completed_native_ad_size"
    const val LEVELS_GAME_NATIVE_AD_SIZE = "levels_game_native_ad_size"
    const val SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE = "sudoku_game_completed_native_ad_size"
    const val SUDOKU_GAME_NATIVE_AD_SIZE = "sudoku_game_native_ad_size"
}

/**
 * Typed Remote Config snapshot. Defaults here ARE the in-app defaults (they equal the shipped ad policy), so a missing
 * or failing config changes nothing. Difficulty curve is deliberately NOT remote (puzzle determinism, generatorVersion);
 * the one exception is [levelsSingleColoredBlock] (only affects levels not yet in the puzzle cache).
 * No master ads switch: each surface has its own key.
 * Level-number cadence for the Levels win interstitial comes from the sheet (v2.1); there is no time-based cap.
 */
data class AppRemoteConfig(
    /** Native under the bottom navigation (remote `home_native_ad_show`). */
    val homeNativeAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val levelsGameNativeAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuGameNativeAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val levelsCompleteNativeAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuCompleteNativeAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuGameCompletedInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Levels / Daily win interstitial on/off (every win shows; no cadence). */
    val levelsGameCompletedInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuGameRestartedInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val levelsGameRestartedInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Interstitial on Levels / Daily gameplay back tap (remote key `levels_gameplay_back_button_interstitial_ad_show`). */
    val levelsGameplayBackButtonInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Interstitial on Sudoku gameplay back tap. */
    val sudokuGameBackInterstitialAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuGameBoostersRewardedAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val levelsGameBoostersRewardedAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val levelsGameReviveRewardedAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    val sudokuGameReviveRewardedAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Streak milestone rewards on/off. false hides the reward UI and refuses claims. */
    val streakRewardsEnabled: Boolean = true,
    /** Streak-at-risk evening notification on/off. false = nothing scheduled, nothing shown. */
    val streakReminderEnabled: Boolean = true,
    /** Daily 20:00 notification on/off. false = nothing scheduled, nothing shown. */
    val dailyReminderEnabled: Boolean = true,
    /** App-wide inner (resume) app-open on/off. false = no inner preload, no inner show (splash app-open unchanged). */
    val appOpenAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** First-session splash app-open on/off (first-session unit). */
    val splashAppOpenAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Later-sessions splash app-open on/off (later-session unit). */
    val splashLaterSessionAppOpenAdShow: Boolean = AdPolicyConfig.DEFAULT_SHOW,
    /** Levels win interstitial cadence from Level 11 on (1 = every level). */
    val levelsWinInterstitialFrequency: Int = AdPolicyConfig.DEFAULT_FREQUENCY,
    /** Levels 1..10 that show a win interstitial (raw comma list, parsed by [AdPolicyConfig]). */
    val levelsFirst10WinInterstitialLevels: String = AdPolicyConfig.DEFAULT_FIRST_10_LEVELS,
    /** Sudoku win interstitial cadence (parsed, not yet applied). */
    val sudokuWinInterstitialFrequency: Int = AdPolicyConfig.DEFAULT_FREQUENCY,
    /** Levels 1..N get the single colored block (forced 1-cell region), 0..500, 0 = off. Cached levels never change. */
    val levelsSingleColoredBlock: Int = DifficultyCurve.SINGLE_BLOCK_THROUGH_LEVEL,
    /** Native slot sizes (remote `*_native_ad_size`). Defaults = the sizes each placement shipped with. */
    val homeNativeAdSize: NativeAdSize = AdPolicyConfig.DEFAULT_HOME_NATIVE_SIZE,
    val levelsGameNativeAdSize: NativeAdSize = AdPolicyConfig.DEFAULT_GAME_NATIVE_SIZE,
    val sudokuGameNativeAdSize: NativeAdSize = AdPolicyConfig.DEFAULT_GAME_NATIVE_SIZE,
    val levelsCompleteNativeAdSize: NativeAdSize = AdPolicyConfig.DEFAULT_COMPLETE_NATIVE_SIZE,
    val sudokuCompleteNativeAdSize: NativeAdSize = AdPolicyConfig.DEFAULT_COMPLETE_NATIVE_SIZE,
) {
    /** Splash app-open allowed for this launch type: first session = `splash_app_open_ad_show`, later = `splash_later_session_app_open_ad_show`. */
    fun splashAppOpenEnabled(firstSession: Boolean): Boolean =
        if (firstSession) splashAppOpenAdShow else splashLaterSessionAppOpenAdShow

    fun toAdPolicyConfig(): AdPolicyConfig = AdPolicyConfig(
        levelsHomeNativeShow = homeNativeAdShow,
        levelsGameNativeShow = levelsGameNativeAdShow,
        sudokuGameNativeShow = sudokuGameNativeAdShow,
        levelsCompleteNativeShow = levelsCompleteNativeAdShow,
        sudokuCompleteNativeShow = sudokuCompleteNativeAdShow,
        levelsWinInterstitialShow = levelsGameCompletedInterstitialAdShow,
        sudokuWinInterstitialShow = sudokuGameCompletedInterstitialAdShow,
        levelsRestartInterstitialShow = levelsGameRestartedInterstitialAdShow,
        sudokuRestartInterstitialShow = sudokuGameRestartedInterstitialAdShow,
        levelsBackInterstitialShow = levelsGameplayBackButtonInterstitialAdShow,
        sudokuBackInterstitialShow = sudokuGameBackInterstitialAdShow,
        levelsBoostersRewardedShow = levelsGameBoostersRewardedAdShow,
        sudokuBoostersRewardedShow = sudokuGameBoostersRewardedAdShow,
        levelsReviveRewardedShow = levelsGameReviveRewardedAdShow,
        sudokuReviveRewardedShow = sudokuGameReviveRewardedAdShow,
        levelsWinInterstitialFrequency = levelsWinInterstitialFrequency,
        levelsFirst10WinInterstitialLevels = AdPolicyConfig.parseLevelList(levelsFirst10WinInterstitialLevels),
        sudokuWinInterstitialFrequency = sudokuWinInterstitialFrequency,
        levelsHomeNativeSize = homeNativeAdSize,
        levelsGameNativeSize = levelsGameNativeAdSize,
        sudokuGameNativeSize = sudokuGameNativeAdSize,
        levelsCompleteNativeSize = levelsCompleteNativeAdSize,
        sudokuCompleteNativeSize = sudokuCompleteNativeAdSize,
    )

    companion object {
        val SINGLE_COLORED_BLOCK_RANGE = 0..500

        /** Cadence N must be >= 1 (0 would divide by zero): out of range = default. */
        val FREQUENCY_RANGE = 1..1000
    }
}

/** Pure parsing of raw string values (blank / missing / malformed / out of range = in-app default). */
object RemoteConfigParser {

    fun parse(read: (String) -> String?): AppRemoteConfig {
        val d = AppRemoteConfig()
        return AppRemoteConfig(
            homeNativeAdShow = bool(read(RemoteConfigKeys.HOME_NATIVE_AD_SHOW), d.homeNativeAdShow),
            levelsGameNativeAdShow = bool(read(RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SHOW), d.levelsGameNativeAdShow),
            sudokuGameNativeAdShow = bool(read(RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SHOW), d.sudokuGameNativeAdShow),
            levelsCompleteNativeAdShow = bool(read(RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SHOW), d.levelsCompleteNativeAdShow),
            sudokuCompleteNativeAdShow = bool(read(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SHOW), d.sudokuCompleteNativeAdShow),
            sudokuGameCompletedInterstitialAdShow = bool(
                read(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_SHOW), d.sudokuGameCompletedInterstitialAdShow,
            ),
            levelsGameCompletedInterstitialAdShow = bool(
                read(RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW), d.levelsGameCompletedInterstitialAdShow,
            ),
            sudokuGameRestartedInterstitialAdShow = bool(
                read(RemoteConfigKeys.SUDOKU_GAME_RESTARTED_INTERSTITIAL_AD_SHOW), d.sudokuGameRestartedInterstitialAdShow,
            ),
            levelsGameRestartedInterstitialAdShow = bool(
                read(RemoteConfigKeys.LEVELS_GAME_RESTARTED_INTERSTITIAL_AD_SHOW), d.levelsGameRestartedInterstitialAdShow,
            ),
            levelsGameplayBackButtonInterstitialAdShow = bool(
                read(RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW), d.levelsGameplayBackButtonInterstitialAdShow,
            ),
            sudokuGameBackInterstitialAdShow = bool(
                read(RemoteConfigKeys.SUDOKU_GAME_BACK_INTERSTITIAL_AD_SHOW), d.sudokuGameBackInterstitialAdShow,
            ),
            sudokuGameBoostersRewardedAdShow = bool(
                read(RemoteConfigKeys.SUDOKU_GAME_BOOSTERS_REWARDED_AD_SHOW), d.sudokuGameBoostersRewardedAdShow,
            ),
            levelsGameBoostersRewardedAdShow = bool(
                read(RemoteConfigKeys.LEVELS_GAME_BOOSTERS_REWARDED_AD_SHOW), d.levelsGameBoostersRewardedAdShow,
            ),
            levelsGameReviveRewardedAdShow = bool(
                read(RemoteConfigKeys.LEVELS_GAME_REVIVE_REWARDED_AD_SHOW), d.levelsGameReviveRewardedAdShow,
            ),
            sudokuGameReviveRewardedAdShow = bool(
                read(RemoteConfigKeys.SUDOKU_GAME_REVIVE_REWARDED_AD_SHOW), d.sudokuGameReviveRewardedAdShow,
            ),
            streakRewardsEnabled = bool(read(RemoteConfigKeys.STREAK_REWARDS_ENABLED), d.streakRewardsEnabled),
            streakReminderEnabled = bool(read(RemoteConfigKeys.STREAK_REMINDER_ENABLED), d.streakReminderEnabled),
            dailyReminderEnabled = bool(read(RemoteConfigKeys.DAILY_REMINDER_ENABLED), d.dailyReminderEnabled),
            appOpenAdShow = bool(read(RemoteConfigKeys.APP_OPEN_AD_SHOW), d.appOpenAdShow),
            splashAppOpenAdShow = bool(read(RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW), d.splashAppOpenAdShow),
            splashLaterSessionAppOpenAdShow = bool(
                read(RemoteConfigKeys.SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW), d.splashLaterSessionAppOpenAdShow,
            ),
            levelsSingleColoredBlock = int(
                read(RemoteConfigKeys.LEVELS_SINGLE_COLORED_BLOCK), d.levelsSingleColoredBlock,
                AppRemoteConfig.SINGLE_COLORED_BLOCK_RANGE,
            ),
            levelsWinInterstitialFrequency = int(
                read(RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY), d.levelsWinInterstitialFrequency,
                AppRemoteConfig.FREQUENCY_RANGE,
            ),
            levelsFirst10WinInterstitialLevels = read(RemoteConfigKeys.LEVELS_GAME_FIRST_10_LEVELS_COMPLETED_INTERSTITIAL_AD_FREQUENCY)
                ?.takeIf { it.isNotBlank() } ?: d.levelsFirst10WinInterstitialLevels,
            sudokuWinInterstitialFrequency = int(
                read(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY), d.sudokuWinInterstitialFrequency,
                AppRemoteConfig.FREQUENCY_RANGE,
            ),
            homeNativeAdSize = NativeAdSize.parse(read(RemoteConfigKeys.HOME_NATIVE_AD_SIZE), d.homeNativeAdSize),
            levelsGameNativeAdSize = NativeAdSize.parse(read(RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE), d.levelsGameNativeAdSize),
            sudokuGameNativeAdSize = NativeAdSize.parse(read(RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE), d.sudokuGameNativeAdSize),
            levelsCompleteNativeAdSize = NativeAdSize.parse(
                read(RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE), d.levelsCompleteNativeAdSize,
            ),
            sudokuCompleteNativeAdSize = NativeAdSize.parse(
                read(RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE), d.sudokuCompleteNativeAdSize,
            ),
        )
    }

    /** In-app defaults as raw strings, for the Remote Config SDK's setDefaults. */
    fun defaults(): Map<String, String> {
        val d = AppRemoteConfig()
        return mapOf(
            RemoteConfigKeys.HOME_NATIVE_AD_SHOW to d.homeNativeAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SHOW to d.levelsGameNativeAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SHOW to d.sudokuGameNativeAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SHOW to d.levelsCompleteNativeAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SHOW to d.sudokuCompleteNativeAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_SHOW to d.sudokuGameCompletedInterstitialAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_SHOW to d.levelsGameCompletedInterstitialAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_RESTARTED_INTERSTITIAL_AD_SHOW to d.sudokuGameRestartedInterstitialAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_RESTARTED_INTERSTITIAL_AD_SHOW to d.levelsGameRestartedInterstitialAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAMEPLAY_BACK_BUTTON_INTERSTITIAL_AD_SHOW to d.levelsGameplayBackButtonInterstitialAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_BACK_INTERSTITIAL_AD_SHOW to d.sudokuGameBackInterstitialAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_BOOSTERS_REWARDED_AD_SHOW to d.sudokuGameBoostersRewardedAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_BOOSTERS_REWARDED_AD_SHOW to d.levelsGameBoostersRewardedAdShow.toString(),
            RemoteConfigKeys.LEVELS_GAME_REVIVE_REWARDED_AD_SHOW to d.levelsGameReviveRewardedAdShow.toString(),
            RemoteConfigKeys.SUDOKU_GAME_REVIVE_REWARDED_AD_SHOW to d.sudokuGameReviveRewardedAdShow.toString(),
            RemoteConfigKeys.STREAK_REWARDS_ENABLED to d.streakRewardsEnabled.toString(),
            RemoteConfigKeys.STREAK_REMINDER_ENABLED to d.streakReminderEnabled.toString(),
            RemoteConfigKeys.DAILY_REMINDER_ENABLED to d.dailyReminderEnabled.toString(),
            RemoteConfigKeys.APP_OPEN_AD_SHOW to d.appOpenAdShow.toString(),
            RemoteConfigKeys.SPLASH_APP_OPEN_AD_SHOW to d.splashAppOpenAdShow.toString(),
            RemoteConfigKeys.SPLASH_LATER_SESSION_APP_OPEN_AD_SHOW to d.splashLaterSessionAppOpenAdShow.toString(),
            RemoteConfigKeys.LEVELS_SINGLE_COLORED_BLOCK to d.levelsSingleColoredBlock.toString(),
            RemoteConfigKeys.LEVELS_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY to d.levelsWinInterstitialFrequency.toString(),
            RemoteConfigKeys.LEVELS_GAME_FIRST_10_LEVELS_COMPLETED_INTERSTITIAL_AD_FREQUENCY to d.levelsFirst10WinInterstitialLevels,
            RemoteConfigKeys.SUDOKU_GAME_COMPLETED_INTERSTITIAL_AD_FREQUENCY to d.sudokuWinInterstitialFrequency.toString(),
            RemoteConfigKeys.HOME_NATIVE_AD_SIZE to d.homeNativeAdSize.remoteValue,
            RemoteConfigKeys.LEVELS_GAME_NATIVE_AD_SIZE to d.levelsGameNativeAdSize.remoteValue,
            RemoteConfigKeys.SUDOKU_GAME_NATIVE_AD_SIZE to d.sudokuGameNativeAdSize.remoteValue,
            RemoteConfigKeys.LEVELS_GAME_COMPLETED_NATIVE_AD_SIZE to d.levelsCompleteNativeAdSize.remoteValue,
            RemoteConfigKeys.SUDOKU_GAME_COMPLETED_NATIVE_AD_SIZE to d.sudokuCompleteNativeAdSize.remoteValue,
        )
    }

    private fun bool(raw: String?, default: Boolean): Boolean = when (raw?.trim()?.lowercase()) {
        "true", "1", "t", "yes", "y", "on" -> true
        "false", "0", "f", "no", "n", "off" -> false
        else -> default
    }

    /** Out of range = default (not clamped): a typo like 9999 must not silently become a policy value. */
    private fun int(raw: String?, default: Int, range: IntRange): Int {
        val v = raw?.trim()?.toIntOrNull() ?: return default
        return if (v in range) v else default
    }
}
