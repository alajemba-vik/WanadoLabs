package com.wanadolabs.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityAction
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.ActivityEntry
import com.wanadolabs.data.activity.ActivityRepository
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.SocialActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The Activity page: the reader's own feed, page by page, and how many entries are unread. */
data class ActivityUiState(
    val entries: List<ActivityEntry> = emptyList(),
    val learners: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val unread: Int = 0,
    val loading: Boolean = false,
    val signedIn: Boolean = false,
    val problem: UiText? = null,
)

/**
 * The learner's activity feed, kept in the app (there are no push notifications: the app has no
 * server). An invitation is answered through its own repository, then the answer is recorded on the
 * entry.
 */
class ActivityViewModel(
    private val activity: ActivityRepository,
    private val profiles: ProfileRepository,
    private val challenges: ChallengeInvitationRepository,
    private val leagues: LeagueInvitationRepository,
    private val auth: AuthRepository,
    private val unreadActivity: UnreadActivity,
) : ViewModel() {
    private val _state = MutableStateFlow(ActivityUiState(signedIn = auth.signedIn))
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(loading = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** Reads the feed from the start, or its next page when [append]. */
    fun refresh(append: Boolean = false) =
        whenSignedIn(quiet = showsReadingOf(auth.account?.uid) && !append) {
            val page = activity.feed(if (append) _state.value.next else null).getOrThrow()
            val names =
                profiles.learners(page.entries.mapNotNull { it.actorId }.distinct()).getOrThrow()
            val unread = activity.unreadCount().getOrThrow()
            unreadActivity.set(unread)
            _state.update {
                it.copy(
                    entries =
                        (if (append) it.entries + page.entries else page.entries).distinctBy { entry
                            ->
                            entry.id
                        },
                    next = page.next,
                    learners = it.learners + names,
                    unread = unread,
                )
            }
            feedFor = auth.account?.uid
        }

    /**
     * The account whose feed the page shows, once read: coming back to the page as that account
     * refreshes quietly, and another account's (or a signed-out page) never shows them.
     */
    private var feedFor: String? = null

    /** Whether the page already shows [reader]'s reading; if not, it lets go of any other's. */
    private fun showsReadingOf(reader: String?): Boolean {
        if (reader == null || reader != feedFor) {
            feedFor = null
            _state.update { it.copy(entries = emptyList(), next = null, unread = 0) }
        }
        return feedFor != null
    }

    /** Marks every entry read. */
    fun markAll() = whenSignedIn {
        activity.markAllRead().getOrThrow()
        unreadActivity.set(0)
        _state.update {
            it.copy(entries = it.entries.map { entry -> entry.copy(read = true) }, unread = 0)
        }
    }

    /** Marks [entry] read and opens what it is about. */
    fun open(entry: ActivityEntry, navigate: (ActivityResource) -> Unit) = whenSignedIn {
        activity.markRead(entry.id).getOrThrow()
        markLocally(entry)
        navigate(entry.resource)
    }

    /** Accepts or declines the invitation [entry] is about; an acceptance opens what it joined. */
    fun answer(
        entry: ActivityEntry,
        answer: ActivityAction,
        navigate: (ActivityResource) -> Unit,
    ) = whenSignedIn {
        val invitation = entry.invitationId ?: return@whenSignedIn
        val accept = answer == ActivityAction.ACCEPTED
        when (entry.category) {
            ActivityCategory.CHALLENGE_INVITATION ->
                if (accept) challenges.accept(invitation).getOrThrow()
                else challenges.decline(invitation).getOrThrow()
            ActivityCategory.LEAGUE_INVITATION ->
                if (accept) leagues.accept(invitation).getOrThrow()
                else leagues.decline(invitation).getOrThrow()
            else -> return@whenSignedIn
        }
        activity.recordAnswer(entry.id, answer).getOrThrow()
        activity.markRead(entry.id).getOrThrow()
        markLocally(entry.copy(action = answer))
        if (accept) navigate(entry.resource)
    }

    private fun markLocally(entry: ActivityEntry) {
        _state.update { current ->
            current.copy(
                entries =
                    current.entries.map { if (it.id == entry.id) entry.copy(read = true) else it },
                unread = (current.unread - if (entry.read) 0 else 1).coerceAtLeast(0),
            )
        }
        unreadActivity.set(_state.value.unread)
    }

    private fun whenSignedIn(quiet: Boolean = false, action: suspend () -> Unit) {
        _state.update { it.copy(signedIn = auth.signedIn) }
        if (auth.signedIn) actions.run(quiet, action)
    }
}
