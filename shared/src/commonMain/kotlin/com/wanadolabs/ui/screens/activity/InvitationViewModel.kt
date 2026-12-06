package com.wanadolabs.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.challenge.ChallengeInvitation
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.LeagueInvitation
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.repository.AuthRepository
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
    val step: ParticipationStep = ParticipationStep.SIGN_IN,
    val loading: Boolean = false,
    val problem: UiText? = null,
)

/**
 * A challenge or league invitation opened from its link. Anyone may read the preview, signed in or
 * not; joining needs an account and a public identity, and goes through the invitation's
 * repository.
 */
class InvitationViewModel(
    private val challenges: ChallengeInvitationRepository,
    private val leagues: LeagueInvitationRepository,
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
                is ShareLink.Lab -> return@run
            }
        val step = ParticipationStep.of(auth, profiles)
        _state.update { it.copy(preview = preview, step = step) }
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
