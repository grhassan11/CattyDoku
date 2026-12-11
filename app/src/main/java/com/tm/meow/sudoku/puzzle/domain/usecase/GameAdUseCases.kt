package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.ads.AdFormat
import com.tm.meow.sudoku.puzzle.domain.ads.AdFreePolicy
import com.tm.meow.sudoku.puzzle.domain.ads.AdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.NoopAdLogger
import com.tm.meow.sudoku.puzzle.domain.ads.AdPolicySource
import com.tm.meow.sudoku.puzzle.domain.ads.AdSessionTracker
import com.tm.meow.sudoku.puzzle.domain.ads.AdSurfaces
import com.tm.meow.sudoku.puzzle.domain.ads.AdsSdkStatus
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedAdRepository
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedPlacement
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedResult
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.NoAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.consent.ConsentRepository
import com.tm.meow.sudoku.puzzle.domain.crash.CrashReporter
import com.tm.meow.sudoku.puzzle.domain.crash.NoopCrashReporter
import com.tm.meow.sudoku.puzzle.domain.network.AlwaysOnline
import com.tm.meow.sudoku.puzzle.domain.network.ConnectivityObserver
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.model.GameState
import com.tm.meow.sudoku.puzzle.domain.model.GameStatus
import com.tm.meow.sudoku.puzzle.domain.repository.AppFlagsRepository
import com.tm.meow.sudoku.puzzle.domain.repository.InventoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Game-screen ad use cases: rewarded (booster refill + lose revive) and the compact game-screen native slot (loaded by LoadNativeAd).
 * Rewarded and the game native slots have no early-level gate.
 */

/**
 * Which ad surfaces are live for the game screen. [screenLevel] = level on screen (0 = unknown / daily); the player's
 * last played level (persisted progress) is folded in with max(), so Daily can never show ads earlier than levels do.
 * Re-emits when consent, SDK init, the last played level or the rewarded preload state changes.
 */
class ObserveAdSurfaces(
    private val flags: AppFlagsRepository,
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val rewarded: RewardedAdRepository,
    private val nativeAds: NativeAdRepository,
    private val config: AdPolicySource,
    private val adsRemovedRepository: AdsRemovedRepository = NoAdsRemoved,
    private val logger: AdLogger = NoopAdLogger,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
) {
    operator fun invoke(screenLevel: Flow<Int>): Flow<AdSurfaces> =
        combine(
            flags.flags.map { it.lastPlayedLevel }.distinctUntilChanged(),
            screenLevel,
            combine(consent.state, adsRemovedRepository.adsRemoved, connectivity.isOnline) { c, removed, online -> Triple(c, removed, online) },
            sdk.isInitialized,
            combine(
                rewarded.loadState(RewardedPlacement.LEVELS_BOOSTERS),
                rewarded.loadState(RewardedPlacement.SUDOKU_BOOSTERS),
            ) { levelsLoad, sudokuLoad -> levelsLoad to sudokuLoad },
        ) { flagLevel, screen, consentAndRemoved, initialized, loads ->
            val load = loads.first
            val sudokuLoad = loads.second
            val consentState = consentAndRemoved.first
            val removed = consentAndRemoved.second
            val online = consentAndRemoved.third
            val level = maxOf(flagLevel, screen)
            val cfg = config.current() // one read per emission; re-evaluated on every upstream change
            // Game native slots (Levels + Sudoku): no level gate, Levels shows from Level 1. Remove Ads still suppresses them.
            val sudokuBase = consentState.canRequestAds && initialized
            // Rewarded: no early-level gate (Levels + Sudoku); only consent + SDK init + configured.
            val rewardedBase = sudokuBase && rewarded.isConfigured
            logger.log(
                "surfaces: level=$level canRequestAds=${consentState.canRequestAds} " +
                    "sdkInit=$initialized rewardedConfigured=${rewarded.isConfigured} boostersShow=${cfg.levelsBoostersRewardedShow} " +
                    "reviveShow=${cfg.levelsReviveRewardedShow} load=$load => levelsBoosters=${rewardedBase && cfg.levelsBoostersRewardedShow}",
            )
            AdSurfaces(
                playerLevel = level,
                levelsBoosters = rewardedBase && cfg.levelsBoostersRewardedShow,
                levelsRevive = rewardedBase && cfg.levelsReviveRewardedShow,
                sudokuBoosters = rewardedBase && cfg.sudokuBoostersRewardedShow,
                sudokuRevive = rewardedBase && cfg.sudokuReviveRewardedShow,
                levelsBoostersLoad = if (online) load else RewardedLoadState.OFFLINE,
                sudokuBoostersLoad = if (online) sudokuLoad else RewardedLoadState.OFFLINE,
                // Remove Ads suppresses the game native slots; rewarded is never suppressed (AdFreePolicy.isSuppressedByPurchase).
                levelsGameNative = sudokuBase && cfg.levelsGameNativeShow && nativeAds.isConfigured && online &&
                    !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                sudokuGameNative = sudokuBase && cfg.sudokuGameNativeShow && nativeAds.isConfigured && online &&
                    !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                levelsCompleteNative = sudokuBase && cfg.levelsCompleteNativeShow && nativeAds.isConfigured && online &&
                    !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                levelsCompleteNativeSlot = cfg.levelsCompleteNativeShow && !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                sudokuCompleteNative = sudokuBase && cfg.sudokuCompleteNativeShow && nativeAds.isConfigured && online &&
                    !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                sudokuCompleteNativeSlot = cfg.sudokuCompleteNativeShow && !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                levelsGameNativeSlot = cfg.levelsGameNativeShow && !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                sudokuGameNativeSlot = cfg.sudokuGameNativeShow && !AdFreePolicy.isSuppressedByPurchase(AdFormat.NATIVE_GAME, removed),
                levelsGameNativeSize = cfg.levelsGameNativeSize,
                sudokuGameNativeSize = cfg.sudokuGameNativeSize,
                levelsCompleteNativeSize = cfg.levelsCompleteNativeSize,
                sudokuCompleteNativeSize = cfg.sudokuCompleteNativeSize,
                adsRemoved = removed,
                online = online,
            )
        }.distinctUntilChanged()
}

