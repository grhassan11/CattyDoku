package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** Opaque loaded native ad. The SDK object lives behind it; the UI adapter (ui/ads) binds it to a view. */
interface NativeAdHandle {
    /** Release the SDK ad. Idempotent. Call exactly when the ad leaves the screen for good. */
    fun destroy()
}

/** Native ad SDK boundary. Impl lives in data/ads. */
interface NativeAdRepository {
    /**
     * False when this build can never serve a native ad (SDK not initialized, placeholder unit ID). Cheap, no I/O.
     * Default true so test fakes need not override it.
     */
    val isConfigured: Boolean get() = true

    /** Emits [isConfigured] again whenever it may have changed (SDK init finishes after the screen started). */
    val configuredChanges: Flow<Boolean> get() = flowOf(isConfigured)

    /** One native ad, or null (SDK not ready, placeholder ID, no fill, timeout). Never throws. */
    suspend fun load(): NativeAdHandle?

    /** Same as [load] but with the placement's own ad unit. Default = [load] (fakes / single-unit impls). */
    suspend fun load(placement: AdPlacement): NativeAdHandle? = load()

    /**
     * Adaptive Banner (banner unit) for a placement whose RC size is [NativeAdSize.BANNER]. Same gates as [load]. Null = not
     * ready / placeholder id / no fill. Never throws. Default null (fakes / impls without banner support).
     */
    suspend fun loadBanner(placement: AdPlacement): NativeAdHandle? = null
}

/**
 * Home native slot lifecycle.
 * [Hidden] slot switched off (remote kill switch or Remove Ads purchase): no slot at all.
 * [Loading] waiting for an ad (request in flight, or offline / no consent / SDK not ready): slot reserved, UI shows a skeleton.
 * [Loaded] ad ready. [Failed] no fill / timeout: slot STAYS reserved with the skeleton (retried later by the owner).
 */
sealed interface NativeAdSlotState {
    data object Hidden : NativeAdSlotState
    data object Loading : NativeAdSlotState
    data class Loaded(val ad: NativeAdHandle) : NativeAdSlotState
    data object Failed : NativeAdSlotState

    /** True while the fixed-height bottom slot occupies layout space (skeleton or real ad): everything except [Hidden]. */
    val reservesSlot: Boolean get() = this !is Hidden
}

/** Whether `MobileAds.initialize` has been called (after UMP allowed ads). Shared by native + app-open. */
interface AdsSdkStatus {
    val isInitialized: StateFlow<Boolean>
}
