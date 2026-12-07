package com.wanadolabs.core.lab

import com.wanadolabs.core.field.STATUS_FACT_SUFFIX
import com.wanadolabs.core.field.StatusScale

/** What kind of news a coach message is, as reported in [LabRunner.messageKind]. */
enum class FeedbackKind {
    GOOD,
    BAD,
    INFO,
}

/**
 * Puff-Puff's side of a lab run: the latest message, and the reactions to what changed on the
 * bench. The field's [scale] says which status changes are mistakes, and which one is spoken when
 * several change at once: the most severe that has a reaction.
 */
internal class LabCoach(private val reactions: Reactions, private val scale: StatusScale) {
    /** The latest message; null before the first. */
    var message: CoachMessage? = null
        private set

    /** Null before the first message. */
    var kind: FeedbackKind? = null
        private set

    /** Goes up every time the message changes, so the screen can tell a repeat from old news. */
    var seq = 0
        private set

    private var lastStatus: Map<String, String> = emptyMap()

    /**
     * While the latest message reports a fault, whether that fault is still on the bench: a short
     * that is still there keeps its warning up until it is fixed. Null for any other message.
     */
    private var fault: ((Map<String, Any>) -> Boolean)? = null

    fun reset() {
        message = null
        kind = null
        fault = null
    }

    fun say(message: CoachMessage, kind: FeedbackKind) {
        this.message =
            if (message is CoachMessage.Text) CoachMessage.Text(message.text.trim()) else message
        this.kind = kind
        fault = null
        seq++
    }

    /** Marks the message just said as a fault's, standing while [present] holds for the facts. */
    fun standUntilFixed(present: (Map<String, Any>) -> Boolean) {
        fault = present
    }

    /** Whether the latest message reports a fault still present in [facts]. */
    fun faultStanding(facts: Map<String, Any>): Boolean = fault?.invoke(facts) == true

    /** Says the reaction for [key] about [owner], if the lab or workshop has one. */
    fun reactTo(
        key: String,
        owner: String,
        kind: FeedbackKind,
        facts: Map<String, Any>,
    ) {
        reactions.text(key, owner, facts)?.let { say(CoachMessage.Text(it), kind) }
    }

    /** Starts watching statuses from [facts] without reacting to them. */
    fun watch(facts: Map<String, Any>) {
        lastStatus = statusFacts(facts)
    }

    /**
     * Reacts to the statuses in [facts] that changed since the last call. Returns how many of the
     * changes were mistakes.
     */
    fun reactToChanges(facts: Map<String, Any>): Int {
        val now = statusFacts(facts)
        var mistakes = 0
        var worst: Pair<String, String>? = null
        var worstRank = Int.MAX_VALUE
        val regressed = HashSet<String>()
        for ((key, status) in now) {
            val was = lastStatus[key]
            if (was == status) continue
            val rank =
                scale.bySeverity.indexOf(status).let { if (it < 0) scale.bySeverity.size else it }
            // A reaction a lab left empty says nothing, so it doesn't hide one that changed with
            // it.
            val said = !reactions.find("$key=$status").isNullOrEmpty()
            if (said && rank < worstRank) {
                worst = key to status
                worstRank = rank
            }
            if (status in scale.mistakes) mistakes++
            else if (said && was in scale.good && status in scale.regressions) {
                mistakes++
                regressed += key
            }
        }
        lastStatus = now
        worst?.let { (key, status) ->
            val kind =
                when {
                    status in scale.mistakes || key in regressed -> FeedbackKind.BAD
                    status in scale.good -> FeedbackKind.GOOD
                    else -> FeedbackKind.INFO
                }
            val before = seq
            reactTo("$key=$status", key.substringBeforeLast('.'), kind, facts)
            // A setup that works stays a word of advice; only a fault stands until it is fixed.
            if (seq != before && status in scale.mistakes) standUntilFixed { it[key] == status }
        }
        return mistakes
    }

    private fun statusFacts(facts: Map<String, Any>): Map<String, String> =
        facts
            .filter { it.key.endsWith(STATUS_FACT_SUFFIX) && it.value is String }
            .mapValues { it.value as String }
}
