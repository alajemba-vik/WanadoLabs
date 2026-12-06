package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode

/** Something a learner did with someone else's community lab. */
internal enum class LearnerEvent {
    OPEN,
    START,
    COMPLETE,
}

/**
 * The writes that record [event] for learner [uid] on lab [labId], given their record as last read
 * ([current], null when they have none): the record moved forward and the lab's counters moved with
 * it, in one commit. Empty when [event] changes nothing (a second open, a second completion), which
 * is what makes each event idempotent.
 *
 * The counters move exactly as `communityLearnerCounted` in firebase/firestore.rules allows:
 * `opens` with the first record, `learners` when the learner first gets past opening, `starts` with
 * every start, `completers` with the first completion.
 */
internal fun learnerWrites(
    labId: String,
    uid: String,
    current: FirestoreDocument<LearnerDocument>?,
    event: LearnerEvent,
): List<DocumentWrite> {
    val before = current?.data
    val wasPlayed = before != null && before.state != LearnerState.OPENED
    val state =
        when (event) {
            LearnerEvent.OPEN -> if (before == null) LearnerState.OPENED else return emptyList()
            LearnerEvent.START -> before?.state?.takeIf { wasPlayed } ?: LearnerState.STARTED
            LearnerEvent.COMPLETE ->
                if (before?.state == LearnerState.COMPLETED) return emptyList()
                else LearnerState.COMPLETED
        }
    val starts =
        when {
            event == LearnerEvent.START -> (before?.starts ?: 0) + 1
            event == LearnerEvent.COMPLETE && !wasPlayed -> 1
            else -> before?.starts ?: 0
        }
    val firstPlay = !wasPlayed && state != LearnerState.OPENED
    val firstCompletion = state == LearnerState.COMPLETED && before?.state != LearnerState.COMPLETED
    val counters = buildList {
        if (before == null) add(LabStatsDocument.OPENS)
        if (firstPlay) add(LabStatsDocument.LEARNERS)
        if (starts > (before?.starts ?: 0)) add(LabStatsDocument.STARTS)
        if (firstCompletion) add(LabStatsDocument.COMPLETERS)
    }
    val times = buildList {
        if (before == null) add(LearnerDocument::openedAt.name)
        if (firstPlay) add(LearnerDocument::startedAt.name)
        if (firstCompletion) add(LearnerDocument::completedAt.name)
    }
    val record = LearnerDocument(uid, state, starts)
    val path = CommunityPaths.learner(labId, uid)
    val transforms = times.map(FieldTransform::ServerTime)
    val learnerWrite =
        if (current == null)
            DocumentWrite.set(
                path,
                record,
                transforms = transforms,
                precondition = Precondition.Exists(false),
            )
        else
            DocumentWrite.set(
                path,
                record,
                SetMode.MERGE,
                transforms,
                Precondition.UpdatedAt(current.updateTime),
            )
    return listOf(learnerWrite, counterWrite(labId, counters.map { it to 1L }))
}

/** One write moving the lab's counters: each [moves] entry is a counter's path and its step. */
internal fun counterWrite(labId: String, moves: List<Pair<String, Long>>): DocumentWrite =
    DocumentWrite.transform(
        CommunityPaths.lab(labId),
        moves.map { (counter, by) -> FieldTransform.Increment(counter, by) },
    )
