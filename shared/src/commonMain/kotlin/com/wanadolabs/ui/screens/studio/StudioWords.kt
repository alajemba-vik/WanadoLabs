package com.wanadolabs.ui.screens.studio

import com.wanadolabs.data.model.SavedLabPart
import com.wanadolabs.studio.AuthorStep
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.components.UiText
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_status_fixing
import wanadolabs.shared.generated.resources.studio_status_reading
import wanadolabs.shared.generated.resources.studio_status_testing
import wanadolabs.shared.generated.resources.studio_status_writing
import wanadolabs.shared.generated.resources.studio_summary_default
import wanadolabs.shared.generated.resources.studio_too_large_lab
import wanadolabs.shared.generated.resources.studio_too_large_picture
import wanadolabs.shared.generated.resources.studio_too_long_blurb
import wanadolabs.shared.generated.resources.studio_too_long_title

/** One line of the Studio conversation. */
class StudioMessage(val fromPerson: Boolean, val text: UiText, val isError: Boolean = false)

/** What the lab author is doing, in words for Studio's working line. */
internal suspend fun AuthorStep.words(): UiText =
    when (this) {
        is AuthorStep.Reading -> UiText.Resource(Res.string.studio_status_reading, workshopTitle)
        AuthorStep.Writing -> UiText.Resource(Res.string.studio_status_writing)
        // UiText has no plural form, so the count is put into words here.
        is AuthorStep.Fixing ->
            UiText.Plain(
                getPluralString(
                    Res.plurals.studio_status_fixing,
                    problems,
                    problems,
                    attempt,
                    LabAuthor.MAX_ATTEMPTS,
                )
            )
        AuthorStep.Testing -> UiText.Resource(Res.string.studio_status_testing)
    }

/** The AI's one-line description of the lab, or a plain one when it wrote none. */
internal suspend fun AuthoredLab.summaryWords(): String = summary.ifBlank {
    getString(Res.string.studio_summary_default)
}

/** Why a lab couldn't be saved when this part is longer than the labs database accepts. */
internal fun SavedLabPart.saveRefusal(): UiText =
    when (this) {
        SavedLabPart.TITLE -> UiText.Resource(Res.string.studio_too_long_title, maxLength)
        SavedLabPart.BLURB -> UiText.Resource(Res.string.studio_too_long_blurb, maxLength)
        SavedLabPart.PICTURE -> UiText.Resource(Res.string.studio_too_large_picture)
        SavedLabPart.LAB_FILE -> UiText.Resource(Res.string.studio_too_large_lab)
    }

/**
 * What the AI is asked to draw for a lab called [name] about [about]. An AI prompt, not UI text.
 */
internal fun picturePrompt(name: String, about: String): String =
    "A warm, friendly illustration for a hands-on learning lab called \"$name\". $about " +
        "Show the real objects involved, as tactile miniatures on a workbench, softly " +
        "lit, with a plain warm background. No text, letters or numbers."
