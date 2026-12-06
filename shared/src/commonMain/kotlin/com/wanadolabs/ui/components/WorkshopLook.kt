package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.theme.Ink
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_hint_any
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
 * next lab, and what Lab Studio suggests asking for in it. A workshop this version of the app does
 * not know is [Unknown].
 */
enum class WorkshopLook(
    val fieldId: String,
    /** The workshop's name in the app's words; null for [Unknown], which goes by its catalog's. */
    private val ownTitle: StringResource?,
    /** The workshop's object; null for [Unknown], which has no picture. */
    val powered: PoweredIllustration?,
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
    /** The picture on the workshop's Chapter 0 safety card; null for none. */
    val safetyArt: Illustration? = null,
    /** The badge a finished lab in this workshop earns, on its result card. */
    val badge: Illustration = Illustration.Badge,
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
        safetyArt = Illustration.SafetyElectronics,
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
        safetyArt = Illustration.SafetyHardware,
        badge = Illustration.HardwareBadge,
    ),
    /**
     * A workshop added on the server after this version of the app: its catalog title on a neutral
     * tint, no picture, and no suggestions that belong to another workshop.
     */
    Unknown(
        "",
        null,
        null,
        Ink.surfaceMuted,
        studioHint = Res.string.studio_hint_any,
        studioIdeas = emptyList(),
    );

    /** The workshop's object as a still picture, or null when it has none. */
    val illustration: Illustration?
        get() = powered?.illustration

    /** The workshop's name: the app's own words, or [catalogTitle] for an [Unknown] workshop. */
    @Composable
    fun title(catalogTitle: String): String = ownTitle?.let { stringResource(it) } ?: catalogTitle

    companion object {
        /**
         * The look of the workshop with catalogue id [id]. Labs made in Lab Studio carry their
         * workshop's id from the server, so an id this version of the app does not know (a workshop
         * added later) is possible: it is shown as [Unknown] rather than failing the whole list.
         */
        fun forField(id: String): WorkshopLook =
            entries.firstOrNull { it != Unknown && it.fieldId == id } ?: Unknown
    }
}
