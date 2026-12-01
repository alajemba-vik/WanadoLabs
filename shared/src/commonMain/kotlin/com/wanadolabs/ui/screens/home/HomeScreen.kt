package com.wanadolabs.ui.screens.home

import com.wanadolabs.ui.components.LocalCompact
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.SavedLabTile
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.screens.account.ProgressStats
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LabGrid
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight

@Composable
fun HomeScreen(
    onOpenField: (String) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenStudio: () -> Unit
) {
    val fields = AppModule.content.catalog?.fields.orEmpty().filter { it.active }
    val progress = AppModule.progress
    val next = fields.firstNotNullOfOrNull { field ->
        field.labs.sortedBy { it.order }.firstOrNull { !progress.completed(it.id) }?.let { field to it }
    }
    val signedIn = AppModule.auth.signedIn
    LaunchedEffect(AppModule.auth.account?.uid) { if (signedIn) AppModule.userLabs.refresh() }

    val wide = LocalExpanded.current
    // Lab Studio works on every device now, so My labs (and the way into Studio) is always on Home.
    val showMyLabs = true
    // Desktop: progress and My labs live in the right-hand rail, the sidebar carries the name and profile.
    WorkshopPage(showScrollCue = true, aside = if (wide) ({
        ProgressStats()
        if (showMyLabs) MyLabs(onOpenLab, { onOpenProfile("signin") }, onOpenStudio, inRail = true)
    }) else null) {
        if (!wide) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("WanadoLabs", Type.title, Ink.forest, Modifier.weight(1f))
            CircleButton(
                "Profile", Glyph.Profile, { onOpenProfile("") },
                modifier = Modifier.border(Border.hairline, Ink.line, CircleShape), fill = Ink.paper2
            )
        }
        next?.let { (field, lab) ->
            FeaturedBuild(field, lab, onOpenLab)
        } ?: if (fields.any { it.labs.isNotEmpty() }) {
            WorkshopCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Txt("Workshop complete", Type.displayLg)
                    Txt("You can replay any lab from its bench.", Type.body, Ink.ink2)
                }
            }
        } else {
            Txt("No labs are available yet.", Type.body)
            WorkshopAction("Settings", onOpenSettings)
        }
        // On a wide screen the chapter you are in is laid out as cards, so Home shows the road ahead
        // instead of one hero and a lot of empty paper.
        if (wide) next?.let { (field, lab) -> CurrentChapter(field, lab, onOpenLab) }
        if (fields.isNotEmpty()) {
            Txt("Workshops", Type.displayLg)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (wide && maxWidth >= 640.dp) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                        fields.forEach { field -> WorkshopShowcase(field, Modifier.weight(1f).fillMaxHeight()) { onOpenField(field.id) } }
                    }
                } else if (maxWidth >= 640.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        fields.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                pair.forEach { field ->
                                    BenchTile(field, Modifier.weight(1f)) { onOpenField(field.id) }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        fields.forEach { field -> BenchTile(field, Modifier.fillMaxWidth()) { onOpenField(field.id) } }
                    }
                }
            }
        }
        if (showMyLabs && !wide) MyLabs(onOpenLab, { onOpenProfile("signin") }, onOpenStudio)
    }
}

