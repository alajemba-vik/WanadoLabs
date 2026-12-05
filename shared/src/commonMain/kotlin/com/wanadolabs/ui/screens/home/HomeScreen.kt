package com.wanadolabs.ui.screens.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LabGrid
import com.wanadolabs.ui.components.LivingScienceHero
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SavedLabTile
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.screens.account.ProgressStats
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onOpenField: (String) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenStudio: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back from a lab: show the stars just earned and the new next lab.
    LaunchedEffect(Unit) { viewModel.refresh() }
    val fields = state.fields
    val progress = state.progress
    val next = state.next

    val wide = LocalExpanded.current
    // Lab Studio works on every device now, so My labs (and the way into Studio) is always on Home.
    val showMyLabs = true
    // Desktop: progress and My labs live in the right-hand rail, the sidebar carries the name and
    // profile.
    WorkshopPage(
        aside =
            if (wide)
                ({
                    ProgressStats(state.journey, state.totalLabs)
                    if (showMyLabs)
                        MyLabs(
                            state,
                            onOpenLab,
                            { onOpenProfile("signin") },
                            onOpenStudio,
                            inRail = true,
                        )
                })
            else null
    ) {
        if (!wide)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                com.wanadolabs.ui.components.BrandLockup(Modifier.weight(1f))
                CircleButton(
                    "Profile",
                    Glyph.Profile,
                    { onOpenProfile("") },
                    modifier = Modifier.border(Border.hairline, Ink.line, CircleShape),
                    fill = Ink.surfaceMuted,
                )
            }
        next?.let { (field, lab) ->
            FeaturedBuild(field, lab, progress, onOpenLab)
        }
            ?: if (fields.any { it.labs.isNotEmpty() }) {
                WorkshopCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(Space.xl),
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Txt("Workshop complete", Type.displayLg)
                        Txt("You can replay any lab from its bench.", Type.body, Ink.ink2)
                    }
                }
            } else {
                Txt("No labs are available yet.", Type.body)
                WorkshopAction("Settings", onOpenSettings)
            }
        // On a wide screen the chapter you are in is laid out as cards, so Home shows the road
        // ahead
        // instead of one hero and a lot of empty paper.
        if (wide) next?.let { (field, lab) -> CurrentChapter(field, lab, progress, onOpenLab) }
        if (fields.isNotEmpty()) {
            Txt("Workshops", Type.displayLg)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (wide && maxWidth >= 640.dp) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(Space.lg),
                    ) {
                        fields.forEach { field ->
                            WorkshopShowcase(
                                field,
                                progress.doneIn(field.labs),
                                Modifier.weight(1f).fillMaxHeight(),
                            ) {
                                onOpenField(field.id)
                            }
                        }
                    }
                } else if (maxWidth >= 640.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        fields.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                pair.forEach { field ->
                                    BenchTile(
                                        field,
                                        progress.doneIn(field.labs),
                                        Modifier.weight(1f),
                                    ) {
                                        onOpenField(field.id)
                                    }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    // The approved phone composition introduces the two workshops as illustrated
                    // objects side by side. Keep a single column only at truly narrow widths, where
                    // two titles would become less legible than the discovery action above them.
                    if (maxWidth < 320.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                            fields.forEach { field ->
                                BenchTile(
                                    field,
                                    progress.doneIn(field.labs),
                                    Modifier.fillMaxWidth(),
                                ) {
                                    onOpenField(field.id)
                                }
                            }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(Space.md),
                        ) {
                            fields.forEach { field ->
                                WorkshopCompactCard(
                                    field,
                                    progress.doneIn(field.labs),
                                    Modifier.weight(1f).fillMaxHeight(),
                                ) {
                                    onOpenField(field.id)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showMyLabs && !wide) MyLabs(state, onOpenLab, { onOpenProfile("signin") }, onOpenStudio)
    }
}

@Composable
private fun FeaturedBuild(
    field: FieldInfo,
    lab: LabInfo,
    progress: LabProgress,
    onOpenLab: (String) -> Unit,
) {
    val look = BenchLook.forField(field.id)
    // The approved Electronics hero is a lilac studio scene. Workshop colours still distinguish the
    // catalogue cards below it, but should not turn this primary discovery moment honey-coloured.
    val heroTint = if (field.id == "electronics") Ink.brandLight else look.tint
    val upAfter =
        field.labs
            .sortedBy { it.order }
            .firstOrNull { it.order > lab.order && !progress.completed(it.id) }
    // Home has one unmistakable destination. The following lab is a quiet preview, not a stack of
    // pretend cards behind it — that made the hero read as a thick, decorative base on a phone.
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // A quieter, lighter hero surface gives the working illustration enough contrast without
        // adding generic product-card shadow everywhere else in the app.
        WorkshopCard(
            Modifier.fillMaxWidth(),
            tint = heroTint,
            brush = Brush.verticalGradient(listOf(heroTint, heroTint.copy(alpha = .86f))),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 640.dp
                // Desktop pages may have a narrow content column beside the persistent progress
                // rail.
                // They still need a generous illustration rather than the phone's compressed art
                // height.
                val stackedArtHeight = if (LocalExpanded.current) 250.dp else 204.dp
                if (wide) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 330.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FeaturedCopy(field, lab, Modifier.weight(1f).padding(Space.xxxl)) {
                            onOpenLab(lab.id)
                        }
                        if (field.id == "electronics")
                            LivingScienceHero(
                                Modifier.weight(1.15f).height(306.dp).padding(Space.lg)
                            )
                        else
                            WorkshopArt(
                                look.objectArt,
                                Modifier.weight(1.15f).height(306.dp).padding(Space.lg),
                                powerOnKey = lab.id,
                            )
                    }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        Txt(
                            "NEXT LAB · ${lab.order.toString().padStart(2, '0')}  /  ${look.let { org.jetbrains.compose.resources.stringResource(it.title) }.uppercase()}",
                            Type.label,
                            Ink.brandDark,
                            Modifier.padding(start = Space.lg, end = Space.lg, top = Space.lg),
                        )
                        if (field.id == "electronics")
                            LivingScienceHero(
                                Modifier.fillMaxWidth()
                                    .height(stackedArtHeight)
                                    .padding(horizontal = Space.lg, vertical = Space.sm)
                            )
                        else
                            WorkshopArt(
                                look.objectArt,
                                Modifier.fillMaxWidth()
                                    .height(stackedArtHeight)
                                    .padding(horizontal = Space.lg, vertical = Space.sm),
                                powerOnKey = lab.id,
                            )
                        FeaturedCopy(
                            field,
                            lab,
                            Modifier.fillMaxWidth()
                                .padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
                            showLabel = false,
                        ) {
                            onOpenLab(lab.id)
                        }
                    }
                }
            }
        }
        // On a wide screen the whole chapter follows as cards, which already shows what comes next.
        if (!LocalExpanded.current)
            upAfter?.let { next -> UpAfterThis(next) { onOpenLab(next.id) } }
    }
}

