package com.wanadolabs.ui.screens.lab

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.bench.RendererRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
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

    /**
     * The lab could not be opened: [reason] in the app's words, with [detail] filled into it, or,
     * for a problem reported by the content packs themselves, just their [detail].
     */
    data class Failed(val reason: StringResource?, val detail: String = "") : LabUiState

    /**
     * The lab is on the bench. [next] is the following lab in the same workshop, if there is one.
     */
    data class Ready(val session: LabSession, val next: LabInfo?) : LabUiState
}

/** Opens one lab: fetches and checks its files, then runs it in a [LabSession]. */
class LabViewModel(
    private val labId: String,
    private val content: ContentRepository,
    private val userLabs: UserLabsRepository,
    private val progress: ProgressRepository,
    private val prefs: PreferencesManager,
) : ViewModel() {
    private val _uiState = MutableStateFlow<LabUiState>(LabUiState.Loading())
    val uiState: StateFlow<LabUiState> = _uiState.asStateFlow()
    private var loading: Job? = null

    init {
        load()
    }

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
                    LabUiState.Ready(session, nextLab(session))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (problem: LabOpenException) {
                    LabUiState.Failed(problem.reason, problem.detail)
                } catch (error: Exception) {
                    error.message?.takeIf { it.isNotBlank() }?.let { LabUiState.Failed(null, it) }
                        ?: LabUiState.Failed(Res.string.labload_failed)
                }
        }
    }

    /**
     * Lab numbers restart in every workshop, so "next" only makes sense within this lab's own
     * workshop.
     */
    private fun nextLab(session: LabSession): LabInfo? {
        if (labId.startsWith(USER_LAB_PREFIX)) return null
        return content.catalog
            ?.field(session.lab.field)
            ?.labs
            ?.sortedBy { it.order }
            ?.firstOrNull { it.order > session.info.order }
    }

    /** Fetches everything the lab needs and checks the lab file before it is opened. */
    private suspend fun open(onDownload: (Long, Long) -> Unit): LabSession {
        val info: LabInfo
        val spec: LabSpec
        if (labId.startsWith(USER_LAB_PREFIX)) {
            // A lab the person made in Lab Studio (or a Studio draft being tried out). It uses the
            // same field, parts and pictures as the bundled labs, so the field's packs must be
            // ready.
            val mine =
                userLabs.get(labId.removePrefix(USER_LAB_PREFIX))
                    ?: throw LabOpenException(Res.string.labload_not_on_device)
            spec = parseLab(mine.json)
            info = LabInfo(labId, 0, mine.title, mine.activity, "core", "")
            val packs =
                content.catalog?.field(spec.field)?.projects.orEmpty().map { it.pack }.distinct()
            val total =
                packs.flatMap { content.missing(it) }.distinctBy { it.id }.sumOf { it.bytes }
            var base = 0L
            for (pack in packs) {
                var last = 0L
                content.ensure(pack) { done, packTotal ->
                    last = packTotal
                    onDownload(base + done, total)
                }
                base += last
            }
        } else {
            info =
                content.catalog?.lab(labId)
                    ?: throw LabOpenException(Res.string.labload_not_in_catalog)
            content.ensure(info.pack, onDownload)
            spec = content.lab(info)
        }
        val field =
            FieldRegistry.get(spec.field)
                ?: throw LabOpenException(Res.string.labload_missing_field, spec.field)
        val renderer =
            RendererRegistry.get(field.id)
                ?: throw LabOpenException(Res.string.labload_no_renderer, field.id)
        val problems = LabCheck.validate(spec, field)
        if (problems.isNotEmpty())
            throw LabOpenException(Res.string.labload_problem, problems.first())
        val probe = LabRunner(spec, field).also { it.start() }
        val images = HashMap<String, ImageBitmap?>()
        for (key in renderer.imageKeys(probe.scene)) images[key] =
            content.image(key.substringBefore('/'), key.substringAfter('/'))
        return LabSession(
            info,
            spec,
            field,
            renderer,
            content.reactions(field.id),
            content.partTexts(field.id),
            images,
            progress,
            prefs,
        )
    }
}

/** Why a lab could not be opened, in the app's own words. */
private class LabOpenException(val reason: StringResource, val detail: String = "") : Exception()
