package com.tm.meow.sudoku.puzzle.domain.billing

/**
 * What the player owns on the ads-removal side. "Ads removed" = monthlyActive OR foreverOwned (see [EntitlementPolicy.isAdsRemoved]).
 */
data class Entitlement(
    val monthlyActive: Boolean = false,
    val foreverOwned: Boolean = false,
) {
    companion object {
        val NONE = Entitlement()
    }
}

/**
 * Pure entitlement rules. Source of truth = Play query ([derive]); the DataStore cache only answers before / without
 * billing. Forever AND monthly are trusted until a successful query says otherwise (no offline expiry).
 */
object EntitlementPolicy {
    /** Entitlement from a FULL purchase list. Only PURCHASED counts: PENDING / unspecified never grant. */
    fun derive(purchases: List<StorePurchase>): Entitlement {
        var monthly = false
        var forever = false
        for (p in purchases) {
            if (p.status != PurchaseStatus.PURCHASED) continue
            for (id in p.productIds) {
                when (ShopProduct.fromId(id)) {
                    ShopProduct.REMOVE_ADS_MONTHLY -> monthly = true
                    ShopProduct.REMOVE_ADS_FOREVER -> forever = true
                    else -> Unit
                }
            }
        }
        return Entitlement(monthlyActive = monthly, foreverOwned = forever)
    }

    /** Add a partial update (a purchase event) to what is already known: never removes. */
    fun merge(current: Entitlement, update: Entitlement): Entitlement = Entitlement(
        monthlyActive = current.monthlyActive || update.monthlyActive,
        foreverOwned = current.foreverOwned || update.foreverOwned,
    )

    /** True when ads must be suppressed right now, given the (possibly cached) entitlement. */
    fun isAdsRemoved(e: Entitlement): Boolean = e.foreverOwned || e.monthlyActive
}
