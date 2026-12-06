package com.wanadolabs.ui.screens.moderation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.CommunityLabVersion
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.SocialActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.moderation_decided

/** The moderation queue, the lab open for review and its waiting version. */
data class ModerationState(
    /** Null until the role is read. */
    val moderator: Boolean? = null,
    val queue: List<Publication> = emptyList(),
    val next: PageCursor? = null,
    val authors: Map<String, LearnerSummary?> = emptyMap(),
    val selected: Publication? = null,
    val version: CommunityLabVersion? = null,
    val busy: Boolean = false,
    val problem: UiText? = null,
    val notice: UiText? = null,
)

/**
 * Moderation: labs waiting for review, oldest first. A moderator opens one, reads the version
 * waiting (and can try it on the bench), then approves it, rejects it or restricts it for a reason.
 */
class ModerationViewModel(
    private val moderation: ModerationRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ModerationState())
    val state: StateFlow<ModerationState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(busy = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** Reads the role, then the first page of the queue. */
    fun refresh() =
        actions.run(quiet = queueRead) {
            val moderator = moderation.isModerator().getOrThrow()
            _state.update { it.copy(moderator = moderator) }
            if (moderator) readQueue(append = false)
            queueRead = true
        }

    /** Whether the queue has been read once; coming back then refreshes quietly. */
    private var queueRead = false

    /** Reads the queue's next page. */
    fun more() = actions.run { readQueue(append = true) }

    private suspend fun readQueue(append: Boolean) {
        val page = moderation.queue(if (append) _state.value.next else null).getOrThrow()
        val authors = profiles.learners(page.items.map { it.authorId }.distinct()).getOrThrow()
        _state.update {
            it.copy(
                queue =
                    (if (append) it.queue + page.items else page.items).distinctBy { lab ->
                        lab.id
                    },
                next = page.next,
                authors = it.authors + authors,
            )
        }
    }

    /** Opens [lab] for review and reads the version waiting. */
    fun select(lab: Publication) = actions.run {
        _state.update { it.copy(selected = lab, version = null, notice = null) }
        val version = moderation.versionToReview(lab.id).getOrThrow()
        _state.update { it.copy(version = version) }
    }

    /** Approves the open lab for the public library. */
    fun approve() = decide { moderation.approve(it) }

    /** Turns the open lab's waiting version down for [reason]. */
    fun reject(reason: ModerationReason) = decide { moderation.reject(it, reason) }

    /** Takes the open lab down for [reason]: only its author can open it again. */
    fun restrict(reason: ModerationReason) = decide { moderation.restrict(it, reason) }

    private fun decide(decision: suspend (String) -> Result<Unit>) = actions.run {
        val lab = _state.value.selected ?: return@run
        decision(lab.id).getOrThrow()
        _state.update {
            it.copy(
                queue = it.queue.filterNot { waiting -> waiting.id == lab.id },
                selected = null,
                version = null,
                notice = UiText.Resource(Res.string.moderation_decided),
            )
        }
    }
}
