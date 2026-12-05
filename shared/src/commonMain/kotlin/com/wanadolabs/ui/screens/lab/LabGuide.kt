package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.launch
import kotlin.math.max
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.theme.Motion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border

/**
 * The guide card floats over the bench and can be moved anywhere by its grab bar or header, like a
 * floating window. The cross in its corner tucks it away: the card is drawn back into Puff-Puff, who gulps
 * and stays where the card was, a little bigger, as a button. Tap Puff-Puff (or drag Puff-Puff somewhere
 * else first) and the card pops back out of Puff-Puff, wherever Puff-Puff is.
 *
 * Everything hangs off one point, Puff-Puff's centre ([LabViewModel.guidePin]): the open card is placed so its
 * Puff-Puff sits there, and the tucked Puff-Puff sits there too. So the two states always line up.
 */
@Composable
internal fun BoxWithConstraintsScope.LabGuideOverlay(
    model: LabViewModel,
    ui: LabUi,
    maxCardWidth: Dp,
    maxCardHeight: Dp,
    visible: Boolean,
    homeLift: Dp = 0.dp
) {
    var review by remember(model) { mutableStateOf<Int?>(null) }
    // Which step was showing when the card was tucked away, so Puff-Puff can show a dot for anything new.
    var seenStep by remember(model) { mutableStateOf(if (model.guideTucked) ui.step else -1) }
    // 1: the card is out. 0: it is inside Puff-Puff. The spring that brings it out may carry it a touch past 1.
    val open = remember(model) { Animatable(if (model.guideTucked) 0f else 1f) }
    // Puff-Puff's swell: the gulp as the card goes in, and the wind-up before it comes back out.
    val gulp = remember(model) { Animatable(0f) }
    val geo = remember(model) { GuideGeometry() }
    val scope = rememberCoroutineScope()
    if (!visible) return

    val density = LocalDensity.current
    val px = { d: Dp -> with(density) { d.toPx() } }
    val margin = px(Space.md)
    // The card may go anywhere below the top bar, over the organiser or the reading if the learner wants it there.
    val bounds = Rect(margin, margin, (px(maxWidth) - margin).coerceAtLeast(margin), (px(maxHeight) - margin).coerceAtLeast(margin))
    geo.homeLift = px(homeLift)
    val mascotLocal = Offset(px(Space.md + PUFF_IN_CARD / 2), px(Space.xs + HANDLE_STRIP + Dim.touch / 2))
    val bubbleRadius = px(PUFF_DISC) / 2f
    geo.bounds = bounds; geo.mascotLocal = mascotLocal; geo.bubbleRadius = bubbleRadius
    val roomW = with(density) { bounds.width.coerceAtLeast(0f).toDp() }
    val roomH = with(density) { bounds.height.coerceAtLeast(0f).toDp() }
    // A size the learner chose wins over the screen's default, as long as the card still fits on the bench.
    val chosen = model.guideSize
    val width = minOf(chosen?.width ?: maxCardWidth, roomW)
    val fixedHeight = chosen?.height?.let { minOf(it, roomH) }
    val cardMax = fixedHeight ?: minOf(maxCardHeight, roomH)
    // Dragging the corner grip: the card's top-left corner stays put and the bottom-right follows the finger.
    val resizeBy by rememberUpdatedState<(Offset) -> Unit>({ delta ->
        if (model.guidePin == null) model.guidePin = geo.mascot
        val from = model.guideSize ?: with(density) { DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp()) }
        model.sizeGuide(DpSize(
            (from.width + with(density) { delta.x.toDp() }).coerceIn(minOf(GUIDE_MIN_WIDTH, roomW), roomW),
            (from.height + with(density) { delta.y.toDp() }).coerceIn(minOf(GUIDE_MIN_HEIGHT, roomH), roomH)
        ), save = false)
    })
    val resizeStep: (Boolean) -> Unit = { bigger ->
        val from = model.guideSize ?: with(density) { DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp()) }
        val k = if (bigger) 1.15f else 1f / 1.15f
        model.sizeGuide(DpSize((from.width * k).coerceIn(minOf(GUIDE_MIN_WIDTH, roomW), roomW), (from.height * k).coerceIn(minOf(GUIDE_MIN_HEIGHT, roomH), roomH)))
    }

    val tuck: () -> Unit = {
        model.guidePin = geo.mascot
        model.workspace.save()
        model.guideTucked = true
        seenStep = ui.step
        scope.launch {
            if (Motion.reduced) { open.snapTo(0f); return@launch }
            // Puff-Puff swallows as the card arrives, not after it is gone.
            launch { kotlinx.coroutines.delay(230); gulp.animateTo(1f, tween(110)); gulp.animateTo(0f, spring(dampingRatio = .38f, stiffness = 520f)) }
            open.animateTo(0f, tween(340, easing = SUCK_IN))
        }
    }
    val spitOut: () -> Unit = {
        model.guideTucked = false
        scope.launch {
            if (Motion.reduced) { open.snapTo(1f); return@launch }
            gulp.animateTo(1f, tween(120))
            launch { gulp.animateTo(0f, spring(dampingRatio = .45f, stiffness = 420f)) }
            open.animateTo(1f, spring(dampingRatio = .62f, stiffness = 380f))
            // Where the card actually came to rest (it is kept on screen) is where Puff-Puff now lives.
            model.guidePin = geo.mascot
            model.workspace.save()
        }
    }
    // Moves the card (or the tucked Puff-Puff) with the finger, never past the edges of the bench.
    val moveBy by rememberUpdatedState<(Offset) -> Unit>({ delta ->
        val from = model.guidePin ?: geo.mascot
        model.guidePin = if (model.guideTucked) geo.clampBubble(from + delta) else geo.clampPin(from + delta)
    })
    val unread = model.guideTucked && ui.step != seenStep

    Layout(
        content = {
            GuideCard(model, ui, width, cardMax, fixedHeight, review, { review = it }, open, onTuck = tuck,
                onResize = resizeBy, onResizeStep = resizeStep, onResizeEnd = { model.sizeGuide(model.guideSize) },
                dragModifier = Modifier.bringsToFront { model.workspace.front = Panel.Guide }.pointerInput(model) {
                    // Let go, it stays exactly where the finger left it: no snapping to an edge, no settle afterwards.
                    detectDragGestures(onDragEnd = model::panelMoved, onDragCancel = model::panelMoved) { change, delta -> change.consume(); moveBy(delta) }
                }.semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Move the guide to the top") { model.guidePin = geo.clampPin(Offset(geo.mascot.x, Float.NEGATIVE_INFINITY)); true },
                        CustomAccessibilityAction("Move the guide to the bottom") { model.guidePin = geo.clampPin(Offset(geo.mascot.x, Float.POSITIVE_INFINITY)); true }
                    )
                }
            )
            PuffBubble(
                pose = ui.pose, showMascot = model.puffPuffOn, unread = unread,
                discAlpha = { (1f - open.value).coerceIn(0f, 1f) },
                onOpen = spitOut,
                dragModifier = Modifier.bringsToFront { model.workspace.front = Panel.Guide }.pointerInput(model) {
                    // Let go, it stays exactly where the finger left it: no snapping to an edge, no settle afterwards.
                    detectDragGestures(onDragEnd = model::panelMoved, onDragCancel = model::panelMoved) { change, delta -> change.consume(); moveBy(delta) }
                }
            )
        },
        modifier = Modifier.matchParentSize()
    ) { measurables, constraints ->
        // Read here, not only in composition: the layout must run again whenever the room around the card changes
        // (the rack moving, the screen turning), or the card would keep a stale position.
        geo.bounds = bounds; geo.mascotLocal = mascotLocal; geo.bubbleRadius = bubbleRadius; geo.homeLift = px(homeLift)
        val cardW = with(density) { width.roundToPx() }
        val card = measurables[0].measure(Constraints(minWidth = cardW, maxWidth = cardW, maxHeight = with(density) { cardMax.roundToPx() }))
        val puff = measurables[1].measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            geo.cardSize = Size(card.width.toFloat(), card.height.toFloat())
            val topLeft = geo.cardTopLeft(model.guidePin)
            geo.mascot = topLeft + geo.mascotLocal
            val p = open.value
            if (p > .001f) card.placeWithLayer(topLeft.x.roundToInt(), topLeft.y.roundToInt()) {
                // Drawn into Puff-Puff: the card shrinks towards Puff-Puff's spot in its header and fades as it arrives.
                val s = .06f + .94f * p
                scaleX = s; scaleY = s
                alpha = (p * 2.4f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(geo.mascotLocal.x / card.width, geo.mascotLocal.y / card.height)
            }
            if (p < .999f) {
                val t = p.coerceIn(0f, 1f)
                val home = geo.clampBubble(model.guidePin ?: geo.mascot)
                val c = Offset(home.x + (geo.mascot.x - home.x) * t, home.y + (geo.mascot.y - home.y) * t)
                puff.placeWithLayer((c.x - puff.width / 2f).roundToInt(), (c.y - puff.height / 2f).roundToInt()) {
                    // Inside the card Puff-Puff is header-sized; tucked, a little bigger, with a swell as it gulps.
                    val s = (1f - (1f - PUFF_IN_CARD / PUFF_TUCKED) * t) * (1f + .14f * gulp.value)
                    scaleX = s; scaleY = s
                }
            }
        }
    }
}

