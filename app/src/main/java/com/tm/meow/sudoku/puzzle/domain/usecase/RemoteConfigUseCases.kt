package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository
import kotlinx.coroutines.CancellationException

/**
 * Remote Config fetch + activate. Not consent-gated (UMP gates ads only). A failed fetch keeps the cached / in-app default values.
 *  - [invoke]: fire-and-forget, returns immediately (reconnect recovery, restored-back-stack fallback).
 *  - [await]: the splash path. Suspends until the fetch FINISHED; success or failure both mean "config ready". No app-side
 *    time limit. Fail-open: any error other than cancellation counts as ready.
 */
class RefreshRemoteConfig(
    private val repository: RemoteConfigRepository,
) {
    operator fun invoke() {
        repository.refresh()
    }

    suspend fun await() {
        try {
            repository.refreshAndAwait()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // fail open: defaults / cached values stay, config counts as ready
        }
    }
}
