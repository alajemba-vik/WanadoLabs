package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.ui.bench.clockSeconds
import kotlin.time.Duration.Companion.seconds

/**
 * What Puff-Puff is reacting to on the guide card, and whether it is still fresh: the lab's latest
 * message, or the session's own [note], each shown for [REACTION] after it was said. News of a
 * fault (a short, a burned LED) stays up while the fault is on the bench. Times are on the
 * session's clock ([LabSession.time]).
 */
internal class GuideReactions(private val runner: LabRunner) {
    /** The session's own news, shown like a reaction until the lab says something new. */
    var note: SessionNote? = null
        private set

    private var lastMessage = 0
    /** When the latest reaction was said; null before anything was. */
    private var saidAt: Float? = null

    /** Forgets every reaction, as when the lab starts again. */
    fun reset() {
        note = null
        lastMessage = runner.messageSeq
        saidAt = null
    }

    /**
     * Picks up a new message from the lab, said at [time]; it replaces the session's note. Returns
     * true when there was one.
     */
    fun catchUp(time: Float): Boolean {
        if (runner.messageSeq == lastMessage) return false
        lastMessage = runner.messageSeq
        saidAt = time
        note = null
        return true
    }

    /** Stops showing the latest reaction, as when the learner moves on to a new step or round. */
    fun clear() {
        note = null
        saidAt = null
    }

    /** The session says [note] at [time], until the lab says something new. */
    fun say(note: SessionNote, time: Float) {
        this.note = note
        saidAt = time
    }

    /** True at [time] while the latest reaction is fresh enough to show. */
    fun fresh(time: Float): Boolean {
        val at = saidAt ?: return false
        if (note == null && runner.faultStanding) return true
        return time - at < REACTION.clockSeconds && (note != null || runner.coachMessage != null)
    }

    private companion object {
        /** How long a reaction stays on the guide card. */
        val REACTION = 5.seconds
    }
}
