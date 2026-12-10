package com.tm.meow.sudoku.puzzle.domain.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementPolicyTest {

    @Test
    fun noPurchasesMeansNothing() {
        val e = EntitlementPolicy.derive(emptyList())
        assertFalse(e.monthlyActive)
        assertFalse(e.foreverOwned)
        assertFalse(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun activeMonthlyRemovesAds() {
        val e = EntitlementPolicy.derive(listOf(purchase("remove_ads_monthly")))
        assertTrue(e.monthlyActive)
        assertFalse(e.foreverOwned)
        assertTrue(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun foreverRemovesAds() {
        val e = EntitlementPolicy.derive(listOf(purchase("remove_ads_forever")))
        assertTrue(e.foreverOwned)
        assertTrue(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun bothOwnedStillOneFlag() {
        val e = EntitlementPolicy.derive(listOf(purchase("remove_ads_monthly"), purchase("remove_ads_forever")))
        assertTrue(e.monthlyActive && e.foreverOwned)
        assertTrue(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun pendingNeverGrants() {
        val e = EntitlementPolicy.derive(
            listOf(
                purchase("remove_ads_forever", status = PurchaseStatus.PENDING),
                purchase("remove_ads_monthly", status = PurchaseStatus.UNSPECIFIED),
            ),
        )
        assertFalse(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun packsAndUnknownProductsDoNotGrantAdsRemoval() {
        val e = EntitlementPolicy.derive(listOf(purchase("cat_pack_50"), purchase("mystery")))
        assertFalse(EntitlementPolicy.isAdsRemoved(e))
    }

    @Test
    fun cachedMonthlyAndForeverNeverExpireOffline() {
        assertTrue(EntitlementPolicy.isAdsRemoved(Entitlement(foreverOwned = true)))
        assertTrue(EntitlementPolicy.isAdsRemoved(Entitlement(monthlyActive = true)))
    }

    @Test
    fun mergeOnlyAdds() {
        val current = Entitlement(monthlyActive = true, foreverOwned = false)
        val update = Entitlement(monthlyActive = false, foreverOwned = true)
        assertEquals(Entitlement(monthlyActive = true, foreverOwned = true), EntitlementPolicy.merge(current, update))
        assertEquals(current, EntitlementPolicy.merge(current, Entitlement.NONE))
    }
}
