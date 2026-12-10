package com.tm.meow.sudoku.puzzle.ui.preload

/**
 * Thread-safe size-bounded LRU (access order). Pure Kotlin so it is unit tested; [sizeOf] supplies the cost of one value
 * (bytes for bitmaps). A value bigger than the whole budget is never stored.
 */
class SizedLruCache<K : Any, V : Any>(
    val maxSize: Long,
    private val sizeOf: (V) -> Int,
) {
    private val map = LinkedHashMap<K, V>(16, 0.75f, true)
    private var size = 0L

    @Synchronized
    fun get(key: K): V? = map[key]

    /** Stores [value] (replacing any previous one), evicting least-recently-used entries to fit. False = too big, not stored. */
    @Synchronized
    fun put(key: K, value: V): Boolean {
        val cost = sizeOf(value).toLong()
        if (cost > maxSize) return false
        map.put(key, value)?.let { size -= sizeOf(it) }
        size += cost
        trimLocked(maxSize)
        return true
    }

    /** Stores only when [key] is absent. True = now present. */
    @Synchronized
    fun putIfAbsent(key: K, value: V): Boolean = map.containsKey(key) || put(key, value)

    @Synchronized
    fun containsKey(key: K): Boolean = map.containsKey(key)

    /** Evicts least-recently-used entries until the total cost is <= [bytes]. */
    @Synchronized
    fun trimTo(bytes: Long) = trimLocked(bytes.coerceAtLeast(0L))

    @Synchronized
    fun clear() {
        map.clear()
        size = 0L
    }

    @Synchronized
    fun currentSize(): Long = size

    @Synchronized
    fun count(): Int = map.size

    private fun trimLocked(limit: Long) {
        val it = map.entries.iterator()
        while (size > limit && it.hasNext()) {
            val e = it.next()
            size -= sizeOf(e.value)
            it.remove()
        }
    }
}
