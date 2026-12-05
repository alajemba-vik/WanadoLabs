package com.wanadolabs.ui.components

import androidx.compose.ui.graphics.Color
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.theme.Ink
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_hint_electronics
import wanadolabs.shared.generated.resources.studio_hint_hardware
import wanadolabs.shared.generated.resources.studio_idea_electronics_1
import wanadolabs.shared.generated.resources.studio_idea_electronics_2
import wanadolabs.shared.generated.resources.studio_idea_electronics_3
import wanadolabs.shared.generated.resources.studio_idea_hardware_1
import wanadolabs.shared.generated.resources.studio_idea_hardware_2
import wanadolabs.shared.generated.resources.studio_idea_hardware_3
import wanadolabs.shared.generated.resources.workshop_electronics
import wanadolabs.shared.generated.resources.workshop_hardware

/**
 * How a workshop looks wherever it appears (Home, the sidebar, Lab Studio, Profile): its name, its
 * object (which switches on where there is room to show it), its tint, how Home's hero shows its
 * next lab, and what Lab Studio suggests asking for in it.
 */
enum class WorkshopLook(
    val fieldId: String,
    val title: StringResource,
    val powered: PoweredIllustration,
    val tint: Color,
    /**
     * Home's hero is a whole studio scene ([ElectronicsHero]) rather than the workshop's object.
     * The scene is lilac, so the hero takes [heroTint] instead of the honey workshop tint.
     */
    val heroScene: Boolean = false,
    val heroTint: Color = tint,
    /** Lab Studio's example request for this workshop, shown in the empty request box. */
    val studioHint: StringResource,
    /** Three requests Lab Studio offers to start from in this workshop. */
    val studioIdeas: List<StringResource>,
) {
    Electronics(
        ElectronicsField.ID,
        Res.string.workshop_electronics,
        PoweredIllustration.ElectronicsWorkshop,
        Ink.canvasWarm,
        heroScene = true,
        heroTint = Ink.brandLight,
        studioHint = Res.string.studio_hint_electronics,
        studioIdeas =
            listOf(
                Res.string.studio_idea_electronics_1,
                Res.string.studio_idea_electronics_2,
                Res.string.studio_idea_electronics_3,
            ),
    ),
    Hardware(
        HardwareField.ID,
        Res.string.workshop_hardware,
        PoweredIllustration.Computer,
        Ink.mintLight,
        studioHint = Res.string.studio_hint_hardware,
        studioIdeas =
            listOf(
                Res.string.studio_idea_hardware_1,
                Res.string.studio_idea_hardware_2,
                Res.string.studio_idea_hardware_3,
            ),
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
