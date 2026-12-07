package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.data.model.PartText
import kotlin.time.Duration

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

/**
 * The part selected on the bench, when it can be turned round where it sits (an LED, swapping its
 * legs); null otherwise. In the tray a tap turns it instead.
 */
val LabSession.turnable: Part?
    get() =
        selected?.let(runner.scene::part)?.takeIf {
            it.placed() && ActionKind.FLIP in field.partTypes[it.type]?.actions.orEmpty()
        }

/** Turns the selected part round where it sits; see [turnable]. */
fun LabSession.turnRound() {
    turnable?.let { act(it.id, ActionKind.FLIP) }
}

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

/**
 * A dial turned by a drag: the bench and the meter follow it, but no step finishes on a reading
 * passed on the way; [endTurn] judges where it was let go.
 */
fun LabSession.turning(partId: String, value: Double) {
    runner.holdSteps = true
    act(partId, ActionKind.TURN, value)
}

/**
 * A lead end pulled out of its hole by a drag (a battery snap lifted, a wire end moved): until it
 * is put down no step finishes, so a snap lifted and dropped back on its battery never finishes a
 * step on the moment it was off. [endTurn] judges where it was put down.
 */
fun LabSession.carryLead() {
    runner.holdSteps = true
}

/** The dial or the lead end was let go: the steps judge the bench as it is now. */
fun LabSession.endTurn() {
    if (!runner.holdSteps) return
    runner.holdSteps = false
    tick(Duration.ZERO)
}

/**
 * Nudges the selected dial by [steps] fine steps (negative turns it back), for the keyboard's arrow
 * and plus/minus keys. False when nothing turnable is selected.
 */
fun LabSession.nudgeSelected(steps: Int): Boolean {
    val part = selected?.let(runner.scene::part) ?: return false
    val type = field.partTypes[part.type] ?: return false
    if (ActionKind.TURN !in type.actions || field.isInstrument(part)) return false
    val next = (field.dialPosition(part) + steps * DIAL_NUDGE).coerceIn(0.0, 1.0)
    act(part.id, ActionKind.TURN, next)
    return true
}

/** One keyboard nudge of a dial, as a share of its full turn. */
private const val DIAL_NUDGE = 0.005
