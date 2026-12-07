package com.wanadolabs.ui.screens.leagues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.challenge.ChallengePolicy
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.League
import com.wanadolabs.data.league.LeagueDetails
import com.wanadolabs.data.league.LeagueInvitation
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.league.LeagueMember
import com.wanadolabs.data.league.LeagueRepository
import com.wanadolabs.data.league.LeagueRound
import com.wanadolabs.data.league.LeagueRoundRepository
import com.wanadolabs.data.league.RoundAttempt
import com.wanadolabs.data.league.Standing
import com.wanadolabs.data.league.StandingsCursor
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.blockedIds
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.PageMemory
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.screens.SocialActions
import com.wanadolabs.ui.screens.challenges.ChallengeChoice
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The league pages: the learner's leagues and invitations, or one league with its standings. */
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
    val step: ParticipationStep = ParticipationStep.CHECKING,
    val loading: Boolean = false,
    val openingRound: Boolean = false,
    val problem: UiText? = null,
    val link: String? = null,
)

/**
 * Leagues: the learner's leagues and invitations, and one league with its current round, its
 * standings (league points, separate from XP) and the round's standings. Standings leave out
 * learners the reader blocked.
 */
class LeagueViewModel(
    private val leagues: LeagueRepository,
    private val rounds: LeagueRoundRepository,
    private val invitations: LeagueInvitationRepository,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val challenges: ChallengeRepository,
    private val challengeInvites: ChallengeInvitationRepository,
    private val safety: SafetyRepository,
    private val memory: PageMemory,
) : ViewModel() {
    /** Its last reading, shown at once when the page opens again; see [PageMemory]. */
    private val kept = memory.recall<KeptLeagues>(KEPT)?.takeIf { it.reader == auth.account?.uid }
    private val _state =
        MutableStateFlow(
            kept?.state?.copy(loading = false, openingRound = false, problem = null, link = null)
                ?: LeagueUiState()
        )
    val state: StateFlow<LeagueUiState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(loading = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** The signed-in learner's uid, to mark their own standing. */
    val uid: String?
        get() = auth.account?.uid

    /**
     * The account whose leagues the page shows, once read: coming back to the page as that account
     * refreshes quietly, and another account's (or a signed-out page) never shows them.
     */
    private var leaguesFor: String? = kept?.leaguesFor

    /** Whether the page already shows [reader]'s reading; if not, it lets go of any other's. */
    private fun showsReadingOf(reader: String?): Boolean {
        if (reader == null || reader != leaguesFor) {
            leaguesFor = null
            _state.update { it.copy(leagues = emptyList(), invitations = emptyList(), next = null) }
        }
        return leaguesFor != null
    }

    /** True once the learner read more than the first page of leagues. */
    private var grown = false

    /** Reads the learner's leagues (or their next page) and the invitations waiting. */
    fun refresh(append: Boolean = false) =
        actions.run(quiet = showsReadingOf(uid) && !append) {
            grown = append
            val step = ParticipationStep.of(auth, profiles)
            _state.update { it.copy(step = step) }
            if (step != ParticipationStep.READY) return@run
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
            leaguesFor = uid
        }

    /**
     * While My leagues is on screen: reads the learner's leagues and invitations again every
     * [LEAGUES_WATCH], quietly, so a member count or a new invitation shows without leaving the
     * page. Cancelled with the caller.
     */
    suspend fun watchLeagues() {
        while (true) {
            delay(LEAGUES_WATCH)
            // A list grown with "More" keeps its rows; reading again would cut it to one page.
            if (!_state.value.loading && leaguesFor != null && !grown) refresh()
        }
    }

    /** Reads league [id], its current round and both standings; quietly when it already shows. */
    fun open(id: String) {
        val showing = _state.value.league?.id == id
        actions.run(quiet = showing) {
            // Another league than the one kept from last time never shows while this one loads.
            if (!showing)
                _state.update {
                    it.copy(
                        league = null,
                        round = null,
                        attempt = null,
                        standings = emptyList(),
                        roundStandings = emptyList(),
                        nextStanding = null,
                        nextRoundStanding = null,
                    )
                }
            read(id)
        }
    }

    /**
     * While league [id] is on screen: reads its card every [LEAGUE_WATCH] and, when someone joined
     * or left or the round moved on, the whole page again, quietly. Every [STANDINGS_WATCH] it also
     * reads both standings again, so a member who finishes a lab or the round moves up the table
     * without anyone leaving the page; standings the reader has paged further down stay as they
     * are. Firestore's REST API has no listeners, so this is how others' progress shows. Cancelled
     * with the caller.
     */
    suspend fun watch(id: String) {
        var sinceStandings = Duration.ZERO
        while (true) {
            delay(LEAGUE_WATCH)
            sinceStandings += LEAGUE_WATCH
            val shown = _state.value.league ?: continue
            if (_state.value.loading) continue
            val now = leagues.league(id).getOrNull() ?: continue
            val changed =
                now.memberCount != shown.memberCount ||
                    now.activeRoundId != shown.activeRoundId ||
                    now.ownerId != shown.ownerId
            if (changed) {
                runCatching { read(id) }
                sinceStandings = Duration.ZERO
            } else if (sinceStandings >= STANDINGS_WATCH) {
                sinceStandings = Duration.ZERO
                runCatching {
                    if (!pagedStandings) readStandings(id, false)
                    val round = _state.value.round
                    if (round != null && !pagedRound) readRound(id, round.id, false)
                }
            }
        }
    }

    /**
     * Whether the reader has paged further down either standings, which a quiet re-read would cut.
     */
    private var pagedStandings = false
    private var pagedRound = false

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
        pagedStandings = false
        pagedRound = false
        readStandings(id, false)
        if (round != null) readRound(id, round.id, false)
    }

    /** Reads the next page of standings. */
    fun moreStandings(id: String) = actions.run {
        pagedStandings = true
        readStandings(id, true)
    }

    /** Reads the next page of the round's standings. */
    fun moreRound(id: String, roundId: String) = actions.run {
        pagedRound = true
        readRound(id, roundId, true)
    }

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

    /** Creates a league of up to [limit] members and opens it. */
    fun create(details: LeagueDetails, limit: Int, onOpen: (String) -> Unit) = actions.run {
        onOpen(leagues.create(details, limit).getOrThrow().id)
    }

    /** Makes an invitation link for the places [league] has left. */
    fun invite(league: League) = actions.run {
        val invitation =
            invitations
                .createLink(
                    league.id,
                    league.memberLimit - league.memberCount,
                )
                .getOrThrow()
        _state.update { it.copy(link = ShareLink.League(invitation.id).url) }
    }

    /** Opens a new round of league [id] made from [choice]. */
    fun openRound(id: String, choice: ChallengeChoice) = actions.run {
        _state.update { it.copy(openingRound = true) }
        try {
            rounds.openRound(id, choice.scope, choice.difficulty, choice.length).getOrThrow()
            read(id)
        } finally {
            _state.update { it.copy(openingRound = false) }
        }
    }

    /** Accepts invitation [id] and opens its league. */
    fun accept(id: String, open: (String) -> Unit) = actions.run {
        open(invitations.accept(id).getOrThrow().id)
    }

    /** Declines invitation [id] and drops it from the list. */
    fun decline(id: String) = actions.run {
        invitations.decline(id).getOrThrow()
        _state.update {
            it.copy(invitations = it.invitations.filterNot { invite -> invite.id == id })
        }
    }

    /** Challenges league member [memberId] one to one and opens the challenge. */
    fun challengeMember(
        leagueId: String,
        memberId: String,
        choice: ChallengeChoice,
        open: (String) -> Unit,
    ) = actions.run {
        val challenge =
            challenges
                .create(
                    choice.scope,
                    choice.difficulty,
                    choice.length,
                    ChallengePolicy.MIN_PARTICIPANTS,
                    choice.kind,
                )
                .getOrThrow()
        challengeInvites.inviteLeagueMember(challenge.id, leagueId, memberId).getOrThrow()
        open(challenge.id)
    }

    /** Leaves league [id]; an owner hands it on (see LeagueRepository.leave). */
    fun leave(id: String, onLeft: () -> Unit) = actions.run {
        leagues.leave(id).getOrThrow()
        onLeft()
    }

    /** Closes the share link dialog. */
    fun clearLink() = _state.update { it.copy(link = null) }

    override fun onCleared() {
        memory.keep(KEPT, KeptLeagues(auth.account?.uid, leaguesFor, _state.value))
    }
}

/**
 * How often an open league page checks for new members: one small read, short enough that someone
 * joining appears while the owner is still looking.
 */
private val LEAGUE_WATCH = 5.seconds

/** How often an open league reads its standings again, for others' progress in the round. */
private val STANDINGS_WATCH = 15.seconds

/** How often My leagues reads the learner's leagues again, for member counts and invitations. */
private val LEAGUES_WATCH = 15.seconds

/** A Leagues reading kept for when the page opens again, with the account it belongs to. */
private class KeptLeagues(val reader: String?, val leaguesFor: String?, val state: LeagueUiState)

private const val KEPT = "leagues"
