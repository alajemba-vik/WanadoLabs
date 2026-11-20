package com.wanadolabs.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.screens.account.Avatar
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wanadolabs.ui.screens.lab.USER_LAB_PREFIX
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.OptionsMenu
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

private fun accentOf(fieldId: String): Color = when (fieldId) {
    "electronics" -> Ink.electric
    "hardware" -> Ink.brand
    else -> Ink.glow
}

/**
 * Home is deliberately a scene, not a dashboard. A learner arrives to one visible next move; the
 * rest of their world lives just below it. This is the compositional change that makes room for the
 * illustration, the mascot, and the actual build rather than asking a child to parse a wall of cards.
 */
@Composable
fun HomeScreen(
    onOpenField: (String) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenSettings: () -> Unit,
    /** Opens the profile page: "" for the overview, "signin" or "signup" for a form. */
    onOpenProfile: (String) -> Unit,
    onOpenStudio: () -> Unit
) {
    val fields = AppModule.content.catalog?.fields.orEmpty()
    val progress = AppModule.progress
    val allLabs = fields.flatMap { it.labs }.map { it.id }
    val resume = fields.filter { it.active }.firstNotNullOfOrNull { field ->
        field.labs.sortedBy { it.order }.firstOrNull { !progress.completed(it.id) }?.let { field to it }
    }
    // Pull the person's own labs from their account each time Home appears (shows the device copy first).
    LaunchedEffect(AppModule.auth.account?.uid) { if (AppModule.auth.signedIn) AppModule.userLabs.refresh() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.canvasWarm)) {
        // Wide means landscape phones, tablets and the web. They get their own composition instead of
        // the phone column centred in a strip: a full-width hero and the world doors side by side.
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            resume?.let { (field, lab) ->
                ImmersiveMissionHero(
                    field = field,
                    lab = lab,
                    builds = allLabs.count { progress.completed(it) },
                    xp = progress.xp(allLabs),
                    streak = progress.streak(),
                    wide = wide,
                    onOpenLab = onOpenLab,
                    onOpenProfile = { onOpenProfile("") }
                )
            } ?: EmptyWorkshopHero(onOpenSettings)

            Column(
                Modifier.widthIn(max = CONTENT_MAX).fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = if (wide) 32.dp else 20.dp, vertical = if (wide) 32.dp else 26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Every active field gets its own door; there is no longer a single "current" world.
                val doors = fields.filter { it.active }
                if (wide) {
                    Txt("YOUR WORLDS", Type.label, Ink.muted)
                    doors.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            pair.forEach { field -> Box(Modifier.weight(1f)) { WorldDoor(field, field.labs.count { progress.completed(it.id) }) { onOpenField(field.id) } } }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else doors.forEach { field ->
                    WorldDoor(field, field.labs.count { progress.completed(it.id) }) { onOpenField(field.id) }
                }
                if (AppConfig.accountsEnabled || isWeb) MyLabs(onOpenLab, { onOpenProfile("signin") }, onOpenStudio)
                val comingSoon = fields.filterNot { it.active }
                if (comingSoon.isNotEmpty()) FutureWorlds(comingSoon)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

private val CONTENT_MAX = 1120.dp
private val HEADER_H = 80.dp

/**
 * Top of Home: the avatar opens the profile. Beside it, who this is and what they've done so far,
 * in terms that hold however the missions are taken (builds finished, not a level that implies an order).
 */
@Composable
private fun HeroHeader(builds: Int, streak: Int, wide: Boolean, onOpenProfile: () -> Unit) {
    val account = AppModule.auth.account
    Row(
        Modifier.fillMaxWidth().height(HEADER_H).padding(horizontal = if (wide) 32.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpenProfile).semantics { contentDescription = "Profile" }.padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Avatar(account?.name?.ifBlank { account.email }, 44.dp, Modifier.border(2.dp, Ink.paper.copy(alpha = 0.85f), CircleShape), seed = account?.uid)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Txt(account?.name?.ifBlank { null }?.let { "Hi, ${it.substringBefore(' ')}" } ?: "Your workshop", Type.bodyStrong, Ink.paper, maxLines = 1)
                    Txt(when (builds) { 0 -> "No builds yet"; 1 -> "1 build done"; else -> "$builds builds done" }, Type.caption, Ink.paper.copy(alpha = 0.85f), maxLines = 1)
                }
            }
        }
        if (streak > 0) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Ink.paper.copy(alpha = 0.18f)).padding(horizontal = 11.dp, vertical = 7.dp)) {
                Txt("$streak day spark", Type.caption, Ink.paper, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ImmersiveMissionHero(
    field: FieldInfo,
    lab: LabInfo,
    builds: Int,
    xp: Int,
    streak: Int,
    wide: Boolean,
    onOpenLab: (String) -> Unit,
    onOpenProfile: () -> Unit
) {
    var cover by remember(field.cover) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(field.cover) { cover = AppModule.content.image("core", field.cover) }
    val accent = accentOf(field.id)

    // The hero runs up under the status bar and notch; only its content is pushed clear of them.
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .background(Ink.electricDark),
        contentAlignment = Alignment.TopCenter
    ) {
        cover?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = 0.95f) }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Ink.night.copy(alpha = 0.45f), Color.Transparent, Ink.ink.copy(alpha = 0.48f)))
            )
        )
        Box(
            Modifier.matchParentSize().background(
                // The cover art is busy; the title side gets a deep shade so the words always read clearly.
                Brush.horizontalGradient(0f to Ink.night.copy(alpha = 0.90f), (if (wide) 0.45f else 0.55f) to Ink.night.copy(alpha = 0.62f), 1f to Ink.night.copy(alpha = 0.12f))
            )
        )
        Column(
            Modifier.widthIn(max = CONTENT_MAX).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            HeroHeader(builds, streak, wide, onOpenProfile)

            if (wide) {
                // Words on the left, the next build as a card under them, Puff-Puff in the open art on the right.
                // The text is never cut short: the hero grows if a title or summary runs long.
                Box(Modifier.fillMaxWidth().heightIn(min = 440.dp - HEADER_H).padding(bottom = 24.dp), contentAlignment = Alignment.CenterStart) {
                    Column(Modifier.padding(start = 32.dp, end = 240.dp).widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Txt("YOUR NEXT BUILD", Type.label, accent)
                        Txt(lab.title, Type.displayXl, Ink.paper)
                        Txt(field.blurb, Type.body, Ink.paper.copy(alpha = 0.9f))
                        Spacer(Modifier.height(6.dp))
                        MissionSheet(field, lab, xp, onOpenLab, Modifier.widthIn(max = 420.dp), floating = true)
                    }
                    Mascot("wave", 150.dp, Modifier.align(Alignment.CenterEnd).padding(end = 56.dp))
                }
            } else {
                // Words at the top, the next-build card at the bottom; the hero grows rather than cut the words.
                Box(Modifier.fillMaxWidth()) {
                    // Puff-Puff belongs to the world, not beside a paragraph inside a narrow dialogue card.
                    Mascot("wave", 122.dp, Modifier.align(Alignment.CenterEnd).padding(end = 18.dp, bottom = 60.dp))
                    Column(Modifier.fillMaxWidth().heightIn(min = 508.dp - HEADER_H), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.padding(start = 22.dp, top = 12.dp, end = 130.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Txt("YOUR NEXT BUILD", Type.label, accent)
                            Txt(lab.title, Type.displayXl, Ink.paper)
                            Txt(field.blurb, Type.body, Ink.paper.copy(alpha = 0.9f))
                        }
                        MissionSheet(field, lab, xp, onOpenLab)
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionSheet(field: FieldInfo, lab: LabInfo, xp: Int, onOpenLab: (String) -> Unit, modifier: Modifier = Modifier, floating: Boolean = false) {
    val accent = accentOf(field.id)
    Column(
        modifier.fillMaxWidth().clip(if (floating) RoundedCornerShape(Dim.radiusLg) else RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Ink.surface)
            .padding(horizontal = 22.dp, vertical = 19.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(field.title.uppercase(), Type.label, Ink.electricDark)
                Txt("Ready when you are", Type.title, Ink.ink)
            }
            Txt("$xp XP", Type.caption, Ink.muted, maxLines = 1)
        }
        PushButton("Open this build", { onOpenLab(lab.id) }, Modifier.fillMaxWidth(), fill = accent, edge = Ink.electricDark, textColor = Ink.ink)
    }
}

@Composable
private fun WorldDoor(field: FieldInfo, completed: Int, onClick: () -> Unit) {
    val accent = accentOf(field.id)
    val shape = RoundedCornerShape(Dim.radiusLg)
    Box(Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.paper).clickable(onClick = onClick).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(accent), contentAlignment = Alignment.Center) {
                Txt("↗", Type.displayLg, Ink.ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt("EXPLORE THE WORLD", Type.label, Ink.electricDark)
                Txt("${field.title} map", Type.title, Ink.ink)
                Txt("$completed of ${field.labs.size} builds complete", Type.caption, Ink.muted)
            }
            Txt("→", Type.title, Ink.ink)
        }
    }
}

@Composable
private fun FutureWorlds(fields: List<FieldInfo>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt("MORE WORLDS AHEAD", Type.label, Ink.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fields.take(3).forEach { field ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.surfaceMuted).padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(6.dp)).background(accentOf(field.id)))
                    Txt(field.title, Type.bodyStrong, Ink.ink2, maxLines = 2)
                    Txt("Soon", Type.caption, Ink.muted)
                }
            }
        }
    }
}

