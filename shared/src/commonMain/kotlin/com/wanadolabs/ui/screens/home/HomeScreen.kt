package com.wanadolabs.ui.screens.home

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

/** Each workshop gets its own accent so the list does not read as one block of blue. */
private fun accentOf(fieldId: String): Color = when (fieldId) {
    "electronics" -> Ink.brand
    "plumbing" -> Ink.good
    "cooking" -> Ink.pop
    else -> Ink.ink2
}

@Composable
fun HomeScreen(onOpenField: (String) -> Unit, onOpenLab: (String) -> Unit) {
    val fields = AppModule.content.catalog?.fields.orEmpty()
    val progress = AppModule.progress
    val allLabs = fields.flatMap { it.labs }.map { it.id }
    val streak = progress.streak()
    val started = allLabs.any { progress.completed(it) }

    // The one thing the person most likely opened the app to do.
    val resume: Pair<FieldInfo, LabInfo>? = fields.filter { it.active }
        .firstNotNullOfOrNull { f -> f.labs.sortedBy { it.order }.firstOrNull { !progress.completed(it.id) }?.let { f to it } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.paper)) {
        val wide = maxWidth > maxHeight
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 28.dp else 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Header(streak, progress.totalStars(allLabs), progress.xp(allLabs))
                    resume?.let { (field, lab) ->
                        ResumeCard(field, lab, started, progress.completed, onOpenLab)
                    }
                    SectionLabel("Workshops")
                    fields.forEach { f ->
                        WorkshopRow(
                            field = f,
                            done = f.labs.count { progress.completed(it.id) },
                            onClick = { onOpenField(f.id) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(streak: Int, stars: Int, xp: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Mascot("calm", 52.dp)
        Column(Modifier.weight(1f)) {
            Txt("WanaDoLabs", Type.displayLg, maxLines = 1)
            Txt("A pocket workshop for learning real skills.", Type.caption, Ink.muted, maxLines = 2)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatPill(if (streak == 1) "1" else "$streak", "DAY STREAK", Modifier.weight(1f))
        StatPill("$stars", "STARS", Modifier.weight(1f))
        StatPill("$xp", "XP", Modifier.weight(1f))
    }
}

@Composable
private fun StatPill(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.paper2).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Txt(value, Type.title, Ink.ink, maxLines = 1)
        Txt(label, Type.label, Ink.muted, maxLines = 1)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Txt(text.uppercase(), Type.label, Ink.muted, Modifier.padding(top = 2.dp))
}

/** The hero: picks up exactly where the last session stopped, so the first tap is never a decision. */
@Composable
private fun ResumeCard(field: FieldInfo, lab: LabInfo, started: Boolean, completed: (String) -> Boolean, onOpenLab: (String) -> Unit) {
    val accent = accentOf(field.id)
    val total = field.labs.size
    val done = field.labs.count { completed(it.id) }
    val shape = RoundedCornerShape(Dim.radiusLg)
    Column(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape)
            .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.82f))))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(if (started) "Pick up where you left off" else "Start here", Type.label, Ink.paper.copy(alpha = 0.8f))
                Txt(lab.title, Type.displayLg, Ink.paper, maxLines = 2)
                Txt("${field.title} · Lab ${lab.order} of $total", Type.caption, Ink.paper.copy(alpha = 0.85f), maxLines = 1)
            }
            ProgressRing(
                progress = if (total == 0) 0f else done.toFloat() / total,
                size = 64.dp, stroke = 7.dp, color = Ink.paper, track = Ink.paper.copy(alpha = 0.28f)
            ) { Txt("$done/$total", Type.caption, Ink.paper, maxLines = 1) }
        }
        PushButton(
            if (started) "Continue" else "Start lab ${lab.order}", { onOpenLab(lab.id) },
            Modifier.fillMaxWidth(), fill = Ink.paper, edge = Ink.paper.copy(alpha = 0.55f), textColor = accent
        )
    }
}