/**
 * Start (or retry) the rewarded load of [RewardedPlacement] when policy allows (that placement's kill switch included).
 * NOT used by the app: no rewarded unit is requested ahead of time (every request comes from [ShowRewardedAd.awaitReady] on a tap).
 * Idempotent, never throws.
 */
class PreloadRewardedAd(
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val repository: RewardedAdRepository,
    private val config: AdPolicySource,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
    private val crash: CrashReporter = NoopCrashReporter,
) {
    operator fun invoke(playerLevel: Int, placement: RewardedPlacement) {
        try {
            if (!config.current().rewardedShowFor(placement) || !repository.isConfigured) return
            if (!connectivity.isOnline.value) return
            if (!consent.state.value.canRequestAds || !sdk.isInitialized.value) return
            repository.preload(placement)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // fail open, but report
            crash.recordNonFatal(t, "rewarded.preloadUc")
        }
    }
}

/**
 * Show the rewarded ad. Re-checks policy at the moment of the tap (kill switch, consent, SDK). Marks the
 * process full-screen-ad-showing while it runs (blocks app-open) and, when an ad actually showed, stamps the splash "already shown" guard
 * ([AdSessionTracker.recordRewardedShown]). Returns [RewardedResult.NOT_READY] when blocked.
 * The caller grants the reward on [RewardedResult.EARNED]; on [RewardedResult.NOT_READY] / [RewardedResult.FAILED] every caller still grants (shipped policy: a failed ad never blocks the reward); never on DISMISSED. Never throws (except cancellation).
 */
