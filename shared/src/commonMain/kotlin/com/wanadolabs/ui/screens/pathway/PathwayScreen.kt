package com.wanadolabs.ui.screens.pathway

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LabGrid
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.megabytes
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun PathwayScreen(
    fieldId: String,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    viewModel: PathwayViewModel = koinViewModel { parametersOf(fieldId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back from a lab: show the stars just earned.
    LaunchedEffect(Unit) { viewModel.refresh() }
    val field = state.workshop
    val progress = state.progress
    val labs = state.labs
    val next = state.next
    val chapters = field?.projects.orEmpty()
    // The chapter holding the next lab starts open, so the page opens on something to do.
    var openChapter by
        rememberSaveable(fieldId) {
            mutableStateOf(chapters.firstOrNull { c -> c.labs.any { it.id == next?.id } }?.id)
        }

    val look = BenchLook.forField(fieldId)
    val done = progress.doneIn(labs)
    val hasLabs = field != null && labs.isNotEmpty()
    // The workshop card (progress and next lab) is the page's rail: beside the chapters when there
    // is room,
    // above them on a phone.
    WorkshopPage(
        header = { WorkshopHeader(look.nameForDisplay, onBack) },
        aside = if (hasLabs) ({ BenchOverview(field!!, look, done, next, onOpenLab) }) else null,
        asideFirstWhenStacked = true,
    ) {
        if (!hasLabs) {
            Txt("No labs are available at this bench yet.", Type.body)
        } else {
            // On a wide screen every chapter is open and its labs are cards: there is room for the
            // whole
            // path, and hiding most of it behind accordions is a phone habit. Phones keep the
            // accordions.
            if (LocalExpanded.current)
                Column(verticalArrangement = Arrangement.spacedBy(Space.section)) {
                    chapters.forEachIndexed { index, chapter ->
                        ChapterSection(chapter, index + 1, progress, next?.id, onOpenLab)
                    }
                }
            else
                Column(verticalArrangement = Arrangement.spacedBy(Space.stack)) {
                    Txt("Chapters", Type.displayLg)
                    chapters.forEachIndexed { index, chapter ->
                        ChapterCard(
                            chapter,
                            index + 1,
                            chapter.id == openChapter,
                            progress,
                            state.downloadSizes[chapter.pack] ?: 0L,
                            next?.id,
                            onOpenLab,
                        ) {
                            openChapter = if (openChapter == chapter.id) null else chapter.id
                        }
                    }
                }
        }
    }
}

@Composable
private fun BenchOverview(
    field: FieldInfo,
    look: BenchLook,
    done: Int,
    next: LabInfo?,
    onOpenLab: (String) -> Unit,
) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = look.tint) {
        Column(Modifier.padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            // A phone held sideways has little height to give, so the object is drawn smaller
            // there.
            WorkshopArt(
                look.objectArt,
                Modifier.fillMaxWidth().height(if (LocalSideways.current) 104.dp else 140.dp),
                powerOnKey = field.id,
            )
            // The page title already names the workshop, so the card leads with what you do in it.
            Txt(field.blurb, Type.body, Ink.ink2)
            BenchProgress(done, field.labs.size, Modifier.fillMaxWidth())
            // The next lab sits in the same card below a hairline, not in a second card nested
            // inside it.
            if (next != null) {
                Box(Modifier.fillMaxWidth().height(Border.hairline).background(Ink.line))
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Txt("NEXT LAB", Type.label, Ink.forest)
                    Txt(next.title, Type.title)
                    WorkshopAction(
                        if (done == 0) "Start lab" else "Start lab ${next.order}",
                        { onOpenLab(next.id) },
                        if (LocalExpanded.current || LocalSideways.current) Modifier.fillMaxWidth()
                        else Modifier, // fills the rail
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterSection(
    chapter: ProjectInfo,
    number: Int,
    progress: LabProgress,
    nextLabId: String?,
    onOpenLab: (String) -> Unit,
) {
    val labs = chapter.labs.sortedBy { it.order }
    val done = progress.doneIn(labs)
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("CHAPTER $number", Type.label, Ink.muted)
                Txt(chapter.title, Type.title)
                Txt(chapter.blurb, Type.caption, Ink.ink2)
            }
            Txt(
                if (done == 0) "${labs.size} labs" else "$done of ${labs.size} done",
                Type.caption,
                if (done == labs.size) Ink.forest else Ink.ink2,
            )
        }
        LabGrid(labs, progress, nextLabId, onOpenLab)
    }
}

@Composable
private fun ChapterCard(
    chapter: ProjectInfo,
    number: Int,
    expanded: Boolean,
    progress: LabProgress,
    download: Long,
    nextLabId: String?,
    onOpenLab: (String) -> Unit,
    onToggle: () -> Unit,
) {
    val labs = chapter.labs.sortedBy { it.order }
    val done = progress.doneIn(labs)
    WorkshopCard(
        Modifier.fillMaxWidth().animateContentSize(tween(if (Motion.reduced) 0 else 200))
    ) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = Dim.row)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide labs" else "Show labs",
                    onClick = onToggle,
                )
                .padding(horizontal = Space.rowH, vertical = Space.rowV),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.inline),
        ) {
            val allDone = done > 0 && done == labs.size
            val inProgress = labs.any { it.id == nextLabId }
            Box(
                Modifier.size(32.dp)
                    .clip(RoundedCornerShape(Dim.radiusSm))
                    .background(
                        when {
                            allDone -> Ink.goodLight
                            inProgress -> Ink.brandLight
                            else -> Ink.paper2
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (allDone) GlyphIcon(Glyph.Check, 16.dp, Ink.forest)
                else Txt(number.toString().padStart(2, '0'), Type.formula, Ink.forest)
            }
            Column(Modifier.weight(1f)) {
                Txt(chapter.title, Type.bodyStrong)
                Txt(
                    if (done == 0) "${labs.size} labs" else "$done of ${labs.size} complete",
                    Type.caption,
                    Ink.muted,
                )
            }
            val turn by
                animateFloatAsState(
                    if (expanded) 180f else 0f,
                    tween(if (Motion.reduced) 0 else 200),
                )
            GlyphIcon(Glyph.ChevronDown, 20.dp, Ink.forest, rotation = turn)
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = Space.rowH, end = Space.rowH, bottom = Space.rowH),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Txt(chapter.blurb, Type.caption, Ink.ink2)
                if (download > 0)
                    Txt(
                        "${megabytes(download)} download · available offline after download",
                        Type.caption,
                        Ink.muted,
                    )
                // One grouped list with hairlines between rows, rather than a stack of separate
                // pills.
                val group = RoundedCornerShape(Dim.radiusMd)
                Column(Modifier.fillMaxWidth().clip(group).background(Ink.surface)) {
                    labs.forEachIndexed { i, lab ->
                        if (i > 0)
                            Box(
                                Modifier.fillMaxWidth()
                                    .padding(start = Space.md)
                                    .height(Border.hairline)
                                    .background(Ink.line.copy(alpha = .6f))
                            )
                        val stars = progress.stars(lab.id)
                        val isNext = lab.id == nextLabId
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .background(
                                    if (isNext) Ink.brandLight.copy(alpha = .6f)
                                    else Color.Transparent
                                )
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (stars > 0) "Replay lab" else "Open lab",
                                ) {
                                    onOpenLab(lab.id)
                                }
                                .padding(horizontal = Space.md, vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.inline),
                        ) {
                            // A node on the chapter's path: filled with a check when done, lit when
                            // it is next.
                            Box(
                                Modifier.size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            stars > 0 -> Ink.forest
                                            isNext -> Ink.glow
                                            else -> Ink.canvasWarm
                                        }
                                    )
                                    .border(
                                        Border.hairline,
                                        if (stars > 0 || isNext) Color.Transparent else Ink.line,
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (stars > 0) GlyphIcon(Glyph.Check, 14.dp, Ink.paper)
                                else
                                    Txt(
                                        lab.order.toString(),
                                        Type.label,
                                        if (isNext) Ink.forestEdge else Ink.muted,
                                    )
                            }
                            Txt(lab.title, Type.bodyStrong, modifier = Modifier.weight(1f))
                            when {
                                stars > 0 -> StarRow(stars, 17.dp)
                                isNext -> Txt("Start", Type.caption, Ink.forest)
                            }
                            GlyphIcon(
                                Glyph.ChevronRight,
                                16.dp,
                                if (isNext) Ink.forest else Ink.muted,
                            )
                        }
                    }
                }
            }
        }
    }
}