@Composable
private fun UpAfterThis(lab: LabInfo, onClick: () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.surfaceMuted) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Open ${lab.title}",
                    onClick = onClick,
                )
                .padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // This is a compact lesson-number badge, not a second navigation arrow.
            Box(
                Modifier.size(48.dp)
                    .clip(RoundedCornerShape(Dim.radiusSm))
                    .background(Ink.brandLight),
                contentAlignment = Alignment.Center,
            ) {
                Txt(lab.order.toString().padStart(2, '0'), Type.label, Ink.brand)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("UP NEXT · LAB ${lab.order.toString().padStart(2, '0')}", Type.label, Ink.muted)
                Txt(lab.title, Type.bodyStrong)
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.brand)
        }
    }
}

@Composable
private fun FeaturedCopy(
    field: FieldInfo,
    lab: LabInfo,
    modifier: Modifier,
    showLabel: Boolean = true,
    onClick: () -> Unit,
) {
    val project = field.projects.firstOrNull { chapter -> chapter.labs.any { it.id == lab.id } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (showLabel)
            Txt(
                "NEXT LAB · ${lab.order.toString().padStart(2, '0')}  /  ${BenchLook.forField(field.id).let { org.jetbrains.compose.resources.stringResource(it.title) }.uppercase()}",
                Type.label,
                Ink.brand,
            )
        Txt(lab.title, Type.displayXl.copy(lineHeight = 38.sp, letterSpacing = (-0.02).em))
        if (project != null) {
            Txt(project.blurb.ifBlank { project.title }, Type.body, Ink.ink2)
        }
        PushButton(
            "Start lab",
            onClick,
            Modifier.fillMaxWidth().padding(top = Space.sm),
            trailing = Glyph.ChevronRight,
        )
    }
}

