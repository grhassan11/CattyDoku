package com.tm.meow.sudoku.puzzle.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.domain.usecase.ObserveProfile
import com.tm.meow.sudoku.puzzle.domain.usecase.SetAvatar
import com.tm.meow.sudoku.puzzle.domain.usecase.SetUsername
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Player profile state + edits. null = not loaded yet (first emission also stores the random defaults once). */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    observeProfile: ObserveProfile,
    private val setAvatar: SetAvatar,
    private val setUsername: SetUsername,
) : ViewModel() {
    val profile: StateFlow<PlayerProfile?> = observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onSelectAvatar(id: Int) {
        viewModelScope.launch { setAvatar(id) }
    }

    fun onSaveUsername(raw: String) {
        viewModelScope.launch { setUsername(raw) }
    }
}
