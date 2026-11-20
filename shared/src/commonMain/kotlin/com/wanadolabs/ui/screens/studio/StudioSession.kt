package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.account.UserLab
import com.wanadolabs.data.nowMillis
import com.wanadolabs.di.AppModule
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.core.lab.parseLab

/** One line of the Studio conversation. */
class StudioMessage(val fromPerson: Boolean, val text: String, val isError: Boolean = false)

/**
 * Lab Studio's state. It outlives the screen so a person can try a draft on the bench and come back
 * to the same conversation, the same lab and the same unsaved changes.
 */
class StudioSession {
    var settings by mutableStateOf(AiSettings.load())
    /** The AI setup panel is open. It stays out of the way until someone asks to create a lab without one. */
    var editingSettings by mutableStateOf(false)
    /** "Create" was pressed before an AI was connected; creating continues as soon as one is. */
    var createAfterSetup by mutableStateOf(false)
    var fieldId by mutableStateOf("")
    var request by mutableStateOf("")
    var busy by mutableStateOf(false)
    var status by mutableStateOf("")
    var lab by mutableStateOf<AuthoredLab?>(null)
    /** Firestore id of the saved lab being edited, or blank for a new one. */
    var savedId by mutableStateOf("")
    var unsaved by mutableStateOf(false)
    var saveMessage by mutableStateOf("")
    val messages = mutableStateListOf<StudioMessage>()

    private val author by lazy { LabAuthor(AppModule.content) }

    suspend fun send() {
        val text = request.trim()
        if (text.isEmpty() || busy || !settings.ready) return
        busy = true; saveMessage = ""
        messages.add(StudioMessage(true, text))
        request = ""
        try {
            val result = author.write(settings, fieldId, text, lab?.json) { status = it }
            lab = result
            unsaved = true
            messages.add(StudioMessage(false, result.summary + if (result.attempts > 1) " (Checked and fixed in ${result.attempts} tries.)" else ""))
            publishDraft()
        } catch (e: Exception) {
            messages.add(StudioMessage(false, e.message ?: "Something went wrong.", isError = true))
            if (lab == null) request = text   // nothing was made: give the words back to edit
        } finally { busy = false; status = "" }
    }

    /** Opens a saved lab for changes. */
    fun edit(saved: UserLab) {
        val spec = runCatching { parseLab(saved.json) }.getOrNull() ?: return
        lab = AuthoredLab(spec, saved.json, "", 0)
        savedId = saved.id; fieldId = saved.field; unsaved = false; saveMessage = ""
        messages.clear()
        messages.add(StudioMessage(false, "Opened \"${saved.title}\". Tell me what to change."))
        publishDraft()
    }

    fun startOver() {
        lab = null; savedId = ""; unsaved = false; saveMessage = ""; messages.clear(); request = ""
        AppModule.userLabs.draft = null
    }

    suspend fun save() {
        val l = lab ?: return
        busy = true; saveMessage = ""
        try {
            val saved = AppModule.userLabs.save(UserLab(savedId, l.spec.title, l.spec.field, l.spec.activity, l.json, nowMillis()))
            savedId = saved.id; unsaved = false
            saveMessage = "Saved. It's in My labs on all your devices."
            publishDraft()
        } catch (e: Exception) { saveMessage = e.message ?: "Could not save." } finally { busy = false }
    }

    /** The bench opens labs by id; the draft lets it open this lab before (or without) saving. */
    private fun publishDraft() {
        val l = lab ?: return
        AppModule.userLabs.draft = UserLab(DRAFT_ID, l.spec.title, l.spec.field, l.spec.activity, l.json, nowMillis())
    }

    companion object { const val DRAFT_ID = "studio-draft" }
}