@Composable
private fun CurrentChapter(
    field: FieldInfo,
    lab: LabInfo,
    progress: LabProgress,
    onOpenLab: (String) -> Unit,
) {
    val chapters = field.projects
    val index = chapters.indexOfFirst { c -> c.labs.any { it.id == lab.id } }
    val chapter = chapters.getOrNull(index) ?: return
    val labs = chapter.labs.sortedBy { it.order }
    val done = progress.doneIn(labs)
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(
                    "CHAPTER ${index + 1}  ·  ${BenchLook.forField(field.id).let { org.jetbrains.compose.resources.stringResource(it.title) }.uppercase()}",
                    Type.label,
                    Ink.muted,
                )
                Txt(chapter.title, Type.displayLg)
            }
            Txt("$done of ${labs.size} done", Type.caption, Ink.ink2)
        }
        LabGrid(labs, progress, lab.id, onOpenLab)
    }
}

/**
 * A workshop as a large card for wide screens: its object big on its tint, then what it teaches.
 */
@Composable
private fun WorkshopShowcase(field: FieldInfo, done: Int, modifier: Modifier, onClick: () -> Unit) {
    val look = BenchLook.forField(field.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by
        animateFloatAsState(
            if (!Motion.reduced && (hovered || focused)) 1f else 0f,
            Motion.tween(165),
        )
    WorkshopCard(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel =
                        "Open ${look.let { org.jetbrains.compose.resources.stringResource(it.title) }}",
                    onClick = onClick,
                )
        ) {
            Box(
                Modifier.fillMaxWidth().height(200.dp).background(look.tint),
                contentAlignment = Alignment.Center,
            ) {
                WorkshopArt(
                    look.objectArt,
                    Modifier.fillMaxWidth()
                        .height(176.dp)
                        .padding(horizontal = Space.xl)
                        .graphicsLayer {
                            translationY = -4.dp.toPx() * lift
                            scaleX = 1f + .04f * lift
                            scaleY = scaleX
                        },
                    powerOnKey = field.id,
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(Space.cardLg),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(
                        look.let { org.jetbrains.compose.resources.stringResource(it.title) },
                        Type.displayLg,
                        modifier = Modifier.weight(1f),
                    )
                    GlyphIcon(Glyph.ChevronRight, 22.dp, Ink.brand)
                }
                Txt(field.blurb, Type.body, Ink.ink2)
                Txt(
                    "${field.projects.size} chapters · ${field.labs.size} labs",
                    Type.caption,
                    Ink.muted,
                )
                BenchProgress(
                    done,
                    field.labs.size,
                    Modifier.fillMaxWidth().padding(top = Space.xs),
                )
            }
        }
    }
}

/**
 * Phone-sized workshop cards preserve the illustrated two-column discovery moment from the approved
 * home.
 */
@Composable
private fun WorkshopCompactCard(
    field: FieldInfo,
    done: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val look = BenchLook.forField(field.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by
        animateFloatAsState(
            if (!Motion.reduced && (hovered || focused)) 1f else 0f,
            Motion.tween(165),
        )
    WorkshopCard(modifier.graphicsLayer { translationY = -2.dp.toPx() * lift }, tint = look.tint) {
        Column(
            Modifier.fillMaxWidth()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel =
                        "Open ${look.let { org.jetbrains.compose.resources.stringResource(it.title) }}",
                    onClick = onClick,
                )
                .padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            WorkshopArt(
                look.objectArt,
                Modifier.fillMaxWidth().height(96.dp).padding(horizontal = Space.xs),
                powerOnKey = field.id,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                Txt(
                    look.let { org.jetbrains.compose.resources.stringResource(it.title) },
                    Type.title,
                    modifier = Modifier.weight(1f),
                )
                GlyphIcon(Glyph.ChevronRight, 16.dp, Ink.brand)
            }
            Txt(
                "${field.projects.size} chapters · ${field.labs.size} labs",
                Type.caption,
                Ink.ink2,
                maxLines = 2,
            )
            WorkshopProgress(
                done.toFloat() / field.labs.size.coerceAtLeast(1),
                Modifier.fillMaxWidth().padding(top = Space.xxs),
            )
            Txt(
                if (done > 0) "$done of ${field.labs.size} complete" else "Explore labs",
                Type.caption,
                if (done > 0) Ink.brand else Ink.mintDark,
            )
        }
    }
}

