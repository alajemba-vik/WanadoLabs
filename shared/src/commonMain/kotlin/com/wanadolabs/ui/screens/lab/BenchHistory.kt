package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.scene.Part
import kotlin.time.Duration

/**
 * The learner's last moves on the bench, so a slip (a part grabbed by accident, a lead pulled out)
 * can be taken back without restarting the lab. Undo puts the parts back as they were; the steps
 * already done stay done. One drag is one move, however many changes it made on the way (a dial
 * turned through many positions).
 */
internal class BenchHistory(private val runner: LabRunner) {
    /** The parts as they were before each move, oldest first. */
    private val before = ArrayList<List<Part>>()
    /** The gesture the last move was part of; a move in the same gesture adds nothing. */
    private var lastGesture = -1

    var canUndo by mutableStateOf(false)
        private set

    fun clear() {
        before.clear()
        lastGesture = -1
        canUndo = false
    }

    /** Called before a change in [gesture] (-1 for one made outside any drag, such as a button). */
    fun beforeMove(gesture: Int) {
        if (gesture >= 0 && gesture == lastGesture) return
        lastGesture = gesture
        before.add(runner.scene.parts.map { it.copy() })
        if (before.size > LIMIT) before.removeAt(0)
        canUndo = true
    }

    /** Forgets the last snapshot: the change it was taken for was refused. */
    fun refused() {
        if (before.isNotEmpty()) before.removeAt(before.lastIndex)
        lastGesture = -1
        canUndo = before.isNotEmpty()
    }

    /**
     * Puts the parts back as they were before the last move. Refused (returns false) when the
     * bench's safety rules would not allow moving those parts now, such as with the battery on.
     */
    fun undo(): Boolean {
        val saved = before.lastOrNull() ?: return false
        val safety = runner.field.safety
        val unsafe =
            safety != null &&
                saved.any { was ->
                    val part = runner.scene.part(was.id)
                    part != null &&
                        !same(part, was) &&
                        safety.check(runner.scene, part, changeBack(part, was)) != null
                }
        if (unsafe) return false
        before.removeAt(before.lastIndex)
        for (was in saved) runner.scene.part(was.id)?.restore(was)
        lastGesture = -1
        canUndo = before.isNotEmpty()
        // Solve the bench as it is now.
        runner.tick(Duration.ZERO)
        return true
    }

    /** The move that takes [part] back to how it [was], as the safety rules judge moves. */
    private fun changeBack(part: Part, was: Part): BenchChange {
        val moved = part.pins.keys.filter { part.pins[it] != was.pins[it] }
        return when {
            was.inTray && !part.inTray -> BenchChange.Store
            moved.size == 1 && part.inTray == was.inTray ->
                BenchChange.Pin(moved.single(), was.pins[moved.single()])
            moved.isEmpty() && part.inTray == was.inTray && part.restingAt == was.restingAt ->
                // A dial or switch set back: judged as turning it to its first position.
                BenchChange.Control(ActionKind.TURN, 0.0)
            else -> BenchChange.Place
        }
    }

    private fun same(a: Part, b: Part): Boolean =
        a.pins == b.pins &&
            a.inTray == b.inTray &&
            a.restingAt == b.restingAt &&
            a.numbers == b.numbers &&
            a.texts == b.texts

    private fun Part.restore(from: Part) {
        numbers.clear()
        numbers.putAll(from.numbers)
        texts.clear()
        texts.putAll(from.texts)
        pins.clear()
        pins.putAll(from.pins)
        restingAt.clear()
        restingAt.putAll(from.restingAt)
        inTray = from.inTray
    }

    private companion object {
        /** How many moves back Undo reaches. */
        const val LIMIT = 30
    }
}