/** The geometry the guide's layout and its gestures share. Plain fields: it is written during layout. */
private class GuideGeometry {
    var bounds = Rect.Zero
    var cardSize = Size.Zero
    /** Where Puff-Puff sits inside the open card, from its top-left corner. */
    var mascotLocal = Offset.Zero
    /** Puff-Puff's centre this frame, in the overlay. */
    var mascot = Offset.Zero
    var bubbleRadius = 0f
    /** How far above the bottom the card's home sits, clear of the organiser's home. */
    var homeLift = 0f

    fun cardTopLeft(pin: Offset?): Offset {
        val raw = if (pin == null) Offset(bounds.left, bounds.bottom - homeLift - cardSize.height) else pin - mascotLocal
        return Offset(
            raw.x.coerceIn(bounds.left, max(bounds.left, bounds.right - cardSize.width)),
            raw.y.coerceIn(bounds.top, max(bounds.top, bounds.bottom - cardSize.height))
        )
    }
    fun clampPin(pin: Offset) = cardTopLeft(pin) + mascotLocal
    fun clampBubble(c: Offset) = Offset(
        c.x.coerceIn(bounds.left + bubbleRadius, max(bounds.left + bubbleRadius, bounds.right - bubbleRadius)),
        c.y.coerceIn(bounds.top + bubbleRadius, max(bounds.top + bubbleRadius, bounds.bottom - bubbleRadius))
    )
}

