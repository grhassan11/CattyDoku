package com.tm.meow.sudoku.puzzle.ui.screens.settings

import androidx.lifecycle.ViewModel
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsEvent
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsLogger
import com.tm.meow.sudoku.puzzle.domain.analytics.AnalyticsUserProps
import com.tm.meow.sudoku.puzzle.domain.usecase.GetAppLanguage
import com.tm.meow.sudoku.puzzle.domain.usecase.SetAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Language dialog outside Settings (Home shortcut). Same use cases and analytics as [SettingsViewModel], without its
 * "settings opened" event and settings observation.
 */
@HiltViewModel
class LanguageViewModel @Inject constructor(
    private val getAppLanguage: GetAppLanguage,
    private val setAppLanguage: SetAppLanguage,
    private val analytics: AnalyticsLogger,
) : ViewModel() {

    private val _languageTag = MutableStateFlow(getAppLanguage().tag)

    /** BCP-47 tag of the language in effect. */
    val languageTag: StateFlow<String> = _languageTag.asStateFlow()

    fun refresh() {
        _languageTag.value = getAppLanguage().tag
    }

    /** Dialog Confirm: apply + persist (platform recreates the activity). No-op when unchanged or unknown. */
    fun onLanguageConfirmed(tag: String) {
        val previous = _languageTag.value
        if (tag == previous) return
        val applied = try {
            setAppLanguage(tag)
        } catch (t: Throwable) {
            null // best effort: the old language stays
        } ?: return
        analytics.log(AnalyticsEvent.AppLanguageChanged(previous, applied.tag))
        analytics.setUserProperty(AnalyticsUserProps.APP_LANGUAGE, applied.tag)
        _languageTag.value = applied.tag
    }
}