@Composable
private fun BenchTile(field: FieldInfo, done: Int, modifier: Modifier, onClick: () -> Unit) {
    val look = BenchLook.forField(field.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val still = Motion.reduced
    val lift =
        animateFloatAsState(
            when {
                still -> 0f
                pressed -> -1f
                hovered || focused -> 1f
                else -> 0f
            },
            Motion.tween(165),
        )
    WorkshopCard(modifier) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 92.dp)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Open workshop",
                    onClick = onClick,
                )
                .background(
                    if (pressed || focused || hovered) look.tint.copy(alpha = .34f) else Ink.surface
                )
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(
                Modifier.size(82.dp, 68.dp)
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(look.tint),
                contentAlignment = Alignment.Center,
            ) {
                WorkshopArt(
                    look.objectArt,
                    Modifier.size(74.dp, 58.dp).graphicsLayer {
                        translationY = -2.5.dp.toPx() * lift.value
                        rotationZ = -4f * lift.value
                        scaleX = 1f + .055f * lift.value
                        scaleY = scaleX
                    },
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(
                    look.let { org.jetbrains.compose.resources.stringResource(it.title) },
                    Type.title,
                )
                // Progress earns space on every device. It gives the catalogue a useful visual
                // rhythm and means the learner does not have to parse a fraction to feel progress.
                if (!LocalExpanded.current)
                    Txt(
                        "${field.projects.size} chapters · ${field.labs.size} labs",
                        Type.caption,
                        Ink.ink2,
                    )
                BenchProgress(
                    done,
                    field.labs.size,
                    Modifier.fillMaxWidth().padding(top = Space.xs),
                )
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.brand)
        }
    }
}

@Composable
private fun MyLabs(
    state: HomeUiState,
    onOpenLab: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenStudio: () -> Unit,
    inRail: Boolean = false,
) {
    val signedIn = state.signedIn
    // A heading like "Workshops" above it, then the labs as tiles of their own: made labs are labs
    // too.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Txt("My labs", if (inRail) Type.title else Type.displayLg)
        when {
            !signedIn ->
                WorkshopCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(Space.lg),
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Txt("Your ideas, ready to experiment.", Type.title)
                        Txt(
                            "Create a lab in Studio. Sign in to save it across devices.",
                            Type.caption,
                            Ink.ink2,
                        )
                        // Two actions: stacked and full width on a phone and in the narrow desktop
                        // rail; side by
                        // side with equal widths anywhere in between, never two ragged widths
                        // stacked.
                        if (
                            LocalExpanded.current ||
                                LocalCompact.current ||
                                !AppConfig.accountsEnabled
                        ) {
                            QuietButton("Open Lab Studio", onOpenStudio, Modifier.fillMaxWidth())
                            if (AppConfig.accountsEnabled)
                                QuietButton("Sign in", onSignIn, Modifier.fillMaxWidth())
                        } else
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                            ) {
                                QuietButton("Open Lab Studio", onOpenStudio, Modifier.weight(1f))
                                QuietButton("Sign in", onSignIn, Modifier.weight(1f))
                            }
                    }
                }
            state.myLabs.isEmpty() ->
                WorkshopCard(Modifier.fillMaxWidth()) {
                    Txt(
                        if (state.myLabsSyncing) "Loading your saved labs…"
                        else "Labs you save in Lab Studio will appear here.",
                        Type.body,
                        Ink.ink2,
                        Modifier.padding(Space.lg),
                    )
                }
            else ->
                state.myLabs.forEach { lab ->
                    SavedLabTile(lab, state.progress.stars(USER_LAB_PREFIX + lab.id), onOpenLab)
                }
        }
        // Home's one primary action is the next lab, so the way into Studio is a quiet button.
        if (signedIn) QuietButton("Open Lab Studio", onOpenStudio, Modifier.fillMaxWidth())
        if (state.myLabsError.isNotEmpty()) Txt(state.myLabsError, Type.caption, Ink.brandDark)
    }
}
