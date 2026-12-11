package com.tm.meow.sudoku.puzzle.domain.startup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashTimingTest {

    private fun proceed(elapsed: Long, consent: Boolean, warm: Boolean, returning: Boolean, config: Boolean = true) =
        SplashTiming.shouldProceed(elapsed, consent, config, warm, returning)

    @Test
    fun firstLaunchWaitsForMinimumEvenWhenEverythingIsDone() {
        assertFalse(proceed(0, consent = true, warm = true, returning = false))
        assertFalse(proceed(SplashTiming.MIN_FIRST_MS - 1, true, true, false))
        assertTrue(proceed(SplashTiming.MIN_FIRST_MS, true, true, false))
    }

    @Test
    fun returningLaunchProceedsAfterShortBeat() {
        assertFalse(proceed(SplashTiming.MIN_RETURNING_MS - 1, true, true, true))
        assertTrue(proceed(SplashTiming.MIN_RETURNING_MS, true, true, true))
        assertTrue(SplashTiming.MIN_RETURNING_MS < SplashTiming.MIN_FIRST_MS)
    }

    @Test
    fun neverProceedsWithoutConsentAtAnyElapsedTime() {
        assertFalse(proceed(SplashTiming.MIN_FIRST_MS, consent = false, warm = true, returning = false))
        assertFalse(proceed(SplashTiming.MAX_MS * 10, consent = false, warm = true, returning = true))
        assertFalse(proceed(SplashTiming.MAX_MS * 10, consent = false, warm = false, returning = false))
    }

    @Test
    fun neverProceedsWithoutConfigAtAnyElapsedTime() {
        assertFalse(proceed(SplashTiming.MIN_FIRST_MS, consent = true, warm = true, returning = false, config = false))
        assertFalse(proceed(SplashTiming.MAX_MS * 10, consent = true, warm = true, returning = true, config = false))
        assertFalse(proceed(SplashTiming.MAX_MS * 10, consent = true, warm = false, returning = false, config = false))
        assertTrue(proceed(SplashTiming.MIN_FIRST_MS, consent = true, warm = true, returning = false, config = true))
    }

    @Test
    fun configAndConsentBothRequired() {
        assertFalse(proceed(SplashTiming.MAX_MS, consent = false, warm = true, returning = true, config = false))
        assertFalse(proceed(SplashTiming.MAX_MS, consent = false, warm = true, returning = true, config = true))
    }

    @Test
    fun adBudgetIsTheFullTwelveSeconds() {
        assertTrue(SplashTiming.MAX_MS == 12_000L)
    }

    @Test
    fun warmUpIsOptionalAfterItsOwnCap() {
        assertFalse(proceed(SplashTiming.WARM_CAP_MS - 1, consent = true, warm = false, returning = true))
        assertTrue(proceed(SplashTiming.WARM_CAP_MS, consent = true, warm = false, returning = true))
    }

    @Test
    fun capsAreOrdered() {
        assertTrue(SplashTiming.MIN_FIRST_MS < SplashTiming.WARM_CAP_MS)
        assertTrue(SplashTiming.WARM_CAP_MS < SplashTiming.MAX_MS)
    }

    @Test
    fun backgroundOrConsentFormTicksAreNotCounted() {
        assertTrue(SplashTiming.countedTickMs(foregroundAfterTick = true, consentFormShowing = false) == SplashTiming.TICK_MS)
        assertTrue(SplashTiming.countedTickMs(foregroundAfterTick = false, consentFormShowing = false) == 0L)
        assertTrue(SplashTiming.countedTickMs(foregroundAfterTick = true, consentFormShowing = true) == 0L)
    }

    @Test
    fun adWaitConstantsMatchTheSpec() {
        assertTrue(SplashTiming.AD_CHECK_MS == 1_000L)
        assertTrue(SplashTiming.AD_RETRY_DELAY_MS == 2_000L)
        assertTrue(SplashTiming.CLOSE_RECOVERY_MS == 1_000L)
        assertTrue(SplashTiming.AD_CHECK_MS % SplashTiming.AD_SUB_TICK_MS == 0L)
    }
}
