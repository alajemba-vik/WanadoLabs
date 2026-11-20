package com.wanadolabs.ui.screens.pathway

import androidx.compose.ui.graphics.graphicsLayer

import com.wanadolabs.data.prefSet

import com.wanadolabs.data.prefGet

import androidx.compose.animation.core.spring

import androidx.compose.animation.core.Animatable

import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.ui.geometry.Size

import androidx.compose.animation.core.LinearEasing

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.ui.theme.raisedShadow
import com.wanadolabs.ui.world.WorldArt
import com.wanadolabs.utils.megabytes
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
fun PathwayScreen(
    fieldId: String,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit
) {
    val content = AppModule.content
    val progress = AppModule.progress
    val field = content.catalog?.field(fieldId)
    val labs = field?.labs.orEmpty().sortedBy { it.order }
    val nextId = labs.firstOrNull { !progress.completed(it.id) }?.id
    val districts = field?.projects.orEmpty()
    var selectedDistrictId by rememberSaveable(fieldId, nextId) {
        mutableStateOf(districts.firstOrNull { project -> project.labs.any { it.id == nextId } }?.id ?: districts.firstOrNull()?.id.orEmpty())
    }

    // The lab screen downloads what a mission needs (with progress, cancel and retry), so every way
    // into a mission behaves the same; the sheet only says up front how big that download is.
    fun open(lab: LabInfo) = onOpenLab(lab.id)

    val density = LocalDensity.current
    var sheetHeight by remember { mutableStateOf(0.dp) }
    var expanded by rememberSaveable(fieldId) { mutableStateOf(false) }
    var artRight by remember { mutableStateOf<Dp?>(null) }

    // The map is the screen, not a card on it. On a phone held upright the district sheet sits over
    // its lower edge, so the missions are visible the moment the map opens. On wide screens (landscape,
    // tablet, web) the missions get their own panel on the right and the map keeps the rest.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.canvasWarm)) {
        val wide = maxWidth >= 640.dp
        val screenH = maxHeight
        val statusTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val selected = districts.firstOrNull { it.id == selectedDistrictId }
        @Composable
        fun sheet(modifier: Modifier, docked: Boolean, maxH: Dp) = selected?.let { district ->
            DistrictSheet(
                project = district,
                district = districts.indexOf(district) + 1,
                nextId = nextId,
                stars = { progress.stars(it) },
                open = ::open,
                expanded = docked || expanded,
                docked = docked,
                toggle = { expanded = !expanded },
                maxHeight = maxH,
                onSettled = { h -> if (!expanded && !docked) sheetHeight = with(density) { h.toDp() } },
                modifier = modifier
            )
        }
        if (wide) {
            // The map runs under the panel too (so its blurred backdrop has no seam); its art and pins are
            // centred in the space left of the panel.
            NeighborhoodMap(
                fieldId, districts, selectedDistrictId, nextId, HEADER_HEIGHT + statusTop, null, Modifier.fillMaxSize(),
                endInset = PANEL_W + PANEL_GAP, onArtRight = { artRight = it }
            ) { selectedDistrictId = it }
            TrailHeader(field?.title.orEmpty(), labs.count { progress.completed(it.id) }, labs.size, onBack, Modifier.align(Alignment.TopStart).padding(end = PANEL_W))
            val anchor = artRight
            Box(
                (if (anchor != null) Modifier.align(Alignment.CenterStart).offset(x = anchor + PANEL_GAP - 4.dp) else Modifier.align(Alignment.CenterEnd))
                    .width(PANEL_W).fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                    .padding(start = 4.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) { sheet(Modifier.fillMaxWidth(), docked = true, maxH = screenH) }
        } else {
            NeighborhoodMap(fieldId, districts, selectedDistrictId, nextId, HEADER_HEIGHT + statusTop, maxHeight - sheetHeight, Modifier.fillMaxSize()) {
                selectedDistrictId = it; expanded = false
            }
            TrailHeader(field?.title.orEmpty(), labs.count { progress.completed(it.id) }, labs.size, onBack, Modifier.align(Alignment.TopCenter))
            sheet(
                // The map makes room for the folded sheet only. It reads the sheet's height once, then
                // only when a fold/unfold animation has finished folded, never frame by frame, so the
                // art stays still while the sheet moves.
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { if (sheetHeight == 0.dp) sheetHeight = with(density) { it.height.toDp() } },
                docked = false, maxH = screenH * 0.62f
            )
        }
    }
}