@Composable
private fun FeaturedBuild(field: FieldInfo, lab: LabInfo, onOpenLab: (String) -> Unit) {
    val look = BenchLook.forField(field.id)
    val firstCircuit = field.id == "electronics" && lab.order == 1
    val upAfter = field.labs.sortedBy { it.order }.firstOrNull { it.order > lab.order && !AppModule.progress.completed(it.id) }
    // Home has one unmistakable destination. The following lab is a quiet preview, not a stack of
    // pretend cards behind it — that made the hero read as a thick, decorative base on a phone.
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // A quieter, lighter hero surface gives the working illustration enough contrast without
        // adding generic product-card shadow everywhere else in the app.
        WorkshopCard(
            Modifier.fillMaxWidth(), tint = look.tint.copy(alpha = .72f),
            brush = Brush.verticalGradient(listOf(Color(0xFFF1D9A9), look.tint.copy(alpha = .82f)))
        ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 640.dp
            if (wide) {
                Row(Modifier.fillMaxWidth().heightIn(min = 330.dp), verticalAlignment = Alignment.CenterVertically) {
                    FeaturedCopy(field, lab, firstCircuit, Modifier.weight(1f).padding(Space.xxxl)) { onOpenLab(lab.id) }
                    WorkshopArt(look.objectArt, Modifier.weight(1.15f).height(306.dp).padding(Space.lg), powerOnKey = lab.id)
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    WorkshopArt(look.objectArt, Modifier.fillMaxWidth().height(172.dp).padding(horizontal = Space.lg, vertical = Space.sm), powerOnKey = lab.id)
                    FeaturedCopy(field, lab, firstCircuit, Modifier.fillMaxWidth().padding(start = Space.xl, end = Space.xl, bottom = Space.lg)) { onOpenLab(lab.id) }
                }
            }
        }
        }
        // On a wide screen the whole chapter follows as cards, which already shows what comes next.
        if (!LocalExpanded.current) upAfter?.let { next -> UpAfterThis(next) { onOpenLab(next.id) } }
    }
}

@Composable
private fun UpAfterThis(lab: LabInfo, onClick: () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.canvasWarm) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open ${lab.title}", onClick = onClick)
                .padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            // This is a compact lesson-number badge, not a second navigation arrow.
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.paper2), contentAlignment = Alignment.Center) {
                Txt(lab.order.toString().padStart(2, '0'), Type.label, Ink.forest)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("UP AFTER THIS", Type.label, Ink.muted)
                Txt(lab.title, Type.bodyStrong)
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.forest)
        }
    }
}

@Composable
private fun FeaturedCopy(field: FieldInfo, lab: LabInfo, firstCircuit: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val project = field.projects.firstOrNull { chapter -> chapter.labs.any { it.id == lab.id } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt("NEXT LAB  ·  ${BenchLook.forField(field.id).nameForDisplay.uppercase()}", Type.label, Ink.forest)
        Txt(
            if (firstCircuit) "Make light happen." else lab.title,
            Type.displayXl.copy(lineHeight = 39.sp, letterSpacing = (-0.02).em)
        )
        if (firstCircuit) {
            Txt("Power the board and start your first circuit.", Type.body, Ink.ink2)
        } else if (project != null) {
            Txt(project.blurb.ifBlank { project.title }, Type.body, Ink.ink2)
        }
        WorkshopAction("Start lab", onClick, Modifier.padding(top = Space.sm))
    }
}

@Composable
private fun CurrentChapter(field: FieldInfo, lab: LabInfo, onOpenLab: (String) -> Unit) {
    val chapters = field.projects
    val index = chapters.indexOfFirst { c -> c.labs.any { it.id == lab.id } }
    val chapter = chapters.getOrNull(index) ?: return
    val labs = chapter.labs.sortedBy { it.order }
    val done = labs.count { AppModule.progress.completed(it.id) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("CHAPTER ${index + 1}  ·  ${BenchLook.forField(field.id).nameForDisplay.uppercase()}", Type.label, Ink.muted)
                Txt(chapter.title, Type.displayLg)
            }
            Txt("$done of ${labs.size} done", Type.caption, Ink.ink2)
        }
        LabGrid(labs, lab.id, onOpenLab)
    }
}

/** A workshop as a large card for wide screens: its object big on its tint, then what it teaches. */
@Composable
private fun WorkshopShowcase(field: FieldInfo, modifier: Modifier, onClick: () -> Unit) {
    val look = BenchLook.forField(field.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by animateFloatAsState(if (!Motion.reduced && (hovered || focused)) 1f else 0f, tween(if (Motion.reduced) 0 else 165))
    WorkshopCard(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = "Open ${look.nameForDisplay}", onClick = onClick)
        ) {
            Box(Modifier.fillMaxWidth().height(200.dp).background(look.tint), contentAlignment = Alignment.Center) {
                WorkshopArt(look.objectArt, Modifier.fillMaxWidth().height(176.dp).padding(horizontal = Space.xl).graphicsLayer {
                    translationY = -4.dp.toPx() * lift
                    scaleX = 1f + .04f * lift
                    scaleY = scaleX
                })
            }
            Column(Modifier.fillMaxWidth().padding(Space.cardLg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(look.nameForDisplay, Type.displayLg, modifier = Modifier.weight(1f))
                    GlyphIcon(Glyph.ChevronRight, 22.dp, Ink.forest)
                }
                Txt(field.blurb, Type.body, Ink.ink2)
                Txt("${field.projects.size} chapters · ${field.labs.size} labs", Type.caption, Ink.muted)
                val count = field.labs.count { AppModule.progress.completed(it.id) }
                BenchProgress(count, field.labs.size, Modifier.fillMaxWidth().padding(top = Space.xs))
            }
        }
    }
}

