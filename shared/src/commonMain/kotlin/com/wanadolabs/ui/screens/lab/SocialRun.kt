package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.Variant
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.community.CommunityLabVersion
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeagueProblem
import com.wanadolabs.data.league.LeagueRoundRepository
import com.wanadolabs.data.model.CORE_PACK
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.moderation_back
import wanadolabs.shared.generated.resources.social_back_to_lab
import wanadolabs.shared.generated.resources.social_error
import wanadolabs.shared.generated.resources.social_view_results

/**
 * Which lab to open and what its result is for. The lab engine runs them all alike; only where the
 * lab comes from and where its stars go differ.
 */
sealed interface LabRequest {
    /**
     * A workshop lab, or the learner's own saved lab; stars go to their progress. [origin] says
     * where it was opened from.
     */
    data class Ordinary(val id: String, val origin: LabOrigin = LabOrigin.PATH) : LabRequest

    /** Community lab [id]; finishing it is recorded on the lab. */
    data class Community(val id: String) : LabRequest

    /** Challenge [id]'s next lab; the stars are the challenge result. */
    data class Challenge(val id: String) : LabRequest

    /** League round [roundId]'s next lab; the stars are the round result. */
    data class Round(val leagueId: String, val roundId: String) : LabRequest

    /** A moderator trying the version of community lab [labId] waiting for review; nothing kept. */
    data class Review(val labId: String) : LabRequest
}

/** Where an ordinary lab was opened from, which decides where finishing it leads. */
enum class LabOrigin {
    /** Home, a workshop's path, or a lab's "Next lab". */
    PATH,

    /** Another lab, as a detour: the safety lab offered when the bench refuses a change. */
    LAB,
}

/** Where sending a finished run's result stands. */
sealed interface ResultSubmission {
    /** The lab isn't finished yet. */
    data object NotStarted : ResultSubmission

    /** The result is on its way. */
    data object Sending : ResultSubmission

    /** The server has the result. */
    data object Confirmed : ResultSubmission

    /** Sending failed, for [problem]; it can be tried again. */
    data class Failed(val problem: UiText) : ResultSubmission
}

/**
 * Sends a finished run's stars once, through [submit], and keeps them while a failed send is tried
 * again, so a retry sends the same result.
 */
class SocialCompletion(
    private val scope: CoroutineScope,
    private val submit: suspend (Int) -> Result<Unit>,
) {
    var state by mutableStateOf<ResultSubmission>(ResultSubmission.NotStarted)
        private set

    private var stars: Int? = null

    /** The run finished with [value] stars: sends them, once. */
    fun complete(value: Int) {
        if (stars != null) return
        stars = value
        send()
    }

    /** Sends the result again after a failure. */
    fun retry() {
        if (state is ResultSubmission.Failed) send()
    }

    private fun send() {
        val value = stars ?: return
        state = ResultSubmission.Sending
        scope.launch {
            state =
                submit(value)
                    .fold(
                        { ResultSubmission.Confirmed },
                        { ResultSubmission.Failed(UiText.of(it, Res.string.social_error)) },
                    )
        }
    }
}

/** A lab ready to open for a [LabRequest] other than an ordinary one. */
internal data class SocialRun(
    val info: LabInfo,
    val spec: LabSpec,
    val variant: Variant?,
    val finish: LabFinish,
    val submit: suspend (Int) -> Result<Unit>,
)

/**
 * Opens the lab a request names, at the version it is pinned to (a challenge or round plays the
 * versions it was made with), and says where its result goes.
 */