/**
 * The illustrated map. District pins are placed through the same transform as the art, so they always
 * land on the clearings painted for them. Three ways to fit it:
 * - phone held upright: the art spans the full width, like a background;
 * - wide and tall (tablet, web): fitted to the height, sides filled with a blurred copy of the art;
 * - wide and short (phone in landscape): fitting would make it tiny, so it keeps a readable width and scrolls.
 * [bandBottom] is where the clear area ends (the top of the bottom sheet), or null when nothing covers the map.
 */
@Composable
private fun NeighborhoodMap(
    fieldId: String, districts: List<ProjectInfo>, selectedId: String, nextId: String?,
    bandTop: Dp, bandBottom: Dp?, modifier: Modifier, endInset: Dp = 0.dp,
    onArtRight: (Dp?) -> Unit = {}, select: (String) -> Unit
) {
    var world by remember(fieldId) { mutableStateOf<ImageBitmap?>(null) }
    // Each field has its own illustrated map; electronics keeps the original file name.
    LaunchedEffect(fieldId) { world = WorldArt.load(if (fieldId == "electronics") "world_map.png" else "world_map_$fieldId.png") ?: WorldArt.load("world_map.png") }
    // Sky and meadow colours taken from the art's own edges, so any uncovered margin blends in.
    BoxWithConstraints(modifier.clipToBounds().background(Brush.verticalGradient(listOf(Ink.canvasWarm, Color(0xFFA0D6AF))))) {
        val bottom = bandBottom ?: maxHeight
        val areaW = maxWidth - endInset
        val ratio = MAP_W / MAP_H
        val span = ANCHOR_BOTTOM - ANCHOR_TOP
        // Room for the top pin's name label above it, and for the bottom pin's glow ring below it.
        val coverFitW = (maxOf(bottom - 40.dp, bandTop + 194.dp) - bandTop - 34.dp) / span * ratio
        val portrait = bandBottom != null && coverFitW >= areaW * 0.92f
        val pinTop = bandTop + if (portrait) 34.dp else 56.dp
        val pinBottom = maxOf(bottom - if (portrait) 40.dp else 72.dp, pinTop + 160.dp)
        val fitW = (pinBottom - pinTop) / span * ratio
        val scrolling = !portrait && fitW < MIN_MAP_W
        val artW = when {
            portrait -> maxOf(areaW, fitW)
            scrolling -> minOf(areaW - 32.dp, MAX_SCROLL_MAP_W)
            else -> fitW
        }
        val artH = artW / ratio
        // Wide screens: the map and the mission panel form one centred group, panel right beside the
        // art, instead of the art in the middle and the panel stranded at the far edge.
        val grouped = endInset > 0.dp && !scrolling && !portrait && artW + endInset <= maxWidth
        val left = if (grouped) (maxWidth - artW - endInset) / 2 else (areaW - artW) / 2
        LaunchedEffect(grouped, left, artW) { onArtRight(if (grouped) left + artW else null) }
        // Scrolling: show the art from just above the top clearing to just below the bottom one.
        val top = when {
            scrolling -> pinTop - artH * (ANCHOR_TOP - 0.02f)
            // Covering the width can make the trail taller than the space between header and sheet.
            // Then lift the art (up to 40dp) so the first district clears the sheet; the sky up top has room.
            else -> maxOf(pinTop, pinTop + ((pinBottom - pinTop) - artH * span) / 2) - artH * ANCHOR_TOP -
                (if (portrait) minOf(maxOf(artH * span - (pinBottom - pinTop), 0.dp), 40.dp) else 0.dp)
        }
        val contentH = if (scrolling) top + artH * (ANCHOR_BOTTOM + 0.06f) else maxHeight
        if (artW < maxWidth) world?.let {
            Image(it, null, Modifier.matchParentSize().blur(28.dp), contentScale = ContentScale.Crop, alpha = 0.85f)
            Box(Modifier.matchParentSize().background(Ink.canvasWarm.copy(alpha = 0.35f)))
        }
        val scroll = rememberScrollState()
        if (scrolling) {
            // Open with the district the learner is working on in view.
            val index = districts.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
            val pinY = top + artH * DISTRICT_ANCHORS.getOrElse(index) { DISTRICT_ANCHORS.last() }.second
            val density = LocalDensity.current
            LaunchedEffect(fieldId, maxHeight) { with(density) { scroll.scrollTo((pinY - maxHeight / 2).roundToPx().coerceAtLeast(0)) } }
        }
        Box(Modifier.fillMaxWidth().then(if (scrolling) Modifier.fillMaxHeight().verticalScroll(scroll) else Modifier.fillMaxHeight())) {
            Box(Modifier.fillMaxWidth().height(contentH)) {
                world?.let {
                    Image(it, null, Modifier.layout { m, _ ->
                        val p = m.measure(Constraints.fixed(artW.roundToPx(), artH.roundToPx()))
                        layout(0, 0) { p.place(left.roundToPx(), top.roundToPx()) }
                    }, contentScale = ContentScale.FillBounds)
                }
                // The map is alive: current flows up the trail from the start to the district being
                // worked on, so finishing districts visibly powers more of the island.
                val nextIndex = districts.indexOfFirst { d -> d.labs.any { it.id == nextId } }.let { if (it < 0) districts.lastIndex else it }
                if (world != null && !com.wanadolabs.ui.theme.Motion.reduced) TrailCurrent(left, top, artW, artH, nextIndex.coerceIn(0, TRAIL_STOPS.lastIndex), Modifier.matchParentSize())
                districts.forEachIndexed { index, district ->
                    val (x, y) = DISTRICT_ANCHORS.getOrElse(index) { DISTRICT_ANCHORS.last() }
                    DistrictPin(
                        id = "$fieldId/${district.id}",
                        number = index + 1,
                        title = district.title,
                        selected = district.id == selectedId,
                        isNext = district.labs.any { it.id == nextId },
                        done = district.labs.count { AppModule.progress.completed(it.id) },
                        total = district.labs.size,
                        labelBelow = y < 0.3f,
                        onClick = { select(district.id) },
                        modifier = Modifier.align(Alignment.TopStart).offset(x = left + artW * x - 27.dp, y = top + artH * y - 27.dp)
                    )
                }
                // Puff-Puff waits beside the district to do next, on the side away from the trail's bend.
                if (world != null && nextId != null) DISTRICT_ANCHORS.getOrNull(nextIndex)?.let { (x, y) ->
                    val side = if (x <= 0.5f) 30.dp else (-30 - 88).dp
                    Mascot("wave", 88.dp, Modifier.align(Alignment.TopStart).offset(x = left + artW * x + side, y = top + artH * y - 58.dp))
                }
            }
        }
    }
}

