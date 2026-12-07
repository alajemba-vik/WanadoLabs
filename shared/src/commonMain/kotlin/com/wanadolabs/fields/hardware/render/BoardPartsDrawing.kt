package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.DEFAULT_GPU_WATTS
import com.wanadolabs.fields.hardware.PcKey
import com.wanadolabs.fields.hardware.PcPart
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush

/*
 * Parts that plug into the motherboard: memory, the graphics card and the SSD.
 */

/** A memory stick seen from above: its aluminium heat spreader and the light bar along the top. */
internal fun DrawScope.drawRam(
    c: Offset,
    s: Float,
    lit: Boolean,
    ctx: RenderCtx,
) {
    block(c, 3.4f * s, 44 * s, Color(0xFF2E3338), 0.7f * s, s, depth = .6f, height = 6f)
    drawRoundRect(
        metalBrush(
            c - Offset(1.4f * s, 21f * s),
            c + Offset(1.4f * s, 21f * s),
            Color(0xFF8A9199),
        ),
        c - Offset(1.4f * s, 21.4f * s),
        Size(.9f * s, 42.8f * s),
        CornerRadius(.4f * s),
    )
    // Lit, the bar steps through four colours, a quarter of the cycle each.
    val rainbow = listOf(AQUA, Color(0xFF78C79B), GOLD, Color(0xFFF47D9C))
    val light =
        if (lit) {
            val phase = (ctx.timeSec * 0.25f) % 1f
            rainbow[(phase * rainbow.size).toInt().coerceIn(0, rainbow.lastIndex)]
        } else Color(0xFFE9ECEF) // the frosted bar, unlit
    drawRoundRect(
        light.copy(alpha = if (lit) 1f else .55f),
        c + Offset(.1f * s, -21f * s),
        Size(1.1f * s, 42 * s),
        CornerRadius(.5f * s),
    )
    if (lit)
        drawRoundRect(
            light.copy(alpha = 0.25f),
            c + Offset(-3.4f * s, -22.5f * s),
            Size(5.2f * s, 45 * s),
            CornerRadius(2 * s),
        )
}

/** How tall (mm) a RAM stick is lying flat in the tray; it is as long as it is in its slot. */
internal const val RAM_FLAT_H = 11.0

/**
 * A RAM stick lying flat, as it waits in the tray: its board, a row of memory chips under a heat
 * spreader stripe, and the gold contacts along its lower edge with the off-centre key notch.
 */
internal fun DrawScope.drawRamFlat(c: Offset, s: Float) {
    val w = 44f * s
    val h = RAM_FLAT_H.toFloat() * s
    block(c, w, h, Color(0xFF2E3338), 0.7f * s, s, depth = .4f, height = 1.2f)
    for (i in 0 until RAM_CHIPS) drawRoundRect(
        Color(0xFF15171A),
        c + Offset((-19.6f + i * 5f) * s, -3.6f * s),
        Size(4.2f * s, 4.6f * s),
        CornerRadius(.3f * s),
    )
    drawRoundRect(
        Color(0xFFE9ECEF).copy(alpha = .55f),
        c + Offset(-20f * s, -4.6f * s),
        Size(40f * s, .7f * s),
        CornerRadius(.3f * s),
    )
    drawRect(GOLD, c + Offset(-20.5f * s, 3.4f * s), Size(41f * s, 1.6f * s))
    // The key notch, a little left of centre, so a stick only goes in one way round.
    drawRect(Color(0xFF2E3338), c + Offset(-4.4f * s, 3.0f * s), Size(1.2f * s, 2.5f * s))
}

/** Memory chips along one side of a RAM stick. */
private const val RAM_CHIPS = 8

/**
 * A graphics card seen from above: the slot bracket with its display port, the fan shroud and its
 * power socket. Drawn as if in the first slot; both slots place their plugs the same way. In its
 * slot the bracket sits in the case's rear wall.
 */