@Composable
private fun WorkshopRow(field: FieldInfo, done: Int, onClick: () -> Unit) {
    val accent = accentOf(field.id)
    val shape = RoundedCornerShape(Dim.radiusLg)
    val total = field.labs.size
    Row(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.paper2)
            .then(if (field.active) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(Dim.radiusMd))
                .background(if (field.active) accent else Ink.line),
            contentAlignment = Alignment.Center
        ) { FieldGlyph(field.id, if (field.active) Ink.paper else Ink.muted) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt(field.title, Type.title, if (field.active) Ink.ink else Ink.muted, maxLines = 1)
            Txt(
                if (field.active) "$total labs · $done done" else "Coming soon",
                Type.caption, Ink.muted, maxLines = 1
            )
            if (field.active) Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Ink.line)) {
                Box(Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(6.dp).background(accent))
            }
        }
        if (field.active) Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { Chevron(Ink.muted) }
    }
}

/** A ring instead of a bar: it reads as "how far through am I" at a glance, and fills the corner of a card. */
@Composable
private fun ProgressRing(progress: Float, size: Dp, stroke: Dp, color: Color, track: Color, center: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
            if (progress > 0f) drawArc(
                color, -90f, 360f * progress.coerceIn(0f, 1f), false,
                Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round)
            )
        }
        center()
    }
}

/** Small drawn marks so each workshop is recognisable before its name is read. */
@Composable
private fun FieldGlyph(fieldId: String, color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val s = size.minDimension
        when (fieldId) {
            // A bolt.
            "electronics" -> drawPath(
                Path().apply {
                    moveTo(s * 0.58f, s * 0.04f); lineTo(s * 0.2f, s * 0.56f); lineTo(s * 0.46f, s * 0.56f)
                    lineTo(s * 0.4f, s * 0.96f); lineTo(s * 0.8f, s * 0.42f); lineTo(s * 0.53f, s * 0.42f); close()
                }, color
            )
            // A droplet.
            "plumbing" -> drawPath(
                Path().apply {
                    moveTo(s * 0.5f, s * 0.05f)
                    cubicTo(s * 0.86f, s * 0.46f, s * 0.82f, s * 0.72f, s * 0.64f, s * 0.87f)
                    cubicTo(s * 0.5f, s * 0.98f, s * 0.26f, s * 0.93f, s * 0.19f, s * 0.7f)
                    cubicTo(s * 0.13f, s * 0.5f, s * 0.3f, s * 0.32f, s * 0.5f, s * 0.05f)
                    close()
                }, color
            )
            // A flame.
            "cooking" -> drawPath(
                Path().apply {
                    moveTo(s * 0.52f, s * 0.03f)
                    cubicTo(s * 0.78f, s * 0.3f, s * 0.88f, s * 0.55f, s * 0.72f, s * 0.78f)
                    cubicTo(s * 0.6f, s * 0.96f, s * 0.32f, s * 0.96f, s * 0.22f, s * 0.76f)
                    cubicTo(s * 0.12f, s * 0.55f, s * 0.3f, s * 0.44f, s * 0.36f, s * 0.26f)
                    cubicTo(s * 0.46f, s * 0.42f, s * 0.42f, s * 0.2f, s * 0.52f, s * 0.03f)
                    close()
                }, color
            )
            // A stacked course of bricks.
            else -> {
                val h = s * 0.22f
                drawRect(color, Offset(s * 0.08f, s * 0.2f), Size(s * 0.84f, h))
                drawRect(color, Offset(s * 0.08f, s * 0.2f + h * 1.4f), Size(s * 0.5f, h))
                drawRect(color, Offset(s * 0.08f, s * 0.2f + h * 2.8f), Size(s * 0.84f, h))
            }
        }
    }
}

@Composable
private fun Chevron(color: Color) {
    Canvas(Modifier.size(14.dp)) {
        val s = size.minDimension
        drawPath(
            Path().apply { moveTo(s * 0.3f, s * 0.08f); lineTo(s * 0.72f, s * 0.5f); lineTo(s * 0.3f, s * 0.92f) },
            color, style = Stroke(s * 0.16f, cap = StrokeCap.Round)
        )
    }
}
