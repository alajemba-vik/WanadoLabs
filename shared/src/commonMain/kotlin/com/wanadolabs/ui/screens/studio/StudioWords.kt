package com.wanadolabs.ui.screens.studio

import com.wanadolabs.data.model.SavedLabPart
import com.wanadolabs.studio.AiException
import com.wanadolabs.studio.AiProblem
import com.wanadolabs.studio.AuthorStep
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.components.UiText
import io.ktor.http.encodeURLParameter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_ai_browser_blocked
import wanadolabs.shared.generated.resources.studio_ai_claude_declined
import wanadolabs.shared.generated.resources.studio_ai_claude_empty
import wanadolabs.shared.generated.resources.studio_ai_cut_off
import wanadolabs.shared.generated.resources.studio_ai_empty
import wanadolabs.shared.generated.resources.studio_ai_free_pictures_used_up
import wanadolabs.shared.generated.resources.studio_ai_free_used_up
import wanadolabs.shared.generated.resources.studio_ai_key_rejected
import wanadolabs.shared.generated.resources.studio_ai_model_not_found
import wanadolabs.shared.generated.resources.studio_ai_model_not_found_detail
import wanadolabs.shared.generated.resources.studio_ai_no_answer
import wanadolabs.shared.generated.resources.studio_ai_no_picture
import wanadolabs.shared.generated.resources.studio_ai_no_working_lab
import wanadolabs.shared.generated.resources.studio_ai_ollama_unreachable
import wanadolabs.shared.generated.resources.studio_ai_request_failed
import wanadolabs.shared.generated.resources.studio_ai_service_failed
import wanadolabs.shared.generated.resources.studio_ai_service_failed_detail
import wanadolabs.shared.generated.resources.studio_ai_too_many_requests
import wanadolabs.shared.generated.resources.studio_ai_unreachable
import wanadolabs.shared.generated.resources.studio_status_fixing
import wanadolabs.shared.generated.resources.studio_status_reading
import wanadolabs.shared.generated.resources.studio_status_testing
import wanadolabs.shared.generated.resources.studio_status_writing
import wanadolabs.shared.generated.resources.studio_summary_default
import wanadolabs.shared.generated.resources.studio_too_large_lab
import wanadolabs.shared.generated.resources.studio_too_large_picture
import wanadolabs.shared.generated.resources.studio_too_long_blurb
import wanadolabs.shared.generated.resources.studio_too_long_title

/**
 * One line of the Studio conversation. [featureRequest] is the learner's request when the AI
 * couldn't make it into a lab: the line then offers to email it to the creator.
 */
class StudioMessage(
    val fromPerson: Boolean,
    val text: UiText,
    val isError: Boolean = false,
    val featureRequest: String? = null,
)

/** Where feature requests go: the address on the privacy policy and in Settings. */
private const val CREATOR_EMAIL = "alaje.vik@gmail.com"

/** The longest request quoted in a feature-request email, to keep the link short. */
private const val REQUEST_IN_EMAIL = 1_500

/** An email to the creator with [subject], and [body] holding the learner's request. */
internal fun featureRequestUri(subject: String, body: String): String =
    "mailto:$CREATOR_EMAIL?subject=${subject.encodeURLParameter()}" +
        "&body=${body.encodeURLParameter()}"

/** What a feature-request email quotes of [request]. */
internal fun requestInEmail(request: String): String = request.take(REQUEST_IN_EMAIL)

/** What the lab author is doing, in words for Studio's working line. */
internal fun AuthorStep.words(): UiText =
    when (this) {
        is AuthorStep.Reading -> UiText.Resource(Res.string.studio_status_reading, workshopTitle)
        AuthorStep.Writing -> UiText.Resource(Res.string.studio_status_writing)
        is AuthorStep.Fixing ->
            UiText.Plural(
                Res.plurals.studio_status_fixing,
                problems,
                problems,
                attempt,
                LabAuthor.MAX_ATTEMPTS,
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
 * Why a Studio call failed: the AI's problem in words, otherwise the error's own message, otherwise
 * [fallback].
 */
internal fun Throwable.problemWords(fallback: StringResource): UiText =
    if (this is AiException) words() else UiText.of(this, fallback)

/** What went wrong with the person's AI. The provider's own explanation is kept where it helps. */
private fun AiException.words(): UiText {
    val explained = detail.isNotBlank()
    // Every failed HTTP reply carries its status; only the statuses below are shown.
    val code = status ?: 0
    return when (problem) {
        AiProblem.CLAUDE_DECLINED -> UiText.Resource(Res.string.studio_ai_claude_declined)
        AiProblem.CLAUDE_EMPTY_ANSWER -> UiText.Resource(Res.string.studio_ai_claude_empty)
        AiProblem.CUT_OFF -> UiText.Resource(Res.string.studio_ai_cut_off)
        AiProblem.NO_ANSWER -> UiText.Resource(Res.string.studio_ai_no_answer)
        AiProblem.EMPTY_ANSWER -> UiText.Resource(Res.string.studio_ai_empty)
        AiProblem.NO_PICTURE -> UiText.Resource(Res.string.studio_ai_no_picture)
        AiProblem.OLLAMA_UNREACHABLE -> UiText.Resource(Res.string.studio_ai_ollama_unreachable)
        AiProblem.UNREACHABLE -> UiText.Resource(Res.string.studio_ai_unreachable)
        AiProblem.BROWSER_CALLS_BLOCKED -> UiText.Resource(Res.string.studio_ai_browser_blocked)
        AiProblem.KEY_REJECTED -> UiText.Resource(Res.string.studio_ai_key_rejected)
        AiProblem.MODEL_NOT_FOUND ->
            if (explained) UiText.Resource(Res.string.studio_ai_model_not_found_detail, detail)
            else UiText.Resource(Res.string.studio_ai_model_not_found)
        AiProblem.TOO_MANY_REQUESTS -> UiText.Resource(Res.string.studio_ai_too_many_requests)
        AiProblem.FREE_LIMIT_REACHED -> UiText.Resource(Res.string.studio_ai_free_used_up)
        AiProblem.FREE_PICTURES_USED_UP ->
            if (explained) UiText.Plain(detail)
            else UiText.Resource(Res.string.studio_ai_free_pictures_used_up)
        AiProblem.SERVICE_FAILED ->
            if (explained) UiText.Resource(Res.string.studio_ai_service_failed_detail, code, detail)
            else UiText.Resource(Res.string.studio_ai_service_failed, code)
        AiProblem.REQUEST_FAILED ->
            if (explained) UiText.Plain(detail)
            else UiText.Resource(Res.string.studio_ai_request_failed, code)
        // The checker's findings ([detail]) stay in the exception's message for logs: a learner
        // can't act on them.
        AiProblem.NO_WORKING_LAB -> UiText.Resource(Res.string.studio_ai_no_working_lab)
    }
}

/**
 * What the AI is asked to draw for a lab called [name] about [about]. An AI prompt, not UI text.
 */
internal fun picturePrompt(name: String, about: String): String =
    "A warm, friendly illustration for a hands-on learning lab called \"$name\". $about " +
        "Show the real objects involved, as tactile miniatures on a workbench, softly " +
        "lit, with a plain warm background. No text, letters or numbers."
