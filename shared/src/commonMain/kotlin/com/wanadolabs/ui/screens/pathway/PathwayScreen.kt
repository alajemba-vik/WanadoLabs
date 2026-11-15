package com.wanadolabs.ui.screens.pathway

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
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
import kotlinx.coroutines.launch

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
    var selectedId by remember(fieldId, nextId) { mutableStateOf(nextId ?: labs.firstOrNull()?.id.orEmpty()) }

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
    // This callback is deliberately independent of the lab route. When this composable is rebuilt
    // after a lab, it receives the last pixel position instead of starting from the top.
    LaunchedEffect(scroll.value) { onScrollChanged(scroll.value) }

    Box(Modifier.fillMaxSize().background(Ink.canvas)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(Modifier.widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                PathHeader(field?.title.orEmpty(), labs.count { progress.completed(it.id) }, labs.size, onBack)
                WorldMapBoard(labs, selectedId, nextId, { progress.stars(it) }) { selectedId = it }
                labs.firstOrNull { it.id == selectedId }?.let { selected ->
                    MissionDock(selected, progress.stars(selected.id), selected.id == nextId) { open(selected) }
                }
            }
        }
        val pack = downloading
        if (pack != null || error.isNotEmpty()) DownloadSheet(pack, error, fraction, { error = "" })
    }
}

@Composable
private fun PathHeader(title: String, done: Int, total: Int, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircleButton("Back", Glyph.Back, onBack, fill = Ink.surfaceMuted, color = Ink.ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt("WORKSHOP MAP", Type.label, Ink.brandDark)
            Txt(title, Type.displayLg, Ink.ink)
            Txt("$done of $total missions complete · explore in any order", Type.caption, Ink.muted)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Ink.surfaceMuted), contentAlignment = Alignment.Center) {
            Txt("$done", Type.title, Ink.brandDark)
        }
    }
    val shape = RoundedCornerShape(Dim.radiusLg)
    Box(
        Modifier.fillMaxWidth().height(124.dp).padding(top = 4.dp).raisedShadow(shape).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFF0EAFF), Color(0xFFFFF8ED))))
    ) {
        MapHeaderTerrain()
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Ink.surface.copy(alpha = 0.91f), Ink.surface.copy(alpha = 0.40f), Color.Transparent))))
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Txt("THE CIRCUIT TRAIL", Type.label, Ink.brandDark)
            Txt("Pick any mission. The glowing stop is a good next challenge.", Type.bodyStrong, Ink.ink, maxLines = 2)
            Spacer(Modifier.weight(1f))
            ChapterMeter(done, total, Ink.brand)
            Txt("$done / $total BUILDS COMPLETED", Type.label, Ink.muted)
        }
        Mascot("point", 76.dp, Modifier.align(Alignment.BottomEnd).padding(end = 4.dp))
    }
}

/** The generated world is navigation, not wallpaper. Every numbered stop is playable in any order. */
@Composable
private fun WorldMapBoard(labs: List<LabInfo>, selectedId: String, nextId: String?, stars: (String) -> Int, select: (String) -> Unit) {
    var world by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) { world = WorldArt.load("world_map.png") }
    val shape = RoundedCornerShape(Dim.radiusLg)
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(768f / 1376f).raisedShadow(shape).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFF4E9DB), Color(0xFFE4D8FF))))
    ) {
        world?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        if (world == null) MapHeaderTerrain()
        // Gentle scrim only beneath stops; it preserves the artwork while making all mission numbers legible.
        Box(Modifier.fillMaxSize().background(Color(0x140A1020)))
        labs.forEachIndexed { index, lab ->
            val point = MAP_STOPS.getOrElse(index) { MAP_STOPS.last() }
            MapStop(
                lab = lab,
                selected = lab.id == selectedId,
                suggested = lab.id == nextId,
                stars = stars(lab.id),
                onClick = { select(lab.id) },
                modifier = Modifier.align(Alignment.TopStart).offset(
                    x = maxWidth * point.first - 22.dp,
                    y = maxHeight * point.second - 22.dp
                )
            )
        }
        MapDistrictTag("POWER GARDEN", .78f, .86f, maxWidth, maxHeight)
        MapDistrictTag("SIGNAL STATION", .20f, .59f, maxWidth, maxHeight)
        MapDistrictTag("REPAIR YARD", .75f, .41f, maxWidth, maxHeight)
        MapDistrictTag("COLOUR OBSERVATORY", .20f, .13f, maxWidth, maxHeight)
    }
}

private val MAP_STOPS = listOf(
    .48f to .91f, .28f to .84f, .60f to .79f, .36f to .72f, .68f to .68f,
    .48f to .62f, .24f to .57f, .65f to .54f, .36f to .49f, .73f to .45f,
    .51f to .41f, .24f to .37f, .67f to .33f, .40f to .29f, .72f to .25f,
    .52f to .21f, .28f to .18f, .61f to .15f, .43f to .11f, .64f to .08f
)

