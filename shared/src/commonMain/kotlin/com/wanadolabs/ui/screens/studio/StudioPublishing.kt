package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.AppConfig
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LabListing
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.community.ValidatedLab
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.utils.Sha256
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.community_publish_failed

/** What [StudioPublishing] is doing. */
enum class PublishStep {
    IDLE,
    /** Reading the open lab's publication. */
    LOADING,
    /**
     * Lab Studio's checker is going over the lab again before it is sent: the publication's
     * [com.wanadolabs.data.community.PublicationStatus.PENDING_VALIDATION] moment.
     */
    VALIDATING,
    /** Writing the new version or state. */
    SENDING,
}

/**
 * Sharing and publishing the lab open in Lab Studio ([StudioSession]): by link, to the community
 * library, a new version of it, no more link, or withdrawn. Like the session it outlives the
 * screen.
 *
 * Only the saved lab is ever shared, and only after Lab Studio's own checker ([LabAuthor.check]:
 * the lab file's format, parts, steps and conditions, and a replay of its solution for every
 * starting variant) has passed it again here. That is structural validation, not a scientific
 * review: nothing here or on screen may call a shared lab verified. Moderators are the check before
 * the public library.
 */
class StudioPublishing(
    private val session: StudioSession,
    private val userLabs: UserLabsRepository,
    private val publishing: PublishingRepository,
    private val moderation: ModerationRepository,
) {
    private var latest by mutableStateOf<Publication?>(null)
    private var failure by mutableStateOf<Pair<String, UiText>?>(null)

    var step by mutableStateOf(PublishStep.IDLE)
        private set

    val busy: Boolean
        get() = step != PublishStep.IDLE

    /**
     * The open saved lab's publication as last read or written; null when it was never shared or
     * not read yet ([load]). Belongs to the lab it came from, so opening another lab clears it.
     */
    val publication: Publication?
        get() = latest?.takeIf { it.sourceLabId == session.savedId }

    /** Why the last step failed for the open lab, until the next step. */
    val problem: UiText?
        get() = failure?.takeIf { it.first == session.savedId }?.second

    /** The open lab was saved with changes its publication's latest version doesn't have. */
    val hasUnsharedChanges: Boolean
        get() {
            val shared = publication ?: return false
            val saved = userLabs.get(session.savedId) ?: return false
            return Sha256.hex(saved.json.encodeToByteArray()) != shared.checksum ||
                startingListing() != shared.listing
        }

    /**
     * The listing a publishing form starts from: the publication's own, or one made from the saved
     * lab's card (its title and description). Null when no saved lab is open, or its workshop has
     * no community library. Difficulty and duration start empty: only the author knows them.
     */
    fun startingListing(): LabListing? {
        val saved = userLabs.get(session.savedId) ?: return null
        val workshop = CommunityWorkshop.of(saved.field) ?: return null
        val previous = publication?.listing
        val description = saved.blurb.trim()
        val summary = description.ifBlank { saved.title }.take(CommunityLimits.SUMMARY_MAX)
        return (previous
                ?: LabListing(
                    title = saved.title.take(CommunityLimits.TITLE_MAX),
                    summary = summary,
                    workshop = workshop,
                ))
            .copy(
                title = saved.title.take(CommunityLimits.TITLE_MAX),
                summary = previous?.summary ?: summary,
                description = description.takeIf { it.isNotBlank() },
            )
    }

    /** Reads the open saved lab's publication. Nothing to read for a lab never saved. */
    suspend fun load() {
        val saved = userLabs.get(session.savedId) ?: return
        perform(PublishStep.LOADING) { publishing.publicationOf(saved).getOrThrow() }
    }

    /** Opens the saved lab to anyone with its link (see [PublishingRepository.shareByLink]). */
    suspend fun shareByLink(listing: LabListing) = publish {
        publishing.shareByLink(it, listing)
    }

    /** Sends the saved lab to moderators (see [PublishingRepository.submitToLibrary]). */
    suspend fun submitToLibrary(listing: LabListing) = publish {
        publishing.submitToLibrary(it, listing)
    }

    /** Shares the saved lab's changes as a new version (see [PublishingRepository.update]). */
    suspend fun update(listing: LabListing) = publish { publishing.update(it, listing) }

    /** Turns the publication's link off (see [PublishingRepository.stopLinkSharing]). */
    suspend fun stopSharing() {
        val id = publication?.id ?: return
        perform(PublishStep.SENDING) { publishing.stopLinkSharing(id).getOrThrow() }
    }

    /** Withdraws the publication for good (see [PublishingRepository.withdraw]). */
    suspend fun withdraw() {
        val id = publication?.id ?: return
        perform(PublishStep.SENDING) { publishing.withdraw(id).getOrThrow() }
    }

    /**
     * Checks the saved lab again, then [send]s it. Only a lab saved exactly as it is on screen is
     * shared.
     */
    private suspend fun publish(send: suspend (ValidatedLab) -> Result<Publication>) =
        perform(PublishStep.VALIDATING) {
            val saved =
                userLabs.get(session.savedId)?.takeIf { !session.unsaved }
                    ?: throw CommunityException(CommunityProblem.SAVE_FIRST)
            // The checker replays the lab's solution: real work, kept off the main thread.
            val validated = withContext(Dispatchers.Default) { validate(saved) }
            step = PublishStep.SENDING
            val sent = send(validated).getOrThrow()
            // For the contest the author approves their own lab at once (AppConfig.AUTO_PUBLISH).
            if (AppConfig.AUTO_PUBLISH && sent.status == PublicationStatus.PENDING_MODERATION) {
                moderation.approveOwn(sent.id).getOrThrow()
                publishing.publicationOf(saved).getOrThrow() ?: sent
            } else sent
        }

    /**
     * Runs [action] for the open lab, starting at [first], and keeps what it returns as the lab's
     * publication (null: it has none). Not while Studio or publishing is busy. A result for a lab
     * no longer open is kept for that lab only (see [publication]).
     */
    private suspend fun perform(first: PublishStep, action: suspend () -> Publication?) {
        if (busy || !session.idle) return
        val savedId = session.savedId
        failure = null
        step = first
        try {
            val result = action()
            if (result != null) latest = result
            else if (latest?.sourceLabId == savedId) latest = null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            failure = savedId to UiText.of(error, Res.string.community_publish_failed)
        } finally {
            step = PublishStep.IDLE
        }
    }

    private companion object {
        /** [lab] through Lab Studio's checker, as a lab ready to become a version. */
        fun validate(lab: UserLab): ValidatedLab {
            val field =
                FieldRegistry.get(lab.field)?.takeIf { CommunityWorkshop.of(it.id) != null }
                    ?: throw CommunityException(CommunityProblem.NO_WORKSHOP)
            val (checked, problems) = LabAuthor.check(lab.json, field)
            if (checked == null || problems.isNotEmpty())
                throw CommunityException(CommunityProblem.NOT_PUBLISHABLE, findings = problems)
            val spec = parseLab(lab.json)
            return ValidatedLab(lab, stepCount = spec.steps.size, solutionRuns = spec.versions.size)
        }
    }
}
