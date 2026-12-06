package com.wanadolabs.challenge

import com.wanadolabs.TestPacks
import com.wanadolabs.challenge.ChallengeFixtures.CHALLENGE
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.challenge.Attempt
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.Challenge
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.data.challenge.ChallengePaths
import com.wanadolabs.data.challenge.ChallengePlay
import com.wanadolabs.data.challenge.ChallengePolicy
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeScore
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.challenge.ChallengeState
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.data.challenge.ChallengeTheme
import com.wanadolabs.data.challenge.ParticipantState
import com.wanadolabs.data.challenge.PendingResult
import com.wanadolabs.data.challenge.RematchMode
import com.wanadolabs.data.challenge.StandingsCursor
import com.wanadolabs.data.challenge.placesAfter
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.fields.electronics.ElectronicsField
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.runBlocking

/** The pure rules of a challenge: its states, places, and how a learner moves through its labs. */
class ChallengeRulesOfPlayTest {
    private val now = FakeFirestore.NOW

    private fun challenge(
        participants: Int = 2,
        finished: Int = 0,
        withdrawn: Int = 0,
        status: ChallengeStatus = ChallengeStatus.OPEN,
        age: Duration = 1.hours,
    ) =
        Challenge(
            id = CHALLENGE,
            creatorId = "u1",
            kind = ChallengeKind.RANKED,
            theme = ChallengeTheme.CIRCUIT_SPRINT,
            sequence = ChallengeFixtures.SEQUENCE,
            maxParticipants = 3,
            participantCount = participants,
            finishedCount = finished,
            withdrawnCount = withdrawn,
            status = status,
            createdAt = now - age,
            rematchOf = null,
        )

    private fun attempt(state: AttemptState = AttemptState.PLAYING, stars: List<Int> = listOf()) =
        Attempt(CHALLENGE, "u1", state, stars, now, now, null, null)

    @Test
    fun aChallengesStateFollowsItsCountersAndItsTime() {
        assertEquals(ChallengeState.AWAITING_PARTICIPANTS, challenge(participants = 1).state(now))
        assertEquals(ChallengeState.ACTIVE, challenge(participants = 2, finished = 2).state(now))
        assertEquals(
            ChallengeState.COMPLETED,
            challenge(participants = 3, finished = 2, withdrawn = 1).state(now),
        )
        assertEquals(
            ChallengeState.COMPLETED,
            challenge(participants = 2, finished = 2, age = 8.days).state(now),
        )
        assertEquals(ChallengeState.EXPIRED, challenge(finished = 1, age = 8.days).state(now))
        assertEquals(
            ChallengeState.CANCELLED,
            challenge(status = ChallengeStatus.CANCELLED).state(now),
        )
    }

    @Test
    fun aParticipantsStateAddsTheChallengesTime() {
        val expired = challenge(age = ChallengePolicy.LIFETIME)
        assertEquals(ParticipantState.EXPIRED, attempt().participantState(expired, now))
        assertEquals(
            ParticipantState.FINISHED,
            attempt(AttemptState.FINISHED, listOf(3, 3, 3)).participantState(expired, now),
        )
        assertEquals(
            ParticipantState.NOT_STARTED,
            attempt(AttemptState.JOINED).participantState(challenge(), now),
        )
    }

    @Test
    fun placesContinueAcrossPagesAndTiesSpanThem() {
        val cursor =
            StandingsCursor(PageCursor(emptyList()), ChallengeScore(3, 8), lastPlace = 2, count = 4)
        val scores = listOf(ChallengeScore(3, 8), ChallengeScore(3, 7), ChallengeScore(3, 7))
        assertEquals(listOf(2, 6, 6), placesAfter(cursor, scores))
        assertEquals(listOf(1, 2, 2), placesAfter(null, scores))
    }

    @Test
    fun onlyChallengeAttemptsHaveAChallenge() {
        assertEquals(
            CHALLENGE,
            ChallengePaths.challengeIdOfAttempt("challenges/$CHALLENGE/attempts/u1"),
        )
        assertNull(ChallengePaths.challengeIdOfAttempt("leagues/L/rounds/R/attempts/u1"))
    }

