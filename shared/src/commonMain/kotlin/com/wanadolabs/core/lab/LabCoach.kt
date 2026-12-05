package com.wanadolabs.core.lab

/** What kind of news a coach message is, as reported in [LabRunner.messageKind]. */
enum class FeedbackKind {
    GOOD,
    BAD,
    INFO,
}

/**
 * Puff-Puff's side of a lab run: the latest message, and the reactions to what changed on the
 * bench. A change of status is a mistake when it is one of [MISTAKES]; when several statuses change
 * at once, the most severe one with a reaction is spoken.
 */
internal class LabCoach(private val reactions: Reactions) {
    var message = ""
        private set

    /** Null before the first message. */
    var kind: FeedbackKind? = null
        private set

    /** Goes up every time the message changes, so the screen can tell a repeat from old news. */
    var seq = 0
        private set

    private var lastStatus: Map<String, String> = emptyMap()

    fun reset() {
        message = ""
        kind = null
    }

    fun say(text: String, kind: FeedbackKind) {
        message = text.trim()
        this.kind = kind
        seq++
    }

    /** Says the reaction for [key] about [owner], if the lab or workshop has one. */
    fun reactTo(
        key: String,
        owner: String,
        kind: FeedbackKind,
        facts: Map<String, Any>,
    ) {
        reactions.text(key, owner, facts)?.let { say(it, kind) }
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
        for ((key, status) in now) {
            if (lastStatus[key] == status) continue
            val rank = SEVERITY.indexOf(status).let { if (it < 0) SEVERITY.size else it }
            if (reactions.find("$key=$status") != null && rank < worstRank) {
                worst = key to status
                worstRank = rank
            }
            if (status in MISTAKES) mistakes++
        }
        lastStatus = now
        worst?.let { (key, status) ->
            val kind =
                when (status) {
                    in MISTAKES -> FeedbackKind.BAD
                    "GOOD" -> FeedbackKind.GOOD
                    else -> FeedbackKind.INFO
                }
            reactTo("$key=$status", key.substringBeforeLast('.'), kind, facts)
        }
        return mistakes
    }

    private fun statusFacts(facts: Map<String, Any>): Map<String, String> =
        facts
            .filter { it.key.endsWith(".status") && it.value is String }
            .mapValues { it.value as String }

    private companion object {
        /** Part statuses a simulator reports, most severe first. */
        val SEVERITY = listOf("SHORT", "BURNING", "REVERSED", "OVER", "GOOD", "DIM", "FAINT")
        val MISTAKES = setOf("SHORT", "BURNING", "REVERSED")
    }
}
