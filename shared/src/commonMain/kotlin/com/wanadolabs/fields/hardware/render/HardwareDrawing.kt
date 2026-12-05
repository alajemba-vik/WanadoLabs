package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.theme.Fonts

/*
 * Drawing helpers shared by every PC part: rectangles, raised blocks, printed text, part sizes.
 */

internal fun DrawScope.rect(c: Offset, w: Float, h: Float, color: Color, r: Float = 0f) =
    drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(r))

/**
 * A solid block lit from the upper left: a darker side face showing its [depth] below, and a top
 * face with a gentle diagonal falloff and a thin lit edge.
 */
internal fun DrawScope.block(
    c: Offset,
    w: Float,
    h: Float,
    color: Color,
    r: Float,
    s: Float,
    depth: Float = 1f,
    height: Float = 3f,
) {
    val tl = Offset(c.x - w / 2, c.y - h / 2)
    softShadow(tl, Size(w, h), r, height, s)
    if (depth > 0)
        drawRoundRect(
            color.shade(.42f),
            tl + Offset(0f, depth * s),
            Size(w, h),
            CornerRadius(r),
        )
    drawRoundRect(
        Brush.linearGradient(
            listOf(color.tint(.14f), color, color.shade(.12f)),
            tl,
            tl + Offset(w, h),
        ),
        tl,
        Size(w, h),
        CornerRadius(r),
    )
    drawRoundRect(
        Color.White.copy(alpha = .10f),
        tl + Offset(.2f * s, .2f * s),
        Size(w - .4f * s, h - .4f * s),
        CornerRadius(r),
        style = Stroke(.25f * s),
    )
}

internal fun DrawScope.text(
    ctx: RenderCtx,
    t: String,
    c: Offset,
    px: Float,
    color: Color,
    weight: FontWeight = FontWeight.Bold,
    mono: Boolean = false,
) {
    if (px < 5f || t.isEmpty()) return
    val layout =
        ctx.measurer.measure(
            t,
            TextStyle(
                color = color,
                fontSize = px.toSp(),
                fontWeight = weight,
                fontFamily = if (mono) Fonts.mono else Fonts.body,
            ),
        )
    drawText(
        layout,
        topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f),
    )
}

internal fun running(ctx: RenderCtx) = ctx.facts["pc.running"] == true

/** Size in millimetres of each one-piece part as drawn, used for the tray and for hit-testing. */
internal fun sizeOf(type: String): Pair<Double, Double> =
    when (type) {
        "cpu" -> 18.0 to 18.0
        "paste" -> 5.0 to 16.0
        "cooler" -> 32.0 to 32.0
        "ram" -> 3.4 to 44.0
        "gpu" -> 84.0 to 18.0
        "ssd" -> 22.0 to 6.0
        "psu" -> 64.0 to 24.0
        "monitor" -> 40.0 to 34.0
        "power" -> 10.0 to 10.0
        else -> 10.0 to 10.0
    }

/** Where a one-piece part's body centre sits relative to its connector, on the board. */
internal fun bodyOffset(type: String): PointMm =
    if (type == "gpu") PointMm(4.0, 5.0) else PointMm(0.0, 0.0)

internal fun mainPin(part: Part) = HardwareField.partTypes[part.type]?.pins?.firstOrNull()

internal fun centerOf(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?): Offset? {
    if (part.type == "monitor") return cam?.toPx(Case.MONITOR)
    if (part.type == "power") return cam?.toPx(Case.POWER_BUTTON)
    val pin = pins[mainPin(part) ?: return null] ?: return null
    if (cam == null) return pin
    val o = bodyOffset(part.type)
    return pin + Offset((o.x * s).toFloat(), (o.y * s).toFloat())
}

// ---------------------------------------------------------------- workspace

internal fun roundBrush(base: Color, top: Float, bottom: Float) =
    Brush.verticalGradient(listOf(base.tint(.35f), base, base.shade(.30f)), top, bottom)
