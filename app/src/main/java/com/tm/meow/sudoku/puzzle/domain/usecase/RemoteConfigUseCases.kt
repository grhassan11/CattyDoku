package com.tm.meow.sudoku.puzzle.domain.usecase

import com.tm.meow.sudoku.puzzle.domain.config.RemoteConfigRepository

/**
 * Kick a background Remote Config fetch + activate. Returns immediately; never blocks or extends the splash.
 * Not consent-gated (UMP gates ads only). A failed fetch keeps the cached / in-app default values.
 */
class RefreshRemoteConfig(
    private val repository: RemoteConfigRepository,
) {
    operator fun invoke() {
        repository.refresh()
    }
}