@Composable
private fun BenchTile(field: FieldInfo, modifier: Modifier, onClick: () -> Unit) {
    val look = BenchLook.forField(field.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val still = Motion.reduced
    val lift = animateFloatAsState(
        when {
            still -> 0f
            pressed -> -1f
            hovered || focused -> 1f
            else -> 0f
        },
        tween(if (still) 0 else 165)
    )
    WorkshopCard(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 92.dp)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = "Open workshop", onClick = onClick)
                .background(if (pressed || focused || hovered) look.tint.copy(alpha = .34f) else Ink.surface)
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Box(Modifier.size(82.dp, 68.dp).clip(RoundedCornerShape(Dim.radiusMd)).background(look.tint), contentAlignment = Alignment.Center) {
                WorkshopArt(look.objectArt, Modifier.size(74.dp, 58.dp).graphicsLayer {
                    translationY = -2.5.dp.toPx() * lift.value
                    rotationZ = -4f * lift.value
                    scaleX = 1f + .055f * lift.value
                    scaleY = scaleX
                })
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(look.nameForDisplay, Type.title)
                val count = field.labs.count { AppModule.progress.completed(it.id) }
                // Progress earns space on every device. It gives the catalogue a useful visual
                // rhythm and means the learner does not have to parse a fraction to feel progress.
                if (!LocalExpanded.current) Txt("${field.projects.size} chapters · ${field.labs.size} labs", Type.caption, Ink.ink2)
                BenchProgress(count, field.labs.size, Modifier.fillMaxWidth().padding(top = Space.xs))
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.forest)
        }
    }
}

@Composable
private fun MyLabs(onOpenLab: (String) -> Unit, onSignIn: () -> Unit, onOpenStudio: () -> Unit, inRail: Boolean = false) {
    val repo = AppModule.userLabs
    val signedIn = AppModule.auth.signedIn
    // A heading like "Workshops" above it, then the labs as tiles of their own: made labs are labs too.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Txt("My labs", if (inRail) Type.title else Type.displayLg)
        when {
            !signedIn -> WorkshopCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Txt("Create your own labs in Lab Studio. Sign in to save them across devices.", Type.body, Ink.ink2)
                    // Two actions: stacked and full width on a phone and in the narrow desktop rail; side by
                    // side with equal widths anywhere in between, never two ragged widths stacked.
                    if (LocalExpanded.current || LocalCompact.current || !AppConfig.accountsEnabled) {
                        QuietButton("Open Lab Studio", onOpenStudio, Modifier.fillMaxWidth())
                        if (AppConfig.accountsEnabled) QuietButton("Sign in", onSignIn, Modifier.fillMaxWidth())
                    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        QuietButton("Open Lab Studio", onOpenStudio, Modifier.weight(1f))
                        QuietButton("Sign in", onSignIn, Modifier.weight(1f))
                    }
                }
            }
            repo.labs.isEmpty() -> WorkshopCard(Modifier.fillMaxWidth()) {
                Txt(
                    if (repo.syncing) "Loading your saved labs…" else "Labs you save in Lab Studio will appear here.",
                    Type.body, Ink.ink2, Modifier.padding(Space.lg)
                )
            }
            else -> repo.labs.forEach { lab -> SavedLabTile(lab, onOpenLab) }
        }
        // Home's one primary action is the next lab, so the way into Studio is a quiet button.
        if (signedIn) QuietButton("Open Lab Studio", onOpenStudio, Modifier.fillMaxWidth())
        if (repo.error.isNotEmpty()) Txt(repo.error, Type.caption, Ink.brandDark)
    }
}
