package com.wanadolabs.ui.screens.challenges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.AppConfig
import com.wanadolabs.data.challenge.Attempt
import com.wanadolabs.data.challenge.Challenge
import com.wanadolabs.data.challenge.ChallengeEntry
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeInvitation
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.challenge.RematchMode
import com.wanadolabs.data.challenge.Standing
import com.wanadolabs.data.challenge.StandingsCursor
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.blockedIds
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.PageMemory
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.screens.SocialActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The Challenges pages: the learner's challenges and invitations, or one challenge. */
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
    val step: ParticipationStep = ParticipationStep.CHECKING,
    val problem: UiText? = null,
    val link: String? = null,
)

/**
 * Challenges: the learner's history and invitations, and one challenge with its standings (equal
 * scores share a place). Standings leave out learners the reader blocked.
 */
class ChallengesViewModel(
    private val challenges: ChallengeRepository,
    private val invites: ChallengeInvitationRepository,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val content: ContentRepository,
    private val safety: SafetyRepository,
    private val memory: PageMemory,
) : ViewModel() {
    /** Its last reading, shown at once when the page opens again; see [PageMemory]. */
    private val kept =
        memory.recall<KeptChallenges>(KEPT)?.takeIf { it.reader == auth.account?.uid }
    private val _state =
        MutableStateFlow(
            kept?.state?.copy(loading = false, problem = null, link = null) ?: ChallengesUiState()
        )
    val state: StateFlow<ChallengesUiState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(loading = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** The signed-in learner's uid, to mark their own results. */
    val uid: String?
        get() = auth.account?.uid

    /**
     * The account whose history the page shows, once read: coming back to the page as that account
     * refreshes quietly, and another account's (or a signed-out page) never shows them.
     */
    private var historyFor: String? = kept?.historyFor

    /** Whether the page already shows [reader]'s reading; if not, it lets go of any other's. */
    private fun showsReadingOf(reader: String?): Boolean {
        if (reader == null || reader != historyFor) {
            historyFor = null
            _state.update { it.copy(history = emptyList(), invitations = emptyList(), next = null) }
        }
        return historyFor != null
    }

    /** Reads the learner's challenges (or their next page) and the invitations waiting. */
    fun history(append: Boolean = false) =
        actions.run(quiet = showsReadingOf(uid) && !append) {
            val step = ParticipationStep.of(auth, profiles)
            _state.update { it.copy(step = step) }
            if (step != ParticipationStep.READY) return@run
            // Results that couldn't be sent earlier go first, so the history is up to date.
            challenges.syncPending().getOrThrow()
            val page = challenges.history(if (append) _state.value.next else null).getOrThrow()
            val pending = invites.pending().getOrThrow()
            val inviters =
                profiles.learners(pending.items.map { it.inviterId }.toSet()).getOrThrow()
            _state.update {
                it.copy(
                    history =
                        (if (append) it.history + page.items else page.items).distinctBy { entry ->
                            entry.challenge.id
                        },
                    invitations = pending.items,
                    learners = it.learners + inviters,
                    next = page.next,
                )
            }
            historyFor = uid
        }

    /** Reads challenge [id], the learner's attempt and the first page of standings. */
    fun open(id: String) {
        // Back on a challenge already showing (from one of its labs, say), it refreshes in place.
        val showing = _state.value.challenge?.id == id
        actions.run(quiet = showing) {
            if (!showing)
                _state.update { it.copy(challenge = null, attempt = null, standings = emptyList()) }
            reopen(id)
        }
    }

    /** Reads the next page of standings. */
    fun moreStandings(id: String) = actions.run { readStandings(id, true) }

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

    /** Creates a ranked challenge from [choice] and opens it. */
    fun create(choice: ChallengeChoice, open: (String) -> Unit) = actions.run {
        val result =
            challenges
                .create(
                    choice.scope,
                    choice.difficulty,
                    choice.length,
                    choice.players,
                    choice.kind,
                )
                .getOrThrow()
        open(result.id)
    }

    /** Makes an invitation link for the places [challenge] has left. */
    fun invite(challenge: Challenge) = actions.run {
        val invitation =
            invites
                .createLink(
                    challenge.id,
                    challenge.maxParticipants - challenge.participantCount,
                )
                .getOrThrow()
        _state.update { it.copy(link = ShareLink.Challenge(invitation.id).url) }
    }

    /**
     * Starts a rematch of challenge [id] with new labs, invites everyone else who played it, and
     * opens it. An opponent who turned rematch invitations off, or who blocked the reader, is
     * skipped without a word; learners the reader blocked are not in the standings to invite.
     */
    fun rematch(id: String, open: (String) -> Unit) = actions.run {
        val result = challenges.rematch(id, RematchMode.NEW_LABS).getOrThrow()
        // Invitations sent straight to a learner arrive in the Activity centre; without it, the
        // new challenge's invitation link is how the others join.
        val opponents =
            if (AppConfig.ACTIVITY_CENTRE)
                _state.value.standings.map { it.attempt.uid }.filter { it != uid }
            else emptyList()
        for (opponent in opponents) {
            invites.invitePreviousOpponent(result.id, opponent).onFailure { failure ->
                val skipped =
                    (failure as? ChallengeException)?.problem ==
                        ChallengeProblem.RECIPIENT_UNAVAILABLE
                if (!skipped) throw failure
            }
        }
        open(result.id)
    }

    /** The creator cancels challenge [id] while nobody has finished; the page reads it again. */
    fun cancel(id: String) = actions.run {
        challenges.cancel(id).getOrThrow()
        reopen(id)
    }

    /** The reader leaves challenge [id] before finishing; the page reads it again. */
    fun withdraw(id: String) = actions.run {
        challenges.withdraw(id).getOrThrow()
        reopen(id)
    }

    private suspend fun reopen(id: String) {
        val challenge = challenges.challenge(id).getOrThrow() ?: return
        val attempt = challenges.myAttempt(id).getOrThrow()
        _state.update { it.copy(challenge = challenge, attempt = attempt) }
        readStandings(id, false)
    }

    /** Accepts invitation [id] and opens its challenge. */
    fun accept(id: String, open: (String) -> Unit) = actions.run {
        val attempt = invites.accept(id).getOrThrow()
        open(attempt.challengeId)
    }

    /** Declines invitation [id] and drops it from the list. */
    fun decline(id: String) = actions.run {
        invites.decline(id).getOrThrow()
        _state.update {
            it.copy(invitations = it.invitations.filterNot { invite -> invite.id == id })
        }
    }

    /** Closes the share link dialog. */
    fun clearLink() = _state.update { it.copy(link = null) }

    /** The title of official lab [id], or null for a lab the catalog doesn't have. */
    fun labTitle(id: String): String? = content.catalog?.lab(id)?.title

    override fun onCleared() {
        memory.keep(KEPT, KeptChallenges(auth.account?.uid, historyFor, _state.value))
    }
}

/** A Challenges reading kept for when the page opens again, with the account it belongs to. */
private class KeptChallenges(
    val reader: String?,
    val historyFor: String?,
    val state: ChallengesUiState,
)

private const val KEPT = "challenges"
