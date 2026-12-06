package com.wanadolabs.challenge

import com.russhwolf.settings.MapSettings
import com.wanadolabs.TestPacks
import com.wanadolabs.data.challenge.AttemptDocument
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeDocument
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.data.challenge.ChallengeLab
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.data.challenge.ChallengeTheme
import com.wanadolabs.data.challenge.InvitationDocument
import com.wanadolabs.data.challenge.InvitationPreview
import com.wanadolabs.data.challenge.InvitationState
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.data.repository.ContentRepositoryImpl
import java.io.File
import kotlin.time.Clock
import kotlin.time.Instant

/** Documents and services the challenge tests share. */
object ChallengeFixtures {
    const val CHALLENGE = "AAAAAAAAAAAAAAAAAAAA"
    const val CHALLENGE_PATH = "challenges/$CHALLENGE"

    val SEQUENCE =
        ChallengeSequence(
            ChallengeScope.ELECTRONICS,
            difficulty = 1,
            labs =
                listOf(
                    ChallengeLab("electronics/p1/01", 1),
                    ChallengeLab("electronics/p1/02", 1),
                    ChallengeLab("electronics/p1/03", 1),
                ),
            seed = 7,
        )

    fun clockAt(time: Instant) =
        object : Clock {
            override fun now() = time
        }

    internal fun challenge(
        creator: String = "u1",
        participants: Int = 2,
        finished: Int = 0,
        status: ChallengeStatus = ChallengeStatus.OPEN,
        createdAt: Instant = FakeFirestore.NOW,
        rematchOf: String? = null,
    ) =
        ChallengeDocument(
            creatorId = creator,
            kind = ChallengeKind.RANKED,
            sequence = SEQUENCE,
            theme = ChallengeTheme.CIRCUIT_SPRINT,
            maxParticipants = 4,
            participantCount = participants,
            finishedCount = finished,
            withdrawnCount = 0,
            status = status,
            createdAt = createdAt,
            rematchOf = rematchOf,
        )

    internal fun attempt(
        uid: String,
        state: AttemptState = AttemptState.PLAYING,
        stars: List<Int> = emptyList(),
    ) =
        AttemptDocument(
            uid = uid,
            state = state,
            stars = stars,
            totalStars = stars.sum(),
            completedLabs = stars.size,
            joinedAt = FakeFirestore.NOW,
            startedAt = FakeFirestore.NOW.takeIf { state != AttemptState.JOINED },
        )

    internal fun invitation(
        recipient: String? = null,
        state: InvitationState =
            if (recipient == null) InvitationState.ACTIVE else InvitationState.PENDING,
        uses: Int = 0,
        createdAt: Instant = FakeFirestore.NOW,
    ) =
        InvitationDocument(
            challengeId = CHALLENGE,
            inviterId = "u1",
            state = state,
            maxUses = if (recipient == null) 3 else 1,
            uses = uses,
            preview =
                InvitationPreview(
                    ChallengeTheme.CIRCUIT_SPRINT,
                    ChallengeScope.ELECTRONICS,
                    ChallengeKind.RANKED,
                    labCount = 3,
                    difficulty = 1,
                ),
            recipientId = recipient,
            createdAt = createdAt,
        )

    /** The real catalog and manifest, read from the packs on disk. */
    suspend fun content(): ContentRepositoryImpl =
        ContentRepositoryImpl(DiskPacks, DiskPacks, PreferencesManager(MapSettings())).also {
            check(it.load()) { "The packs on disk could not be read" }
        }

    private object DiskPacks : PackSource {
        override val bundled = true

        override suspend fun manifest(): String = TestPacks.text("manifest.json")

        override suspend fun file(pack: PackInfo, path: String): ByteArray =
            File(TestPacks.root, "${pack.id}/${pack.version}/$path").readBytes()
    }
}
