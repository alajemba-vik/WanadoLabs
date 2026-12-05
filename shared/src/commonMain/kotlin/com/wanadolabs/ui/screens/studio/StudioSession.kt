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
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.shrinkPicture
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.studio.pictureModel
import com.wanadolabs.ui.components.ELECTRONICS_FIELD
import com.wanadolabs.ui.components.UiText
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import wanadolabs.shared.generated.resources.studio_status_reading
import wanadolabs.shared.generated.resources.studio_status_testing
import wanadolabs.shared.generated.resources.studio_status_writing

/** One line of the Studio conversation. */
class StudioMessage(val fromPerson: Boolean, val text: UiText, val isError: Boolean = false)

/**
 * Lab Studio's state. It outlives the screen so a person can try a draft on the bench and come back
 * to the same conversation, the same lab and the same unsaved changes.
 */
class StudioSession(
    private val prefs: PreferencesManager,
    private val content: ContentRepository,
    private val userLabs: UserLabsRepository,
    private val author: LabAuthor,
    private val ai: AiClient,
) {
    var settings by mutableStateOf(AiSettings.load(prefs))
    /**
     * The AI setup panel is open. It stays out of the way until someone asks to create a lab
     * without one.
     */
    var editingSettings by mutableStateOf(false)
    /** "Create" was pressed before an AI was connected; creating continues as soon as one is. */
    var createAfterSetup by mutableStateOf(false)
    var fieldId by mutableStateOf("")
    var request by mutableStateOf("")
    var busy by mutableStateOf(false)
    /** What a long step is doing right now, or null to show a plain "working". */
    var status by mutableStateOf<UiText?>(null)
    var lab by mutableStateOf<AuthoredLab?>(null)
    /** Firestore id of the saved lab being edited, or blank for a new one. */
    var savedId by mutableStateOf("")
    var unsaved by mutableStateOf(false)
    var saveMessage by mutableStateOf<UiText?>(null)
    val messages = mutableStateListOf<StudioMessage>()

    /** Keeps the person's AI connection on this device and closes the setup panel. */
    fun saveSettings(next: AiSettings) {
        next.save(prefs)
        settings = next
        editingSettings = false
    }

    /** Forgets the saved key and reopens the setup panel. */
    fun forgetKey() {
        AiSettings.forget(prefs)
        settings = AiSettings.load(prefs)
        editingSettings = true
    }

    // The lab's card, as the person wants it: their title, their description, their picture (base64
    // JPEG). Until they edit the title or description, those follow what the AI wrote.
    var title by mutableStateOf("")
    var blurb by mutableStateOf("")
    var picture by mutableStateOf("")
    private var titleEdited = false
    private var blurbEdited = false
    /**
     * The picture model for the connected AI (remembered on this device), and the drawing in
     * progress.
     */
    var pictureModel by
        mutableStateOf(
            prefs.getString(PICTURE_MODEL_KEY)?.takeIf { it.isNotBlank() }
                ?: AiSettings.load(prefs).preset.pictureModel
        )
    var drawing by mutableStateOf(false)
    var pictureError by mutableStateOf<UiText?>(null)

    // Kept within what the labs database accepts (firebase/firestore.rules).
    fun rename(text: String) {
        title = text.take(120)
        titleEdited = true
        changed()
    }

    fun describe(text: String) {
        blurb = text.take(600)
        blurbEdited = true
        changed()
    }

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
        val l = lab ?: return
        if (drawing) return
        drawing = true
        pictureError = null
        try {
            prefs.putString(PICTURE_MODEL_KEY, pictureModel)
            val name = title.ifBlank { l.spec.title }
            val prompt =
                "A warm, friendly illustration for a hands-on learning lab called \"$name\". ${blurb.ifBlank { l.spec.learned }} " +
                    "Show the real objects involved, as tactile miniatures on a workbench, softly lit, with a plain warm background. No text, letters or numbers."
            usePicture(shrinkPicture(ai.draw(settings, pictureModel.trim(), prompt)))
        } catch (e: Exception) {
            pictureError = UiText.of(e, Res.string.studio_draw_failed)
        } finally {
            drawing = false
        }
    }

    /** The lab on screen came from the recorded example, not the person's own AI. */
    var example by mutableStateOf(false)

    /**
     * Shows Lab Studio working without an AI: replays a recorded request and answer, at the pace of
     * a real run. The answer still goes through the real checker and a full simulated run before it
     * is shown, so what appears is exactly what Studio would have accepted from an AI.
     */
    suspend fun playExample() {
        if (busy) return
        startOver()
        example = true
        fieldId = ELECTRONICS_FIELD
        busy = true
        messages.add(StudioMessage(true, UiText.Resource(Res.string.studio_example_request)))
        fun fail(text: UiText) = messages.add(StudioMessage(false, text, isError = true))
        try {
            status = UiText.Resource(Res.string.studio_status_reading)
            delay(900)
            status = UiText.Resource(Res.string.studio_status_writing)
            delay(1800)
            val answer = bundledBytes(EXAMPLE_FILE).decodeToString()
            status = UiText.Resource(Res.string.studio_status_testing)
            delay(900)
            val field = FieldRegistry.get(ELECTRONICS_FIELD)
            if (field == null) {
                fail(UiText.Resource(Res.string.studio_example_unavailable))
                return
            }
            val (json, problems) = LabAuthor.check(answer, field)
            if (json == null || problems.isNotEmpty()) {
                fail(
                    UiText.Resource(
                        Res.string.studio_example_failed,
                        problems.firstOrNull().orEmpty(),
                    )
                )
                return
            }
            val result = AuthoredLab(parseLab(json), json, LabAuthor.summaryOf(answer), 1)
            lab = result
            title = result.spec.title
            blurb = result.spec.learned
            unsaved = true
            messages.add(
                StudioMessage(
                    false,
                    UiText.Resource(Res.string.studio_example_done, result.summary),
                )
            )
            publishDraft()
        } catch (e: Exception) {
            fail(UiText.of(e, Res.string.studio_example_not_shown))
        } finally {
            busy = false
            status = null
        }
    }

    private fun changed() {
        if (lab != null) {
            unsaved = true
            publishDraft()
        }
    }

    suspend fun send() {
        val text = request.trim()
        if (text.isEmpty() || busy || !settings.ready) return
        busy = true
        saveMessage = null
        messages.add(StudioMessage(true, UiText.Plain(text)))
        request = ""
        try {
            val result =
                author.write(settings, fieldId, text, lab?.json) { status = UiText.Plain(it) }
            lab = result
            example = false
            if (!titleEdited) title = result.spec.title.take(120)
            if (!blurbEdited) blurb = result.spec.learned.take(600)
            unsaved = true
            messages.add(
                StudioMessage(
                    false,
                    if (result.attempts > 1)
                        UiText.Resource(
                            Res.string.studio_fixed_in_tries,
                            result.summary,
                            result.attempts,
                        )
                    else UiText.Plain(result.summary),
                )
            )
            publishDraft()
        } catch (e: Exception) {
            messages.add(
                StudioMessage(false, UiText.of(e, Res.string.studio_error_generic), isError = true)
            )
            if (lab == null) request = text // nothing was made: give the words back to edit
        } finally {
            busy = false
            status = null
        }
    }

    /** Opens a saved lab for changes. */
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
        messages.clear()
        messages.add(StudioMessage(false, UiText.Resource(Res.string.studio_opened, saved.title)))
        publishDraft()
    }

    fun startOver() {
        lab = null
        savedId = ""
        unsaved = false
        saveMessage = null
        messages.clear()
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
        val l = lab ?: return
        busy = true
        saveMessage = null
        try {
            userLabs
                .save(card(savedId, l))
                .onSuccess { saved ->
                    savedId = saved.id
                    unsaved = false
                    // save() updates the local list immediately; refresh also reconciles it with
                    // the server so returning to Studio never needs a manual page leave/re-enter.
                    userLabs.refresh()
                    saveMessage = UiText.Resource(Res.string.studio_saved_message)
                    publishDraft()
                }
                .onFailure { saveMessage = UiText.of(it, Res.string.studio_save_failed) }
        } finally {
            busy = false
        }
    }

    /** The bench opens labs by id; the draft lets it open this lab before (or without) saving. */
    private fun publishDraft() {
        val l = lab ?: return
        userLabs.draft = card(DRAFT_ID, l)
    }

    /**
     * The lab as saved: the person's title goes into the lab file too, so the bench shows the same
     * name.
     */
    private fun card(id: String, l: AuthoredLab): UserLab {
        val name = title.trim().ifBlank { l.spec.title }
        val json = runCatching {
            val j = parseJson(l.json) as JsonObject
            JsonObject(j + ("title" to JsonPrimitive(name))).toJson()
        }
            .getOrDefault(l.json)
        return UserLab(
            id,
            name,
            l.spec.field,
            l.spec.activity,
            json,
            Clock.System.now().toEpochMilliseconds(),
            blurb.trim(),
            picture,
        )
    }

    companion object {
        const val DRAFT_ID = "studio-draft"
        private const val PICTURE_MODEL_KEY = "ai.pictureModel"
        private const val EXAMPLE_FILE = "files/studio/example-electronics.txt"
    }
}
