package com.wanadolabs.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Draws [glyph]. Coordinates are shares of the glyph's side; see [GlyphPen]. */
internal fun GlyphPen.draw(glyph: Glyph) {
    when (glyph) {
        Glyph.Back -> polyline(.64f, .08f, .22f, .5f, .64f, .92f)
        Glyph.Close -> {
            line(.16f, .16f, .84f, .84f)
            line(.84f, .16f, .16f, .84f)
        }
        Glyph.ChevronDown -> polyline(.18f, .36f, .5f, .68f, .82f, .36f)
        Glyph.ChevronRight -> polyline(.36f, .18f, .68f, .5f, .36f, .82f)
        Glyph.More -> repeat(3) { i -> dot(.1f, .25f + i * .25f, .5f) }
        Glyph.Home -> home()
        Glyph.Profile -> profile()
        Glyph.Settings -> gear()
        Glyph.Pencil -> {
            line(.2f, .8f, .72f, .28f, width = .2f)
            line(.16f, .84f, .26f, .74f, width = .1f)
            line(.76f, .24f, .84f, .16f, width = .2f)
        }
        Glyph.SignOut -> {
            // A door frame with an arrow leaving it.
            polyline(.46f, .14f, .16f, .14f, .16f, .86f, .46f, .86f)
            line(.38f, .5f, .86f, .5f)
            polyline(.68f, .32f, .86f, .5f, .68f, .68f)
        }
        Glyph.Restart -> restart()
        Glyph.Play -> fill(.32f, .18f, .79f, .5f, .32f, .82f)
        Glyph.Pause -> {
            line(.34f, .22f, .34f, .78f, width = .16f)
            line(.66f, .22f, .66f, .78f, width = .16f)
        }
        Glyph.Rotate -> rotate()
        Glyph.Grip ->
            for (row in 0..1) for (column in 0..2) {
                dot(.075f, .24f + column * .26f, .34f + row * .32f)
            }
        // A magnifying glass with a minus: "see the whole bench again".
        Glyph.ZoomOut -> {
            magnifier()
            line(.29f, .42f, .55f, .42f)
        }
        // A magnifying glass with a plus: focus the camera on the current work.
        Glyph.ZoomIn -> {
            magnifier()
            line(.31f, .42f, .53f, .42f)
            line(.42f, .31f, .42f, .53f)
        }
        Glyph.Frame -> frameCorners()
        Glyph.Expand -> {
            // Two arrows pointing apart: see everything.
            line(.2f, .8f, .8f, .2f)
            polyline(.52f, .2f, .8f, .2f, .8f, .48f)
            polyline(.2f, .52f, .2f, .8f, .48f, .8f)
        }
        Glyph.Wrench -> hammer()
        // A lightning bolt: energy earned, "XP".
        Glyph.Bolt -> fill(.58f, .08f, .22f, .56f, .48f, .56f, .40f, .92f, .78f, .42f, .52f, .42f)
        Glyph.Star -> star()
        Glyph.Flame -> flame()
        Glyph.Sparkle -> sparkle()
        Glyph.Tag -> {
            // A name tag.
            polyline(
                .12f,
                .14f,
                .5f,
                .14f,
                .88f,
                .52f,
                .52f,
                .88f,
                .14f,
                .5f,
                closed = true,
                round = true,
            )
            dot(.07f, .32f, .32f)
        }
        Glyph.Vibrate -> {
            // A phone with motion lines on each side.
            frame(.34f, .14f, .32f, .72f, corner = .07f, line = .1f)
            for (x in listOf(.14f, .86f)) line(x, .34f, x, .66f, width = .1f)
        }
        Glyph.Motion -> {
            // A ball with speed lines behind it: animation.
            dot(.16f, .7f, .5f)
            for ((y, x0) in listOf(.3f to .18f, .5f to .08f, .7f to .18f)) {
                line(x0, y, .44f, y, width = .1f)
            }
        }
        Glyph.Check -> polyline(.16f, .52f, .4f, .76f, .86f, .26f, round = true)
        Glyph.Eye -> eye()
        Glyph.EyeOff -> {
            eye()
            line(.15f, .15f, .85f, .85f)
        }
    }
}

/** A house: roof and walls, with a door. */
private fun GlyphPen.home() {
    polyline(.12f, .48f, .5f, .14f, .88f, .48f)
    polyline(.24f, .42f, .24f, .86f, .76f, .86f, .76f, .42f)
    line(.5f, .86f, .5f, .64f)
}

/** Head and shoulders, the familiar "account" mark. */
private fun GlyphPen.profile() {
    dot(.2f, .5f, .3f)
    scope.drawArc(
        color,
        180f,
        180f,
        useCenter = true,
        topLeft = at(.12f, .6f),
        size = size(.76f, .7f),
    )
}

