package com.wanadolabs.ui.components

import androidx.compose.ui.graphics.Color
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.theme.Ink
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_computer
import wanadolabs.shared.generated.resources.artwork_electronics

/**
 * How a workshop looks wherever it appears (Home, the sidebar, Lab Studio, Profile): its name, its
 * object (which switches on where there is room to show it) and its tint.
 */
enum class WorkshopLook(
    val fieldId: String,
    val title: StringResource,
    val powered: PoweredIllustration,
    val tint: Color,
) {
    Electronics(
        ElectronicsField.ID,
        Res.string.artwork_electronics,
        PoweredIllustration.ElectronicsWorkshop,
        Ink.canvasWarm,
    ),
    Hardware(
        HardwareField.ID,
        Res.string.artwork_computer,
        PoweredIllustration.Computer,
        Ink.mintLight,
    );

    /** The workshop's object as a still picture. */
    val illustration: Illustration
        get() = powered.illustration

    companion object {
        /**
         * The look of the workshop with catalogue id [id]. Labs made in Lab Studio carry their
         * workshop's id from the server, so an id this version of the app does not know (a workshop
         * added later) is possible: it is shown as Electronics, the first workshop, rather than
         * failing the whole list.
         */
        fun forField(id: String): WorkshopLook =
            entries.firstOrNull { it.fieldId == id } ?: Electronics
    }
}

/** The catalogue id of the Build a PC workshop. */
@Deprecated("Use HardwareField.ID", ReplaceWith("HardwareField.ID"))
const val HARDWARE_FIELD = HardwareField.ID

/** The catalogue id of the Electronics workshop. */
@Deprecated("Use ElectronicsField.ID", ReplaceWith("ElectronicsField.ID"))
const val ELECTRONICS_FIELD = ElectronicsField.ID