/** The open guide card: the step, its answers and feedback, and the actions. [dragModifier] goes on its title bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideCard(
    model: LabViewModel,
    ui: LabUi,
    width: Dp,
    cardMax: Dp,
    fixedHeight: Dp?,
    review: Int?,
    setReview: (Int?) -> Unit,
    open: Animatable<Float, AnimationVector1D>,
    onTuck: () -> Unit,
    onResize: (Offset) -> Unit,
    onResizeStep: (Boolean) -> Unit,
    onResizeEnd: () -> Unit,
    dragModifier: Modifier
) {
    val viewed = review?.takeIf { it < ui.step } ?: ui.step
    val current = viewed == ui.step
    val scroll = rememberScrollState()
    LaunchedEffect(ui.step, viewed) {
        if (current) setReview(null)
        scroll.scrollTo(0)
    }
    // Once a question is answered, bring its explanation into view.
    LaunchedEffect(ui.step, ui.chosen) { if (ui.chosen != null) scroll.animateScrollTo(scroll.maxValue) }
    val tryThis = if (current && ui.completed) model.lab.whatIf.takeIf { it.isNotBlank() && it != model.lab.learned } else null
    val text = if (current && ui.completed) "Nicely done. The bench is still live, so keep experimenting." else if (current) ui.text else model.lab.steps.getOrNull(viewed)?.let { step ->
        step.say.ifBlank { step.rounds.firstOrNull()?.say.orEmpty() }
    }.orEmpty()
    val canHint = current && !ui.completed && model.hintCount > 0
    val info = model.selectedText?.takeIf { it.long.isNotEmpty() }
    val surface = RoundedCornerShape(Dim.radiusCard)
    // iOS Compose rejects a vertical scroller that is measured with an unbounded height. Reserve a
    // finite reading area inside the guide before applying verticalScroll, rather than relying on the
    // outer card's maximum height to trickle down through its Column.
    // The reading area leaves room for the header row and the action row (Previous, Hint, Continue), each one
    // touch target tall, plus the card's padding and dividers, so the actions are never pushed out of the card.
    val readingHeight = (cardMax - Dim.touch * 2 - HANDLE_STRIP - Space.xl - Space.sm - Space.md * 2).coerceAtLeast(Dim.touch)

    Box(Modifier.width(width).then(if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier.heightIn(max = cardMax)).raisedShadow(surface)) {
    // A drag anywhere on the card scrolls its reading area (and never reaches the bench below), so the
    // learner doesn't have to find the one strip that scrolls. Inner handlers, like the grab bar, go first.
    WorkshopCard(
        Modifier.fillMaxWidth().then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier).overBench().scrollable(scroll, Orientation.Vertical, reverseDirection = true)
    ) {
        // New text grows or shrinks the card smoothly, with a soft settle, instead of snapping.
        Column(Modifier.then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier.animateContentSize(if (Motion.reduced) snap() else spring(dampingRatio = .85f, stiffness = 380f)))
            .padding(top = Space.xxs)) {
            // 1. The header: grab bar, Puff-Puff, the step and the close cross. Drag it to move the card.
            Column(dragModifier) {
            Box(Modifier.fillMaxWidth().height(HANDLE_STRIP), contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp, 4.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.handle.copy(alpha = .55f)))
            }
            Row(
                // The cross's touch target runs to the card's edge, so its glyph sits as far right as the text sits left.
                Modifier.fillMaxWidth().heightIn(min = Dim.touch).padding(start = Space.lg, end = Space.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                // While the card goes into Puff-Puff or comes back out, the travelling Puff-Puff stands in for this one.
                if (model.puffPuffOn) Box(Modifier.graphicsLayer { alpha = if (open.value >= .999f) 1f else 0f }) {
                    if (canHint) TappableMascot(ui.pose, PUFF_IN_CARD, model::toggleHint, milestone = ui.step)
                    else Mascot(if (current) ui.pose else "focus", PUFF_IN_CARD)
                }
                Txt(
                    when {
                        !current -> "Review step ${viewed + 1}"
                        ui.completed -> "Lab complete"
                        ui.step >= ui.totalSteps -> "Almost there"
                        // Do not advertise the finish line while someone is concentrating on a
                        // physical task. The next actionable step is all they need right now.
                        else -> "Step ${viewed + 1}"
                    },
                    Type.bodyStrong, Ink.forest, Modifier.weight(1f), maxLines = 1
                )
                // Close tucks the card into Puff-Puff. A bare cross: it is the quietest thing on the card.
                Box(
                    Modifier.size(Dim.touch).clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Tuck the guide into Puff-Puff", onClick = onTuck)
                        .semantics { contentDescription = "Close the guide" },
                    contentAlignment = Alignment.Center
                ) { GlyphIcon(Glyph.Close, 18.dp, Ink.muted) }
            }
            }

            Box(Modifier.fillMaxWidth().padding(horizontal = Space.lg).height(Border.hairline).background(Ink.line.copy(alpha = .65f)))

            // 3. Only the actions this moment allows. Continue is the one primary action and always sits trailing;
            // the quieter ones lead. With a single quiet action and no Continue, that action takes the trailing spot.
            val canGoBack = viewed > 0 && !(current && ui.completed)
            val anotherHint = current && !ui.completed && canHint && model.hintOpen && model.hasAnotherHint
            // Once the hint is open it stays open for this step: there is nothing to gain from hiding what was already read.
            val showHint = current && !ui.completed && canHint && !model.hintOpen
            val quiet = buildList<Pair<String, () -> Unit>> {
                if (canGoBack) add("Previous" to { setReview(viewed - 1) })
                if (!current) {
                    if (viewed + 1 < ui.step) add("Next" to { setReview(viewed + 1) })
                    add("Current step" to { setReview(null) })
                } else if (!ui.completed) {
                    if (showHint) add("Hint" to model::toggleHint)
                    if (anotherHint) add("Another hint" to model::anotherHint)
                }
            }
            val continues = current && !ui.completed && ui.canContinue
            val hasFooter = continues || quiet.isNotEmpty()

            // 2. The body: the instruction and everything that belongs to it, scrolling on its own when it is long.
            // A question stays pinned above its answers, so scrolling the answers never hides what is asked.
            val pinQuestion = current && ui.options.isNotEmpty()
            if (pinQuestion) Txt(text, Type.bubble, modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite })
            Column(
                // A card the learner sized gives all its spare height to the reading area, with the actions kept at the foot.
                (if (fixedHeight != null) Modifier.weight(1f) else Modifier.heightIn(max = if (pinQuestion) (readingHeight - 56.dp).coerceAtLeast(Dim.touch) else readingHeight))
                    .verticalScroll(scroll).padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = if (hasFooter) Space.sm else Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                if (!pinQuestion) Txt(text, Type.bubble, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                val reviewed = if (current) null else model.lab.steps.getOrNull(viewed)?.takeIf { it.kind == "predict" }
                if (reviewed != null) {
                    Spacer(Modifier.height(Space.xs))
                    val chosen = model.runner.predictionChoice(viewed)
                    AnswerChoices(reviewed.options, chosen ?: reviewed.answer, reviewed.answer) { }
                    if (reviewed.why.isNotBlank()) Txt(reviewed.why, Type.caption, Ink.ink2)
                }
                if (current) {
                    // The answers come straight under the question; the explanation follows them, so choosing
                    // never pushes the answers out of the card.
                    if (ui.options.isNotEmpty()) {
                        Spacer(Modifier.height(Space.xs))
                        AnswerChoices(ui.options, ui.chosen, ui.answer) { index -> model.answer(ui.step, index) }
                    }
                    // An answered prediction keeps its explanation for as long as the step is open, instead of
                    // the five-second reaction other feedback gets.
                    val why = if (ui.chosen != null) model.lab.steps.getOrNull(ui.step)?.why.orEmpty() else ""
                    val feedback = if (why.isNotBlank()) (if (ui.chosen == ui.answer) "Right. " else "Not quite. ") + why else ui.feedback
                    if (feedback.isNotBlank() && feedback != text) {
                        val kind = if (why.isNotBlank()) (if (ui.chosen == ui.answer) "good" else "bad") else ui.feedbackKind
                        val (tone, fill, edge) = when (kind) {
                            "good" -> Triple(Ink.forest, Ink.goodLight.copy(alpha = .42f), Ink.mintDark.copy(alpha = .45f))
                            "bad" -> Triple(Ink.brandDark, Ink.brandLight.copy(alpha = .46f), Ink.brandDark.copy(alpha = .42f))
                            else -> Triple(Ink.ink, Ink.canvasWarm, Ink.line)
                        }
                        Txt(
                            feedback,
                            Type.caption,
                            tone,
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm))
                                .background(fill)
                                .border(Border.hairline, edge, RoundedCornerShape(Dim.radiusSm))
                                .padding(Space.sm).semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                    if (model.hintOpen && model.hintText.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm)
                                .border(Border.hairline, Ink.glowDark.copy(alpha = .50f), RoundedCornerShape(Dim.radiusSm))
                                .padding(Space.sm),
                            verticalArrangement = Arrangement.spacedBy(Space.xxs)
                        ) {
                            Txt("HINT ${model.hintsUsed} OF ${model.hintCount}", Type.label, Ink.glowDark)
                            Txt(model.hintText, Type.caption, Ink.forest)
                        }
                    }
                    // The lab's "what if" is an invitation, so it is labelled as one rather than read as an order.
                    if (tryThis != null) Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm)
                            .border(Border.hairline, Ink.line, RoundedCornerShape(Dim.radiusSm)).padding(Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.xxs)
                    ) {
                        Txt("TRY THIS", Type.label, Ink.forest)
                        Txt(tryThis, Type.caption, Ink.ink)
                    }
                    if (ui.completed && ui.tidyLeft >= 0) TidyUp(ui.tidyLeft)
                    if (ui.checks.isNotEmpty()) {
                        CheckProgress(ui.checks, ui.testedChecks, ui.liveChecks)
                    }
                    // Tapping a part always offers to learn about it, even while Puff-Puff is explaining something.
                    if (info != null) GuideAction("About ${info.name}", model::openPartDetails)
                }
            }
            if (hasFooter) {
                Box(Modifier.fillMaxWidth().padding(horizontal = Space.lg).height(Border.hairline).background(Ink.line.copy(alpha = .70f)))
                val leading = if (continues) quiet else quiet.dropLast(1)
                val trailing = if (continues) null else quiet.last()
                Row(
                    // The end padding keeps every action clear of the resize grip in the corner.
                    Modifier.fillMaxWidth().padding(start = Space.sm, end = GRIP_TOUCH, top = Space.xxs, bottom = Space.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm)
                ) {
                    // Quiet actions wrap onto a second line rather than squeezing Continue at narrow widths or large text.
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        leading.forEach { (label, click) -> GuideAction(label, click) }
                    }
                    if (trailing != null) GuideAction(trailing.first, trailing.second)
                    if (continues) PushButton("Continue", { model.continueStep(ui.step) }, fillOnCompact = false)
                }
            }
        }
    }
    // 4. The resize grip, quieter than any action, in the card's corner; the footer keeps clear of it. It shows only
    // while the learner is arranging the workspace, so the lab never looks like a window manager.
    if (model.arranging) ArrangeOutline(surface, Modifier.matchParentSize())
    if (model.arranging) ResizeGrip("guide", Ink.handle, onResize, onResizeStep, Modifier.align(Alignment.BottomEnd), onEnd = onResizeEnd, size = GRIP_TOUCH, inset = Space.xs + Space.xxs)
    }
}

/**
 * The end-of-lab tidy-up, as in any shared workshop: every part you took out goes back in its own drawer and
 * nothing is left lying on the bench. Optional, and it never affects stars.
 */
