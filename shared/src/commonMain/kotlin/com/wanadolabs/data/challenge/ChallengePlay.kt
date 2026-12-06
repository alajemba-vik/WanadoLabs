package com.wanadolabs.data.challenge

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.Variant

/**
 * Moves one learner through a challenge's labs, outside the engine: which lab comes next, the
 * starting variant every participant gets for it, a refusal for any lab version but the pinned one,
 * and each finished run's stars, as [LabRunner] scored them, handed to
 * [ChallengeRepository.submitResult]. Nothing about challenges enters `core/`.
 *
 * Made by [ChallengeRepository.play]. A lab screen asks for [nextLab], opens it, starts its runner
 * with [start], and calls [record] when the runner reports the lab completed.
 */
class ChallengePlay
internal constructor(
    val challenge: Challenge,
    attempt: Attempt,
    private val repository: ChallengeRepository,
) {
    /** The attempt as the server last confirmed it. */
    var attempt: Attempt = attempt
        private set

    /** Results played on this device that the server hasn't confirmed yet: never final. */
    val pending: List<PendingResult>
        get() = repository.pendingResults(challenge.id)

    /**
     * The position (0-based) of the lab to play next, counting results still pending; null once
     * every lab has a result.
     */
    val position: Int?
        get() {
            val afterPending = pending.lastOrNull()?.let { it.position + 1 } ?: 0
            return maxOf(attempt.completedLabs, afterPending).takeIf {
                it < challenge.labCount && attempt.state != AttemptState.WITHDRAWN
            }
        }

    /** The lab to play next with its pinned version, or null when there is none. */
    val nextLab: ChallengeLab?
        get() = position?.let(challenge.sequence.labs::get)

    /**
     * Starts [runner] on the next lab as every participant starts it. [version] is the version this
     * device has of the lab: for a catalog lab its chapter pack's version
     * (`ContentRepository.pack(info.pack)?.version`), for a community lab the version read. Any
     * other version than the pinned one is refused with [ChallengeProblem.WRONG_LAB_VERSION], so
     * nobody plays a different lab than their opponents.
     */
    fun start(runner: LabRunner, version: Int) {
        runner.start(startingVariant(runner.lab, version))
    }

    /** The starting variant of [lab], at [version], for the next position (see [start]). */
    fun startingVariant(lab: LabSpec, version: Int): Variant {
        val position = checkNotNull(position) { "Every lab of the challenge has a result" }
        if (version != challenge.sequence.labs[position].version)
            throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        return lab.versions[challenge.sequence.variantAt(position, lab.versions.size)]
    }

    /**
     * Records [runner]'s completed lab as the next result. A failure means it wasn't confirmed:
     * offline, it stays [pending] and is sent later; the next lab can be played meanwhile.
     */
    suspend fun record(runner: LabRunner): Result<Attempt> {
        require(runner.completed) { "Only a completed lab has a result" }
        val position = checkNotNull(position) { "Every lab of the challenge has a result" }
        return repository.submitResult(challenge.id, position, runner.stars).onSuccess {
            attempt = it
        }
    }
}
