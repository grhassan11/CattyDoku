package com.tm.meow.sudoku.puzzle.firebase

import com.tm.meow.sudoku.puzzle.di.DefaultDispatcher
import com.tm.meow.sudoku.puzzle.domain.billing.AdsRemovedRepository
import com.tm.meow.sudoku.puzzle.domain.usecase.UserPropsSync
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Refreshes GA4 user properties on app start, and again when the Remove Ads flag changes. Started from the Application. */
@Singleton
class UserPropsObserver @Inject constructor(
    private val adsRemoved: AdsRemovedRepository,
    private val userProps: UserPropsSync,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) {
    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            try {
                // Emits at once (startup sync). The flag reads false until its cache loads, so a payer is synced again.
                adsRemoved.adsRemoved.collect { userProps.sync() }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // best effort; the game view models sync again after each finished attempt
            }
        }
    }
}