class ShowRewardedAd(
    private val consent: ConsentRepository,
    private val sdk: AdsSdkStatus,
    private val repository: RewardedAdRepository,
    private val tracker: AdSessionTracker,
    private val config: AdPolicySource,
    private val connectivity: ConnectivityObserver = AlwaysOnline,
) {
    suspend operator fun invoke(playerLevel: Int, placement: RewardedPlacement): RewardedResult {
        if (!config.current().rewardedShowFor(placement) || !repository.isConfigured) return RewardedResult.NOT_READY
        if (!connectivity.isOnline.value) return RewardedResult.NOT_READY // offline: never attempt a load or show
        if (!consent.state.value.canRequestAds || !sdk.isInitialized.value) return RewardedResult.NOT_READY
        return try {
            tracker.fullScreenAdShowing = true
            val result = try {
                repository.show(placement)
            } catch (e: CancellationException) {
                // Cancelled while the ad may still be on screen: the repository clears the flag from the SDK
                // dismiss / show-failed callback (or immediately if no ad was ever shown). Do not clear it here.
                throw e
            } catch (t: Throwable) {
                tracker.fullScreenAdShowing = false
                throw t
            }
            tracker.fullScreenAdShowing = false
            if (result == RewardedResult.EARNED || result == RewardedResult.DISMISSED) tracker.recordRewardedShown()
            result
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            RewardedResult.FAILED
        }
    }

    /**
     * Request-on-tap (booster + revive): make sure [placement]'s ad is loaded. READY returns true at once; otherwise
     * start the load ([RewardedAdRepository.retryNow]) and wait for READY or FAILED. Revive: one retry after [RETRY_DELAY_MS] if the
     * first load fails. Boosters: exactly ONE request per tap, no retry. The whole wait is capped at [LOAD_TIMEOUT_MS].
     * False on failure, timeout, offline, or policy block: nothing shown (the caller decides: the shipped policy grants the reward).
     * Cancellable: cancelling only ever drops the wait (no ad is on screen yet). Never throws (except cancellation).
     */
    suspend fun awaitReady(placement: RewardedPlacement): Boolean {
        if (!config.current().rewardedShowFor(placement) || !repository.isConfigured) return false
        if (!connectivity.isOnline.value) return false
        if (!consent.state.value.canRequestAds || !sdk.isInitialized.value) return false
        return try {
            withTimeoutOrNull(LOAD_TIMEOUT_MS) { loadWithOneRetry(placement) } == true
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            false
        }
    }

    private suspend fun loadWithOneRetry(placement: RewardedPlacement): Boolean {
        val state = repository.loadState(placement)
        var retried = false
        while (true) {
            var s = state.value
            if (s == RewardedLoadState.READY && repository.isAdAvailable(placement)) return true
            // FAILED / IDLE / stale READY: the tap forces a (re)load, no throttle. No-op while LOADING.
            if (s != RewardedLoadState.LOADING) {
                repository.retryNow(placement)
                s = state.value
            }
            if (s == RewardedLoadState.LOADING) s = state.first { it != RewardedLoadState.LOADING }
            when (s) {
                RewardedLoadState.READY -> return repository.isAdAvailable(placement)
                RewardedLoadState.FAILED -> {
                    if (retried || placement.isBooster) return false // boosters: one request per tap, never a second
                    retried = true
                    delay(RETRY_DELAY_MS)
                }
                else -> return false // IDLE (gated) / OFFLINE
            }
        }
    }

    companion object {
        /** Cap for the tap-time load wait (loading dialog), retry included. */
        const val LOAD_TIMEOUT_MS = 8_000L

        /** Pause before the single retry after a failed tap-time load. */
        const val RETRY_DELAY_MS = 2_000L
    }
}

/** Reward: +[amount] of a [Booster] into persistent inventory (the source of truth for charges). */
class GrantBoosterReward(private val inventory: InventoryRepository) {
    suspend operator fun invoke(booster: Booster, amount: Int = 1) {
        if (amount > 0) inventory.add(booster, amount)
    }
}

/**
 * Reward: revive a lost game with one life (+1 fish) so the level continues. Only a LOST state revives; anything else
 * returns null (no-op). Board, undo history, score inputs and charges are kept.
 */
class ReviveGame {
    operator fun invoke(state: GameState): GameState? =
        if (state.status == GameStatus.LOST) state.copy(hearts = REVIVE_HEARTS, status = GameStatus.PLAYING) else null

    companion object {
        const val REVIVE_HEARTS = 1
    }
}
