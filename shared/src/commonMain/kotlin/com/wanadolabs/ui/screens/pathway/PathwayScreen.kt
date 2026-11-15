package com.wanadolabs.ui.screens.pathway

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.ui.theme.raisedShadow
import com.wanadolabs.ui.world.WorldArt
import com.wanadolabs.utils.fixed
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/** How far a stop may sit from the centre line, as a fraction of the trail's width. */
private const val TRAIL_SWING = 0.17f
private val STOP_SIZE = 62.dp
private val STOP_PITCH = 96.dp
private val LABEL_GAP = 14.dp

/**
 * Where stop [index] sits across the trail, as a 0..1 fraction. The trail is generated from this one
 * function and the connecting ribbon is stroked through the very same points, so a stop can never drift
 * off its path — the previous map pinned stops to hand-written coordinates over a painted background,
 * which is what made them look scattered on top of the art rather than placed along a route.
 */
private fun stopFraction(index: Int): Float = 0.5f + TRAIL_SWING * sin(index * 0.9f + 0.4f)

@Composable
fun PathwayScreen(
    fieldId: String,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    initialScroll: Int = 0,
    onScrollChanged: (Int) -> Unit = {}
) {
    val content = AppModule.content
    val progress = AppModule.progress
    val field = content.catalog?.field(fieldId)
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf<String?>(null) }
    var fraction by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf("") }
    val labs = field?.labs.orEmpty().sortedBy { it.order }
    val nextId = labs.firstOrNull { !progress.completed(it.id) }?.id

    fun open(lab: LabInfo) {
        if (content.isReady(lab.pack)) { onOpenLab(lab.id); return }
        if (downloading != null) return
        downloading = lab.pack; fraction = 0f; error = ""
        scope.launch {
            try { content.ensure(lab.pack) { fraction = it }; downloading = null; onOpenLab(lab.id) }
            catch (e: Exception) { error = e.message ?: "The download failed."; downloading = null }
        }
    }

    val scroll = rememberScrollState(initialScroll)
    LaunchedEffect(scroll.value) { onScrollChanged(scroll.value) }

    Box(Modifier.fillMaxSize().background(Ink.canvas)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 18.dp)) {
                TrailHeader(field?.title.orEmpty(), labs.count { progress.completed(it.id) }, labs.size, onBack)
                // Stops are numbered across the whole workshop, but grouped under the district they belong
                // to, so a long trail still reads as chapters rather than one undifferentiated ribbon.
                var walked = 0
                field?.projects?.forEachIndexed { districtIndex, project ->
                    val ordered = project.labs.sortedBy { it.order }
                    DistrictBanner(project, districtIndex + 1, ordered.count { progress.completed(it.id) })
                    ordered.forEachIndexed { withinDistrict, lab ->
                        TrailStop(
                            lab = lab,
                            index = walked,
                            stars = progress.stars(lab.id),
                            done = progress.completed(lab.id),
                            isNext = lab.id == nextId,
                            // The ribbon stops at a district boundary rather than running under its banner.
                            continuesBelow = withinDistrict < ordered.lastIndex,
                            onOpen = { open(lab) }
                        )
                        walked++
                    }
                }
                TrailEnd(labs.isNotEmpty() && labs.all { progress.completed(it.id) })
            }
        }
        val pack = downloading
        if (pack != null || error.isNotEmpty()) DownloadSheet(pack, error, fraction) { error = "" }
    }
}

@Composable
private fun TrailHeader(title: String, done: Int, total: Int, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircleButton("Back", Glyph.Back, onBack, fill = Ink.surfaceMuted, color = Ink.ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, Type.title, Ink.ink, maxLines = 1)
            // One progress statement, not three.
            Txt("$done of $total missions complete", Type.caption, Ink.muted, maxLines = 1)
        }
        Box(Modifier.size(46.dp).clip(CircleShape).background(Ink.surfaceMuted), contentAlignment = Alignment.Center) {
            Txt("$done", Type.bodyStrong, Ink.brandDark)
        }
    }
}

/** A district marks a chapter of the trail and is where the illustrated landmark art earns its place. */
@Composable
private fun DistrictBanner(project: ProjectInfo, number: Int, done: Int) {
    val art = when (number) {
        1 -> "landmarks/battery_station.png"
        2 -> "landmarks/resistor_grove.png"
        3 -> "landmarks/repair_bay.png"
        else -> "landmarks/rgb_observatory.png"
    }
    var landmark by remember(art) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(art) { landmark = WorldArt.load(art) }
    val shape = RoundedCornerShape(Dim.radiusLg)
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp).raisedShadow(shape).clip(shape)
            .background(Brush.horizontalGradient(listOf(Ink.surface, Ink.canvasWarm)))
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt("DISTRICT ${number.toString().padStart(2, '0')}", Type.label, Ink.brandDark, maxLines = 1)
            Txt(project.title, Type.title, Ink.ink, maxLines = 2)
            Txt("$done of ${project.labs.size} built", Type.caption, Ink.muted, maxLines = 1)
        }
        landmark?.let { Image(it, null, Modifier.size(84.dp), contentScale = ContentScale.Fit) }
    }
}

/**
 * One stop and the ribbon leaving it. The outgoing segment is drawn by *this* row rather than the next
 * one so it is painted before the following stop's marker, which keeps the ribbon underneath every
 * marker instead of across it. Titles sit beside the marker, not beneath it, so a long name can never
 * collide with the stop below.
 */
