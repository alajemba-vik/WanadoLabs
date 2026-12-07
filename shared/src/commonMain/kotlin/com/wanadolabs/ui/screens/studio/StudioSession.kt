package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.bundledBytes
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.LabFileKey
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabTooLargeException
import com.wanadolabs.data.model.SavedLabPart
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.shrinkPicture
import com.wanadolabs.data.warnBeforeClosing
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.AiException
import com.wanadolabs.studio.AiProblem
import com.wanadolabs.studio.AuthorStep
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.studio.LabOutOfScope
import com.wanadolabs.ui.components.UiText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_draw_failed
import wanadolabs.shared.generated.resources.studio_error_generic
import wanadolabs.shared.generated.resources.studio_example_done
import wanadolabs.shared.generated.resources.studio_example_failed
import wanadolabs.shared.generated.resources.studio_example_not_shown
import wanadolabs.shared.generated.resources.studio_example_request
import wanadolabs.shared.generated.resources.studio_example_unavailable
import wanadolabs.shared.generated.resources.studio_fixed_in_tries
import wanadolabs.shared.generated.resources.studio_opened
import wanadolabs.shared.generated.resources.studio_out_of_scope_default
import wanadolabs.shared.generated.resources.studio_save_failed

/**
 * Lab Studio's state. It outlives the screen so a person can try a draft on the bench and come back
 * to the same conversation, the same lab and the same unsaved changes.
 */
