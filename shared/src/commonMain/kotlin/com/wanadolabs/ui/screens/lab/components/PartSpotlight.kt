package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CardHeader
import com.wanadolabs.ui.components.FloatingCard
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.rememberEntrance
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.Spotlight
import com.wanadolabs.ui.screens.lab.selectedText
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.spotlight_cutaway

/**
 * A part's spotlight, in the style of an annotated photo: the bench dims except for a lit cut-out
 * around the part (which the camera has zoomed to), a dotted leader runs from the part to its
 * description, and the description sits in the free space beside it, or below it on a tall screen.
 * Tap the dim area or the close button to dismiss; the camera stays zoomed until the top bar's
 * zoom-out button is used. [endInset] is the safe area along the trailing edge, kept clear.
 */
@Composable
internal fun BoxWithConstraintsScope.PartSpotlight(
    session: LabSession,
    endInset: Dp,
    loadImage: suspend (String) -> ImageBitmap?,
) {
    val text = session.selectedText ?: return
    var cutaway by remember(text.type) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(text.type) {
        cutaway = if (text.cutaway.isEmpty()) null else loadImage(text.cutaway)
    }
    val shown = rememberEntrance(ENTER)
    val beside = session.director.spotlightBeside
    val benchWidth = maxWidth - endInset
    SpotlightDim(session, shown, beside, benchWidth)

    // The focused part owns the left portion of a wide bench. The description begins after a
    // deliberate gap, never on top of the part; a tall view instead keeps the card below the
    // separately framed part.
    val place =
        if (beside)
            Modifier.align(Alignment.CenterStart)
                .padding(start = benchWidth * Spotlight.CARD_START, end = Space.md + endInset)
                .widthIn(max = BESIDE_WIDTH)
                .heightIn(max = maxHeight - Space.xxl)
        else
            Modifier.align(Alignment.BottomCenter)
                .padding(start = Space.md, end = Space.md + endInset, bottom = Space.md)
                .widthIn(max = BELOW_WIDTH)
                .heightIn(max = maxHeight * BELOW_HEIGHT_SHARE)
    FloatingCard(place.safeDrawingPadding().fillMaxWidth(), entrance = shown) {
        // The name and the close cross stay put; only the description scrolls, so closing never
        // means scrolling back up.
        CardHeader(
            text.name,
            onClose = session::closeDetail,
            modifier = Modifier.padding(start = Space.card, end = Space.xxs, top = Space.xs),
        )
        HairlineDivider(Modifier.padding(end = Space.card), start = Space.card)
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
                    contentDescription = stringResource(Res.string.spotlight_cutaway, text.name),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd)),
                )
            }
            Txt(text.long, Type.bubble, Ink.ink2)
        }
    }
}

/**
 * The dim over the bench with its lit cut-out around the part, and the dotted leader from the part
 * towards its description. Tapping it closes the spotlight. Redrawn every frame while the camera
 * settles.
 */
@Composable
private fun BoxScope.SpotlightDim(
    session: LabSession,
    shown: State<Float>,
    beside: Boolean,
    benchWidth: Dp,
) {
    Canvas(
        Modifier.matchParentSize().pointerInput(Unit) {
            detectTapGestures { session.closeDetail() }
        }
    ) {
        session.frame
        val cutout = session.bench.selectedScreenRect?.inflate(CUTOUT_MARGIN.toPx())
        val corner = CornerRadius(CUTOUT_CORNER.toPx())
        val dim =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                if (cutout != null) addRoundRect(RoundRect(cutout, corner))
            }
        drawPath(dim, Ink.ink.copy(alpha = DIM_ALPHA * shown.value))
        if (cutout == null) return@Canvas
        drawRoundRect(
            Ink.glow.copy(alpha = shown.value),
            cutout.topLeft,
            cutout.size,
            corner,
            style = Stroke(SPOTLIGHT_STROKE.toPx()),
        )
        val from =
            if (beside) Offset(cutout.right, cutout.center.y)
            else Offset(cutout.center.x, cutout.bottom)
        val to =
            if (beside)
                Offset(
                    benchWidth.toPx() * Spotlight.CARD_START,
                    cutout.center.y.coerceIn(size.height * LEADER_MIN, size.height * LEADER_MAX),
                )
            else
                Offset(
                    cutout.center.x.coerceIn(size.width * LEADER_MIN, size.width * LEADER_MAX),
                    size.height * LEADER_BELOW,
                )
        drawLine(
            Ink.paper.copy(alpha = LEADER_ALPHA * shown.value),
            from,
            to,
            SPOTLIGHT_STROKE.toPx(),
            pathEffect =
                PathEffect.dashPathEffect(floatArrayOf(LEADER_DASH.toPx(), LEADER_GAP.toPx())),
        )
        drawCircle(Ink.paper.copy(alpha = shown.value), LEADER_DOT.toPx(), from)
    }
}

private val ENTER = 260.milliseconds
/** The lit cut-out around the part: how far it reaches past the part, and its corners. */
private val CUTOUT_MARGIN = 10.dp
private val CUTOUT_CORNER = 16.dp
private const val DIM_ALPHA = .58f
private const val LEADER_ALPHA = .9f
/** The cut-out's edge and the leader's width; the leader's dashes, gaps and the dot at the part. */
private val SPOTLIGHT_STROKE = 2.dp
private val LEADER_DASH = 5.dp
private val LEADER_GAP = 4.dp
private val LEADER_DOT = 4.dp
/** The leader's end stays within this share of the screen, and sits this far down below a part. */
private const val LEADER_MIN = .2f
private const val LEADER_MAX = .8f
private const val LEADER_BELOW = .46f
private val BESIDE_WIDTH = 420.dp
private val BELOW_WIDTH = 520.dp
private const val BELOW_HEIGHT_SHARE = .5f
