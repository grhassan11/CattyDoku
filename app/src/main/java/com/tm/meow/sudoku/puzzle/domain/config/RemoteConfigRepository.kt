package com.tm.meow.sudoku.puzzle.domain.config

/**
 * Remote Config boundary.
 *
 * [current] returns the latest ACTIVATED values (in-app defaults when nothing was ever fetched). It is cached, but the
 * cache is replaced when a fetch activates, so a late fetch applies to the NEXT read in the same session (B+C).
 * Consumers must read once per decision (never capture a value). [refresh] is fire-and-forget (own scope, own time
 * budget, never throws).
 */
interface RemoteConfigRepository {
    fun current(): AppRemoteConfig
    fun refresh()

    /**
     * [refresh], then suspend until that fetch + activate has FINISHED (success or failure: both mean "config ready").
     * Joins a fetch already in flight; returns at once when a fetch already succeeded this process. No app-side time limit.
     * Default = fire-and-forget [refresh] (returns at once) for adapters with no completion signal.
     */
    suspend fun refreshAndAwait() {
        refresh()
    }
}

/** Firebase not configured: in-app defaults forever. */
object NoopRemoteConfigRepository : RemoteConfigRepository {
    override fun current(): AppRemoteConfig = AppRemoteConfig()
    override fun refresh() = Unit
}
