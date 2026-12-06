package com.wanadolabs.ui.screens.pathway

import androidx.lifecycle.ViewModel
import com.wanadolabs.data.model.ChapterInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.inPathOrder
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One chapter of the path: its place (from 1), and its labs in path order. */
data class PathwayChapter(val info: ChapterInfo, val number: Int, val labs: List<LabInfo>) {
    companion object {
        /** The chapter at [index] in [workshop]'s chapters. */
        fun at(workshop: WorkshopInfo, index: Int): PathwayChapter {
            val info = workshop.chapters[index]
            return PathwayChapter(info, index + 1, info.labs.inPathOrder())
        }
    }
}

data class PathwayUiState(
    val workshop: WorkshopInfo? = null,
    val progress: LabProgress = LabProgress(),
    val safetyComplete: Boolean = false,
    val puffPuffOn: Boolean = true,
    /**
     * Bytes still to download for each chapter's pack, by pack id; absent once a pack is on the
     * device.
     */
    val downloadSizes: Map<String, Long> = emptyMap(),
) {
    val labs: List<LabInfo>
        get() = workshop?.labs.orEmpty().inPathOrder()

    val chapters: List<PathwayChapter>
        get() =
            workshop
                ?.let { workshop ->
                    workshop.chapters.indices.map { index -> PathwayChapter.at(workshop, index) }
                }
                .orEmpty()

    /** The first lab not yet finished: where the learner picks up. */
    val next: LabInfo?
        get() = labs.firstOrNull { !progress.completed(it.id) }

    /** The chapter holding [next], which starts open so the page opens on something to do. */
    val nextChapterId: String?
        get() = next?.let { workshop?.chapterOf(it.id)?.id }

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
        val workshop = content.catalog?.field(fieldId)
        val labs = workshop?.labs.orEmpty()
        _uiState.value =
            PathwayUiState(
                workshop = workshop,
                safetyComplete = progress.safetyCompleted(fieldId),
                puffPuffOn = progress.puffPuffOn,
                progress = progress.snapshot(labs.map { it.id }),
                downloadSizes =
                    workshop
                        ?.chapters
                        .orEmpty()
                        .associate { it.pack to content.downloadSize(it.pack) }
                        .filterValues { it > 0 },
            )
    }
}
