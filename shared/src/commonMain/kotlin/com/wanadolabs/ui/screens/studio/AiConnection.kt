package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings

/**
 * The AI Lab Studio uses: WanadoLabs AI in this release, kept on this device, and the model that
 * draws card pictures. There is nothing for the learner to set up.
 */
class AiConnection(private val prefs: PreferencesManager) {
    var settings by mutableStateOf(AiSettings.load(prefs))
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

    /** Keeps [next] on this device. A new provider brings its own picture model. */
    fun save(next: AiSettings) {
        if (next.preset != settings.preset) pictureModel = next.preset.pictureModel
        next.save(prefs)
        settings = next
    }

    /** Remembers [pictureModel] on this device, once it is used to draw. */
    fun rememberPictureModel() {
        prefs.putString(PICTURE_MODEL_KEY, pictureModel)
    }

    private companion object {
        const val PICTURE_MODEL_KEY = "ai.pictureModel"
    }
}
