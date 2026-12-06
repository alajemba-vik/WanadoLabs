package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.data.model.PartText

// What the lab screen reads off a session, kept apart from the session's own state and events.

/** True while the result is up: the lab is done and the learner has not closed it. */
val LabSession.resultOpen: Boolean
    get() = ui.completed && !resultDismissed

/** True once the learner closed the result to look at, or tidy, the finished bench. */
val LabSession.resultClosed: Boolean
    get() = ui.completed && resultDismissed

/** Closes the result to look at, or tidy, the finished bench. */
fun LabSession.dismissResult() {
    resultDismissed = true
}

fun LabSession.showResult() {
    resultDismissed = false
}

val LabSession.selectedText: PartText?
    get() = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }

val LabSession.pickHighlight: String
    get() =
        runner.currentStep
            ?.takeIf { it.kind == StepKind.PICK }
            ?.rounds
            ?.getOrNull(runner.roundIndex)
            ?.highlight ?: ""

/** See [CameraDirector.setViewport]. */
fun LabSession.setViewport(
    width: Float,
    height: Float,
    padding: Float,
    left: Float,
    top: Float = 0f,
) = director.setViewport(width, height, padding, left, top)

/** True while the learner is arranging the workspace; see [Workspace.arranging]. */
val LabSession.arranging: Boolean
    get() = workspace.arranging

fun LabSession.scaleTray(scale: Float, save: Boolean = true) = workspace.scaleTray(scale, save)

/** Tucks the guide card into Puff-Puff, where it stays until [untuckGuide]. */
fun LabSession.tuckGuide() {
    guideTucked = true
}

fun LabSession.untuckGuide() {
    guideTucked = false
}

val LabSession.puffPuffOn: Boolean
    get() = progress.puffPuffOn

val LabSession.hapticsOn: Boolean
    get() = progress.hapticsOn

/** True when there is a move on the bench that Undo can take back. */
val LabSession.canUndo: Boolean
    get() = history.canUndo