@Composable
private fun BoxScope.MapDistrictTag(text: String, x: Float, y: Float, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.align(Alignment.TopStart).offset(x = width * x - 58.dp, y = height * y)
            .clip(RoundedCornerShape(50)).background(Ink.ink.copy(alpha = 0.68f)).padding(horizontal = 8.dp, vertical = 5.dp)
    ) { Txt(text, Type.label, Ink.paper, maxLines = 1) }
}

@Composable
private fun MapStop(lab: LabInfo, selected: Boolean, suggested: Boolean, stars: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fill = when { suggested -> Ink.star; selected -> Ink.brand; stars > 0 -> Ink.brandLight; else -> Ink.paper }
    val edge = when { suggested -> Color(0xFFB77512); selected -> Ink.brandDark; else -> Ink.ink.copy(alpha = .46f) }
    Box(
        modifier.size(44.dp).raisedShadow(CircleShape).clip(CircleShape).background(edge).padding(3.dp)
            .clip(CircleShape).background(fill).clickable(onClick = onClick), contentAlignment = Alignment.Center
    ) {
        Txt(lab.order.toString(), Type.label.copy(fontSize = Type.caption.fontSize), if (suggested || selected) Ink.paper else Ink.ink)
        if (stars > 0) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(Ink.star), contentAlignment = Alignment.Center) {
            Txt("★", Type.label.copy(fontSize = 8.sp), Ink.ink)
        }
    }
}

@Composable
private fun MissionDock(lab: LabInfo, stars: Int, suggested: Boolean, open: () -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusLg)
    Column(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Txt(if (suggested) "PUFF-PUFF'S SUGGESTION" else "MISSION STOP ${lab.order}", Type.label, if (suggested) Ink.brandDark else Ink.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(lab.title, Type.title, Ink.ink)
                Txt(lab.activity.uppercase() + " LAB", Type.caption, Ink.muted)
            }
            StarRow(stars, 18.dp)
        }
        PushButton(if (stars > 0) "Play again" else "Start mission", open, Modifier.fillMaxWidth())
    }
}

/** A vertical path deliberately uses the screen's spare depth rather than forcing side-scrollable dots. */
@Composable
private fun ProjectChapter(project: ProjectInfo, chapter: Int, nextId: String?, stars: (String) -> Int, unlocked: (LabInfo) -> Boolean, onOpen: (LabInfo) -> Unit) {
    val done = project.labs.count { stars(it.id) > 0 }
    val isCurrent = project.labs.any { it.id == nextId }
    val shape = RoundedCornerShape(Dim.radiusLg)
    val landmarkPath = when (chapter) {
        1 -> "landmarks/battery_station.png"
        2 -> "landmarks/resistor_grove.png"
        3 -> "landmarks/repair_bay.png"
        else -> "landmarks/rgb_observatory.png"
    }
    var landmark by remember(landmarkPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(landmarkPath) { landmark = WorldArt.load(landmarkPath) }
    Box(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape)
            .background(Brush.verticalGradient(if (isCurrent) listOf(Color(0xFFF0EAFF), Ink.surface) else listOf(Ink.surface, Ink.canvasWarm)))
    ) {
        DistrictTerrain(chapter, if (isCurrent) Ink.brand else Ink.electric)
        landmark?.let { Image(it, null, Modifier.align(Alignment.TopEnd).size(106.dp).padding(top = 4.dp, end = 4.dp), contentScale = ContentScale.Fit, alpha = 0.90f) }
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Ink.brand), contentAlignment = Alignment.Center) { Txt(chapter.toString(), Type.label, Ink.paper) }
                Column(Modifier.weight(1f)) {
                    Txt(if (isCurrent) "YOU ARE HERE" else "WORKSHOP DISTRICT ${chapter.toString().padStart(2, '0')}", Type.label, if (isCurrent) Ink.brandDark else Ink.muted)
                    Txt(project.title, Type.title, Ink.ink)
                    Txt(project.blurb, Type.caption, Ink.ink2, maxLines = 2)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Txt("$done/${project.labs.size}", Type.title, Ink.brandDark)
                    Txt("COMPLETE", Type.label, Ink.muted)
                }
            }
            ChapterMeter(done, project.labs.size, if (isCurrent) Ink.brand else Ink.electric)
            project.labs.sortedBy { it.order }.forEachIndexed { index, lab ->
                MissionNode(lab, stars(lab.id), lab.id == nextId, unlocked(lab), index != project.labs.lastIndex) { onOpen(lab) }
            }
        }
    }
}

