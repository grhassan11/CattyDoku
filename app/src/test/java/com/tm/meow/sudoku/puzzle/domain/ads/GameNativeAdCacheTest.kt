package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.Entitlement
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import com.tm.meow.sudoku.puzzle.domain.usecase.FakeTimeProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private class CacheHandle : NativeAdHandle {
    var destroyed = false
    override fun destroy() {
        destroyed = true
    }
}

private class ToggleAdsRemoved : AdsRemovedRepository {
    override val adsRemoved = MutableStateFlow(false)
    override val entitlement: StateFlow<Entitlement> = MutableStateFlow(Entitlement.NONE)
    override suspend fun apply(entitlement: Entitlement) = Unit
}

class GameNativeAdCacheTest {
    private val time = FakeTimeProvider(now = 1_000_000L)
    private val adsRemoved = ToggleAdsRemoved()
    private val cache = GameNativeAdCache(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), adsRemoved)
    private val levels = AdPlacement.LEVELS_GAME
    private val sudoku = AdPlacement.SUDOKU_GAME

    private var loads = 0
    private val made = mutableListOf<CacheHandle>()
    private suspend fun okLoad(): NativeAdHandle? {
        loads++
        return CacheHandle().also { made += it }
    }

    @Test
    fun takeHandsTheAdOverExactlyOnce() = runTest {
        cache.preload(levels) { okLoad() }
        val first = cache.take(levels)
        assertSame(made[0], first)
        assertNull("take-once", cache.take(levels))
        assertFalse("ownership moved to the caller, cache must not destroy it", made[0].destroyed)
    }

    @Test
    fun placementsAreIndependent() = runTest {
        cache.preload(levels) { okLoad() }
        assertNull(cache.take(sudoku))
        assertNotNull(cache.take(levels))
    }

    @Test
    fun freshEntryIsNotReloaded() = runTest {
        cache.preload(levels) { okLoad() }
        cache.preload(levels) { okLoad() }
        assertEquals(1, loads)
    }

    @Test
    fun heldEntryNeverExpiresByAge() = runTest {
        cache.preload(levels) { okLoad() }
        time.now += 24 * 60 * 60 * 1000L
        assertSame(made[0], cache.take(levels))
        assertFalse(made[0].destroyed)
    }

    @Test
    fun failedPreloadRetriesOnceThenStopsUntilNextPreloadCall() = runTest {
        val quick = GameNativeAdCache(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), adsRemoved, retryDelayMs = 0L)
        var calls = 0
        quick.preload(levels) { calls++; null }
        assertEquals("first load + exactly one retry", 2, calls)
        quick.preload(levels) { calls++; null } // next screen entry: allowed again, no throttle window
        assertEquals(4, calls)
    }

    @Test
    fun retrySucceedingStoresTheAd() = runTest {
        val quick = GameNativeAdCache(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), adsRemoved, retryDelayMs = 0L)
        var calls = 0
        quick.preload(levels) { calls++; if (calls == 1) null else okLoad() }
        assertEquals(2, calls)
        assertSame(made[0], quick.take(levels))
    }

    @Test
    fun clearDestroysEveryHeldAd() = runTest {
        cache.preload(levels) { okLoad() }
        cache.preload(sudoku) { okLoad() }
        cache.clear()
        assertTrue(made.all { it.destroyed })
        assertNull(cache.take(levels))
        assertNull(cache.take(sudoku))
    }

    @Test
    fun removeAdsPurchaseDestroysHeldAds() = runTest {
        cache.preload(levels) { okLoad() }
        adsRemoved.adsRemoved.value = true
        assertTrue(made[0].destroyed)
        assertNull(cache.take(levels))
    }

    @Test
    fun adArrivingAfterClearIsDestroyed() = runTest {
        val gate = CompletableDeferred<Unit>()
        // NonCancellable: the SDK still delivers an ad after the preload job was cancelled.
        cache.preload(levels) { withContext(NonCancellable) { gate.await(); okLoad() } }
        cache.clear()
        gate.complete(Unit)
        assertEquals(1, made.size)
        assertTrue("late ad destroyed, never cached", made[0].destroyed)
        assertNull(cache.take(levels))
    }

    @Test
    fun preloadsAreSerialized() = runTest {
        val gate = CompletableDeferred<Unit>()
        var sudokuStarted = false
        cache.preload(levels) { gate.await(); okLoad() }
        cache.preload(sudoku) { sudokuStarted = true; okLoad() }
        assertFalse("second load waits for the first (shared native unit)", sudokuStarted)
        gate.complete(Unit)
        assertTrue(sudokuStarted)
        assertNotNull(cache.take(levels))
        assertNotNull(cache.take(sudoku))
    }

    @Test
    fun awaitPreloadReturnsOnceTheInFlightLoadSettles() = runTest {
        val gate = CompletableDeferred<Unit>()
        cache.preload(levels) { gate.await(); okLoad() }
        val waiter = launch { cache.awaitPreload(levels) }
        assertTrue(waiter.isActive)
        gate.complete(Unit)
        waiter.join()
        assertNotNull(cache.take(levels))
    }
}
