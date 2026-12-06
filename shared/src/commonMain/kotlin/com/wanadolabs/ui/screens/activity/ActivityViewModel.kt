package com.wanadolabs.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.*
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

data class ActivityUiState(
    val entries: List<ActivityEntry> = emptyList(),
    val learners: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val unread: Int = 0,
    val loading: Boolean = false,
    val signedIn: Boolean = false,
    val problem: UiText? = null,
)

/** Only the learner's own feed is loaded. Answers use the invitation's actual repository. */
class ActivityViewModel(
    private val activity: ActivityRepository,
    private val profiles: ProfileRepository,
    private val challenges: ChallengeInvitationRepository,
    private val leagues: LeagueInvitationRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ActivityUiState(signedIn = auth.signedIn))
    val state = _state.asStateFlow()

    fun refresh(append: Boolean = false) = perform {
        val page = activity.feed(if (append) _state.value.next else null).getOrThrow()
        val names =
            profiles.learners(page.entries.mapNotNull { it.actorId }.distinct()).getOrThrow()
        val unread = activity.unreadCount().getOrThrow()
        _state.update {
            it.copy(
                entries =
                    (if (append) it.entries + page.entries else page.entries).distinctBy { entry ->
                        entry.id
                    },
                next = page.next,
                learners = it.learners + names,
                unread = unread,
            )
        }
    }

    fun count() {
        if (!auth.signedIn) return
        viewModelScope.launch {
            activity
                .unreadCount()
                .onSuccess { unread -> _state.update { it.copy(unread = unread) } }
                .onFailure(::problem)
        }
    }

    fun markAll() = perform {
        activity.markAllRead().getOrThrow()
        _state.update {
            it.copy(entries = it.entries.map { entry -> entry.copy(read = true) }, unread = 0)
        }
    }

    fun open(entry: ActivityEntry, navigate: (ActivityResource) -> Unit) = perform {
        activity.markRead(entry.id).getOrThrow()
        markLocally(entry)
        navigate(entry.resource)
    }

    fun answer(entry: ActivityEntry, answer: ActivityAction, navigate: (ActivityResource) -> Unit) =
        perform {
            val invitation = entry.invitationId ?: return@perform
            when (entry.category) {
                ActivityCategory.CHALLENGE_INVITATION ->
                    if (answer == ActivityAction.ACCEPTED)
                        challenges.accept(invitation).getOrThrow()
                    else challenges.decline(invitation).getOrThrow()
                ActivityCategory.LEAGUE_INVITATION ->
                    if (answer == ActivityAction.ACCEPTED) leagues.accept(invitation).getOrThrow()
                    else leagues.decline(invitation).getOrThrow()
                else -> return@perform
            }
            activity.recordAnswer(entry.id, answer).getOrThrow()
            activity.markRead(entry.id).getOrThrow()
            markLocally(entry.copy(action = answer))
            if (answer == ActivityAction.ACCEPTED) navigate(entry.resource)
        }

    private fun markLocally(entry: ActivityEntry) {
        _state.update { current ->
            current.copy(
                entries =
                    current.entries.map { if (it.id == entry.id) entry.copy(read = true) else it },
                unread = (current.unread - if (entry.read) 0 else 1).coerceAtLeast(0),
            )
        }
    }

    private fun perform(action: suspend () -> Unit) {
        if (_state.value.loading || !auth.signedIn) return
        _state.update { it.copy(loading = true, problem = null, signedIn = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                problem(error)
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private fun problem(error: Throwable) {
        _state.update {
            it.copy(problem = dataProblemWords(error) ?: UiText.Resource(Res.string.social_error))
        }
    }
}
