package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository

/**
 * Kick a background Remote Config fetch + activate. Returns immediately; never blocks or extends the splash.
 * Not consent-gated (UMP gates ads only). A failed fetch keeps the cached / in-app default values.
 */
class RefreshRemoteConfig(
    private val repository: RemoteConfigRepository,
    private val online: () -> Boolean = { true },
) {
    operator fun invoke() {
        repository.refresh()
    }

    /**
     * Splash variant (B): not awaited while offline (no pointless wait). Bounded by [timeoutMs]; the
     * fetch result activates into [RemoteConfigRepository.current]. Returns true when fresh values are active. Never throws.
     */
    suspend fun awaitFirst(timeoutMs: Long): Boolean {
        if (!online()) {
            repository.refresh() // offline: still arm the single-flight attempt, but do not wait
            return false
        }
        return try {
            repository.refreshAndAwait(timeoutMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            false
        }
    }
}