@Composable
private fun TidyUp(left: Int) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    val done = left == 0
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (done) Ink.goodLight.copy(alpha = .42f) else Ink.canvasWarm)
            .border(Border.hairline, if (done) Ink.mintDark.copy(alpha = .45f) else Ink.line, shape).padding(Space.sm)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        GlyphIcon(if (done) Glyph.Check else Glyph.Wrench, 18.dp, if (done) Ink.forest else Ink.glowDark)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Txt(if (done) "BENCH TIDY" else "TIDY UP", Type.label, if (done) Ink.forest else Ink.glowDark)
            Txt(
                if (done) "Every part is back in its drawer."
                else "Put the ${if (left == 1) "part" else "$left parts"} you used back in ${if (left == 1) "its drawer" else "their drawers"}, as you would in a shared workshop.",
                Type.caption, Ink.ink
            )
        }
    }
}

private val HANDLE_STRIP = 12.dp
/** The resize grip's touch area in the card's corner (its strokes are drawn at 14dp). */
private val GRIP_TOUCH = 30.dp
/** The smallest the learner can make the guide card: still wide enough for the header and one action. */
private val GUIDE_MIN_WIDTH = 260.dp
private val GUIDE_MIN_HEIGHT = 120.dp


/** Short quiz answers become compact keys; longer answers remain easy-to-read full rows. */
@Composable
private fun AnswerChoices(options: List<String>, chosen: Int?, answer: Int, choose: (Int) -> Unit) {
    val grid = (options.size == 2 || options.size == 4) && options.all { it.length <= 20 }
    if (grid) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            options.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    pair.forEachIndexed { column, label ->
                        AnswerChoice(label, row * 2 + column, chosen, answer, choose, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        options.forEachIndexed { index, label -> AnswerChoice(label, index, chosen, answer, choose, Modifier.fillMaxWidth()) }
    }
}

/**
 * One answer. Before an answer is chosen it is a button. Afterwards every option stays visible but locked:
 * the right answer is marked green, a wrong pick is marked red, and the rest fade back.
 */
@Composable
private fun AnswerChoice(label: String, index: Int, chosen: Int?, answer: Int, choose: (Int) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    val locked = chosen != null
    val right = locked && index == answer
    val wrongPick = locked && index == chosen && chosen != answer
    val fill = when { right -> Ink.goodLight.copy(alpha = .58f); wrongPick -> Ink.brandLight.copy(alpha = .58f); else -> Ink.surface }
    val edge = when { right -> Ink.mintDark.copy(alpha = .55f); wrongPick -> Ink.brandDark.copy(alpha = .50f); else -> Ink.line }
    val faded = locked && !right && !wrongPick
    val state = when { right && index == chosen -> "your answer, correct"; right -> "correct answer"; wrongPick -> "your answer, not correct"; else -> "" }
    Row(
        modifier.heightIn(min = Dim.touch).clip(shape).background(fill).border(Border.hairline, edge, shape)
            .then(if (locked) Modifier.semantics { if (state.isNotEmpty()) stateDescription = state } else Modifier.clickable(role = Role.Button) { choose(index) })
            .graphicsLayer { alpha = if (faded) .5f else 1f }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm), contentAlignment = Alignment.Center) {
            Txt(('A'.code + index).toChar().toString(), Type.label, Ink.forest)
        }
        Txt(label, Type.caption, if (wrongPick) Ink.brandDark else if (right) Ink.forest else Ink.ink, Modifier.weight(1f), maxLines = 2)
        if (right && index == chosen) Txt("Yours", Type.label, Ink.forest)
        else if (wrongPick) Txt("Yours", Type.label, Ink.brandDark)
        else if (right) Txt("Answer", Type.label, Ink.forest)
    }
}

