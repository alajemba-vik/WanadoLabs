package com.wanadolabs.ui.screens.leagues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.*
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.blockedIds
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import com.wanadolabs.ui.screens.challenges.ChallengeChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

data class LeagueUiState(
    val leagues: List<League> = emptyList(),
    val invitations: List<LeagueInvitation> = emptyList(),
    val next: PageCursor? = null,
    val league: League? = null,
    val round: LeagueRound? = null,
    val attempt: RoundAttempt? = null,
    val standings: List<Standing<LeagueMember>> = emptyList(),
    val roundStandings: List<Standing<RoundAttempt>> = emptyList(),
    val nextStanding: StandingsCursor? = null,
    val nextRoundStanding: StandingsCursor? = null,
    val learners: Map<String, LearnerSummary?> = emptyMap(),
    val signedIn: Boolean = false,
    val hasIdentity: Boolean = false,
    val loading: Boolean = false,
    val problem: UiText? = null,
    val notice: UiText? = null,
    val link: String? = null,
)

/** League membership, rounds and standings remain separate from personal progression. */
class LeagueViewModel(
    private val leagues: LeagueRepository,
    private val rounds: LeagueRoundRepository,
    private val invitations: LeagueInvitationRepository,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val challenges: ChallengeRepository,
    private val challengeInvites: ChallengeInvitationRepository,
    private val safety: com.wanadolabs.data.safety.SafetyRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LeagueUiState(signedIn = auth.signedIn))
    val state = _state.asStateFlow()
    val uid: String?
        get() = auth.account?.uid

    fun refresh(append: Boolean = false) = perform {
        val profile = profiles.ownProfile().getOrThrow()
        _state.update { it.copy(hasIdentity = profile != null) }
        if (profile == null) return@perform
        val page = leagues.myLeagues(if (append) _state.value.next else null).getOrThrow()
        val pending = invitations.received().getOrThrow()
        _state.update {
            it.copy(
                leagues =
                    (if (append) it.leagues + page.items else page.items).distinctBy { league ->
                        league.id
                    },
                invitations = pending.items,
                next = page.next,
            )
        }
    }

    fun open(id: String) = perform { read(id) }

    private suspend fun read(id: String) {
        val league = leagues.league(id).getOrThrow()
        val round = rounds.currentRound(id).getOrThrow()
        val attempt =
            if (round == null) null
            else
                uid?.let {
                    rounds.attempt(id, round.id, it).getOrThrow()
                }
        _state.update { it.copy(league = league, round = round, attempt = attempt) }
        readStandings(id, false)
        if (round != null) readRound(id, round.id, false)
    }

    fun moreStandings(id: String) = perform { readStandings(id, true) }

    fun moreRound(id: String, roundId: String) = perform { readRound(id, roundId, true) }

    private suspend fun readStandings(id: String, append: Boolean) {
        val page =
            rounds
                .leagueStandings(
                    id,
                    if (append) _state.value.nextStanding else null,
                )
                .getOrThrow()
        val blocked = safety.blockedIds().getOrThrow()
        val visible = page.entries.filterNot { it.entry.uid in blocked }
        val learners = profiles.learners(visible.map { it.entry.uid }).getOrThrow()
        _state.update {
            it.copy(
                standings = if (append) it.standings + visible else visible,
                nextStanding = page.next,
                learners = it.learners + learners,
            )
        }
    }

    private suspend fun readRound(id: String, roundId: String, append: Boolean) {
        val page =
            rounds
                .roundStandings(
                    id,
                    roundId,
                    if (append) _state.value.nextRoundStanding else null,
                )
                .getOrThrow()
        val blocked = safety.blockedIds().getOrThrow()
        val visible = page.entries.filterNot { it.entry.uid in blocked }
        val names = profiles.learners(visible.map { it.entry.uid }).getOrThrow()
        _state.update {
            it.copy(
                roundStandings = if (append) it.roundStandings + visible else visible,
                nextRoundStanding = page.next,
                learners = it.learners + names,
            )
        }
    }

    fun create(details: LeagueDetails, limit: Int, onOpen: (String) -> Unit) = perform {
        onOpen(leagues.create(details, limit).getOrThrow().id)
    }

    fun invite(league: League) = perform {
        val invitation =
            invitations
                .createLink(
                    league.id,
                    league.memberLimit - league.memberCount,
                )
                .getOrThrow()
        _state.update { it.copy(link = ShareLink.League(invitation.id).url) }
    }

    fun openRound(id: String, choice: ChallengeChoice) = perform {
        rounds.openRound(id, choice.scope, choice.difficulty, choice.length).getOrThrow()
        read(id)
    }

    fun accept(id: String, open: (String) -> Unit) = perform {
        open(invitations.accept(id).getOrThrow().id)
    }

    fun decline(id: String) = perform {
        invitations.decline(id).getOrThrow()
        _state.update {
            it.copy(invitations = it.invitations.filterNot { invite -> invite.id == id })
        }
    }

    fun challengeMember(
        leagueId: String,
        memberId: String,
        choice: ChallengeChoice,
        open: (String) -> Unit,
    ) = perform {
        val challenge =
            challenges.create(choice.scope, choice.difficulty, choice.length, 2).getOrThrow()
        challengeInvites.inviteLeagueMember(challenge.id, leagueId, memberId).getOrThrow()
        open(challenge.id)
    }

    fun leave(id: String, onLeft: () -> Unit) = perform {
        leagues.leave(id).getOrThrow()
        onLeft()
    }

    fun clearLink() = _state.update { it.copy(link = null) }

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