/**
 * The trail as the map art draws it (tools/make_world_map.py): a Catmull-Rom curve through the same
 * control points, in the art's 768x1376 pixels, from the bottom edge up to the last district.
 */
private val TRAIL: List<Offset> = run {
    val ctrl = listOf(
        Offset(384f, 1420f), Offset(384f, 1380f), Offset(402f, 1268f), Offset(384f, 1142f), Offset(296f, 1000f), Offset(230f, 839f),
        Offset(300f, 712f), Offset(538f, 578f), Offset(468f, 450f), Offset(420f, 330f), Offset(384f, 220f), Offset(384f, 160f)
    )
    val out = ArrayList<Offset>()
    for (i in 1 until ctrl.size - 2) {
        val p0 = ctrl[i - 1]; val p1 = ctrl[i]; val p2 = ctrl[i + 1]; val p3 = ctrl[i + 2]
        for (k in 0 until 40) {
            val t = k / 40f; val t2 = t * t; val t3 = t2 * t
            fun c(a: Float, b: Float, cc: Float, dd: Float) = 0.5f * (2 * b + (-a + cc) * t + (2 * a - 5 * b + 4 * cc - dd) * t2 + (-a + 3 * b - 3 * cc + dd) * t3)
            out.add(Offset(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y)))
        }
    }
    out.filter { it.y >= 219f && it.y <= MAP_H }
}
/** Distance along [TRAIL] (art pixels) to each district's clearing. */
private val TRAIL_LENGTHS: FloatArray = FloatArray(TRAIL.size).also { l -> for (i in 1 until TRAIL.size) l[i] = l[i - 1] + (TRAIL[i] - TRAIL[i - 1]).getDistance() }
private val TRAIL_STOPS: List<Float> = listOf(Offset(384f, 1142f), Offset(230f, 839f), Offset(538f, 578f), Offset(384f, 220f)).map { stop ->
    TRAIL_LENGTHS[TRAIL.indices.minBy { (TRAIL[it] - stop).getDistance() }]
}