    @Test
    fun eachScopeHasItsTheme() {
        assertEquals(ChallengeTheme.CIRCUIT_SPRINT, ChallengeTheme.of(ChallengeScope.ELECTRONICS))
        assertEquals(ChallengeTheme.OPERATION_OVERHEAT, ChallengeTheme.of(ChallengeScope.HARDWARE))
        assertEquals(ChallengeTheme.SCIENCE_GAUNTLET, ChallengeTheme.of(ChallengeScope.MIXED))
        assertEquals(ChallengeTheme.CUSTOM, ChallengeTheme.of(ChallengeScope.CUSTOM))
    }

    @Test
    fun theRulesNameEveryPlaceOfASequenceAndCountTheSameActions() {
        // The rules check each lab of a 3- or 5-lab sequence by its place, having no loops.
        assertEquals(listOf(3, 5), ChallengeSequence.LENGTHS)
        val rules = rulesText()
        assertTrue(
            "withinRateLimit('${ChallengePolicy.CHALLENGE_ACTION}', challengesPerDay())" in rules
        )
        assertTrue(
            "withinRateLimit('${ChallengePolicy.LINK_ACTION}', challengeLinksPerDay())" in rules
        )
    }

    @Test
    fun everyoneStartsTheSameVariantAndOnlyThePinnedVersion() {
        val lab = parseLab(TestPacks.current("electronics-p1", "labs/01.json"))
        val play = ChallengePlay(challenge(), attempt(), NoRepository)
        val variant = play.startingVariant(lab, version = 1)
        assertEquals(
            lab.versions[ChallengeFixtures.SEQUENCE.variantAt(0, lab.versions.size)],
            variant,
        )
        val refused = assertFailsWith<ChallengeException> { play.startingVariant(lab, 2) }
        assertEquals(ChallengeProblem.WRONG_LAB_VERSION, refused.problem)

        // An unfinished run has no result to record.
        val runner = LabRunner(lab, ElectronicsField).also { play.start(it, version = 1) }
        assertFailsWith<IllegalArgumentException> { runBlocking { play.record(runner) } }
    }

    @Test
    fun theNextLabCountsResultsStillWaitingToBeSent() {
        val waiting =
            object : ChallengeRepository by NoRepository {
                override fun pendingResults(challengeId: String) =
                    listOf(PendingResult(CHALLENGE, 1, 2))
            }
        val play = ChallengePlay(challenge(), attempt(stars = listOf(3)), waiting)
        assertEquals(2, play.position)
        assertEquals(ChallengeFixtures.SEQUENCE.labs[2], play.nextLab)
        assertNull(
            ChallengePlay(challenge(), attempt(AttemptState.WITHDRAWN), NoRepository).position
        )
    }

    private fun rulesText(): String =
        listOf("firebase", "../firebase", "../../firebase")
            .map { File(it, "firestore.rules") }
            .first { it.isFile }
            .readText()

    /** A repository for play that never leaves the device. */
    private object NoRepository : ChallengeRepository {
        override suspend fun create(
            scope: ChallengeScope,
            difficulty: Int,
            length: Int,
            maxParticipants: Int,
            kind: ChallengeKind,
        ) = error("unused")

        override suspend fun createCustom(
            communityLabId: String,
            version: Int,
            difficulty: Int?,
            maxParticipants: Int,
        ) = error("unused")

        override suspend fun challenge(id: String) = error("unused")

        override suspend fun myAttempt(challengeId: String) = error("unused")

        override suspend fun play(challengeId: String) = error("unused")

        override suspend fun submitResult(
            challengeId: String,
            position: Int,
            stars: Int,
        ) = error("unused")

        override fun pendingResults(challengeId: String) = emptyList<PendingResult>()

        override suspend fun syncPending() = error("unused")

        override suspend fun withdraw(challengeId: String) = error("unused")

        override suspend fun standings(challengeId: String, after: StandingsCursor?) =
            error("unused")

        override suspend fun history(after: PageCursor?) = error("unused")

        override suspend fun rematch(previousId: String, mode: RematchMode) = error("unused")

        override suspend fun cancel(challengeId: String) = error("unused")
    }
}
