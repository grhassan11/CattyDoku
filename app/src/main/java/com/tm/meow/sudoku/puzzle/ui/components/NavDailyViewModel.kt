package com.tm.meow.sudoku.puzzle.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.engine.DailyRules
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveDailyStatus
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveStreakCalendar
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveStreakRewards
import com.tm.meow.sudoku.puzzle.domain.model.StreakRewardState
import com.tm.meow.sudoku.puzzle.ui.screens.home.DailyUi
import com.tm.meow.sudoku.puzzle.ui.screens.home.HomeUiMapper
import androidx.compose.runtime.Immutable
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Streak tab state on the bottom bar: current streak days + a claimable-reward dot. */
@Immutable
data class NavStreakUi(val count: Int = 0, val rewardPending: Boolean = false)

/**
 * Daily Challenge + streak state + tab analytics for the persistent bottom nav bar (activity-scoped, hosted by AppNavHost).
 * Same source and mapping as Home ([ObserveDailyStatus] + [HomeUiMapper.dailyUi]). [refresh] on screen start re-reads
 * "today" after a date change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NavDailyViewModel @Inject constructor(
    observeDailyStatus: ObserveDailyStatus,
    observeStreakCalendar: ObserveStreakCalendar,
    observeStreakRewards: ObserveStreakRewards,
    private val analytics: AnalyticsLogger,
) : ViewModel() {
    private val tick = MutableStateFlow(0)

    val daily: StateFlow<DailyUi> = tick
        .flatMapLatest { observeDailyStatus() }
        .map { HomeUiMapper.dailyUi(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyUi.Locked(DailyRules.UNLOCK_LEVEL))

    /** Same sources as the old Home streak chip (calendar current + claimable reward count). */
    val streak: StateFlow<NavStreakUi> = tick
        .flatMapLatest {
            combine(observeStreakCalendar(), observeStreakRewards()) { cal, rw: StreakRewardState ->
                NavStreakUi(cal.info.current.coerceAtLeast(0), rw.pendingCount > 0)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NavStreakUi())

    /** Sudoku / Levels tab tapped on the bar (AttemptMode value): same `home_mode_tab` event the Home and Sudoku screens used to log. */
    fun onModeTab(mode: String) {
        analytics.log(AnalyticsEvent.HomeModeTab(mode))
    }

    fun refresh() {
        tick.value += 1
    }
}