@Composable
private fun EmptyWorkshopHero(onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().height(440.dp).background(Ink.electricDark).padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Mascot("thinking", 126.dp)
        Txt("Your workshop is getting ready", Type.displayLg, Ink.paper, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Txt("Choose what you want Puff-Puff to help with next.", Type.body, Ink.paper.copy(alpha = 0.82f), align = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        PushButton("Workshop settings", onOpenSettings, Modifier.fillMaxWidth(), fill = Ink.glow, edge = Ink.glowDark, textColor = Ink.ink)
    }
}

/**
 * The labs a person made in Lab Studio. Creating happens on the web; every device can play them once
 * the person is signed in.
 */
@Composable
private fun MyLabs(onOpenLab: (String) -> Unit, onSignIn: () -> Unit, onOpenStudio: () -> Unit) {
    val repo = AppModule.userLabs
    val signedIn = AppModule.auth.signedIn
    val shape = RoundedCornerShape(Dim.radiusLg)
    Column(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.paper).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt("MADE BY YOU", Type.label, Ink.electricDark)
                Txt("My labs", Type.title, Ink.ink)
            }
            if (isWeb) Txt("Lab Studio →", Type.caption, Ink.brandDark, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenStudio).padding(6.dp))
        }
        when {
            !signedIn && AppConfig.accountsEnabled -> {
                Txt(
                    if (isWeb) "Describe a lab and your own AI builds it. Sign in to save your labs and play them on your phone."
                    else "Make your own labs with AI on the web${if (AppConfig.WEB_APP_URL.isNotBlank()) " at ${AppConfig.WEB_APP_URL}" else ""}. Sign in here to play them.",
                    Type.caption, Ink.ink2
                )
                PushButton("Sign in or create an account", onSignIn, Modifier.fillMaxWidth(), fill = Ink.electric, edge = Ink.electricDark, textColor = Ink.ink)
                if (isWeb) QuietButton("Try Lab Studio first", onOpenStudio, Modifier.fillMaxWidth())
            }
            !signedIn -> {
                Txt("Describe a lab and your own AI builds it.", Type.caption, Ink.ink2)
                PushButton("Open Lab Studio", onOpenStudio, Modifier.fillMaxWidth(), fill = Ink.electric, edge = Ink.electricDark, textColor = Ink.ink)
            }
            repo.labs.isEmpty() -> {
                Txt(
                    if (repo.syncing) "Looking for your labs…"
                    else if (isWeb) "You haven't saved a lab yet. Open Lab Studio to make one."
                    else "You haven't made a lab yet. Create one on the web${if (AppConfig.WEB_APP_URL.isNotBlank()) " at ${AppConfig.WEB_APP_URL}" else ""} and it will appear here.",
                    Type.caption, Ink.ink2
                )
                if (repo.error.isNotEmpty()) Txt(repo.error, Type.caption, Ink.bad)
            }
            else -> {
                if (repo.error.isNotEmpty()) Txt("Showing the labs saved on this device. ${repo.error}", Type.caption, Ink.muted)
                repo.labs.forEach { lab ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.canvasWarm)
                            .clickable { onOpenLab(USER_LAB_PREFIX + lab.id) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(6.dp)).background(accentOf(lab.field)))
                        Column(Modifier.weight(1f)) {
                            Txt(lab.title, Type.bodyStrong, Ink.ink, maxLines = 1)
                            Txt((AppModule.content.catalog?.field(lab.field)?.title ?: lab.field).uppercase() + " · " + lab.activity.uppercase(), Type.label, Ink.muted, maxLines = 1)
                        }
                        StarRow(AppModule.progress.stars(USER_LAB_PREFIX + lab.id), 14.dp)
                    }
                }
            }
        }
    }
}
