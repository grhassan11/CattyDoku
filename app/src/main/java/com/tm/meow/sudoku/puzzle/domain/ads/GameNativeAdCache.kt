package com.tm.meow.sudoku.puzzle.domain.ads

import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.billing.NoAdsRemoved
import com.tm.meow.sudoku.puzzle.domain.usecase.AdPlacement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * App-scoped holder (one per process) for ONE preloaded native ad per game placement AND size, so the game screen binds instantly.
 * Pure Kotlin; the SDK is behind [NativeAdHandle]. Policy gates (consent, Remove Ads, switches, offline) live in the
 * use cases that call [preload]; this class only owns lifetime:
 *  - the key is (placement, [NativeAdSize]): an ad held for one size is never handed to a slot of another size (a size change
 *    destroys the stale entry on the next [preload] / [take]);
 *  - no age expiry (removed on purpose): a held ad is handed over whatever its age;
 *  - [take] hands the ad over (caller owns + destroys it) and removes it: an ad is never bound twice;
 *  - preloads run one at a time ([loadMutex]) so the shared native unit never has two cache loads in flight;
 *  - a failed preload is retried ONCE after [retryDelayMs], then it stops until the next [preload] call (screen entry);
 *  - Remove Ads (or [clear]) destroys every held ad and drops in-flight results.
 */
class GameNativeAdCache(
    private val scope: CoroutineScope,
    adsRemoved: AdsRemovedRepository = NoAdsRemoved,
    private val retryDelayMs: Long = RETRY_DELAY_MS,
) {
    private data class Key(val placement: AdPlacement, val size: NativeAdSize)

    private val lock = Any()
    private val entries = HashMap<Key, NativeAdHandle>()
    private val inFlight = HashMap<Key, Job>()
    private val loadMutex = Mutex()
    private var generation = 0

    // Declared after the fields it touches (the collector may run inline on an immediate dispatcher).
    init {
        scope.launch { adsRemoved.adsRemoved.collect { removed -> if (removed) clear() } }
    }

    /** Held ad for ([placement], [size]) or null. Removes it from the cache (the caller owns + destroys it). A held ad of another size is destroyed. */
    fun take(placement: AdPlacement, size: NativeAdSize = DEFAULT_SIZE): NativeAdHandle? {
        val (hit, stale) = synchronized(lock) {
            val key = Key(placement, size)
            val hit = entries.remove(key)
            hit to removeOtherSizes(placement, size)
        }
        stale.forEach { it.destroy() }
        return hit
    }

    /** Suspends until the in-flight preload for ([placement], [size]) (if any) finishes. Returns at once when none. */
    suspend fun awaitPreload(placement: AdPlacement, size: NativeAdSize = DEFAULT_SIZE) {
        val job = synchronized(lock) { inFlight[Key(placement, size)] }
        job?.join()
    }

    /**
     * Start loading an ad for ([placement], [size]) via [load] unless one is held or one is already loading. A failed load is
     * retried once after [retryDelayMs] (inside the same job). [load] must apply its own gates and return null when gated / no fill.
     * Held ads of the same placement but another size are destroyed first. Never throws.
     */
    fun preload(placement: AdPlacement, size: NativeAdSize = DEFAULT_SIZE, load: suspend () -> NativeAdHandle?) {
        val key = Key(placement, size)
        var stale: List<NativeAdHandle> = emptyList()
        val job = synchronized(lock) {
            stale = removeOtherSizes(placement, size)
            if (entries[key] != null) return@synchronized null
            if (inFlight[key]?.isActive == true) return@synchronized null
            val gen = generation
            scope.launch(start = CoroutineStart.LAZY) { run(key, gen, load) }.also { inFlight[key] = it }
        }
        stale.forEach { it.destroy() }
        job?.start() // outside the lock: an immediate dispatcher runs the body inline
    }

    /** Caller holds [lock]. Removes + returns held ads of [placement] whose size differs from [keep]. */
    private fun removeOtherSizes(placement: AdPlacement, keep: NativeAdSize): List<NativeAdHandle> {
        val out = ArrayList<NativeAdHandle>(0)
        val it = entries.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.key.placement == placement && e.key.size != keep) {
                out += e.value
                it.remove()
            }
        }
        return out
    }

    private suspend fun run(key: Key, gen: Int, load: suspend () -> NativeAdHandle?) {
        val self = currentCoroutineContext()[Job]
        try {
            suspend fun attempt(): NativeAdHandle? = try {
                loadMutex.withLock { load() }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null
            }
            var handle = attempt()
            if (handle == null) {
                delay(retryDelayMs) // single retry; the mutex is free meanwhile
                handle = attempt()
            }
            store(key, gen, handle)
        } finally {
            synchronized(lock) { if (inFlight[key] === self) inFlight.remove(key) }
        }
    }

    private fun store(key: Key, gen: Int, handle: NativeAdHandle?) {
        var stale: NativeAdHandle? = null
        synchronized(lock) {
            if (handle == null) {
                // both attempts failed: nothing stored, the next preload() call (screen entry) tries again
            } else if (gen != generation) {
                stale = handle // cleared (Remove Ads) while loading
            } else {
                stale = entries.put(key, handle)
            }
        }
        stale?.destroy()
    }

    /** Destroy every held ad, cancel in-flight preloads and forget failures. Safe to call repeatedly. */
    fun clear() {
        val (held, loading) = synchronized(lock) {
            generation++
            val h = entries.values.toList()
            val l = inFlight.values.toList()
            entries.clear()
            inFlight.clear()
            h to l
        }
        loading.forEach { it.cancel() }
        held.forEach { it.destroy() }
    }

    companion object {
        /** Delay before the single retry of a failed preload. */
        const val RETRY_DELAY_MS = 2_000L

        /** Key size when a caller does not pass one (tests / legacy call sites). Production call sites always pass the RC size. */
        private val DEFAULT_SIZE = NativeAdSize.SMALL
    }
}
