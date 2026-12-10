package com.tm.meow.sudoku.puzzle.domain.sudoku.repository

/** Persisted TOTAL Sudoku win count across ALL tiers (drives the win interstitial cadence). Survives restarts. */
interface SudokuWinCounterRepository {
    /** Atomically adds one win and returns the new total (>= 1). */
    suspend fun incrementAndGet(): Int
}
