package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.theme.Motion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border

@Composable
internal fun BoxWithConstraintsScope.LabGuideOverlay(
    model: LabViewModel,
    ui: LabUi,
    maxCardWidth: Dp,
    maxCardHeight: Dp,
    rackEnd: Dp,
    rackBottom: Dp,
    visible: Boolean
) {
    var location by remember(model) { mutableStateOf<Offset?>(null) }
    var cardHeight by remember(model) { mutableStateOf(0) }
    var review by remember(model) { mutableStateOf<Int?>(null) }
    var collapsed by remember(model) { mutableStateOf(false) }
    // Which step was showing when the card was tucked away, so the bubble can show a dot for anything new.
    var seenStep by remember(model) { mutableStateOf(-1) }
    if (!visible) return
    if (collapsed) {
        GuideBubble(
            pose = ui.pose, unread = ui.step != seenStep,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = Space.md, bottom = Space.md + rackBottom)
        ) { collapsed = false }
        return
    }

    val width = minOf(maxCardWidth, (maxWidth - rackEnd - Space.md * 2).coerceAtLeast(0.dp))
    val density = LocalDensity.current
    val margin = with(density) { Space.md.toPx() }
    val maxX = with(density) { (maxWidth - rackEnd - width).toPx() - margin }.coerceAtLeast(margin)
    val maxY = with(density) { (maxHeight - rackBottom).toPx() - cardHeight - margin }.coerceAtLeast(margin)
    fun Offset.inBounds() = Offset(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
    val position = location?.inBounds() ?: Offset(margin, maxY)
    val docked = location == null
    val placement = if (docked) {
        Modifier.align(Alignment.BottomStart).padding(start = Space.md, bottom = Space.md + rackBottom)
    } else Modifier.align(Alignment.TopStart).offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
    val onDrag by rememberUpdatedState<(Offset) -> Unit>({ delta ->
        location = (((location ?: position).inBounds()) + delta).inBounds()
    })
    val viewed = review?.takeIf { it < ui.step } ?: ui.step
    val current = viewed == ui.step
    val scroll = rememberScrollState()
    LaunchedEffect(ui.step, viewed) {
        if (current) review = null
        scroll.scrollTo(0)
    }
    val text = if (current) ui.text else model.lab.steps.getOrNull(viewed)?.let { step ->
        step.say.ifBlank { step.rounds.firstOrNull()?.say.orEmpty() }
    }.orEmpty()
    val canHint = current && !ui.completed && model.lab.hints.isNotEmpty()
    val info = model.selectedText?.takeIf { it.long.isNotEmpty() }
    val surface = RoundedCornerShape(Dim.radiusCard)

    WorkshopCard(placement.width(width).heightIn(max = maxCardHeight).onSizeChanged { cardHeight = it.height }.raisedShadow(surface)) {
        // New text grows or shrinks the card smoothly, with a soft settle, instead of snapping.
        Column(Modifier.animateContentSize(if (Motion.reduced) snap() else spring(dampingRatio = .85f, stiffness = 380f))
            .padding(horizontal = Space.md, vertical = Space.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (model.puffPuffOn) {
                    if (canHint) TappableMascot(ui.pose, 36.dp, model::toggleHint, milestone = ui.step)
                    else Mascot(if (current) ui.pose else "focus", 36.dp)
                }
                Txt(
                    when {
                        !current -> "Review step ${viewed + 1}"
                        ui.completed -> "Lab complete"
                        else -> "Step ${viewed + 1} of ${ui.totalSteps}"
                    },
                    Type.bodyStrong, Ink.forest, Modifier.weight(1f), maxLines = 1
                )
                // Tuck the card away into a small Puff-Puff bubble in the corner; tap the bubble to bring it back.
                Box(
                    Modifier.size(Dim.touch).clip(RoundedCornerShape(Dim.radiusSm))
                        .clickable(role = Role.Button, onClickLabel = "Collapse the guide") { seenStep = ui.step; collapsed = true },
                    contentAlignment = Alignment.Center
                ) { GlyphIcon(Glyph.ChevronDown, 20.dp, Ink.muted) }
                // A plain grip: drag it to move the card anywhere on the bench. Tapping (or a screen
                // reader's activate) still swaps between docked at the bottom and the top.
                Box(
                    Modifier.size(Dim.touch).clip(RoundedCornerShape(Dim.radiusSm))
                        .pointerInput(Unit) { detectDragGestures { change, delta -> change.consume(); onDrag(delta) } }
                        .clickable(role = Role.Button, onClickLabel = if (docked) "Move guide to top" else "Dock guide below") {
                            location = if (docked) Offset(margin, margin) else null
                        }
                        .semantics { contentDescription = "Move the guide" },
                    contentAlignment = Alignment.Center
                ) { GlyphIcon(Glyph.Grip, 20.dp, Ink.muted) }
            }

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(top = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                Txt(text, Type.bubble, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (current) {
                    if (ui.feedback.isNotBlank() && ui.feedback != text) {
                        Txt(ui.feedback, Type.caption, Ink.electricDark, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    if (model.hintOpen && model.hintText.isNotEmpty()) {
                        Txt(model.hintText, Type.caption, Ink.forest, Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm).padding(Space.sm))
                        if (model.hasAnotherHint) GuideAction("Another hint", model::anotherHint)
                    }
                    ui.options.forEachIndexed { index, label ->
                        Spacer(Modifier.fillMaxWidth().height(Border.hairline).background(Ink.line))
                        GuideAction(label, { model.answer(ui.step, index) }, Modifier.fillMaxWidth())
                    }
                    // Tapping a part always offers to learn about it, even while Puff-Puff is explaining something.
                    if (info != null) GuideAction("About ${info.name}", model::openPartDetails)
                }
            }
            if (viewed > 0 || !current || canHint || ui.canContinue) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    if (viewed > 0) GuideAction("Previous", { review = viewed - 1 })
                    Spacer(Modifier.weight(1f))
                    if (!current) {
                        if (viewed + 1 < ui.step) GuideAction("Next", { review = viewed + 1 })
                        GuideAction("Current step", { review = null })
                    } else if (!ui.completed) {
                        if (canHint) GuideAction(if (model.hintOpen) "Hide hint" else "Hint", model::toggleHint)
                        // The one main action gets a real button; everything else stays a quiet text button.
                        if (ui.canContinue) PushButton("Continue", { model.continueStep(ui.step) }, fillOnCompact = false)
                    }
                }
            }
        }
    }
}

