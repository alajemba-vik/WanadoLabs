package com.wanadolabs.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

/** Accent identity survives even when a future workshop has no illustrated cover yet. */
private fun accentOf(fieldId: String): Color = when (fieldId) {
    "electronics" -> Ink.electric
    "plumbing" -> Ink.mint
    "cooking" -> Color(0xFFFFB463)
    else -> Ink.glow
}

/**
 * The fill accents are pale by design — they are backgrounds for dark text. Used *as* text on the
 * workshop's own light surfaces they measured about 2:1 against WCAG's 4.5:1 minimum, which is what
 * made labels like "OPEN WORKSHOP" look washed out. These are the same hues carried to a weight that
 * can actually be read on paper.
 */
private fun accentInkOf(fieldId: String): Color = when (fieldId) {
    "electronics" -> Ink.brandDark
    "plumbing" -> Color(0xFF0F6B52)
    "cooking" -> Color(0xFF8A4B10)
    else -> Ink.ink2
}

@Composable
fun HomeScreen(onOpenField: (String) -> Unit, onOpenLab: (String) -> Unit, onOpenSettings: () -> Unit) {
    val fields = AppModule.content.catalog?.fields.orEmpty()
    val progress = AppModule.progress
    val allLabs = fields.flatMap { it.labs }.map { it.id }
    val completed = allLabs.count { progress.completed(it) }
    val resume = fields.filter { it.active }.firstNotNullOfOrNull { field ->
        field.labs.sortedBy { it.order }.firstOrNull { !progress.completed(it.id) }?.let { field to it }
    }

    var menuOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.canvas)) {
        WorkshopBackdrop()
        val wide = maxWidth >= 760.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 32.dp else 18.dp, vertical = if (wide) 26.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // `widthIn` alone only caps a child; it does not give it a width. On desktop that let the
            // header measure to the width of its tiniest child and the headline became a vertical word.
            Column(Modifier.widthIn(max = 1080.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // The work order is the reason the app was opened, so it gets the top of the screen.
                // It previously sat below a decorative headline and a second status block that together
                // pushed the only real action most of the way down the first screen.
                HomeTopBar(progress.streak(), progress.xp(allLabs)) { menuOpen = true }
                resume?.let { (field, lab) -> MissionCard(field, lab, progress.completed(lab.id), onOpenLab) }
                Txt("WORKSHOPS", Type.label, Ink.brandDark)
                fields.forEach { field -> WorkshopWorld(field, field.labs.count { progress.completed(it.id) }) { onOpenField(field.id) } }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (menuOpen) HomeMenu({ menuOpen = false }, onOpenSettings)
    }
}

/** Identity, status and the overflow menu on one line, so the first card stays above the fold. */
@Composable
private fun HomeTopBar(streak: Int, xp: Int, onOpenMenu: () -> Unit) {
    val level = xp / 100 + 1
    val toNext = 100 - xp % 100
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Mascot("calm", 44.dp)
            // No progress line here: the meter below and each workshop card already carry the counts,
            // and stating the same number three times was most of what made this screen feel padded.
            Txt("WanaDoLabs", Type.title, Ink.ink, Modifier.weight(1f), maxLines = 1)
            CircleButton("More", Glyph.More, onOpenMenu, fill = Ink.surfaceMuted, color = Ink.ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeStat("LV $level", Ink.brandLight, Ink.brandDark)
            HomeStat("$xp XP", Color(0xFFFFF0B8), Ink.ink)
            if (streak > 0) HomeStat("$streak day streak", Color(0xFFFFDFEA), Ink.ink)
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ProgressMeter(xp % 100, 100, Ink.brand)
            Txt("$toNext XP to level ${level + 1}", Type.caption, Ink.muted, maxLines = 1)
        }
    }
}

@Composable
private fun HomeMenu(close: () -> Unit, onOpenSettings: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Transparent).clickable { close() }, contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier.padding(top = 58.dp, end = 20.dp).width(230.dp).raisedShadow(RoundedCornerShape(Dim.radiusMd)).clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.surface).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Txt("WORKSHOP", Type.label, Ink.muted, Modifier.padding(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).clickable { close(); onOpenSettings() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Txt("Settings", Type.bodyStrong, Ink.ink)
                    Txt("Guidance, names, and touch feedback", Type.caption, Ink.muted)
                }
            }
        }
    }
}

@Composable
private fun HomeStat(text: String, fill: Color, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(fill).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Txt(text.uppercase(), Type.label, color, maxLines = 1)
    }
}