@Composable
private fun TrailStop(
    lab: LabInfo,
    index: Int,
    stars: Int,
    done: Boolean,
    isNext: Boolean,
    continuesBelow: Boolean,
    onOpen: () -> Unit
) {
    val here = stopFraction(index)
    val below = stopFraction(index + 1)
    val pulse by rememberInfiniteTransition(label = "stop").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "stop-pulse"
    )
    val labelOnRight = here < 0.5f

    Box(
        Modifier.fillMaxWidth().height(STOP_PITCH).drawBehind {
            if (continuesBelow) drawTrailSegment(here, below, done)
        }
    ) {
        Box(Modifier.align(Alignment.CenterStart).placeAcross(here, STOP_SIZE), contentAlignment = Alignment.Center) {
            if (isNext) Box(
                Modifier.size(STOP_SIZE + 16.dp * pulse).clip(CircleShape)
                    .background(Ink.star.copy(alpha = 0.26f * (1f - pulse * 0.55f)))
            )
            Box(
                Modifier.size(STOP_SIZE).raisedShadow(CircleShape).clip(CircleShape)
                    .background(
                        when {
                            isNext -> Brush.verticalGradient(listOf(Ink.star, Color(0xFFE2A32B)))
                            done -> Brush.verticalGradient(listOf(Ink.brand, Ink.brandDark))
                            else -> Brush.verticalGradient(listOf(Ink.surface, Ink.canvasWarm))
                        }
                    )
                    // Every stop is playable in any order, so an unvisited one gets a confident ring
                    // rather than the washed-out fill that made it look locked.
                    .then(if (done || isNext) Modifier else Modifier.border(2.dp, Ink.surfaceLine, CircleShape))
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center
            ) {
                if (done) Tick(Ink.paper)
                else Txt(lab.order.toString().padStart(2, '0'), Type.title, if (isNext) Ink.ink else Ink.ink2, maxLines = 1)
            }
        }
        Column(
            Modifier.align(Alignment.CenterStart).labelBeside(here, STOP_SIZE, LABEL_GAP, labelOnRight),
            horizontalAlignment = if (labelOnRight) Alignment.Start else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isNext) Txt("NEXT UP", Type.label, Ink.brandDark, maxLines = 1)
            Txt(
                lab.title, Type.bodyStrong, if (done || isNext) Ink.ink else Ink.muted, maxLines = 2,
                align = if (labelOnRight) TextAlign.Start else TextAlign.End
            )
            if (stars > 0) StarRow(stars, 13.dp)
        }
    }
}

/** The ribbon: a soft casing with a lighter core, like a routed trace on the bench. */
private fun DrawScope.drawTrailSegment(fromFraction: Float, toFraction: Float, done: Boolean) {
    val x0 = size.width * fromFraction
    val x1 = size.width * toFraction
    val y0 = size.height / 2f
    val y1 = y0 + size.height
    val path = Path().apply {
        moveTo(x0, y0)
        cubicTo(x0, y0 + (y1 - y0) * 0.5f, x1, y1 - (y1 - y0) * 0.5f, x1, y1)
    }
    drawPath(path, Ink.surfaceLine.copy(alpha = 0.9f), style = Stroke(13.dp.toPx(), cap = StrokeCap.Round))
    drawPath(
        path,
        if (done) Ink.brand.copy(alpha = 0.9f) else Ink.surface,
        style = Stroke(5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = if (done) null else PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 11.dp.toPx())))
    )
}

/** Places a marker so its *centre* lands on the given fraction of the row's width. */
private fun Modifier.placeAcross(fraction: Float, stop: Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val x = constraints.maxWidth * fraction - stop.toPx() / 2f
        layout(constraints.maxWidth, placeable.height) { placeable.place(x.toInt(), 0) }
    }
)

/** Gives the title whatever room is left on the roomier side of the marker, and no more. */
private fun Modifier.labelBeside(fraction: Float, stop: Dp, gap: Dp, onRight: Boolean): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val full = constraints.maxWidth
        val centre = full * fraction
        val edge = stop.toPx() / 2f + gap.toPx()
        val available = (if (onRight) full - (centre + edge) else centre - edge).toInt().coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = available, minHeight = 0))
        layout(full, placeable.height) {
            placeable.place(if (onRight) (centre + edge).toInt() else 0, 0)
        }
    }
)

@Composable
private fun Tick(color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val s = size.minDimension
        drawPath(
            Path().apply {
                moveTo(s * 0.22f, s * 0.52f); lineTo(s * 0.43f, s * 0.72f); lineTo(s * 0.8f, s * 0.29f)
            },
            color, style = Stroke(s * 0.14f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun TrailEnd(allDone: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Mascot(if (allDone) "cheer" else "point", 64.dp)
        Txt(
            if (allDone) "Every mission built. More districts are on the way." else "More missions are being built.",
            Type.caption, Ink.muted, align = TextAlign.Center
        )
    }
}

@Composable
private fun DownloadSheet(pack: String?, error: String, fraction: Float, close: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.72f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp).padding(18.dp).floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Mascot(if (error.isEmpty()) "focus" else "burned", 84.dp)
            if (error.isEmpty()) {
                val mb = (AppModule.content.pack(pack ?: "")?.bytes ?: 0L) / 1_048_576.0
                Txt("Preparing your next chapter", Type.title, align = TextAlign.Center)
                Txt("Downloading ${fixed(mb, 1)} MB once. It will then be available offline.", Type.body, Ink.ink2, align = TextAlign.Center)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp)).background(Ink.paper2)) {
                    Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(10.dp).background(Ink.brand))
                }
            } else {
                Txt("Couldn't open this chapter", Type.title, align = TextAlign.Center)
                Txt(error, Type.body, Ink.ink2, align = TextAlign.Center)
                QuietButton("Close", close, Modifier.fillMaxWidth())
            }
        }
    }
}
