package com.wanadolabs.data.league

/**
 * One lab's result for an attempt: [stars] for the lab at [position] in the round's sequence. The
 * same step the rules' shared `isAttemptStep` checks: results arrive in order, one at a time, and
 * the last lab finishes the attempt.
 */
internal class AttemptStep(val position: Int, val stars: Int) {
    /** Whether [attempt] holds this result already: an earlier send went through. */
    fun isRecordedIn(attempt: AttemptDocument): Boolean = attempt.stars.getOrNull(position) == stars

    /** Whether this is the result [attempt] takes next. */
    fun follows(attempt: AttemptDocument): Boolean =
        attempt.state == AttemptState.PLAYING && attempt.stars.size == position

    /** [attempt] with this result added, in a sequence of [labCount] labs. */
    fun applyTo(attempt: AttemptDocument, labCount: Int): AttemptResult {
        val played = attempt.stars + stars
        return AttemptResult(
            stars = played,
            totalStars = attempt.totalStars + stars,
            completedLabs = played.size,
            state = if (played.size == labCount) AttemptState.FINISHED else AttemptState.PLAYING,
        )
    }
}