@Composable
/**
 * The holes to test. Each one says what the test found: "power" on a live hole, "no power" on a dead one.
 * A dead hole is a correct finding too, but it must never look like part of the connected group.
 */
private fun CheckProgress(checks: List<String>, tested: Set<String>, live: Set<String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        checks.forEach { check ->
            val socket = check.take(1) + ":" + check.drop(1)
            val done = socket in tested
            val powered = socket in live
            val shape = RoundedCornerShape(Dim.radiusSm)
            Column(
                Modifier.weight(1f).heightIn(min = Dim.touch).clip(shape)
                    .background(when { !done -> Ink.surface; powered -> Ink.goodLight.copy(alpha = .58f); else -> Ink.canvasWarm })
                    .border(Border.hairline, when { !done -> Ink.line; powered -> Ink.mintDark.copy(alpha = .55f); else -> Ink.ink2.copy(alpha = .45f) }, shape)
                    .semantics { stateDescription = when { !done -> "not tested yet"; powered -> "has power"; else -> "no power" } },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Txt(check, Type.label, if (done) Ink.ink else Ink.muted, maxLines = 1)
                if (done) Txt(if (powered) "power" else "no power", Type.label, if (powered) Ink.forest else Ink.ink2, maxLines = 1)
            }
        }
    }
}

