package com.wanadolabs.data.progression

import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import kotlin.time.Duration

/**
 * The writes that move a learner's progression, each shaped as the rules for progress/{uid} and its
 * subcollections expect (firebase/firestore.rules, area A).
 */
internal object ProgressWrites {
    /** The progression record identity setup creates: [offset] from the device, no streak yet. */
    fun create(uid: String, offset: Duration): DocumentWrite =
        DocumentWrite.set(
            ProgressPaths.progress(uid),
            ProgressDocument(offset.inWholeMinutes.toInt()),
            transforms = listOf(FieldTransform.ServerTime(ProgressDocument::offsetChangedAt.name)),
            precondition = Precondition.Exists(false),
        )

    /**
     * Counts [today] in the streak: today's day document and the streak moved on, which the rules
     * accept only together. The precondition makes a concurrent count fail as a conflict.
     */
    fun countDay(
        uid: String,
        progress: FirestoreDocument<ProgressDocument>,
        today: Long,
    ): List<DocumentWrite> =
        listOf(
            DocumentWrite.set(
                ProgressPaths.day(uid, today),
                DayDocument(),
                transforms = listOf(FieldTransform.ServerTime(DayDocument::createdAt.name)),
                precondition = Precondition.Exists(false),
            ),
            DocumentWrite.set(
                ProgressPaths.progress(uid),
                StreakChange(progress.data.toStreak().countedOn(today).toDocument()),
                mode = SetMode.MERGE,
                precondition = Precondition.UpdatedAt(progress.updateTime),
            ),
        )

    /** Moves the learner's day offset to [offset] (see [LearnerDay.canMoveOffset]). */
    fun moveOffset(
        uid: String,
        progress: FirestoreDocument<ProgressDocument>,
        offset: Duration,
    ): DocumentWrite =
        DocumentWrite.set(
            ProgressPaths.progress(uid),
            OffsetChange(offset.inWholeMinutes.toInt()),
            mode = SetMode.MERGE,
            transforms = listOf(FieldTransform.ServerTime(OffsetChange::offsetChangedAt.name)),
            precondition = Precondition.UpdatedAt(progress.updateTime),
        )

    /**
     * Records [completion] in its lab's stars document, [before] as last read (null when the lab
     * was never completed). Stars never go down: a replay with fewer only moves the time.
     */
    fun labStars(
        uid: String,
        completion: PendingCompletion,
        before: FirestoreDocument<LabStarsDocument>?,
    ): DocumentWrite {
        val path = ProgressPaths.lab(uid, completion.labKey)
        val lastCompleted = FieldTransform.ServerTime(LabStarsDocument::lastCompletedAt.name)
        if (before == null)
            return DocumentWrite.set(
                path,
                LabStarsDocument(
                    completion.labId,
                    completion.version,
                    completion.stars,
                    completion.kind.id,
                ),
                transforms =
                    listOf(
                        FieldTransform.ServerTime(LabStarsDocument::firstCompletedAt.name),
                        lastCompleted,
                    ),
                precondition = Precondition.Exists(false),
            )
        return DocumentWrite.set(
            path,
            LabReplay(maxOf(before.data.stars, completion.stars), completion.version),
            mode = SetMode.MERGE,
            transforms = listOf(lastCompleted),
            precondition = Precondition.UpdatedAt(before.updateTime),
        )
    }
}
