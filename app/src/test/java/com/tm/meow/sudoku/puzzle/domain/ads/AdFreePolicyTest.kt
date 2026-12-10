package com.tm.meow.sudoku.puzzle.domain.ads

import org.junit.Assert.assertEquals
import org.junit.Test

class AdFreePolicyTest {

    // ---- app-open has no level gate ----

    private fun appOpenCtx() = AppOpenContext(
        coldStart = false,
        canRequestAds = true,
        sdkInitialized = true,
        fullScreenAdShowing = false,
        consentFormShowing = false,
        adAgeMs = 1_000L,
    )

    @Test
    fun appOpenHasNoLevelGate() {
        assertEquals(AppOpenDecision.Show, AppOpenPolicy.decide(appOpenCtx()))
    }
}