/** A quiet text button in the guide: forest text, with room around it so the press highlight has a shape. */
@Composable
private fun GuideAction(label: String, click: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = Dim.touch).clip(RoundedCornerShape(Dim.radiusSm))
            .clickable(role = Role.Button, onClick = click).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically
    ) { Txt(label, Type.bodyStrong.copy(fontSize = Type.caption.fontSize), Ink.forest) }
}

/**
 * The guide tucked away: Puff-Puff in a round bubble in the corner. A dot means there's something new to
 * read. Tapping it opens the guide again, with a little pop.
 */
@Composable
private fun GuideBubble(pose: String, unread: Boolean, modifier: Modifier, open: () -> Unit) {
    val appear = remember { androidx.compose.animation.core.Animatable(if (Motion.reduced) 1f else .6f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = .5f, stiffness = 380f)) }
    Box(modifier.graphicsLayer { scaleX = appear.value; scaleY = appear.value }) {
        Box(
            Modifier.size(60.dp).raisedShadow(androidx.compose.foundation.shape.CircleShape)
                .clip(androidx.compose.foundation.shape.CircleShape).background(Ink.surface)
                .clickable(role = Role.Button, onClickLabel = "Open the guide", onClick = open)
                .semantics { contentDescription = if (unread) "Puff-Puff has something new to tell you" else "Open the guide" },
            contentAlignment = Alignment.Center
        ) { Mascot(pose, 46.dp) }
        if (unread) Box(
            Modifier.align(Alignment.TopEnd).size(14.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(Ink.brand).border(Border.outline, Ink.surface, androidx.compose.foundation.shape.CircleShape)
        )
    }
}
