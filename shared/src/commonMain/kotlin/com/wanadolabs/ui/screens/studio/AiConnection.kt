package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings

/**
 * The person's own AI as Lab Studio uses it: the connection kept on this device, the setup panel
 * that changes it, and the model that draws card pictures.
 */
class AiConnection(private val prefs: PreferencesManager) {
    var settings by mutableStateOf(AiSettings.load(prefs))
        private set

    /**
     * The setup panel is open. It stays out of the way until someone asks to create a lab without
     * an AI, or to change the one they have.
     */
    var panelOpen by mutableStateOf(false)
        private set

    /** "Create" was pressed before an AI was connected; creating continues as soon as one is. */
    var createAfterSetup by mutableStateOf(false)
        private set

    /**
     * The picture model for the connected AI, remembered on this device once it draws. WanadoLabs
     * AI's is fixed by its Worker, so one remembered for another provider is not used.
     */
    var pictureModel by
        mutableStateOf(
            prefs.getString(PICTURE_MODEL_KEY)?.takeIf {
                it.isNotBlank() && settings.preset != AiPreset.WANADOLABS
            } ?: settings.preset.pictureModel
        )

    fun openPanel() {
        panelOpen = true
    }

    /** "Create" without an AI: opens the panel, and creating goes on once one is connected. */
    fun setUpThenCreate() {
        createAfterSetup = true
        panelOpen = true
    }

    /** Closes the panel unchanged; a waiting "Create" is dropped. */
    fun closePanel() {
        panelOpen = false
        createAfterSetup = false
    }

    /**
     * Keeps [next] on this device and closes the panel. A new provider brings its own picture
     * model. The caller sends a waiting "Create" ([createAfterSetup]).
     */
    fun save(next: AiSettings) {
        if (next.preset != settings.preset) pictureModel = next.preset.pictureModel
        next.save(prefs)
        settings = next
        panelOpen = false
        createAfterSetup = false
    }

    /** Forgets the saved key and reopens the panel. */
    fun forgetKey() {
        AiSettings.forget(prefs)
        settings = AiSettings.load(prefs)
        panelOpen = true
    }

    /** Remembers [pictureModel] on this device, once it is used to draw. */
    fun rememberPictureModel() {
        prefs.putString(PICTURE_MODEL_KEY, pictureModel)
    }

    private companion object {
        const val PICTURE_MODEL_KEY = "ai.pictureModel"
    }
}
