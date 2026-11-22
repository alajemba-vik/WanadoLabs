package com.wanadolabs.ui.screens.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.screens.lab.USER_LAB_PREFIX
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.CardStack
import com.wanadolabs.ui.screens.account.ProgressStats
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.GlyphIcon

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
    val showMyLabs = isWeb || signedIn
    // Desktop: progress and My labs live in the right-hand rail, the sidebar carries the name and profile.
    WorkshopPage(aside = if (wide) ({
        ProgressStats()
        if (showMyLabs) MyLabs(onOpenLab, { onOpenProfile("signin") }, onOpenStudio)
    }) else null) {
        if (!wide) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("WanadoLabs", Type.title, Ink.forest, Modifier.weight(1f))
            CircleButton("Profile", Glyph.Profile, { onOpenProfile("") }, fill = Ink.paper2)
        }
        next?.let { (field, lab) ->
            FeaturedBuild(field, lab) { onOpenLab(lab.id) }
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
        if (fields.isNotEmpty()) {
            Txt("Workshops", Type.displayLg)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 640.dp) {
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
private fun FeaturedBuild(field: FieldInfo, lab: LabInfo, onClick: () -> Unit) {
    val look = BenchLook.forField(field.id)
    val firstCircuit = field.id == "electronics" && lab.order == 1
    // The next lab is the top of a deck: the edges behind it are the labs still to come in this workshop.
    val after = field.labs.count { it.order > lab.order && !AppModule.progress.completed(it.id) }
    CardStack(behind = after, modifier = Modifier.fillMaxWidth(), tint = look.tint) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 640.dp
            if (wide) {
                Row(Modifier.fillMaxWidth().heightIn(min = 330.dp), verticalAlignment = Alignment.CenterVertically) {
                    FeaturedCopy(field, lab, firstCircuit, Modifier.weight(1f).padding(Space.xxxl), onClick)
                    WorkshopArt(look.objectArt, Modifier.weight(1.15f).height(306.dp).padding(Space.lg), powerOnKey = lab.id)
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    WorkshopArt(look.objectArt, Modifier.fillMaxWidth().height(172.dp).padding(horizontal = Space.lg, vertical = Space.sm), powerOnKey = lab.id)
                    FeaturedCopy(field, lab, firstCircuit, Modifier.fillMaxWidth().padding(start = Space.xl, end = Space.xl, bottom = Space.lg), onClick)
                }
            }
        }
    }
}

@Composable
private fun FeaturedCopy(field: FieldInfo, lab: LabInfo, firstCircuit: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val project = field.projects.firstOrNull { chapter -> chapter.labs.any { it.id == lab.id } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt("NEXT LAB  ·  ${field.title.uppercase()}", Type.label, Ink.forest)
        Txt(if (firstCircuit) "Make light happen." else lab.title, Type.displayXl.copy(fontSize = 39.sp, lineHeight = 42.sp))
        if (firstCircuit) {
            Txt("Power the board and start your first circuit.", Type.body, Ink.ink2)
        } else if (project?.title != null) {
            Txt(project.title, Type.body, Ink.ink2)
        }
        WorkshopAction("Start lab", onClick, Modifier.padding(top = Space.sm))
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
                if (LocalExpanded.current) {
                    // Desktop has the room: show how far along the workshop is, not just its size.
                    Txt("${field.projects.size} chapters · ${field.labs.size} labs", Type.caption, Ink.ink2)
                    BenchProgress(count, field.labs.size, Modifier.fillMaxWidth().padding(top = Space.xs))
                } else {
                    val detail = if (count > 0) "$count of ${field.labs.size} labs complete" else "${field.projects.size} chapters · ${field.labs.size} labs"
                    Txt(detail, Type.caption, Ink.ink2)
                }
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.forest)
        }
    }
}

@Composable
private fun MyLabs(onOpenLab: (String) -> Unit, onSignIn: () -> Unit, onOpenStudio: () -> Unit) {
    val repo = AppModule.userLabs
    val signedIn = AppModule.auth.signedIn
    WorkshopCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt("My labs", Type.title)
            when {
                !signedIn -> {
                    Txt("Create your own labs in Lab Studio. Sign in to save them across devices.", Type.body, Ink.ink2)
                    // In the narrow desktop rail the buttons fill the card, like the rest of the rail.
                    val full = if (LocalExpanded.current) Modifier.fillMaxWidth() else Modifier
                    WorkshopAction("Open Lab Studio", onOpenStudio, full)
                    if (AppConfig.accountsEnabled) QuietButton("Sign in", onSignIn, full)
                }
                repo.labs.isEmpty() -> {
                    Txt(if (repo.syncing) "Loading your saved labs…" else "Your saved labs will appear here.", Type.body, Ink.ink2)
                }
                else -> repo.labs.forEach { lab ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(Dim.radiusSm))
                            .clickable(role = Role.Button) { onOpenLab(USER_LAB_PREFIX + lab.id) }.padding(horizontal = Space.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Txt(lab.title, Type.bodyStrong, modifier = Modifier.weight(1f))
                        StarRow(AppModule.progress.stars(USER_LAB_PREFIX + lab.id), 16.dp)
                    }
                }
            }
            if (signedIn && isWeb) WorkshopAction("Open Lab Studio", onOpenStudio, if (LocalExpanded.current) Modifier.fillMaxWidth() else Modifier)
            if (repo.error.isNotEmpty()) Txt(repo.error, Type.caption, Ink.brandDark)
        }
    }
}
