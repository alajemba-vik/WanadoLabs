package com.wanadolabs.ui.screens.pathway

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.components.ChapterSection
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PoweredWorkshopArt
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.rememberIdleMotion
import com.wanadolabs.ui.screens.pathway.components.ChapterCard
import com.wanadolabs.ui.screens.pathway.components.SafetyIntroCard
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.pathway_chapter
import wanadolabs.shared.generated.resources.pathway_chapters
import wanadolabs.shared.generated.resources.pathway_empty_title
import wanadolabs.shared.generated.resources.pathway_next_lab
import wanadolabs.shared.generated.resources.pathway_no_labs
import wanadolabs.shared.generated.resources.pathway_start_lab
import wanadolabs.shared.generated.resources.pathway_start_lab_number

/**
 * One workshop's path. Phones show its chapters as accordions; a wide screen lays every chapter out
 * with its labs as cards. The workshop card (progress and next lab) is the page's rail.
 */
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
    val workshop = state.workshop
    val next = state.next
    var openChapter by rememberSaveable(fieldId) { mutableStateOf(state.nextChapterId) }
    val look = WorkshopLook.forField(fieldId)
    val rail = LocalExpanded.current || LocalSideways.current
    val hasOverview = workshop != null && state.labs.isNotEmpty()
    val eligibleNext = next.takeIf { state.safetyComplete || workshop?.safety == null }
    WorkshopPage(
        puffMoments = true,
        header = { WorkshopHeader(look.title(workshop?.title.orEmpty()), onBack) },
        aside =
            if (rail && hasOverview && workshop != null)
                ({ WorkshopOverview(workshop, look, state.done, eligibleNext, onOpenLab) })
            else null,
        asideFirstWhenStacked = state.safetyComplete || workshop?.safety == null,
    ) {
        if (!rail && hasOverview && workshop != null && state.safetyComplete)
            WorkshopOverview(workshop, look, state.done, eligibleNext, onOpenLab)
        workshop?.safety?.let { chapter ->
            chapter.labs.singleOrNull()?.let { lab ->
                SafetyIntroCard(fieldId, chapter, lab, state, onOpenLab)
            }
        }
        if (!rail && hasOverview && workshop != null && !state.safetyComplete)
            WorkshopOverview(workshop, look, state.done, eligibleNext, onOpenLab)
        when {
            workshop == null || state.labs.isEmpty() ->
                EmptyState(
                    if (look == WorkshopLook.Hardware) Illustration.Computer
                    else Illustration.Circuit,
                    stringResource(Res.string.pathway_no_labs),
                    title = stringResource(Res.string.pathway_empty_title),
                    sidewaysLayout = true,
                )
            // On a wide screen every chapter is open and its labs are cards: there is room for the
            // whole path, and hiding most of it behind accordions is a phone habit.
            LocalExpanded.current ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.section)) {
                    state.chapters.forEach { chapter ->
                        ChapterSection(
                            stringResource(Res.string.pathway_chapter, chapter.number),
                            chapter.info.title,
                            chapter.labs,
                            state.progress,
                            next?.id,
                            onOpenLab,
                            blurb = chapter.info.blurb,
                        )
                    }
                }
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.stack)) {
                    Txt(stringResource(Res.string.pathway_chapters), Type.displayLg)
                    state.chapters.forEach { chapter ->
                        val id = chapter.info.id
                        ChapterCard(
                            chapter,
                            expanded = id == openChapter,
                            progress = state.progress,
                            download = state.downloadSizes[chapter.info.pack] ?: 0L,
                            nextLabId = next?.id,
                            onOpenLab = onOpenLab,
                        ) {
                            openChapter = if (openChapter == id) null else id
                        }
                    }
                }
        }
    }
}

/** The workshop at a glance: its object, what you do there, progress, and the next lab. */
@Composable
private fun WorkshopOverview(
    workshop: WorkshopInfo,
    look: WorkshopLook,
    done: Int,
    next: LabInfo?,
    onOpenLab: (String) -> Unit,
) {
    val sideways = LocalSideways.current
    // Now and then the object does something small; when its light goes out, the card dims too.
    val idle = rememberIdleMotion(workshop.id)
    PaddedCard(tint = idle.cardTint(look.tint), spacing = Space.lg) {
        val short = sideways && LocalDensity.current.fontScale <= 1.3f
        if (short && look.powered != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PoweredWorkshopArt(
                    look.powered,
                    workshop.id,
                    Modifier.size(ART_SIDEWAYS),
                    idle = idle,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    LabCompletion(
                        done,
                        workshop.labs.size,
                        Modifier.fillMaxWidth(),
                        puffBalances = true,
                    )
                }
            }
            Txt(workshop.blurb, Type.body, Ink.ink2)
        } else {
            look.powered?.let { powered ->
                PoweredWorkshopArt(
                    powered,
                    workshop.id,
                    Modifier.fillMaxWidth().height(if (sideways) ART_SIDEWAYS else ART),
                    idle = idle,
                )
            }
            Txt(workshop.blurb, Type.body, Ink.ink2)
            LabCompletion(done, workshop.labs.size, Modifier.fillMaxWidth(), puffBalances = true)
        }
        // The next lab sits in the same card below a hairline, not in a second card nested inside.
        if (next != null) {
            HairlineDivider(start = 0.dp)
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Eyebrow(stringResource(Res.string.pathway_next_lab), color = Ink.brand)
                Txt(next.title, Type.title)
                WorkshopAction(
                    if (done == 0) stringResource(Res.string.pathway_start_lab)
                    else stringResource(Res.string.pathway_start_lab_number, next.order),
                    { onOpenLab(next.id) },
                    // In the rail the button fills it.
                    if (LocalExpanded.current || sideways) Modifier.fillMaxWidth() else Modifier,
                )
            }
        }
    }
}

/** The workshop's picture height in its card: smaller on a phone held sideways. */
private val ART = 140.dp
private val ART_SIDEWAYS = 84.dp