/** A gear: eight teeth around a ring, with a hole for the hub. */
private fun GlyphPen.gear() {
    repeat(8) { tooth ->
        val angle = tooth * (PI.toFloat() / 4f)
        line(
            .5f + cos(angle) * .28f,
            .5f + sin(angle) * .28f,
            .5f + cos(angle) * .47f,
            .5f + sin(angle) * .47f,
            width = .16f,
            cap = StrokeCap.Butt,
        )
    }
    dot(.33f, .5f, .5f)
    punch(side * .13f, at(.5f, .5f))
}

/** A circular arrow, nearly closed. */
private fun GlyphPen.restart() {
    val radius = side * .34f
    val center = at(.5f, .5f)
    val startDeg = -50f
    scope.drawArc(
        color,
        startAngle = startDeg,
        sweepAngle = 280f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = size(.68f, .68f),
        style = stroke,
    )
    val radians = startDeg * (PI.toFloat() / 180f)
    val tip = Offset(center.x + radius * cos(radians), center.y + radius * sin(radians))
    fill(
        Path().apply {
            moveTo(tip.x - side * .02f, tip.y - side * .16f)
            lineTo(tip.x + side * .18f, tip.y)
            lineTo(tip.x - side * .1f, tip.y + side * .14f)
            close()
        }
    )
}

/** A phone on its side with an arrow curling round it: "turn your phone". */
private fun GlyphPen.rotate() {
    frame(.14f, .36f, .6f, .38f, corner = .07f, line = .1f)
    scope.drawArc(
        color,
        200f,
        120f,
        false,
        at(.28f, .06f),
        size(.62f, .5f),
        style = Stroke(side * .1f, cap = StrokeCap.Round),
    )
    fill(.78f, .08f, .9f, .24f, .7f, .26f)
}

/** The ring and handle of a magnifying glass. */
private fun GlyphPen.magnifier() {
    ring(.3f, .42f, .42f)
    line(.64f, .64f, .88f, .88f)
}

/** Four corner marks around a dot: frame the current step. */
private fun GlyphPen.frameCorners() {
    for ((left, top) in listOf(true to true, false to true, true to false, false to false)) {
        val x = if (left) .14f else .86f
        val y = if (top) .14f else .86f
        val dx = if (left) .24f else -.24f
        val dy = if (top) .24f else -.24f
        polyline(x, y + dy, x, y, x + dx, y)
    }
    dot(.1f, .5f, .5f)
}

/** A hammer, for "builds": a diagonal handle with a square-ended head across its top. */
private fun GlyphPen.hammer() {
    line(.22f, .86f, .6f, .42f, width = .13f)
    val headCenter = at(.62f, .34f)
    val across = Offset(.75f, .66f)
    scope.drawLine(
        color,
        headCenter - across * (side * .30f),
        headCenter + across * (side * .20f),
        side * .22f,
        cap = StrokeCap.Square,
    )
}

private fun GlyphPen.star() {
    fill(
        Path().apply {
            val center = at(.5f, .54f)
            for (point in 0 until 10) {
                val radius = if (point % 2 == 0) side * .46f else side * .19f
                val angle = (-PI / 2 + point * PI / 5).toFloat()
                val x = center.x + radius * cos(angle)
                val y = center.y + radius * sin(angle)
                if (point == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    )
}

/** A flame, for days in a row, with a hollow core. */
private fun GlyphPen.flame() {
    fill(
        Path().apply {
            moveTo(side * .5f, side * .92f)
            cubicTo(side * .18f, side * .92f, side * .12f, side * .6f, side * .3f, side * .42f)
            cubicTo(side * .34f, side * .56f, side * .42f, side * .58f, side * .44f, side * .56f)
            cubicTo(side * .38f, side * .36f, side * .48f, side * .18f, side * .6f, side * .08f)
            cubicTo(side * .62f, side * .3f, side * .88f, side * .44f, side * .86f, side * .66f)
            cubicTo(side * .86f, side * .82f, side * .7f, side * .92f, side * .5f, side * .92f)
            close()
        }
    )
    punch(side * .1f, at(.52f, .74f))
}

/** A four-pointed sparkle: something new. */
private fun GlyphPen.sparkle() {
    val center = at(.5f, .5f)
    val bend = side * .07f
    fill(
        Path().apply {
            moveTo(center.x, side * .06f)
            quadraticTo(center.x + bend, center.y - bend, side * .94f, center.y)
            quadraticTo(center.x + bend, center.y + bend, center.x, side * .94f)
            quadraticTo(center.x - bend, center.y + bend, side * .06f, center.y)
            quadraticTo(center.x - bend, center.y - bend, center.x, side * .06f)
            close()
        }
    )
}

/** An open eye: two lids and a pupil. */
private fun GlyphPen.eye() {
    scope.drawArc(color, 200f, 140f, false, at(.04f, .2f), size(.92f, .9f), style = stroke)
    scope.drawArc(color, 20f, 140f, false, at(.04f, -.1f), size(.92f, .9f), style = stroke)
    dot(.14f, .5f, .5f)
}
