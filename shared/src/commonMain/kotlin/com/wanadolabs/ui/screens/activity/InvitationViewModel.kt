package com.wanadolabs.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.challenge.ChallengeInvitation
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.LeagueInvitation
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.league.LeagueRepository
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.screens.SocialActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What an invitation link offers, read before joining. */
sealed interface InvitationPreview {
    /** A challenge invitation. */
    data class Challenge(val invite: ChallengeInvitation) : InvitationPreview

    /** A league invitation. */
    data class League(val invite: LeagueInvitation) : InvitationPreview
}

/** The invitation page: the preview and the reader's next step. */
data class InvitationUiState(
    val preview: InvitationPreview? = null,
    /** Who sent it; null while unknown or when their account is gone. */
    val inviter: LearnerSummary? = null,
    /** A challenge's players so far and its places, once signed in to read them. */
    val players: Pair<Int, Int>? = null,
    /** The reader blocked the inviter, so joining would be refused. */
    val blockedInviter: Boolean = false,
    val step: ParticipationStep = ParticipationStep.CHECKING,
    val loading: Boolean = false,
    val problem: UiText? = null,
    /** The reader is already in the league or challenge: the page opens it instead. */
    val alreadyIn: ActivityResource? = null,
)

/**
 * A challenge or league invitation opened from its link. Anyone may read the preview, signed in or
 * not; joining needs an account and a public identity, and goes through the invitation's
 * repository.
 */
class InvitationViewModel(
    private val challenges: ChallengeInvitationRepository,
    private val challengeReader: ChallengeRepository,
    private val safety: SafetyRepository,
    private val leagues: LeagueInvitationRepository,
    private val leagueReader: LeagueRepository,
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(InvitationUiState())
    val state: StateFlow<InvitationUiState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(loading = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** Reads what [link] invites to, and what the reader must do before joining. */
    fun preview(link: ShareLink) = actions.run {
        val preview =
            when (link) {
                is ShareLink.Challenge ->
                    InvitationPreview.Challenge(challenges.preview(link.token).getOrThrow())
                is ShareLink.League ->
                    InvitationPreview.League(leagues.preview(link.token).getOrThrow())
                is ShareLink.Lab,
                is ShareLink.OfficialLab -> return@run
            }
        // Someone already in it has nothing to join: the link opens the league or challenge.
        val alreadyIn =
            if (auth.account == null) null
            else
                when (preview) {
                    is InvitationPreview.Challenge ->
                        preview.invite.challengeId
                            .takeIf {
                                challengeReader.myAttempt(it).getOrNull() != null
                            }
                            ?.let { ActivityResource(ResourceKind.CHALLENGE, it) }
                    is InvitationPreview.League ->
                        preview.invite.leagueId
                            .takeIf {
                                leagueReader.league(it).isSuccess
                            }
                            ?.let { ActivityResource(ResourceKind.LEAGUE, it) }
                }
        if (alreadyIn != null) {
            _state.update { it.copy(alreadyIn = alreadyIn) }
            return@run
        }
        val step = ParticipationStep.of(auth, profiles)
        val inviterId =
            when (preview) {
                is InvitationPreview.Challenge -> preview.invite.inviterId
                is InvitationPreview.League -> preview.invite.inviterId
            }
        // Extras: the page still works without them.
        val inviter = profiles.learners(listOf(inviterId)).getOrNull()?.get(inviterId)
        val signedIn = auth.account != null
        val blocked = signedIn && safety.isBlocked(inviterId).getOrNull() == true
        val players =
            (preview as? InvitationPreview.Challenge)
                ?.takeIf { signedIn }
                ?.let { challengeReader.challenge(it.invite.challengeId).getOrNull() }
                ?.let { it.participantCount to it.maxParticipants }
        _state.update {
            it.copy(
                preview = preview,
                step = step,
                inviter = inviter,
                players = players,
                blockedInviter = blocked,
            )
        }
    }

    /** Joins the previewed challenge or league, then opens it. */
    fun accept(navigate: (ActivityResource) -> Unit) = actions.run {
        when (val preview = _state.value.preview) {
            is InvitationPreview.Challenge -> {
                val result = challenges.accept(preview.invite.id).getOrThrow()
                navigate(ActivityResource(ResourceKind.CHALLENGE, result.challengeId))
            }
            is InvitationPreview.League -> {
                val result = leagues.accept(preview.invite.id).getOrThrow()
                navigate(ActivityResource(ResourceKind.LEAGUE, result.id))
            }
            null -> Unit
        }
    }
}
