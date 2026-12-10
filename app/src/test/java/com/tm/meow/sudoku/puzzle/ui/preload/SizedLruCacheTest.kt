package com.tm.meow.sudoku.puzzle.ui.preload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SizedLruCacheTest {
    private fun cache(max: Long) = SizedLruCache<Int, Int>(max) { it }

    @Test
    fun evictsLeastRecentlyUsedWhenOverBudget() {
        val c = cache(10)
        c.put(1, 4)
        c.put(2, 4)
        c.get(1) // 2 is now the eldest
        c.put(3, 4)
        assertEquals(4, c.get(1))
        assertNull(c.get(2))
        assertEquals(4, c.get(3))
        assertEquals(8L, c.currentSize())
    }

    @Test
    fun oversizedValueIsRejected() {
        val c = cache(10)
        assertFalse(c.put(1, 11))
        assertEquals(0, c.count())
    }

    @Test
    fun replacingKeyAdjustsSize() {
        val c = cache(10)
        c.put(1, 6)
        c.put(1, 2)
        assertEquals(2L, c.currentSize())
        assertEquals(1, c.count())
    }

    @Test
    fun putIfAbsentKeepsFirst() {
        val c = cache(10)
        assertTrue(c.putIfAbsent(1, 3))
        assertTrue(c.putIfAbsent(1, 5))
        assertEquals(3, c.get(1))
    }

    @Test
    fun trimToAndClear() {
        val c = cache(100)
        c.put(1, 30)
        c.put(2, 30)
        c.put(3, 30)
        c.trimTo(50)
        assertEquals(30L, c.currentSize())
        assertEquals(30, c.get(3))
        c.clear()
        assertEquals(0L, c.currentSize())
        assertEquals(0, c.count())
    }
}