/** A quiet text button in the guide: forest text, with room around it so the press highlight has a shape. */
@Composable
private fun GuideAction(
    label: String,
    click: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    choice: Boolean = false
) {
    Row(
        modifier.heightIn(min = Dim.touch).clip(RoundedCornerShape(Dim.radiusSm))
            .background(if (emphasized) Ink.canvasWarm else Ink.surface)
            .clickable(role = Role.Button, onClick = click).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Txt(
            label,
            Type.bodyStrong.copy(fontSize = Type.caption.fontSize),
            when {
                emphasized -> Ink.forest
                choice -> Ink.ink
                else -> Ink.electricDark
            }
        )
    }
}

/**
 * The guide tucked away: Puff-Puff on a small disc, a little bigger than in the card's header, wherever the card
 * was. A dot means there is something new to read. Tap to bring the card back out; drag to move Puff-Puff.
 */
@Composable
private fun PuffBubble(pose: String, showMascot: Boolean, unread: Boolean, discAlpha: () -> Float, onOpen: () -> Unit, dragModifier: Modifier) {
    Box(Modifier.size(PUFF_DISC)) {
        Box(
            Modifier.matchParentSize().graphicsLayer { alpha = discAlpha() }.raisedShadow(CircleShape).clip(CircleShape).background(Ink.surface)
        )
        Box(
            Modifier.matchParentSize().clip(CircleShape).then(dragModifier)
                .clickable(role = Role.Button, onClickLabel = "Open the guide", onClick = onOpen)
                .semantics { contentDescription = if (unread) "Puff-Puff has something new to tell you" else "Open the guide" },
            contentAlignment = Alignment.Center
        ) {
            if (showMascot) Mascot(pose, PUFF_TUCKED)
            else Box(Modifier.graphicsLayer { alpha = discAlpha() }) { GlyphIcon(Glyph.ChevronDown, 22.dp, Ink.forest, rotation = 180f) }
        }
        if (unread) Box(
            Modifier.align(Alignment.TopEnd).size(14.dp).graphicsLayer { alpha = discAlpha() }.clip(CircleShape)
                .background(Ink.brand).border(Border.outline, Ink.surface, CircleShape)
        )
    }
}

/** Puff-Puff in the card's header, and tucked away: only a little bigger, so it reads as the same Puff-Puff. */
private val PUFF_IN_CARD = 30.dp
private val PUFF_TUCKED = 38.dp
private val PUFF_DISC = 52.dp
/** Accelerates into Puff-Puff, like something being drawn in. */
private val SUCK_IN = CubicBezierEasing(.55f, 0f, .8f, .25f)
