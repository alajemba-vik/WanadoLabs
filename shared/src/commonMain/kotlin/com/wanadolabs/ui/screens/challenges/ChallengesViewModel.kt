package com.wanadolabs.ui.screens.challenges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.challenge.*
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.safety.blockedIds
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

data class ChallengesUiState(
    val history: List<ChallengeEntry> = emptyList(),
    val invitations: List<ChallengeInvitation> = emptyList(),
    val challenge: Challenge? = null,
    val attempt: Attempt? = null,
    val standings: List<Standing> = emptyList(),
    val learners: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val nextStanding: StandingsCursor? = null,
    val loading: Boolean = false,
    val hasIdentity: Boolean = false,
    val signedIn: Boolean = false,
    val problem: UiText? = null,
    val link: String? = null,
)

/** A challenge's history and results are returned by the repository, including shared ties. */
class ChallengesViewModel(
    private val challenges: ChallengeRepository,
    private val invites: ChallengeInvitationRepository,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val content: ContentRepository,
    private val safety: com.wanadolabs.data.safety.SafetyRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ChallengesUiState(signedIn = auth.signedIn))
    val state = _state.asStateFlow()
    val uid: String?
        get() = auth.account?.uid

    fun history(append: Boolean = false) = perform {
        val profile = profiles.ownProfile().getOrThrow()
        _state.update { it.copy(hasIdentity = profile != null) }
        if (profile == null) return@perform
        val page = challenges.history(if (append) _state.value.next else null).getOrThrow()
        val pending = invites.pending().getOrThrow()
        _state.update {
            it.copy(
                history =
                    (if (append) it.history + page.items else page.items).distinctBy { entry ->
                        entry.challenge.id
                    },
                invitations = pending.items,
                next = page.next,
            )
        }
    }

    fun open(id: String) = perform {
        _state.update { it.copy(challenge = null, attempt = null, standings = emptyList()) }
        val challenge = challenges.challenge(id).getOrThrow() ?: return@perform
        val attempt = challenges.myAttempt(id).getOrThrow()
        _state.update { it.copy(challenge = challenge, attempt = attempt) }
        readStandings(id, false)
    }

    fun moreStandings(id: String) = perform { readStandings(id, true) }

    private suspend fun readStandings(id: String, append: Boolean) {
        val page =
            challenges.standings(id, if (append) _state.value.nextStanding else null).getOrThrow()
        val blocked = safety.blockedIds().getOrThrow()
        val visible = page.standings.filterNot { it.attempt.uid in blocked }
        val names = profiles.learners(visible.map { it.attempt.uid }).getOrThrow()
        _state.update {
            it.copy(
                standings = if (append) it.standings + visible else visible,
                learners = it.learners + names,
                nextStanding = page.next,
            )
        }
    }

    fun create(choice: ChallengeChoice, open: (String) -> Unit) = perform {
        val result =
            challenges
                .create(choice.scope, choice.difficulty, choice.length, choice.players)
                .getOrThrow()
        open(result.id)
    }

    fun invite(challenge: Challenge) = perform {
        val invitation =
            invites
                .createLink(
                    challenge.id,
                    challenge.maxParticipants - challenge.participantCount,
                )
                .getOrThrow()
        _state.update { it.copy(link = ShareLink.Challenge(invitation.id).url) }
    }

    fun rematch(id: String, open: (String) -> Unit) = perform {
        val result = challenges.rematch(id, RematchMode.NEW_LABS).getOrThrow()
        open(result.id)
    }

    fun accept(id: String, open: (String) -> Unit) = perform {
        val attempt = invites.accept(id).getOrThrow()
        open(attempt.challengeId)
    }

    fun decline(id: String) = perform {
        invites.decline(id).getOrThrow()
        _state.update {
            it.copy(invitations = it.invitations.filterNot { invite -> invite.id == id })
        }
    }

    fun clearLink() = _state.update { it.copy(link = null) }

    fun labTitle(id: String): String? = content.catalog?.lab(id)?.title

    private fun perform(action: suspend () -> Unit) {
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
