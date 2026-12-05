package com.wanadolabs.ui.screens.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.repository.ContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ContentPhase {
    LOADING,
    OFFLINE,
    READY,
}

data class SplashUiState(
    val phase: ContentPhase = ContentPhase.LOADING,
    /** The workshops, once the catalog has loaded; the desktop sidebar lists them. */
    val fields: List<WorkshopInfo> = emptyList(),
    /** A first visit is welcomed with a short introduction before Home. */
    val onboardingSeen: Boolean = false,
) {
    /**
     * Where the introduction's "Start your first lab" leads: the first lab of the first workshop.
     */
    val firstLabId: String?
        get() = fields.firstOrNull()?.labs?.minByOrNull { it.order }?.id
}

/**
 * Getting the workshop ready: the catalog of workshops and labs, then updates to packs already on
 * the device.
 */
class SplashViewModel(
    private val content: ContentRepository,
    private val prefs: PreferencesManager,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            SplashUiState(onboardingSeen = prefs.getString(ONBOARDING_KEY) == ONBOARDING_SEEN)
        )
    val uiState: StateFlow<SplashUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(phase = ContentPhase.LOADING) }
        viewModelScope.launch {
            val ready = content.load()
            _uiState.update {
                it.copy(
                    phase = if (ready) ContentPhase.READY else ContentPhase.OFFLINE,
                    fields = content.catalog?.activeFields.orEmpty(),
                )
            }
            // Then, in the background, update packs the person already has, so updates never block
            // a lab.
            if (ready) content.updateInstalled()
        }
    }

    fun finishOnboarding() {
        prefs.putString(ONBOARDING_KEY, ONBOARDING_SEEN)
        _uiState.update { it.copy(onboardingSeen = true) }
    }

    private companion object {
        const val ONBOARDING_KEY = "onboarding.workshop.v1"
        const val ONBOARDING_SEEN = "seen"
    }
}