/** The first tap is intentionally a confident "continue", never a menu decision. */
@Composable
private fun MissionCard(field: FieldInfo, lab: LabInfo, started: Boolean, onOpenLab: (String) -> Unit) {
    val accent = accentOf(field.id)
    val accentInk = accentInkOf(field.id)
    val shape = RoundedCornerShape(Dim.radiusLg)
    Box(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFF0EAFF), Ink.surface, Color(0xFFF8EEDD)))).padding(20.dp)
    ) {
        MissionCircuit(accent)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(if (started) "ACTIVE WORK ORDER" else "NEW WORK ORDER", Type.label, accentInk)
                    Txt(lab.title, Type.displayLg, Ink.ink, maxLines = 2)
                    Txt("${field.title}  ·  mission ${lab.order}", Type.caption, Ink.muted, maxLines = 1)
                }
                Mascot("wave", 74.dp)
            }
            PushButton(if (started) "Continue mission" else "Start mission", { onOpenLab(lab.id) }, Modifier.fillMaxWidth(), fill = accent, edge = accent.copy(alpha = 0.64f), textColor = Ink.ink)
        }
    }
}

@Composable
private fun WorkshopWorld(field: FieldInfo, done: Int, onClick: () -> Unit) {
    val accent = accentOf(field.id)
    val accentInk = accentInkOf(field.id)
    val shape = RoundedCornerShape(Dim.radiusLg)
    var cover by remember(field.cover) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(field.cover) { cover = AppModule.content.image("core", field.cover) }
    Box(
        Modifier.fillMaxWidth().height(if (field.active) 184.dp else 132.dp).raisedShadow(shape).clip(shape)
            .background(if (field.active) Ink.surface else Ink.surfaceMuted).then(if (field.active) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (field.active) 0.50f else 0.18f) }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Ink.surface.copy(alpha = 0.96f), Ink.surface.copy(alpha = 0.34f), Ink.surface.copy(alpha = 0.80f)))))
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Txt(if (field.active) "OPEN WORKSHOP" else "COMING SOON", Type.label, if (field.active) accentInk else Ink.muted)
                    Txt(field.title, Type.displayLg, if (field.active) Ink.ink else Ink.muted)
                    Txt(field.blurb, Type.caption, Ink.ink2, maxLines = 2)
                }
                if (field.active) Box(Modifier.size(40.dp).clip(RoundedCornerShape(Dim.radiusMd)).background(accent), contentAlignment = Alignment.Center) { Txt("→", Type.title, Ink.ink) }
            }
            if (field.active) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Txt("$done of ${field.labs.size} missions complete", Type.caption, Ink.ink2, Modifier.weight(1f))
                    Txt("ENTER", Type.label, accentInk)
                }
                ProgressMeter(done, field.labs.size, accent)
            }
        }
    }
}

@Composable
private fun ProgressMeter(done: Int, total: Int, fill: Color = Ink.electric) {
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(20.dp)).background(Ink.surfaceLine)) {
        Box(Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(7.dp).background(fill))
    }
}

/** Subtle construction lines make empty regions feel like an explorable space, without visual noise. */
@Composable
private fun WorkshopBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val grid = 42.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(Ink.surfaceLine.copy(alpha = 0.50f), Offset(x, 0f), Offset(x, size.height), 1f); x += grid }
        var y = 0f
        while (y < size.height) { drawLine(Ink.surfaceLine.copy(alpha = 0.50f), Offset(0f, y), Offset(size.width, y), 1f); y += grid }
        drawCircle(Ink.brand.copy(alpha = 0.13f), size.width * 0.34f, Offset(size.width * 0.92f, size.height * 0.05f), style = Stroke(1.dp.toPx()))
        drawCircle(Ink.electric.copy(alpha = 0.10f), size.width * 0.23f, Offset(size.width * 0.04f, size.height * 0.80f), style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun MissionCircuit(color: Color) {
    val motion = rememberInfiniteTransition(label = "mission-circuit")
    val signal by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "mission-signal"
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val line = color.copy(alpha = 0.22f)
        drawLine(line, Offset(w * .62f, h * .18f), Offset(w * .92f, h * .18f), 2.dp.toPx())
        drawLine(line, Offset(w * .82f, h * .18f), Offset(w * .82f, h * .55f), 2.dp.toPx())
        drawLine(line, Offset(w * .72f, h * .76f), Offset(w * .94f, h * .76f), 2.dp.toPx())
        drawCircle(color.copy(alpha = 0.40f), 5.dp.toPx(), Offset(w * .82f, h * .18f))
        drawCircle(color.copy(alpha = 0.36f), 5.dp.toPx(), Offset(w * .72f, h * .76f))
        // A single travelling signal gives the featured mission a living, game-like cue without
        // making the surrounding cards compete for attention.
        val x = w * (.62f + .30f * signal)
        drawCircle(color.copy(alpha = 0.22f), 11.dp.toPx(), Offset(x, h * .18f))
        drawCircle(Ink.star.copy(alpha = 0.92f), 3.dp.toPx(), Offset(x, h * .18f))
    }
}
