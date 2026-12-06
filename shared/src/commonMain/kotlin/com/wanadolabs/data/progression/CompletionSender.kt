package com.wanadolabs.data.progression

import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * Sends one learner's progression writes: a finished lab with its reward and streak day, a counted
 * day on its own, and the day offset following the device. Each send is one commit the rules check
 * whole, and each is safe to repeat: a commit that already applied fails its preconditions, and the
 * sender then reads back what is there instead of writing twice.
 */
internal class CompletionSender(
    private val firestore: FirestoreClient,
    private val clock: Clock,
    private val deviceOffset: () -> Duration,
) {
    /** The learner's progression record, or null before identity setup. */
    suspend fun progressOf(uid: String): FirestoreDocument<ProgressDocument>? =
        firestore.get<ProgressDocument>(ProgressPaths.progress(uid))

    /** [progressOf], failing when the learner hasn't set up their identity. */
    suspend fun requireProgress(uid: String): FirestoreDocument<ProgressDocument> =
        progressOf(uid) ?: throw ProfileException(ProfileProblem.NOT_SET_UP)

    /**
     * Moves the stored day offset to the device's when the rules allow it (see
     * [LearnerDay.canMoveOffset]), and returns the record as it now stands.
     */
    suspend fun alignOffset(
        uid: String,
        progress: FirestoreDocument<ProgressDocument>,
    ): FirestoreDocument<ProgressDocument> {
        val wanted = LearnerDay.offsetFor(deviceOffset())
        val data = progress.data
        if (!LearnerDay.canMoveOffset(data.offset, data.offsetChangedAt, wanted, clock.now()))
            return progress
        try {
            firestore.commit(ProgressWrites.moveOffset(uid, progress, wanted))
        } catch (refused: FirestoreException) {
            // Following the device is a refinement: when the server's clock disagrees with the
            // device's (a refusal) or another device moved first (a conflict), the streak simply
            // keeps counting at the stored offset, and the next sync tries again.
            if (refused.problem !in KEEP_OFFSET_ON) throw refused
            return progress
        }
        return requireProgress(uid)
    }

    /**
     * Counts today in the streak unless it already is, and returns the streak as it now stands. A
     * conflict that turns out to be today already counted (by another call) is a success.
     */
    suspend fun countToday(uid: String, progress: FirestoreDocument<ProgressDocument>): Streak {
        val today = today(progress)
        val streak = progress.data.toStreak()
        if (streak.counts(today)) return streak
        try {
            firestore.commit(ProgressWrites.countDay(uid, progress, today))
        } catch (conflict: FirestoreException) {
            val stored = requireProgress(uid).data.toStreak()
            if (conflict.problem == FirestoreProblem.CONFLICT && stored.counts(today)) return stored
            throw conflict
        }
        return streak.countedOn(today)
    }

    /**
     * Sends [completion]: its lab's stars, the reward for stars newly earned in an official lab,
     * and today's streak day when it was finished today. Returns the progression record as it
     * stands after.
     */
    suspend fun send(
        uid: String,
        completion: PendingCompletion,
        progress: FirestoreDocument<ProgressDocument>,
    ): FirestoreDocument<ProgressDocument> {
        val labPath = ProgressPaths.lab(uid, completion.labKey)
        val lab = firestore.get<LabStarsDocument>(labPath)
        val writes = ArrayList<DocumentWrite>()
        writes += ProgressWrites.labStars(uid, completion, lab)
        writes += rewardWrites(uid, completion, lab?.data?.stars ?: 0)
        val today = today(progress)
        val countsDay =
            finishedOn(completion, progress) == today && !progress.data.toStreak().counts(today)
        if (countsDay) writes += ProgressWrites.countDay(uid, progress, today)
        try {
            firestore.commit(writes)
        } catch (conflict: FirestoreException) {
            val stored = firestore.get<LabStarsDocument>(labPath)?.data?.stars ?: 0
            val alreadySent =
                conflict.problem == FirestoreProblem.CONFLICT && stored >= completion.stars
            if (!alreadySent) throw conflict
            return requireProgress(uid)
        }
        if (!countsDay) return progress
        val counted =
            progress.data.copy(streak = progress.data.toStreak().countedOn(today).toDocument())
        return progress.copy(data = counted)
    }

    /** The reward for stars newly earned in an official lab, above the [before] stars confirmed. */
    private fun rewardWrites(
        uid: String,
        completion: PendingCompletion,
        before: Int,
    ): List<DocumentWrite> {
        if (completion.kind != LabKind.OFFICIAL || completion.stars <= before) return emptyList()
        return RewardLedger.writes(
            uid,
            RewardSource.LAB,
            completion.labKey,
            RewardLedger.labRewardId(completion.labKey, completion.stars),
            (completion.stars - before) * RewardPolicy.XP_PER_STAR,
        )
    }

    private fun today(progress: FirestoreDocument<ProgressDocument>) =
        LearnerDay.of(clock.now(), progress.data.offset)

    private fun finishedOn(
        completion: PendingCompletion,
        progress: FirestoreDocument<ProgressDocument>,
    ): Long? = completion.completedAt?.let { LearnerDay.of(it, progress.data.offset) }

    private companion object {
        val KEEP_OFFSET_ON = setOf(FirestoreProblem.PERMISSION_DENIED, FirestoreProblem.CONFLICT)
    }
}
