package com.wanadolabs.challenge

import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.data.challenge.toAttempt
import com.wanadolabs.data.challenge.toChallenge
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.ui.screens.challenges.Ending
import com.wanadolabs.ui.screens.challenges.endingFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days

/** Who is offered Cancel or Leave on a challenge's page. */
class ChallengeEndingTest {
    private val now = FakeFirestore.NOW

    private fun challenge(
        finished: Int = 0,
        status: ChallengeStatus = ChallengeStatus.OPEN,
    ) =
        FirestoreDocument(
                ChallengeFixtures.CHALLENGE_PATH,
                ChallengeFixtures.challenge(finished = finished, status = status),
                now,
            )
            .toChallenge()

    private fun attempt(uid: String, state: AttemptState = AttemptState.PLAYING) =
        FirestoreDocument(
                "${ChallengeFixtures.CHALLENGE_PATH}/attempts/$uid",
                ChallengeFixtures.attempt(uid, state),
                now,
            )
            .toAttempt(ChallengeFixtures.CHALLENGE)

    @Test
    fun aReaderWithoutAnAttemptIsOfferedNothing() {
        assertNull(endingFor(challenge(), null, "u9", now))
        assertNull(endingFor(challenge(), null, null, now))
    }

    @Test
    fun theCreatorCancelsWhileNobodyHasFinishedAndLeavesAfter() {
        assertEquals(Ending.CANCEL, endingFor(challenge(), attempt("u1"), "u1", now))
        assertEquals(
            Ending.WITHDRAW,
            endingFor(challenge(finished = 1), attempt("u1"), "u1", now),
        )
    }

    @Test
    fun aParticipantStillPlayingLeaves() {
        assertEquals(Ending.WITHDRAW, endingFor(challenge(), attempt("u2"), "u2", now))
        assertEquals(
            Ending.WITHDRAW,
            endingFor(challenge(), attempt("u2", AttemptState.JOINED), "u2", now),
        )
    }

    @Test
    fun nothingToEndOnceFinishedLeftCancelledOrExpired() {
        assertNull(endingFor(challenge(), attempt("u2", AttemptState.FINISHED), "u2", now))
        assertNull(endingFor(challenge(), attempt("u2", AttemptState.WITHDRAWN), "u2", now))
        assertNull(
            endingFor(challenge(status = ChallengeStatus.CANCELLED), attempt("u2"), "u2", now)
        )
        assertNull(endingFor(challenge(), attempt("u2"), "u2", now + 30.days))
    }
}
