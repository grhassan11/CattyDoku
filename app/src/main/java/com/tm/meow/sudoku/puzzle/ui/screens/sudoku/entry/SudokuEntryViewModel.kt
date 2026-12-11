package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.NoopAnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.domain.sudoku.usecase.GetActiveSudokuElapsed
import com.tm.meow.sudoku.puzzle.domain.sudoku.usecase.ObserveSudokuProgress
import com.tm.meow.sudoku.puzzle.domain.sudoku.usecase.ResetActiveSudokuGame
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Sudoku entry (difficulty cards, each with its own PLAY). The tier last played is kept in [SavedStateHandle] (survives rotation + process death)
 * and drives the stats card + CONTINUE. A locked PLAY never changes it; it emits [SudokuEntryEvent.Locked]. The saved timer of the selected tier is
 * re-read on every emission and on [refresh] (Room may not re-emit when only the save's elapsed time changed).
 */
@HiltViewModel
class SudokuEntryViewModel @Inject constructor(
    observeProgress: ObserveSudokuProgress,
    private val resetActiveGame: ResetActiveSudokuGame,
    private val activeElapsed: GetActiveSudokuElapsed,
    private val savedState: SavedStateHandle,
    private val analytics: AnalyticsLogger = NoopAnalyticsLogger,
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val confirmNew = MutableStateFlow(false)
    private val eventChannel = Channel<SudokuEntryEvent>(Channel.BUFFERED)
    val events: Flow<SudokuEntryEvent> = eventChannel.receiveAsFlow()

    private var latest: SudokuEntryUiState = SudokuEntryUiMapper.map(
        SudokuEntryUiMapper.emptyStatuses(), SudokuTier.EASY, null,
    )

    val state: StateFlow<SudokuEntryUiState> = combine(
        observeProgress(),
        savedState.getStateFlow(KEY_TIER, SudokuTier.EASY.name),
        refreshTick,
        confirmNew,
    ) { statuses, requested, _, confirm ->
        val selected = SudokuEntryUiMapper.resolveSelected(statuses, SudokuTier.entries.firstOrNull { it.name == requested })
        val hasSave = statuses.firstOrNull { it.tier == selected }?.hasActiveGame == true
        val elapsed = if (hasSave) elapsedOf(selected) else null
        SudokuEntryUiMapper.map(statuses, selected, elapsed).copy(confirmNewGame = confirm && hasSave)
    }
        .map { it.also { s -> latest = s } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), latest)

    private suspend fun elapsedOf(tier: SudokuTier): Long? = try {
        activeElapsed(tier)
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        null
    }

    /** Call on screen start: re-read the saved timer after returning from a game. */
    fun refresh() {
        refreshTick.value += 1
    }

    /**
     * PLAY on a difficulty card: starts a NEW game at [tier]. The tier becomes the selected one (its stats + saved game drive the
     * stats card and CONTINUE). A locked tier only emits [SudokuEntryEvent.Locked] (the UI disables its button, this is a guard).
     * A tier with a saved game asks before discarding it ([onConfirmNewGame] / [onDismissConfirm]).
     */
    fun onPlay(tier: SudokuTier) {
        val row = latest.rows.firstOrNull { it.tier == tier } ?: return
        analytics.log(AnalyticsEvent.SudokuCardTap(tier.name.lowercase()))
        val required = row.requiredTier
        if (row.locked && required != null) {
            analytics.log(AnalyticsEvent.SudokuTierSelect(tier.name.lowercase(), true))
            eventChannel.trySend(SudokuEntryEvent.Locked(tier, required, row.winsNeeded, row.winsHave))
            return
        }
        analytics.log(AnalyticsEvent.SudokuTierSelect(tier.name.lowercase(), false))
        analytics.log(AnalyticsEvent.SudokuNewGame(tier.name.lowercase(), row.hasActiveGame))
        savedState[KEY_TIER] = tier.name
        if (row.hasActiveGame) {
            confirmNew.value = true
        } else {
            eventChannel.trySend(SudokuEntryEvent.OpenGame(tier, resume = false))
        }
    }

    /** CONTINUE on any tier card that has a saved game (saves are per tier). Default = the selected tier. */
    fun onContinue(tier: SudokuTier = latest.selected) {
        val row = latest.rows.firstOrNull { it.tier == tier } ?: return
        if (row.locked || !row.hasActiveGame) return
        analytics.log(AnalyticsEvent.SudokuContinue(tier.name.lowercase()))
        savedState[KEY_TIER] = tier.name
        eventChannel.trySend(SudokuEntryEvent.OpenGame(tier, resume = true))
    }

    fun onConfirmNewGame() {
        val tier = latest.selected
        confirmNew.value = false
        viewModelScope.launch {
            try {
                resetActiveGame(tier)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                return@launch // clear failed: keep the save, stay on the picker
            }
            eventChannel.send(SudokuEntryEvent.OpenGame(tier, resume = false))
        }
    }

    fun onDismissConfirm() {
        confirmNew.value = false
    }

    private companion object {
        const val KEY_TIER = "sudoku_entry_tier"
    }
}