class StudioSession(
    prefs: PreferencesManager,
    private val userLabs: UserLabsRepository,
    private val author: LabAuthor,
    private val ai: AiClient,
) {
    /** The person's own AI, which writes the lab and can draw its picture. */
    val connection = AiConnection(prefs)

    var fieldId by mutableStateOf("")
    var request by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set

    /** What a long step is doing right now, or null to show a plain "working". */
    var status by mutableStateOf<UiText?>(null)
        private set

    var lab by mutableStateOf<AuthoredLab?>(null)
        private set

    /**
     * Moves on whenever a different lab, or none, is on screen: one the AI wrote or changed, the
     * recorded example, a saved lab opened, a fresh start. The screen shows each new one, and a
     * picture chosen for an earlier one is dropped (see [usePicture]).
     */
    var resultRevision by mutableStateOf(0L)
        private set

    /** The lab on screen came from the recorded example, not the person's own AI. */
    var example by mutableStateOf(false)
        private set

    /** Firestore id of the saved lab being edited, or blank for a new one. */
    var savedId by mutableStateOf("")
        private set

    private var changed by mutableStateOf(false)

    /** Whether the lab has changes not yet saved; on the web, closing the page then asks first. */
    var unsaved: Boolean
        get() = changed
        private set(value) {
            changed = value
            warnBeforeClosing(value)
        }

    /**
     * What the last save did, until the lab changes. A failed save leaves the lab [unsaved], so
     * [unsaved] tells the two outcomes apart.
     */
    var saveMessage by mutableStateOf<UiText?>(null)
        private set

    private val _messages = mutableStateListOf<StudioMessage>()
    /** The conversation so far, oldest first. */
    val messages: List<StudioMessage>
        get() = _messages

    // The lab's card, as the person wants it: their title, their description, their picture (base64
    // JPEG). Until they edit the title or description, those follow what the AI wrote.
    var title by mutableStateOf("")
        private set

    var blurb by mutableStateOf("")
        private set

    var picture by mutableStateOf("")
        private set

    private var titleEdited = false
    private var blurbEdited = false
    /** The AI is drawing the card picture. */
    var drawing by mutableStateOf(false)
        private set

    /**
     * Neither writing, saving nor drawing. Anything that replaces the lab on screen waits for this,
     * so a late answer or picture can't land on a different lab.
     */
    val idle: Boolean
        get() = !busy && !drawing

    var pictureError by mutableStateOf<UiText?>(null)
        private set

    fun rename(text: String) {
        title = text.take(TITLE_LENGTH)
        titleEdited = true
        changed()
    }

    fun describe(text: String) {
        blurb = text.take(SavedLabPart.BLURB.maxLength)
        blurbEdited = true
        changed()
    }

    /**
     * Uses a picture the person chose while [revision] was on screen; null when they closed the
     * picker without one. A picture that comes back after the lab changed, or while Studio is busy,
     * was chosen for another lab and is dropped.
     */
    fun usePicture(base64: String?, revision: Long) {
        if (revision == resultRevision && idle) showPicture(base64)
    }

    private fun showPicture(base64: String?) {
        if (base64 == null) return
        picture = base64
        pictureError = null
        changed()
    }

    fun removePicture() {
        picture = ""
        changed()
    }

    /** Asks the person's own AI to draw the card picture from the title and description. */
    suspend fun drawPicture() {
        val authored = lab ?: return
        if (!idle) return
        drawing = true
        pictureError = null
        try {
            connection.rememberPictureModel()
            val prompt =
                picturePrompt(
                    title.ifBlank { authored.spec.title },
                    blurb.ifBlank { authored.spec.learned },
                )
            val model = connection.pictureModel.trim()
            showPicture(shrinkPicture(ai.draw(connection.settings, model, prompt)))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            pictureError = error.problemWords(Res.string.studio_draw_failed)
        } finally {
            drawing = false
        }
    }

    /**
     * Types [text] into the request box a few letters at a time, as a person would, then clears it.
     */
    private suspend fun typeRequest(text: String) {
        text.chunked(TYPING_CHUNK).forEach {
            request += it
            delay(TYPING_PAUSE)
        }
        delay(EXAMPLE_SEND_PAUSE)
        request = ""
    }

    /**
     * Shows Lab Studio working without an AI: types a recorded request into the box, sends it, and
     * replays the recorded answer at the pace of a real run. The answer still goes through the real
     * checker and a full simulated run before it is shown, so what appears is exactly what Studio
     * would have accepted from an AI.
     */
    suspend fun playExample() {
        if (!idle) return
        startOver()
        example = true
        fieldId = ElectronicsField.ID
        busy = true
        try {
            typeRequest(getString(Res.string.studio_example_request))
            say(UiText.Resource(Res.string.studio_example_request), fromPerson = true)
            status = AuthorStep.Reading(author.workshopTitle(ElectronicsField.ID)).words()
            delay(EXAMPLE_READING)
            status = AuthorStep.Writing.words()
            delay(EXAMPLE_WRITING)
            val answer = bundledBytes(EXAMPLE_FILE).decodeToString()
            status = AuthorStep.Testing.words()
            delay(EXAMPLE_TESTING)
            val field = FieldRegistry.get(ElectronicsField.ID)
            if (field == null) {
                sayProblem(UiText.Resource(Res.string.studio_example_unavailable))
                return
            }
            val (json, problems) = LabAuthor.check(answer, field)
            if (json == null || problems.isNotEmpty()) {
                val firstProblem = problems.firstOrNull().orEmpty()
                sayProblem(UiText.Resource(Res.string.studio_example_failed, firstProblem))
                return
            }
            val result = AuthoredLab(parseLab(json), json, LabAuthor.summaryOf(answer), 1)
            lab = result
            title = result.spec.title
            blurb = result.spec.learned
            unsaved = true
            say(UiText.Resource(Res.string.studio_example_done, result.summaryWords()))
            publishDraft()
            resultRevision += 1
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            sayProblem(UiText.of(error, Res.string.studio_example_not_shown))
        } finally {
            busy = false
            status = null
        }
    }

    /** Sends the request to the person's AI: a new lab, or a change to the one on screen. */
    suspend fun send() {
        val text = request.trim()
        val settings = connection.settings
        if (text.isEmpty() || !idle || !settings.ready) return
        busy = true
        saveMessage = null
        say(UiText.Plain(text), fromPerson = true)
        val sent = _messages.last()
        request = ""
        try {
            val result = author.write(settings, fieldId, text, lab?.json) { status = it.words() }
            lab = result
            example = false
            if (!titleEdited) title = result.spec.title.take(TITLE_LENGTH)
            if (!blurbEdited) blurb = result.spec.learned.take(SavedLabPart.BLURB.maxLength)
            unsaved = true
            val summary = result.summaryWords()
            say(
                if (result.attempts > 1)
                    UiText.Resource(Res.string.studio_fixed_in_tries, summary, result.attempts)
                else UiText.Plain(summary)
            )
            publishDraft()
            resultRevision += 1
        } catch (error: LabOutOfScope) {
            // Not a failure: the AI explains what WanadoLabs can't do yet and what it could make.
            val reply = error.reply.ifBlank { getString(Res.string.studio_out_of_scope_default) }
            _messages.add(
                StudioMessage(fromPerson = false, UiText.Plain(reply), featureRequest = text)
            )
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            val words = error.problemWords(Res.string.studio_error_generic)
            // A lab that never worked on the bench may need a feature the app doesn't have yet.
            val noWorkingLab = (error as? AiException)?.problem == AiProblem.NO_WORKING_LAB
            _messages.add(
                StudioMessage(
                    fromPerson = false,
                    words,
                    isError = true,
                    featureRequest = text.takeIf { noWorkingLab },
                )
            )
            // Nothing was made: the words go back into the field to edit or send again, and leave
            // the conversation, so they don't show twice.
            if (lab == null) {
                _messages.remove(sent)
                request = text
            }
        } finally {
            busy = false
            status = null
        }
    }

    /**
     * Opens a saved lab for changes, and says whether it opened: not while Studio is busy, and not
     * a saved lab whose file no longer reads.
     */
    fun edit(saved: UserLab): Boolean {
        if (!idle) return false
        val spec = runCatching { parseLab(saved.json) }.getOrNull() ?: return false
        replaceLab(AuthoredLab(spec, saved.json, "", 0), saved)
        fieldId = saved.field
        say(UiText.Resource(Res.string.studio_opened, title))
        publishDraft()
        return true
    }

    /** Clears the lab, the conversation and the card, for a new lab. Not while Studio is busy. */
    fun startOver() {
        if (!idle) return
        replaceLab(null, null)
        userLabs.draft = null
    }

    /**
     * Puts [authored] on screen in place of the lab there, with the card it was [saved] with (none
     * for a new lab), and clears the conversation, the request and what was said about the old lab.
     */
    private fun replaceLab(authored: AuthoredLab?, saved: UserLab?) {
        lab = authored
        savedId = saved?.id.orEmpty()
        title = saved?.title.orEmpty().ifBlank { authored?.spec?.title.orEmpty() }
        blurb = saved?.blurb.orEmpty().ifBlank { authored?.spec?.learned.orEmpty() }
        picture = saved?.picture.orEmpty()
        titleEdited = saved != null && saved.title != authored?.spec?.title
        blurbEdited = !saved?.blurb.isNullOrBlank()
        unsaved = false
        saveMessage = null
        pictureError = null
        example = false
        request = ""
        _messages.clear()
        resultRevision += 1
    }

    suspend fun save() {
        val authored = lab ?: return
        if (!idle) return
        busy = true
        saveMessage = null
        try {
            userLabs
                .save(savedLab(savedId, authored))
                .onSuccess { saved ->
                    savedId = saved.id
                    unsaved = false
                    // save() updates the local list immediately; refresh also reconciles it with
                    // the server so returning to Studio never needs a manual page leave/re-enter.
                    userLabs.refresh()
                    // The Save button turning to "Saved" says it worked; only a failure gets words.
                    publishDraft()
                }
                .onFailure { error ->
                    saveMessage =
                        if (error is LabTooLargeException) error.part.saveRefusal()
                        else UiText.of(error, Res.string.studio_save_failed)
                }
        } finally {
            busy = false
        }
    }

    /**
     * The lab on screen changed. A save message described the lab as it was, so it goes: a "Saved"
     * beside the "Not saved" mark would contradict it.
     */
    private fun changed() {
        if (lab != null) {
            unsaved = true
            saveMessage = null
            publishDraft()
        }
    }

    private fun say(text: UiText, fromPerson: Boolean = false) {
        _messages.add(StudioMessage(fromPerson, text))
    }

    private fun sayProblem(text: UiText) {
        _messages.add(StudioMessage(fromPerson = false, text, isError = true))
    }

    /** The bench opens labs by id; the draft lets it open this lab before (or without) saving. */
    private fun publishDraft() {
        val authored = lab ?: return
        userLabs.draft = savedLab(DRAFT_ID, authored)
    }

    /**
     * The lab as saved: the person's title goes into the lab file too, so the bench shows the same
     * name.
     */
    private fun savedLab(id: String, authored: AuthoredLab): UserLab {
        val name = title.trim().ifBlank { authored.spec.title }
        return UserLab(
            id = id,
            title = name,
            field = authored.spec.field,
            activity = authored.spec.activity,
            json = withTitle(authored.json, name),
            updatedAt = Clock.System.now().toEpochMilliseconds(),
            blurb = blurb.trim(),
            picture = picture,
        )
    }

    companion object {
        const val DRAFT_ID = "studio-draft"
        private const val EXAMPLE_FILE = "files/studio/example-electronics.txt"

        /** The longest title a person can type, well within what the labs database accepts. */
        private const val TITLE_LENGTH = 120

        // The recorded example moves at the pace of a real run.
        private val EXAMPLE_READING = 900.milliseconds
        private const val TYPING_CHUNK = 3
        private val TYPING_PAUSE = 35.milliseconds
        private val EXAMPLE_SEND_PAUSE = 400.milliseconds
        private val EXAMPLE_WRITING = 1.8.seconds
        private val EXAMPLE_TESTING = 900.milliseconds

        /** The lab file with its title replaced by [title]. */
        private fun withTitle(json: String, title: String): String = runCatching {
            val lab = parseJson(json) as JsonObject
            JsonObject(lab + (LabFileKey.TITLE to JsonPrimitive(title))).toJson()
        }
            // Every lab here passed the checker, so it reads; if not, keep the file as written.
            .getOrDefault(json)
    }
}
