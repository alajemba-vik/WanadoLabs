package com.wanadolabs.ui.screens.lab

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.league.LeagueRoundRepository
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.CORE_PACK
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.savedLabIdOf
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.studio.StudioSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.lab_outdated_challenge
import wanadolabs.shared.generated.resources.lab_outdated_lab
import wanadolabs.shared.generated.resources.labload_failed
import wanadolabs.shared.generated.resources.labload_missing_field
import wanadolabs.shared.generated.resources.labload_no_renderer
import wanadolabs.shared.generated.resources.labload_not_in_catalog
import wanadolabs.shared.generated.resources.labload_not_on_device
import wanadolabs.shared.generated.resources.labload_problem

sealed interface LabUiState {
    /**
     * Fetching the lab, and downloading its pack if it is not on the device yet: bytes [done] of
     * [total].
     */
    data class Loading(val done: Long = 0, val total: Long = 0) : LabUiState

    /** The lab could not be opened, and [message] says why; trying again may help (a download). */
    data class Failed(val message: UiText) : LabUiState

    /**
     * The lab can't be opened here, and [message] says why: it isn't in the catalogue, isn't on the
     * device, or its file is broken. Trying again can't help, so the screen offers only a way back.
     */
    data class Unavailable(val message: UiText) : LabUiState

    /**
     * The lab or challenge was made for an older version and can't be played in this one; [message]
     * says which. Trying again can't help, so the screen offers a way back and, for the learner's
     * own Lab Studio lab ([savedId]), a way to open it in Lab Studio and bring it up to date.
     */
    data class Outdated(val message: UiText, val savedId: String? = null) : LabUiState

    /** The lab is on the bench; [finish] is where the result's main button leads. */
    data class Ready(val session: LabSession, val finish: LabFinish) : LabUiState
}

/** Where the result's main button takes the learner once the lab is done. */
sealed interface LabFinish {
    /** The following lab in the same workshop. */
    data class NextLab(val lab: LabInfo) : LabFinish

    /** A workshop's last lab goes back to the page it was opened from. */
    data object BackToWorkshop : LabFinish

    /** A person's own saved lab belongs to no workshop, so it ends at Home. */
    data object Home : LabFinish

    /** A Lab Studio draft being tried goes back to Lab Studio, where it is still being written. */
    data object BackToStudio : LabFinish

    /**
     * A lab played for Community, a challenge, a league round or a review goes back to where it was
     * opened, once its result is confirmed; [action] names the button.
     */
    data class BackToSocial(val action: StringResource) : LabFinish

    /** A challenge's or league round's next lab, on a fresh bench. */
    data object NextInSequence : LabFinish

    /**
     * A safety lab taken from inside another lab (the bench refused an unsafe change) goes back to
     * that lab, which is still where it was left.
     */
    data object BackToLab : LabFinish
}

