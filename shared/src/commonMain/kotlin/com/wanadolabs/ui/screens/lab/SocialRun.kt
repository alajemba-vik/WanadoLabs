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
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeagueProblem
import com.wanadolabs.data.league.LeagueRoundRepository
import com.wanadolabs.data.model.CORE_PACK
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_back_to_lab
import wanadolabs.shared.generated.resources.social_error
import wanadolabs.shared.generated.resources.social_view_results

/** The UI orchestration context, not a mode in the lab engine. */
sealed interface LabRequest {
    data class Ordinary(val id: String) : LabRequest

    data class Community(val id: String) : LabRequest

    data class Challenge(val id: String) : LabRequest

    data class Round(val leagueId: String, val roundId: String) : LabRequest
}

/** How one finished run's social result is being recorded. */
sealed interface ResultSubmission {
    data object NotStarted : ResultSubmission

    data object Sending : ResultSubmission

    data object Confirmed : ResultSubmission

    data class Failed(val problem: UiText) : ResultSubmission
}

/** Keeps a finished lab's result stable while a retry is pending. */
class SocialCompletion(
    private val scope: CoroutineScope,
    private val submit: suspend (Int) -> Result<Unit>,
) {
    var state by mutableStateOf<ResultSubmission>(ResultSubmission.NotStarted)
        private set

    private var stars: Int? = null

    fun complete(value: Int) {
        if (stars != null) return
        stars = value
        send()
    }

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
                        {
                            ResultSubmission.Failed(
                                dataProblemWords(it) ?: UiText.Resource(Res.string.social_error)
                            )
                        },
                    )
        }
    }
}

internal data class SocialRun(
    val info: LabInfo,
    val spec: LabSpec,
    val variant: Variant?,
    val finish: LabFinish,
    val submit: suspend (Int) -> Result<Unit>,
)

/** Loads pinned lab versions and uses the existing repository's actual result submission. */
internal class SocialRunLoader(
    private val content: ContentRepository,
    private val community: CommunityRepository,
    private val challenges: ChallengeRepository,
    private val rounds: LeagueRoundRepository,
) {
    suspend fun open(
        request: LabRequest,
        download: (Long, Long) -> Unit,
        fieldPacks: suspend (String, (Long, Long) -> Unit) -> Unit,
    ): SocialRun =
        when (request) {
            is LabRequest.Ordinary -> error("Ordinary labs have their own loader")
            is LabRequest.Community -> {
                val version = community.start(request.id).getOrThrow()
                val spec = parseLab(version.spec)
                fieldPacks(spec.field, download)
                SocialRun(
                    LabInfo(
                        id = request.id,
                        title = version.title,
                        activity = spec.activity,
                        pack = CORE_PACK,
                    ),
                    spec,
                    null,
                    LabFinish.BackToSocial(Res.string.social_back_to_lab),
                ) { stars ->
                    community.recordCompletion(request.id, version.number, stars).map { Unit }
                }
            }
            is LabRequest.Challenge -> challenge(request.id, download, fieldPacks)
            is LabRequest.Round -> round(request.leagueId, request.roundId, download)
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
                val spec = parseLab(version.spec)
                fieldPacks(spec.field, download)
                LabInfo(
                    id = lab.id,
                    title = version.title,
                    activity = spec.activity,
                    pack = CORE_PACK,
                ) to spec
            } else pinned(lab.id, lab.version, download)
        val variant = play.startingVariant(loaded.second, lab.version)
        val finish =
            if (position + 1 < play.challenge.labCount) LabFinish.NextSocial(id)
            else LabFinish.BackToSocial(Res.string.social_view_results)
        return SocialRun(loaded.first, loaded.second, variant, finish) { stars ->
            challenges.submitResult(id, position, stars).map { Unit }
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
            if (position + 1 < round.sequence.labs.size) LabFinish.NextSocial(roundId)
            else LabFinish.BackToSocial(Res.string.social_view_results)
        return SocialRun(info, spec, variant, finish) { stars ->
            rounds.submitResult(leagueId, roundId, position, stars).map { Unit }
        }
    }

    private suspend fun pinned(
        id: String,
        version: Int,
        download: (Long, Long) -> Unit,
    ): Pair<LabInfo, LabSpec> {
        val info =
            content.catalog?.lab(id) ?: throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        if (content.pack(info.pack)?.version != version)
            throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        content.ensure(info.pack, download)
        if (content.pack(info.pack)?.version != version)
            throw ChallengeException(ChallengeProblem.WRONG_LAB_VERSION)
        return info to content.lab(info)
    }
}