private fun trailAt(distance: Float): Offset {
    val i = TRAIL_LENGTHS.indexOfFirst { it >= distance }.let { if (it <= 0) return TRAIL[maxOf(it, 0)] else it }
    val a = TRAIL_LENGTHS[i - 1]; val b = TRAIL_LENGTHS[i]
    val f = if (b > a) (distance - a) / (b - a) else 0f
    return TRAIL[i - 1] + (TRAIL[i] - TRAIL[i - 1]) * f
}

/**
 * Sparks of current running up the whole trail on a slow loop. Up to district [upTo] (the one being
 * worked on) they glow warm yellow, powered; beyond it they are faint, so the island visibly lights
 * up further as districts are finished.
 */
@Composable
private fun TrailCurrent(left: Dp, top: Dp, artW: Dp, artH: Dp, upTo: Int, modifier: Modifier) {
    val loop = rememberInfiniteTransition(label = "trail-current")
    val phase by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "trail-phase")
    val total = TRAIL_LENGTHS.last()
    val powered = TRAIL_STOPS[upTo]
    Canvas(modifier) {
        val sx = artW.toPx() / MAP_W; val sy = artH.toPx() / MAP_H
        val ox = left.toPx(); val oy = top.toPx()
        val r = 5.dp.toPx() * (artW.value / 420f).coerceIn(0.75f, 1.4f)
        val sparks = 9
        for (i in 0 until sparks) {
            val f = (phase + i.toFloat() / sparks) % 1f
            val d = f * total
            val pt = trailAt(d)
            val c = Offset(ox + pt.x * sx, oy + pt.y * sy)
            val fade = minOf(1f, f * 10f, (1f - f) * 10f)
            val lit = d <= powered + 2f
            // Warm amber where the trail is powered, a quiet teal beyond; both read on the pale sand.
            val glow = if (lit) Color(0xFFFFA81F) else Color(0xFF3FB8AA)
            val a = fade * if (lit) 1f else 0.6f
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.7f * a), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
            drawCircle(glow.copy(alpha = a), r * 0.75f, c)
            drawCircle(Color.White.copy(alpha = 0.95f * a), r * 0.4f, c)
        }
    }
}

/** Below this width a fitted map is too small to read and tap, so it scrolls instead. */
private val MIN_MAP_W = 320.dp
/** Space between the map art and the mission panel when they sit together. */
private val PANEL_GAP = 28.dp
/** Width of the mission panel on wide screens. */
private val PANEL_W = 380.dp
private val MAX_SCROLL_MAP_W = 520.dp

private const val MAP_W = 768f
private const val MAP_H = 1376f
private const val ANCHOR_TOP = 0.16f
private const val ANCHOR_BOTTOM = 0.83f
private val HEADER_HEIGHT = 84.dp

/** Matches the authored landmarks in the bundled illustration: power below, colour at the observatory. */
private val DISTRICT_ANCHORS = listOf(
    0.50f to 0.83f,
    0.30f to 0.61f,
    0.70f to 0.42f,
    0.50f to 0.16f
)

