package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.bundledBytes
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabTooLargeException
import com.wanadolabs.data.model.SavedLabPart
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.shrinkPicture
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.AuthorStep
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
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
import wanadolabs.shared.generated.resources.studio_save_failed
import wanadolabs.shared.generated.resources.studio_saved_message

/**
 * Lab Studio's state. It outlives the screen so a person can try a draft on the bench and come back
 * to the same conversation, the same lab and the same unsaved changes.
 */
class StudioSession(
    private val prefs: PreferencesManager,
    private val userLabs: UserLabsRepository,
    private val author: LabAuthor,
    private val ai: AiClient,
) {
    var settings by mutableStateOf(AiSettings.load(prefs))
        private set

    /**
     * The AI setup panel is open. It stays out of the way until someone asks to create a lab
     * without one.
     */
    var editingSettings by mutableStateOf(false)
        private set

    /** "Create" was pressed before an AI was connected; creating continues as soon as one is. */
    var createAfterSetup by mutableStateOf(false)
        private set

    var fieldId by mutableStateOf("")
    var request by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set

    /** What a long step is doing right now, or null to show a plain "working". */
    var status by mutableStateOf<UiText?>(null)
        private set

    var lab by mutableStateOf<AuthoredLab?>(null)
        private set

    /** The lab on screen came from the recorded example, not the person's own AI. */
    var example by mutableStateOf(false)
        private set

    /** Firestore id of the saved lab being edited, or blank for a new one. */
    var savedId by mutableStateOf("")
        private set

    var unsaved by mutableStateOf(false)
        private set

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
    /** The picture model for the connected AI, remembered on this device. */
    var pictureModel by
        mutableStateOf(
            prefs.getString(PICTURE_MODEL_KEY)?.takeIf { it.isNotBlank() }
                ?: settings.preset.pictureModel
        )
    /** The AI is drawing the card picture. */
    var drawing by mutableStateOf(false)
        private set

    var pictureError by mutableStateOf<UiText?>(null)
        private set

    fun openSettings() {
        editingSettings = true
    }

    /**
     * "Create" without an AI: opens the setup panel, and creating goes on once one is connected.
     */
    fun setUpThenCreate() {
        createAfterSetup = true
        editingSettings = true
    }

    /** Closes the setup panel unchanged; a waiting "Create" is dropped. */
    fun closeSettings() {
        editingSettings = false
        createAfterSetup = false
    }

    /**
     * Keeps the person's AI connection on this device and closes the setup panel. A new provider
     * brings its own picture model. The caller sends a waiting "Create" ([createAfterSetup]).
     */
    fun saveSettings(next: AiSettings) {
        if (next.preset != settings.preset) pictureModel = next.preset.pictureModel
        next.save(prefs)
        settings = next
        editingSettings = false
        createAfterSetup = false
    }

    /** Forgets the saved key and reopens the setup panel. */
    fun forgetKey() {
        AiSettings.forget(prefs)
        settings = AiSettings.load(prefs)
        editingSettings = true
    }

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

    /** Uses a picture the person chose; null when they closed the picker without one. */
    fun usePicture(base64: String?) {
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
        if (drawing) return
        drawing = true
        pictureError = null
        try {
            prefs.putString(PICTURE_MODEL_KEY, pictureModel)
            val prompt =
                picturePrompt(
                    title.ifBlank { authored.spec.title },
                    blurb.ifBlank { authored.spec.learned },
                )
            usePicture(shrinkPicture(ai.draw(settings, pictureModel.trim(), prompt)))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            pictureError = error.problemWords(Res.string.studio_draw_failed)
        } finally {
            drawing = false
        }
    }

    /**
     * Shows Lab Studio working without an AI: replays a recorded request and answer, at the pace of
     * a real run. The answer still goes through the real checker and a full simulated run before it
     * is shown, so what appears is exactly what Studio would have accepted from an AI.
     */
    suspend fun playExample() {
        if (busy) return
        startOver()
        example = true
        fieldId = ElectronicsField.ID
        busy = true
        say(UiText.Resource(Res.string.studio_example_request), fromPerson = true)
        try {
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
        if (text.isEmpty() || busy || !settings.ready) return
        busy = true
        saveMessage = null
        say(UiText.Plain(text), fromPerson = true)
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
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            sayProblem(error.problemWords(Res.string.studio_error_generic))
            if (lab == null) request = text // nothing was made: give the words back to edit
        } finally {
            busy = false
            status = null
        }
    }

    /** Opens a saved lab for changes. A saved lab whose file no longer reads is left closed. */
    fun edit(saved: UserLab) {
        val spec = runCatching { parseLab(saved.json) }.getOrNull() ?: return
        lab = AuthoredLab(spec, saved.json, "", 0)
        savedId = saved.id
        fieldId = saved.field
        unsaved = false
        saveMessage = null
        title = saved.title.ifBlank { spec.title }
        blurb = saved.blurb.ifBlank { spec.learned }
        picture = saved.picture
        titleEdited = saved.title != spec.title
        blurbEdited = saved.blurb.isNotBlank()
        pictureError = null
        _messages.clear()
        say(UiText.Resource(Res.string.studio_opened, saved.title))
        publishDraft()
    }

    fun startOver() {
        lab = null
        savedId = ""
        unsaved = false
        saveMessage = null
        _messages.clear()
        request = ""
        title = ""
        blurb = ""
        picture = ""
        titleEdited = false
        blurbEdited = false
        pictureError = null
        example = false
        userLabs.draft = null
    }

    suspend fun save() {
        val authored = lab ?: return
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
                    saveMessage = UiText.Resource(Res.string.studio_saved_message)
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

    private fun changed() {
        if (lab != null) {
            unsaved = true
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
        private const val PICTURE_MODEL_KEY = "ai.pictureModel"
        private const val EXAMPLE_FILE = "files/studio/example-electronics.txt"
        /** The lab file's title key (the same key the lab runner reads). */
        private const val TITLE_KEY = "title"

        /** The longest title a person can type, well within what the labs database accepts. */
        private const val TITLE_LENGTH = 120

        // The recorded example moves at the pace of a real run.
        private val EXAMPLE_READING = 900.milliseconds
        private val EXAMPLE_WRITING = 1.8.seconds
        private val EXAMPLE_TESTING = 900.milliseconds

        /** The lab file with its title replaced by [title]. */
        private fun withTitle(json: String, title: String): String = runCatching {
            val lab = parseJson(json) as JsonObject
            JsonObject(lab + (TITLE_KEY to JsonPrimitive(title))).toJson()
        }
            // Every lab here passed the checker, so it reads; if not, keep the file as written.
            .getOrDefault(json)
    }
}
