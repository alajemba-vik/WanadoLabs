package com.wanadolabs.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.challenge.ChallengeInvitation
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.league.LeagueInvitation
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

sealed interface InvitationPreview {
    data class Challenge(val invite: ChallengeInvitation) : InvitationPreview

    data class League(val invite: LeagueInvitation) : InvitationPreview
}

data class InvitationUiState(
    val preview: InvitationPreview? = null,
    val loading: Boolean = false,
    val problem: UiText? = null,
    val signedIn: Boolean = false,
    val hasIdentity: Boolean = false,
)

/**
 * Token previews are allowed before authentication; accepting always goes through the repository.
 */
class InvitationViewModel(
    private val challenges: ChallengeInvitationRepository,
    private val leagues: LeagueInvitationRepository,
    private val auth: AuthRepository,
    private val profiles: com.wanadolabs.data.identity.ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(InvitationUiState())
    val state = _state.asStateFlow()

    fun preview(link: ShareLink) = work {
        val preview =
            when (link) {
                is ShareLink.Challenge ->
                    InvitationPreview.Challenge(challenges.preview(link.token).getOrThrow())
                is ShareLink.League ->
                    InvitationPreview.League(leagues.preview(link.token).getOrThrow())
                is ShareLink.Lab -> return@work
            }
        val hasIdentity = auth.signedIn && profiles.ownProfile().getOrThrow() != null
        _state.update { it.copy(preview = preview, hasIdentity = hasIdentity) }
    }

    fun accept(navigate: (ActivityResource) -> Unit) = work {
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

    private fun work(action: suspend () -> Unit) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, problem = null, signedIn = auth.signedIn) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        problem =
                            dataProblemWords(error) ?: UiText.Resource(Res.string.social_error)
                    )
                }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}