internal fun DrawScope.drawGpu(
    part: Part,
    c: Offset,
    s: Float,
    spin: Boolean,
    ctx: RenderCtx,
    inTray: Boolean,
) {
    val w = 84 * s
    val h = 18 * s
    val body =
        Case.at(Case.PCIE1).let {
            PointMm(it.x + bodyOffset(PcPart.GPU).x, it.y + bodyOffset(PcPart.GPU).y)
        }
    if (inTray) {
        // Loose, its bracket is a plate at the card's left end with the display port in it.
        drawRoundRect(
            metalBrush(c + Offset(-43.3f * s, -11f * s), c + Offset(-40.7f * s, 11f * s)),
            c + Offset(-43.3f * s, -11f * s),
            Size(2.6f * s, 22 * s),
            CornerRadius(0.6f * s),
        )
        rect(c + Offset(-42f * s, 3f * s), 2.2f * s, 3f * s, PLUG, 0.4f * s)
    } else {
        // In its slot, the card's board reaches the case's rear wall, where its bracket takes the
        // place of the slot cover and its display port faces out of the case.
        val wallIn = ((Case.REAR_IN - body.x) * s).toFloat()
        val wallOut = ((Case.REAR_OUT + .6 - body.x) * s).toFloat()
        drawRect(
            Color(0xFF1E3A2C),
            c + Offset(wallIn, -6f * s),
            Size(-42f * s - wallIn, 12f * s),
        )
        drawRoundRect(
            metalBrush(c + Offset(wallOut, -11f * s), c + Offset(wallIn, 11f * s), BRACKET),
            c + Offset(wallOut, -11f * s),
            Size(wallIn - wallOut, 22 * s),
            CornerRadius(0.5f * s),
        )
        val port = c + socketOffset(Case.GPU1_HDMI, body, s)
        drawRoundRect(
            metalBrush(port - Offset(1.8f * s, 2.6f * s), port + Offset(1.8f * s, 2.6f * s)),
            port - Offset(1.8f * s, 2.6f * s),
            Size(3.6f * s, 5.2f * s),
            CornerRadius(.5f * s),
        )
        rect(port, 2f * s, 4f * s, PLUG, 0.3f * s)
    }
    block(c, w, h, SHROUD, 2.5f * s, s, depth = 2f, height = 9f)
    // Brushed accent panels on the shroud and a soft white light bar along the top edge.
    drawRoundRect(
        metalBrush(
            c + Offset(-38f * s, -7.6f * s),
            c + Offset(38f * s, -6.4f * s),
            Color(0xFF9AA1A8),
        ),
        c + Offset(-39f * s, -8.2f * s),
        Size(78f * s, 1.0f * s),
        CornerRadius(.5f * s),
    )
    drawRoundRect(
        if (spin) Color.White.copy(alpha = .9f) else Color.White.copy(alpha = .25f),
        c + Offset(-30f * s, 7.4f * s),
        Size(60f * s, .6f * s),
        CornerRadius(.3f * s),
    )
    val big = (part.numbers[PcKey.WATTS] ?: DEFAULT_GPU_WATTS) >= TRIPLE_FAN_WATTS
    val fans = if (big) listOf(-24f, 0f, 24f) else listOf(-14f, 14f)
    for (fanX in fans) {
        val hub = c + Offset(fanX * s, 1f * s)
        drawCircle(Color.Black.copy(alpha = .45f), 7.9f * s, hub)
        fan(hub, 7.4f * s, spin, ctx)
    }
    // Its own power socket on the top edge, near the end.
    rect(c + socketOffset(Case.GPU1_PWR, body, s), 5f * s, 2.6f * s, PLUG, 0.4f * s)
    benchText(ctx, part.texts[PcKey.NAME] ?: "", c + Offset(36f * s, 4.5f * s), 2.0f * s, SILK)
}

/**
 * An M.2 2280 SSD: a black board with gold edge fingers, memory chips under a printed label, and
 * its screw notch.
 */
internal fun DrawScope.drawSsd(
    c: Offset,
    s: Float,
    ctx: RenderCtx,
) {
    block(c, 22 * s, 6 * s, Color(0xFF202427), 0.6f * s, s, depth = .3f, height = 1f)
    for (i in 0 until 6) drawRect(
        GOLD,
        c + Offset(-10.9f * s, (-2.5f + i * .9f) * s),
        Size(1.2f * s, .55f * s),
    )
    drawRoundRect(
        Color(0xFF111315),
        c + Offset(-7.6f * s, -2.3f * s),
        Size(4.4f * s, 4.6f * s),
        CornerRadius(.3f * s),
    )
    drawRoundRect(
        Brush.linearGradient(listOf(CREAM, Color(0xFFEDE6CC)), c, c + Offset(10f * s, 4f * s)),
        c + Offset(-2.6f * s, -2.4f * s),
        Size(12.2f * s, 4.8f * s),
        CornerRadius(.5f * s),
    )
    benchText(ctx, "SSD", c + Offset(3.5f * s, 0f), 2.4f * s, SHROUD)
    drawCircle(Color.Black.copy(alpha = .6f), .8f * s, c + Offset(11f * s, 0f))
}

/** A card's bracket: plain steel, a little darker than the bright parts on the board. */
private val BRACKET = Color(0xFF8F969E)

/** A graphics card drawing this many watts or more gets three fans. */
private const val TRIPLE_FAN_WATTS = 300.0