/** A lightweight illustrated map layer: responsive vector scenery rather than a copied or fixed-size game map. */
@Composable
private fun MapHeaderTerrain() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        drawCircle(Ink.glow.copy(alpha = 0.18f), w * 0.46f, Offset(w * 0.95f, h * 0.06f))
        drawCircle(Ink.star.copy(alpha = 0.12f), w * 0.24f, Offset(w * 0.13f, h * 1.04f))
        val path = Path().apply {
            moveTo(-w * .08f, h * .84f)
            cubicTo(w * .20f, h * .38f, w * .48f, h * 1.12f, w * .76f, h * .48f)
            cubicTo(w * .84f, h * .32f, w * .92f, h * .48f, w * 1.08f, h * .22f)
        }
        drawPath(path, Ink.brand.copy(alpha = 0.28f), style = Stroke(9.dp.toPx()))
        drawPath(path, Ink.paper.copy(alpha = 0.72f), style = Stroke(3.dp.toPx()))
        listOf(Offset(w * .15f, h * .60f), Offset(w * .45f, h * .72f), Offset(w * .73f, h * .48f)).forEachIndexed { i, at ->
            drawCircle(if (i == 2) Ink.star else Ink.brandLight, 10.dp.toPx(), at)
            drawCircle(Ink.brandDark.copy(alpha = 0.55f), 4.dp.toPx(), at)
        }
    }
}

@Composable
private fun DistrictTerrain(chapter: Int, accent: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        // Soft islands, traces and component-like landmarks make each chapter read as a place while
        // preserving contrast and space for real mission names.
        drawCircle(accent.copy(alpha = 0.09f), w * .30f, Offset(w * .96f, h * .10f))
        drawCircle(Ink.mint.copy(alpha = 0.13f), w * .22f, Offset(w * .03f, h * .82f))
        val route = Path().apply {
            moveTo(w * .10f, h * .28f)
            cubicTo(w * .86f, h * .36f, w * .15f, h * .68f, w * .88f, h * .86f)
        }
        drawPath(route, accent.copy(alpha = 0.16f), style = Stroke(14.dp.toPx()))
        drawPath(route, Ink.paper.copy(alpha = 0.72f), style = Stroke(4.dp.toPx()))
        repeat(4) { i ->
            val x = if (i % 2 == 0) w * .13f else w * .87f
            val y = h * (.27f + i * .17f)
            drawCircle(accent.copy(alpha = 0.16f), 18.dp.toPx(), Offset(x, y))
            drawCircle(accent.copy(alpha = 0.54f), 5.dp.toPx(), Offset(x, y))
        }
        // A tiny different landmark in each district keeps a long map from becoming a list of clones.
        val landmark = Offset(w * .89f, h * .13f)
        drawCircle(if (chapter % 2 == 0) Ink.star.copy(alpha = 0.38f) else Ink.mint.copy(alpha = 0.42f), 18.dp.toPx(), landmark)
        drawCircle(Ink.paper.copy(alpha = 0.90f), 8.dp.toPx(), landmark)
    }
}

@Composable
private fun ChapterMeter(done: Int, total: Int, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(8.dp)).background(Ink.surfaceLine)) {
        Box(Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(6.dp).background(color))
    }
}

@Composable
private fun MissionNode(lab: LabInfo, stars: Int, isNext: Boolean, unlocked: Boolean, hasNext: Boolean, onOpen: () -> Unit) {
    val node = when {
        isNext -> Ink.electric
        unlocked -> Ink.brand
        else -> Ink.surfaceLine
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd))
            .background(if (isNext) Ink.brandLight.copy(alpha = 0.82f) else Ink.surface.copy(alpha = 0.58f))
            .then(if (unlocked) Modifier.clickable(onClick = onOpen) else Modifier).padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(node), contentAlignment = Alignment.Center) {
                Txt(if (unlocked) lab.order.toString().padStart(2, '0') else "•", Type.label, if (unlocked) Ink.paper else Ink.muted)
            }
            if (hasNext) Box(Modifier.width(2.dp).height(20.dp).background(Ink.surfaceLine))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(lab.title, Type.bodyStrong, if (unlocked) Ink.ink else Ink.muted, maxLines = 1)
            Txt(lab.activity.uppercase() + " MISSION", Type.label, if (unlocked) Ink.muted else Ink.muted, maxLines = 1)
            if (unlocked) StarRow(stars, 14.dp)
        }
        if (unlocked) Box(Modifier.clip(RoundedCornerShape(Dim.radiusSm)).background(if (isNext) Ink.brand else Ink.surfaceMuted).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Txt(if (isNext) "PLAY" else "REPLAY", Type.label, if (isNext) Ink.paper else Ink.ink)
        }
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
                Txt("Couldn’t open this chapter", Type.title, align = TextAlign.Center)
                Txt(error, Type.body, Ink.ink2, align = TextAlign.Center)
                QuietButton("Close", close, Modifier.fillMaxWidth())
            }
        }
    }
}
