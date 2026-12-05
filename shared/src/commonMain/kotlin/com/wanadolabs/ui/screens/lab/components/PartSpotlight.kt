package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

/**
 * A part's spotlight, in the style of an annotated photo: the bench dims except for a lit cut-out
 * around the part (which the camera has zoomed to), a dotted leader runs from the part to its
 * description, and the description sits in the free space beside it, or below it on a tall screen.
 * Tap the dim area or the close button to dismiss; the camera stays zoomed until the top bar's
 * zoom-out button is used.
 */
@Composable
internal fun BoxWithConstraintsScope.PartSpotlight(
    vm: LabSession,
    rackEnd: Dp,
    loadImage: suspend (String) -> ImageBitmap?,
) {
    val text = vm.selectedText ?: return
    var cutaway by remember(text.type) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(text.type) {
        cutaway = if (text.cutaway.isEmpty()) null else loadImage(text.cutaway)
    }
    val shown = remember { Animatable(if (Motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(260)) }
    val density = LocalDensity.current
    val beside = vm.spotlightBeside
    val area =
        with(density) {
            androidx.compose.ui.geometry.Size((maxWidth - rackEnd).toPx(), maxHeight.toPx())
        }

    // The dim with its lit cut-out, and the leader to the card. Redrawn every frame while the
    // camera settles.
    Canvas(
        Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { vm.closeDetail() } }
    ) {
        vm.frame
        val r = vm.selectedScreenRect?.inflate(10.dp.toPx())
        val dim =
            androidx.compose.ui.graphics.Path().apply {
                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                if (r != null)
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            r,
                            androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                        )
                    )
            }
        drawPath(dim, Ink.ink.copy(alpha = .58f * shown.value))
        if (r != null) {
            drawRoundRect(
                Ink.glow.copy(alpha = shown.value),
                r.topLeft,
                r.size,
                androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
            )
            val from = if (beside) Offset(r.right, r.center.y) else Offset(r.center.x, r.bottom)
            val to =
                if (beside)
                    Offset(
                        area.width * .55f,
                        r.center.y.coerceIn(size.height * .2f, size.height * .8f),
                    )
                else
                    Offset(
                        r.center.x.coerceIn(size.width * .2f, size.width * .8f),
                        size.height * .46f,
                    )
            drawLine(
                Ink.paper.copy(alpha = .9f * shown.value),
                from,
                to,
                2.dp.toPx(),
                pathEffect =
                    androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(5.dp.toPx(), 4.dp.toPx())
                    ),
            )
            drawCircle(Ink.paper.copy(alpha = shown.value), 4.dp.toPx(), from)
        }
    }

    // The focused part owns the left portion of a wide bench. The explanation begins after a
    // deliberate
    // gap, never on top of the component; a tall view instead keeps the card below the separately
    // framed part.
    val card =
        if (beside)
            Modifier.align(Alignment.CenterStart)
                .padding(start = (maxWidth - rackEnd) * .55f, end = Space.md + rackEnd)
                .widthIn(max = 420.dp)
                .heightIn(max = maxHeight - Space.xxl)
        else
            Modifier.align(Alignment.BottomCenter)
                .padding(start = Space.md, end = Space.md + rackEnd, bottom = Space.md)
                .widthIn(max = 520.dp)
                .heightIn(max = maxHeight * .5f)
    WorkshopCard(
        card
            .safeDrawingPadding()
            .fillMaxWidth()
            .graphicsLayer {
                alpha = shown.value
                translationY = (1f - shown.value) * 12.dp.toPx()
            }
            .raisedShadow(RoundedCornerShape(Dim.radiusCard))
    ) {
        // The name and the close cross stay put; only the explanation scrolls, so closing never
        // means scrolling back up.
        Row(
            Modifier.fillMaxWidth().padding(start = Space.card, end = Space.xxs, top = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(
                text.name,
                Type.button,
                Ink.ink,
                Modifier.weight(1f).semantics { heading() },
                maxLines = 2,
            )
            Box(
                Modifier.size(Dim.touch)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Close",
                        onClick = vm::closeDetail,
                    )
                    .semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.Close, 18.dp, Ink.muted)
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .padding(horizontal = Space.card)
                .height(Border.hairline)
                .background(Ink.line)
        )
        Column(
            Modifier.weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = Space.card, end = Space.card, top = Space.sm, bottom = Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Txt(text.short, Type.bubble, Ink.ink)
            cutaway?.let {
                Image(
                    bitmap = it,
                    contentDescription = "Inside a ${text.name}",
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd)),
                )
            }
            Txt(text.long, Type.bubble, Ink.ink2)
        }
    }
}