/** Opens one lab: fetches and checks its files, then runs it in a [LabSession]. */
class LabViewModel(
    private val request: LabRequest,
    private val content: ContentRepository,
    private val userLabs: UserLabsRepository,
    private val progress: ProgressRepository,
    private val prefs: PreferencesManager,
    community: CommunityRepository,
    challenges: ChallengeRepository,
    rounds: LeagueRoundRepository,
    moderation: ModerationRepository,
) : ViewModel() {
    private val socialLoader = SocialRunLoader(content, community, challenges, rounds, moderation)
    private val ordinary = request as? LabRequest.Ordinary
    private val labId = ordinary?.id.orEmpty()
    private val _uiState = MutableStateFlow<LabUiState>(LabUiState.Loading())
    val uiState: StateFlow<LabUiState> = _uiState.asStateFlow()
    private val _safetyOffer = MutableStateFlow<LabInfo?>(null)

    /**
     * The workshop's safety lab, offered when the bench refuses an unsafe change, while the learner
     * hasn't done it. Null when there is nothing to offer: it is done, this is the safety lab, the
     * lab is played for others (a challenge's clock keeps running), or the catalog has none.
     */
    val safetyOffer: StateFlow<LabInfo?> = _safetyOffer.asStateFlow()
    private var loading: Job? = null
    /** Whether this workshop's safety lab was already done when the lab opened. */
    private var safetyDoneBefore = false

    init {
        load()
    }

    /** Checks the safety offer again, e.g. when the learner comes back from the safety lab. */
    fun checkSafetyOffer() {
        val session = (_uiState.value as? LabUiState.Ready)?.session ?: return
        _safetyOffer.value = safetyLabFor(session.info, session.lab.field)
    }

    private fun safetyLabFor(info: LabInfo, fieldId: String): LabInfo? =
        safetyLabToOffer(
            request,
            info,
            content.catalog?.field(fieldId),
            progress.safetyCompleted(fieldId),
        )

    /**
     * Tries again after a failed download. Files already saved are kept, so it resumes where it
     * stopped.
     */
    fun retry() = load()

    /** A picture from the content packs, such as a part's cut-away drawing. */
    suspend fun image(path: String): ImageBitmap? = content.findImage(path)

    private fun load() {
        loading?.cancel()
        _uiState.value = LabUiState.Loading()
        loading = viewModelScope.launch {
            _uiState.value =
                try {
                    val session = open { done, total ->
                        _uiState.value = LabUiState.Loading(done, total)
                    }
                    _safetyOffer.value = safetyLabFor(session.info, session.lab.field)
                    LabUiState.Ready(session, finishOf(session))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (old: OutdatedLabException) {
                    LabUiState.Outdated(
                        UiText.Resource(Res.string.lab_outdated_lab),
                        // The draft Lab Studio tries is already open there: Back is the way to it.
                        savedLabIdOf(labId)?.takeUnless { it == StudioSession.DRAFT_ID },
                    )
                } catch (problem: ChallengeException) {
                    if (problem.problem == ChallengeProblem.OLDER_LAB_VERSION)
                        LabUiState.Outdated(UiText.Resource(Res.string.lab_outdated_challenge))
                    else LabUiState.Failed(UiText.of(problem, Res.string.labload_failed))
                } catch (problem: LabOpenException) {
                    LabUiState.Unavailable(UiText.Resource(problem.reason, problem.detail))
                } catch (gone: CommunityException) {
                    // A community lab that was deleted, withdrawn or restricted: trying again
                    // can't bring it back.
                    LabUiState.Unavailable(UiText.of(gone, Res.string.labload_failed))
                } catch (error: Exception) {
                    // A failure from the data layer, worded the way every screen words it.
                    LabUiState.Failed(UiText.of(error, Res.string.labload_failed))
                }
        }
    }

    /**
     * Lab numbers restart in every workshop, so the next lab is looked for in this lab's own
     * workshop only. A person's own lab has no next lab (see [LabFinish] for where it leads).
     */
    private fun finishOf(session: LabSession): LabFinish {
        session.finishOverride?.let {
            return it
        }
        if (session.info.induction)
            return safetyLabFinish(
                ordinary?.origin ?: LabOrigin.PATH,
                safetyDoneBefore,
                content.catalog?.field(session.lab.field),
            )
        val savedId = savedLabIdOf(labId)
        return when {
            savedId == null ->
                content.catalog
                    ?.field(session.lab.field)
                    ?.labs
                    ?.sortedBy { it.order }
                    ?.firstOrNull { it.order > session.info.order }
                    ?.let(LabFinish::NextLab) ?: LabFinish.BackToWorkshop
            savedId == userLabs.draft?.id -> LabFinish.BackToStudio
            else -> LabFinish.Home
        }
    }

    /**
     * Fetches everything the lab needs and checks the lab file before it is opened. A lab never
     * waits for the safety lab: the bench's interlocks refuse unsafe changes in every lab, and the
     * first refusal offers the safety lab ([safetyOffer]).
     */
    private suspend fun open(onDownload: (done: Long, total: Long) -> Unit): LabSession {
        val savedId = savedLabIdOf(labId)
        val social =
            if (request is LabRequest.Ordinary) null
            else socialLoader.open(request, onDownload, ::downloadFieldPacks)
        val (info, spec) =
            if (social != null) social.info to social.spec
            else if (savedId != null) openSavedLab(savedId, onDownload)
            else openCatalogLab(onDownload)
        safetyDoneBefore = progress.safetyCompleted(spec.field)
        return makeSession(info, spec, social, social?.finish)
    }

    private suspend fun makeSession(
        info: LabInfo,
        spec: LabSpec,
        social: SocialRun?,
        finish: LabFinish?,
    ): LabSession {
        val field =
            FieldRegistry.get(spec.field)
                ?: throw LabOpenException(Res.string.labload_missing_field, spec.field)
        val renderer =
            RendererRegistry.get(field.id)
                ?: throw LabOpenException(Res.string.labload_no_renderer, field.id)
        val problems = LabCheck.validate(spec, field)
        if (problems.isNotEmpty())
            throw LabOpenException(Res.string.labload_problem, problems.first())
        val reactions = content.reactions(field.id)
        if (!info.induction && (savedLabIdOf(info.id) != null || info.pack == CORE_PACK)) {
            // Replaying every variant is heavy, so it runs off the main thread.
            val playable =
                withContext(Dispatchers.Default) {
                    spec.versions.all { LabCheck.runSolution(spec, field, reactions, it) == null }
                }
            if (!playable) throw OutdatedLabException()
        }
        // The pictures the opening bench draws, keyed "pack/path".
        val opening =
            LabRunner(spec, field).also { runner ->
                social?.variant?.let(runner::start) ?: runner.start()
            }
        val images =
            renderer.imageKeys(opening.scene).associateWith { key ->
                content.image(key.substringBefore('/'), key.substringAfter('/'))
            }
        return LabSession(
            info,
            spec,
            field,
            renderer,
            reactions,
            content.partTexts(field.id),
            images,
            progress,
            prefs,
            startingVariant = social?.variant,
            socialCompletion = social?.let { SocialCompletion(viewModelScope, it.submit) },
            finishOverride = finish,
        )
    }

    /** A lab from the catalog: its pack is downloaded if needed, then its file read. */
    private suspend fun openCatalogLab(
        onDownload: (done: Long, total: Long) -> Unit
    ): Pair<LabInfo, LabSpec> {
        val info =
            content.catalog?.lab(labId) ?: throw LabOpenException(Res.string.labload_not_in_catalog)
        content.ensure(info.pack, onDownload)
        return info to content.lab(info)
    }

    /**
     * A lab the person made in Lab Studio (or a Studio draft being tried out). It uses the same
     * field, parts and pictures as the bundled labs, so every pack of its field must be ready.
     */
    private suspend fun openSavedLab(
        savedId: String,
        onDownload: (done: Long, total: Long) -> Unit,
    ): Pair<LabInfo, LabSpec> {
        val mine = userLabs.get(savedId) ?: throw LabOpenException(Res.string.labload_not_on_device)
        val spec = parseLab(mine.json)
        downloadFieldPacks(spec.field, onDownload)
        val info =
            LabInfo(id = labId, title = mine.title, activity = mine.activity, pack = CORE_PACK)
        return info to spec
    }

    /** Downloads every pack of [fieldId], reporting the bytes of all of them as one download. */
    private suspend fun downloadFieldPacks(
        fieldId: String,
        onDownload: (done: Long, total: Long) -> Unit,
    ) {
        val packs = content.catalog?.field(fieldId)?.chapters.orEmpty().map { it.pack }.distinct()
        val total = packs.flatMap { content.missing(it) }.distinctBy { it.id }.sumOf { it.bytes }
        var finished = 0L
        for (pack in packs) {
            var packBytes = 0L
            content.ensure(pack) { done, packTotal ->
                packBytes = packTotal
                onDownload(finished + done, total)
            }
            finished += packBytes
        }
    }
}

/** Why a lab could not be opened, in the app's own words: [reason] with [detail] filled in. */
private class LabOpenException(val reason: StringResource, val detail: String = "") : Exception()

/** The lab's solution no longer works under the bench safety rules: it is from an older version. */
private class OutdatedLabException : Exception()