internal class SocialRunLoader(
    private val content: ContentRepository,
    private val community: CommunityRepository,
    private val challenges: ChallengeRepository,
    private val rounds: LeagueRoundRepository,
    private val moderation: ModerationRepository,
) {
    /** Loads [request]'s lab, downloading what it needs ([download] reports progress). */
    suspend fun open(
        request: LabRequest,
        download: (Long, Long) -> Unit,
        fieldPacks: suspend (String, (Long, Long) -> Unit) -> Unit,
    ): SocialRun =
        when (request) {
            is LabRequest.Ordinary -> error("Ordinary labs have their own loader")
            is LabRequest.Community -> {
                val version = community.start(request.id).getOrThrow()
                val (info, spec) = communityLab(version, download, fieldPacks)
                SocialRun(
                    info,
                    spec,
                    null,
                    LabFinish.BackToSocial(Res.string.social_back_to_lab),
                ) { stars ->
                    community.recordCompletion(request.id, version.number, stars).map {}
                }
            }
            is LabRequest.Challenge -> challenge(request.id, download, fieldPacks)
            is LabRequest.Round -> round(request.leagueId, request.roundId, download)
            is LabRequest.Review -> {
                val version = moderation.versionToReview(request.labId).getOrThrow()
                val (info, spec) = communityLab(version, download, fieldPacks)
                // A review records nothing.
                SocialRun(info, spec, null, LabFinish.BackToSocial(Res.string.moderation_back)) {
                    Result.success(Unit)
                }
            }
        }

    private suspend fun challenge(
        id: String,
        download: (Long, Long) -> Unit,
        fieldPacks: suspend (String, (Long, Long) -> Unit) -> Unit,
    ): SocialRun {
        if (challenges.pendingResults(id).isNotEmpty()) challenges.syncPending().getOrThrow()
        val play = challenges.play(id).getOrThrow()
        val position = play.position ?: throw ChallengeException(ChallengeProblem.ALREADY_FINISHED)
        val lab = play.nextLab ?: throw ChallengeException(ChallengeProblem.ALREADY_FINISHED)
        val loaded =
            if (play.challenge.sequence.scope == ChallengeScope.CUSTOM) {
                val version = community.pinnedVersion(lab.id, lab.version).getOrThrow()
                if (version.number != lab.version)
                    throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
                communityLab(version, download, fieldPacks)
            } else pinned(lab.id, lab.version, download)
        val variant = play.startingVariant(loaded.second, lab.version)
        val finish =
            if (position + 1 < play.challenge.labCount) LabFinish.NextInSequence
            else LabFinish.BackToSocial(Res.string.social_view_results)
        return SocialRun(loaded.first, loaded.second, variant, finish) { stars ->
            challenges.submitResult(id, position, stars).map {}
        }
    }

    private suspend fun round(
        leagueId: String,
        roundId: String,
        download: (Long, Long) -> Unit,
    ): SocialRun {
        val round =
            rounds.currentRound(leagueId).getOrThrow()?.takeIf { it.id == roundId }
                ?: throw LeagueException(LeagueProblem.ROUND_CLOSED)
        val attempt = rounds.start(leagueId, roundId).getOrThrow()
        val position = attempt.completedLabs
        val lab =
            round.sequence.labs.getOrNull(position)
                ?: throw LeagueException(LeagueProblem.ROUND_CLOSED)
        val (info, spec) = pinned(lab.id, lab.version, download)
        val variant = spec.versions[round.sequence.variantAt(position, spec.versions.size)]
        val finish =
            if (position + 1 < round.sequence.labs.size) LabFinish.NextInSequence
            else LabFinish.BackToSocial(Res.string.social_view_results)
        return SocialRun(info, spec, variant, finish) { stars ->
            rounds.submitResult(leagueId, roundId, position, stars).map {}
        }
    }

    /** A community lab version, parsed, with its workshop's packs downloaded. */
    private suspend fun communityLab(
        version: CommunityLabVersion,
        download: (Long, Long) -> Unit,
        fieldPacks: suspend (String, (Long, Long) -> Unit) -> Unit,
    ): Pair<LabInfo, LabSpec> {
        val spec = parseLab(version.spec)
        fieldPacks(spec.field, download)
        val info =
            LabInfo(
                id = version.labId,
                title = version.title,
                activity = spec.activity,
                pack = CORE_PACK,
            )
        return info to spec
    }

    private suspend fun pinned(
        id: String,
        version: Int,
        download: (Long, Long) -> Unit,
    ): Pair<LabInfo, LabSpec> {
        val info =
            content.catalog?.lab(id) ?: throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        val current = content.pack(info.pack)?.version
        // Only the current version is published: an older pin is labelled, not loaded.
        if (current != null && version < current)
            throw ChallengeException(ChallengeProblem.OLDER_LAB_VERSION)
        if (current != version) throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        content.ensure(info.pack, download)
        if (content.pack(info.pack)?.version != version)
            throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        return info to content.lab(info)
    }
}
