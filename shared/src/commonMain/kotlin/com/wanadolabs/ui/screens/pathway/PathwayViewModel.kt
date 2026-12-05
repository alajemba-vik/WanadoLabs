package com.wanadolabs.ui.screens.pathway

import androidx.lifecycle.ViewModel
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One chapter of the path: its place (from 1), and its labs in path order. */
data class PathwayChapter(val info: ProjectInfo, val number: Int, val labs: List<LabInfo>)

data class PathwayUiState(
    val workshop: FieldInfo? = null,
    val progress: LabProgress = LabProgress(),
    /**
     * Bytes still to download for each chapter's pack, by pack id; absent once a pack is on the
     * device.
     */
    val downloadSizes: Map<String, Long> = emptyMap(),
) {
    val labs: List<LabInfo>
        get() = workshop?.labs.orEmpty().sortedBy { it.order }

    val chapters: List<PathwayChapter>
        get() =
            workshop?.projects.orEmpty().mapIndexed { index, chapter ->
                PathwayChapter(chapter, index + 1, chapter.labs.sortedBy { it.order })
            }

    /** The first lab not yet finished: where the learner picks up. */
    val next: LabInfo?
        get() = labs.firstOrNull { !progress.completed(it.id) }

    /** The chapter holding [next], which starts open so the page opens on something to do. */
    val nextChapterId: String?
        get() = next?.let { lab ->
            workshop?.projects?.firstOrNull { c -> c.labs.any { it.id == lab.id } }?.id
        }

    /** How many labs of the workshop are done. */
    val done: Int
        get() = progress.doneIn(labs)
}

/** One workshop's path: its chapters and labs, and how far the learner is along it. */
class PathwayViewModel(
    private val fieldId: String,
    private val content: ContentRepository,
    private val progress: ProgressRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PathwayUiState())
    val uiState: StateFlow<PathwayUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    /** Reads the path again, e.g. when the learner comes back from a lab with new stars. */
    fun refresh() {
        val field = content.catalog?.field(fieldId)
        val labs = field?.labs.orEmpty()
        _uiState.value =
            PathwayUiState(
                workshop = field,
                progress = progress.snapshot(labs.map { it.id }),
                downloadSizes =
                    field
                        ?.projects
                        .orEmpty()
                        .associate { it.pack to content.downloadSize(it.pack) }
                        .filterValues { it > 0 },
            )
    }
}