@Composable
private fun DistrictPin(id: String, number: Int, title: String, selected: Boolean, isNext: Boolean, done: Int, total: Int, labelBelow: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "district-pin").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1450, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "district-pulse"
    )
    Box(modifier.size(54.dp), contentAlignment = Alignment.Center) {
        if (isNext) Box(Modifier.size((62 + 10 * (if (com.wanadolabs.ui.theme.Motion.reduced) 0.5f else pulse)).dp).clip(CircleShape).background(Ink.glow.copy(alpha = 0.24f * (1f - pulse * .45f))))
        Box(
            Modifier.size(54.dp).raisedShadow(CircleShape).clip(CircleShape)
                .background(if (selected) Ink.brand else if (isNext) Ink.glow else Ink.surface)
                .then(if (selected || isNext) Modifier else Modifier.border(2.dp, Ink.surfaceLine, CircleShape))
                .clickable(onClick = onClick).semantics { contentDescription = "District $number, $title, $done of $total built" },
            contentAlignment = Alignment.Center
        ) {
            // A district reads as a place with a number and a ring that fills as its missions are built,
            // and a tick once it's finished, rather than a fraction.
            val complete = total > 0 && done >= total
            val onColour = if (selected || isNext) Ink.paper else Ink.ink
            // Back from a mission, the ring fills from where it was when you last saw the map, and the
            // pin gives a little hop, so progress is something you see happen.
            val target = if (total > 0) done.toFloat() / total else 0f
            val ringAnim = remember(id) { Animatable(prefGet("map.seen.$id")?.toFloatOrNull()?.coerceAtMost(target) ?: target) }
            val hop = remember(id) { Animatable(1f) }
            LaunchedEffect(id, target) {
                if (ringAnim.value < target - 0.001f) {
                    kotlinx.coroutines.delay(450)
                    launch { hop.animateTo(1.18f, tween(160)); hop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f)) }
                    ringAnim.animateTo(target, tween(900, easing = FastOutSlowInEasing))
                } else ringAnim.snapTo(target)
                prefSet("map.seen.$id", target.toString())
            }
            val ring = ringAnim.value
            Canvas(Modifier.size(46.dp).graphicsLayer { scaleX = hop.value; scaleY = hop.value }) {
                val w = 4.dp.toPx()
                val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(onColour.copy(alpha = 0.22f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                if (ring > 0f) drawArc(if (selected || isNext) Ink.paper else Ink.mintDark, -90f, 360f * ring, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Txt(if (complete) "✓" else "$number", Type.title, onColour)
        }
        // Near the top of the map the label hangs below the pin so it never slides under the header.
        if (selected) Box(
            Modifier.align(if (labelBelow) Alignment.BottomCenter else Alignment.TopCenter)
                .offset(y = if (labelBelow) 34.dp else (-34).dp).wrapContentWidth(unbounded = true).clip(RoundedCornerShape(50))
                .background(Ink.ink.copy(alpha = .83f)).padding(horizontal = 9.dp, vertical = 5.dp)
        ) { Txt(title.uppercase(), Type.label, Ink.paper, maxLines = 1) }
    }
}

/**
 * The selected district's missions, docked over the bottom of the map. Collapsed, a single button starts the
 * mission to do next; the handle opens the full list for the district.
 */
@Composable
private fun DistrictSheet(
    project: ProjectInfo,
    district: Int,
    nextId: String?,
    stars: (String) -> Int,
    open: (LabInfo) -> Unit,
    expanded: Boolean,
    docked: Boolean,
    toggle: () -> Unit,
    maxHeight: Dp,
    onSettled: (Int) -> Unit,
    modifier: Modifier
) {
    val shape = if (docked) RoundedCornerShape(Dim.radiusLg) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    val labs = project.labs.sortedBy { it.order }
    val focus = labs.firstOrNull { it.id == nextId } ?: labs.firstOrNull { stars(it.id) == 0 } ?: labs.firstOrNull()
    val doneCount = labs.count { AppModule.progress.completed(it.id) }
    Column(
        modifier.heightIn(max = maxHeight).floatingShadow(shape).clip(shape).background(Ink.surface)
            .clickable(enabled = false) {}.animateContentSize { _, end -> onSettled(end.height) }
            .then(if (docked) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)))
            .padding(start = 18.dp, end = 18.dp, top = if (docked) 18.dp else 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Drag the top of the sheet up to see every mission, down to fold it away (like any bottom
        // sheet); the handle and the "All N" link also toggle it. The title itself is not a button.
        var dragged by remember { mutableStateOf(0f) }
        val dragState = rememberDraggableState { dragged += it }
        Column(
            Modifier.fillMaxWidth().then(
                if (docked) Modifier else Modifier.draggable(dragState, Orientation.Vertical,
                    onDragStarted = { dragged = 0f },
                    onDragStopped = { velocity ->
                        // Up (negative) opens, down closes; a quick flick counts as much as a long drag.
                        if (!expanded && (dragged < -24f || velocity < -400f)) toggle()
                        else if (expanded && (dragged > 24f || velocity > 400f)) toggle()
                    })
            ).padding(vertical = 4.dp)
        ) {
            if (!docked) Box(
                Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).clickable(onClick = toggle)
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            ) { Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(Ink.surfaceLine)) }
            Column(Modifier.fillMaxWidth().padding(top = if (docked) 0.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // "See all" sits on the district line, at the end, the way list headers do in most apps.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt("DISTRICT ${district.toString().padStart(2, '0')}  ·  $doneCount OF ${labs.size} BUILT", Type.label, Ink.brandDark, Modifier.weight(1f), maxLines = 1)
                    if (!docked) Txt(
                        if (expanded) "Show less" else "See all", Type.bodyStrong, Ink.brandDark,
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = toggle).padding(horizontal = 8.dp, vertical = 4.dp)
                            .semantics { contentDescription = if (expanded) "Show fewer missions" else "See all ${labs.size} missions" },
                        maxLines = 1
                    )
                }
                Txt(project.title, Type.title, Ink.ink, maxLines = if (docked) 2 else 1)
                val download = AppModule.content.downloadSize(project.pack)
                if (download > 0) Txt("${megabytes(download)} download · then plays offline", Type.caption, Ink.muted, maxLines = 1)
            }
        }
        if (expanded) {
            Txt(project.blurb, Type.caption, Ink.ink2)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labs.forEach { lab -> MissionRow(lab, lab.id == nextId, stars(lab.id)) { open(lab) } }
            }
        }
        // Collapsed, the button alone names the mission to do next; the full list is one tap away.
        focus?.let {
            val label = if (stars(it.id) > 0) "Play again: ${it.title}" else if (it.id == nextId) "Next up: ${it.title}" else "Start: ${it.title}"
            PushButton(label, { open(it) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MissionRow(lab: LabInfo, isNext: Boolean, stars: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd))
            .background(if (isNext) Ink.brandLight else Ink.canvasWarm).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (isNext) Ink.brand else Ink.surfaceMuted), contentAlignment = Alignment.Center) {
            Txt(lab.order.toString(), Type.label, if (isNext) Ink.paper else Ink.ink)
        }
        Column(Modifier.weight(1f)) {
            if (isNext) Txt("NEXT UP", Type.label, Ink.brandDark, maxLines = 1)
            Txt(lab.title, Type.bodyStrong, Ink.ink, maxLines = 1)
            Txt(lab.activity.uppercase() + " LAB", Type.label, Ink.muted, maxLines = 1)
        }
        StarRow(stars, 15.dp)
    }
}

@Composable
private fun TrailHeader(title: String, done: Int, total: Int, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // A soft fade from the sky keeps the title readable over the art without boxing it in a bar.
    Row(
        modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Ink.canvasWarm.copy(alpha = 0.92f), Ink.canvasWarm.copy(alpha = 0f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircleButton("Back", Glyph.Back, onBack, fill = Ink.paper, color = Ink.ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, Type.title, Ink.ink, maxLines = 1)
            // One progress statement, not three.
            Txt("$done of $total missions complete", Type.caption, Ink.muted, maxLines = 1)
        }
    }
}

