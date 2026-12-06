package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import com.wanadolabs.data.model.UserLab

/**
 * What Lab Studio's screen keeps beside the [StudioSession]: the view a phone shows, whether My
 * labs is open, and an action waiting for the person to agree to lose their unsaved work.
 */
@Stable
class StudioScreenState(
    private val session: StudioSession,
    private val focus: FocusManager,
    view: MutableState<StudioView>,
    drawerOpen: MutableState<Boolean>,
) {
    /** The view a phone held upright shows; anywhere wider both show. */
    var view by view
        private set

    var drawerOpen by drawerOpen

    /** What runs once the person agrees to lose their unsaved work; null while nothing asks. */
    var afterDiscard by mutableStateOf<(() -> Unit)?>(null)
        private set

    /** Shows [shown]. The preview takes the keyboard away and closes My labs, to be seen. */
    fun show(shown: StudioView) {
        if (shown == StudioView.Preview) {
            focus.clearFocus()
            drawerOpen = false
        }
        view = shown
    }

    /**
     * Runs [action], which replaces the lab or the request on screen: at once when nothing would be
     * lost, otherwise once the person agrees (see [discard]). Nothing runs while [locked].
     */
    fun replaceDraft(locked: Boolean, action: () -> Unit) {
        when {
            locked -> Unit
            session.unsaved || session.request.isNotBlank() -> {
                drawerOpen = false
                afterDiscard = action
            }
            else -> action()
        }
    }

    /**
     * The person agreed to lose their unsaved work: the waiting action runs, unless Studio became
     * [locked] while they were asked.
     */
    fun discard(locked: Boolean) {
        val action = afterDiscard
        afterDiscard = null
        if (!locked) action?.invoke()
    }

    /** Where the person was going when asked about leaving with unsaved work; null otherwise. */
    var afterLeave by mutableStateOf<(() -> Unit)?>(null)
        private set

    /** Runs [go], which leaves Studio: at once when the lab is saved, otherwise once agreed. */
    fun leave(go: () -> Unit) {
        if (!session.unsaved) return go()
        drawerOpen = false
        afterLeave = go
    }

    /** The person leaves anyway; the unsaved lab waits in Studio. */
    fun confirmLeave() {
        val go = afterLeave
        afterLeave = null
        go?.invoke()
    }

    /** The person stays in Studio. */
    fun stay() {
        afterLeave = null
    }

    /** The person keeps their unsaved work: the waiting action is dropped. */
    fun keepWorking() {
        afterDiscard = null
    }

    /**
     * Opens [saved] in the preview with [open]. The lab already open just shows; another asks first
     * when it would replace unsaved work. If it can't be opened My labs stays open, saying why.
     */
    fun openSaved(
        saved: UserLab,
        locked: Boolean,
        open: (UserLab) -> Boolean,
    ) {
        if (saved.id == session.savedId && session.lab != null) show(StudioView.Preview)
        else replaceDraft(locked) { if (!open(saved)) drawerOpen = true }
    }
}

/** The screen state of Lab Studio, its view and drawer kept across rotation. */
@Composable
fun rememberStudioScreenState(session: StudioSession): StudioScreenState {
    val view = rememberSaveable { mutableStateOf(StudioView.of(session)) }
    val drawerOpen = rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val state = remember(session, focus) { StudioScreenState(session, focus, view, drawerOpen) }
    ShowEachNewLab(session, state::show)
    return state
}

/**
 * Shows each new lab in the preview, and the conversation after a fresh start, once Studio has
 * finished making it. A lab already seen, such as the one there on coming back from trying it,
 * leaves the view as it was.
 */
@Composable
private fun ShowEachNewLab(session: StudioSession, show: (StudioView) -> Unit) {
    var seen by rememberSaveable { mutableStateOf(session.resultRevision) }
    val currentShow by rememberUpdatedState(show)
    LaunchedEffect(session.resultRevision, session.busy) {
        if (session.busy || seen == session.resultRevision) return@LaunchedEffect
        seen = session.resultRevision
        currentShow(StudioView.of(session))
    }
}
