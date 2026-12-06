package com.wanadolabs.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.wanadolabs.utils.radians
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
        Glyph.Community -> {
            ring(.37f, .5f, .5f)
            line(.15f, .5f, .85f, .5f, width = .08f)
            polyline(.5f, .13f, .32f, .31f, .28f, .5f, .32f, .69f, .5f, .87f, round = true)
            polyline(.5f, .13f, .68f, .31f, .72f, .5f, .68f, .69f, .5f, .87f, round = true)
        }
        Glyph.Trophy -> {
            polyline(
                .28f,
                .12f,
                .72f,
                .12f,
                .68f,
                .52f,
                .5f,
                .65f,
                .32f,
                .52f,
                .28f,
                .12f,
                round = true,
            )
            polyline(.28f, .22f, .12f, .22f, .14f, .44f, .34f, .48f, round = true)
            polyline(.72f, .22f, .88f, .22f, .86f, .44f, .66f, .48f, round = true)
            line(.5f, .65f, .5f, .86f)
            line(.3f, .87f, .7f, .87f)
        }
        Glyph.Bell -> {
            polyline(
                .13f,
                .72f,
                .25f,
                .58f,
                .25f,
                .32f,
                .34f,
                .18f,
                .5f,
                .12f,
                .66f,
                .18f,
                .75f,
                .32f,
                .75f,
                .58f,
                .87f,
                .72f,
                closed = true,
                round = true,
            )
            line(.43f, .86f, .57f, .86f)
        }
        Glyph.Bookmark ->
            polyline(
                .25f,
                .13f,
                .75f,
                .13f,
                .75f,
                .87f,
                .5f,
                .68f,
                .25f,
                .87f,
                closed = true,
                round = true,
            )
        Glyph.Heart,
        Glyph.HeartFilled -> heart(glyph == Glyph.HeartFilled)
        Glyph.Share -> {
            ring(.11f, .72f, .18f)
            ring(.11f, .27f, .5f)
            ring(.11f, .72f, .82f)
            line(.36f, .44f, .62f, .24f)
            line(.36f, .56f, .62f, .76f)
        }
        Glyph.Flask -> {
            polyline(
                .38f,
                .12f,
                .62f,
                .12f,
                .62f,
                .40f,
                .85f,
                .78f,
                .8f,
                .88f,
                .2f,
                .88f,
                .15f,
                .78f,
                .38f,
                .40f,
                closed = true,
                round = true,
            )
            line(.28f, .63f, .72f, .63f, width = .08f)
        }
        Glyph.Atom -> {
            repeat(3) { axis ->
                scope.rotate(axis * 60f, at(.5f, .5f)) {
                    drawOval(
                        this@draw.color,
                        at(.12f, .33f),
                        this@draw.size(.76f, .34f),
                        style = stroke,
                    )
                }
            }
            dot(.08f, .5f, .5f)
        }
        Glyph.Magnet -> {
            polyline(
                .18f,
                .16f,
                .18f,
                .60f,
                .30f,
                .79f,
                .5f,
                .86f,
                .70f,
                .79f,
                .82f,
                .60f,
                .82f,
                .16f,
                round = true,
            )
            polyline(
                .35f,
                .16f,
                .35f,
                .57f,
                .42f,
                .68f,
                .58f,
                .68f,
                .65f,
                .57f,
                .65f,
                .16f,
                round = true,
            )
            line(.18f, .16f, .35f, .16f)
            line(.65f, .16f, .82f, .16f)
        }
        Glyph.Chip -> {
            frame(.27f, .27f, .46f, .46f, .07f, .09f)
            for (p in listOf(.34f, .5f, .66f)) {
                line(p, .13f, p, .26f)
                line(p, .74f, p, .87f)
                line(.13f, p, .26f, p)
                line(.74f, p, .87f, p)
            }
        }
        Glyph.Rocket -> {
            polyline(
                .5f,
                .10f,
                .66f,
                .30f,
                .70f,
                .55f,
                .60f,
                .72f,
                .40f,
                .72f,
                .30f,
                .55f,
                .34f,
                .30f,
                .50f,
                .10f,
                closed = true,
                round = true,
            )
            ring(.09f, .5f, .4f)
            polyline(.34f, .48f, .16f, .72f, .40f, .71f, round = true)
            polyline(.66f, .48f, .84f, .72f, .60f, .71f, round = true)
            line(.5f, .78f, .5f, .92f)
        }
        Glyph.Prism -> {
            polyline(.45f, .15f, .12f, .77f, .82f, .77f, .45f, .15f, closed = true, round = true)
            line(.05f, .48f, .37f, .52f, width = .07f)
            line(.37f, .52f, .93f, .37f, width = .07f)
            line(.37f, .52f, .93f, .59f, width = .07f)
        }
        Glyph.Search -> magnifier()
        Glyph.Bolt ->
            polyline(
                .55f,
                .09f,
                .22f,
                .55f,
                .48f,
                .55f,
                .43f,
                .91f,
                .78f,
                .42f,
                .52f,
                .42f,
                closed = true,
            )
        Glyph.Flame ->
            polyline(
                .5f,
                .1f,
                .76f,
                .43f,
                .83f,
                .67f,
                .7f,
                .85f,
                .5f,
                .92f,
                .3f,
                .85f,
                .17f,
                .67f,
                .28f,
                .38f,
                .38f,
                .54f,
                .5f,
                .1f,
                closed = true,
                round = true,
            )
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
        Glyph.Rotate -> rotate()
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
        Glyph.External -> {
            // An arrow leaving up and to the right: opens outside the app.
            line(.2f, .8f, .8f, .2f)
            polyline(.4f, .2f, .8f, .2f, .8f, .6f)
        }
        Glyph.Hammer -> hammer()
        Glyph.Star -> star()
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
    val startAngle = -50f
    scope.drawArc(
        color,
        startAngle = startAngle,
        sweepAngle = 280f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = size(.68f, .68f),
        style = stroke,
    )
    val angle = radians(startAngle)
    val tip = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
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
    fill(starPath(at(.5f, .54f), outer = side * .46f, inner = side * .19f))
}

/**
 * A five-pointed star around [center], its points [outer] from the centre and the notches between
 * them [inner], turned by [tilt] radians from point-up. Shared by the star glyph and [StarRow].
 */
internal fun starPath(
    center: Offset,
    outer: Float,
    inner: Float,
    tilt: Double = 0.0,
) =
    Path().apply {
        repeat(10) { corner ->
            val angle = -PI / 2 + corner * PI / 5 + tilt
            val reach = if (corner % 2 == 0) outer else inner
            val x = center.x + cos(angle).toFloat() * reach
            val y = center.y + sin(angle).toFloat() * reach
            if (corner == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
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

/** One shared heart silhouette, so selected and unselected states have identical geometry. */
private fun GlyphPen.heart(filled: Boolean) {
    val path =
        Path().apply {
            moveTo(at(.5f, .88f).x, at(.5f, .88f).y)
            val a = at(.07f, .53f)
            val b = at(.02f, .12f)
            val c = at(.3f, .14f)
            cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
            val d = at(.42f, .14f)
            val e = at(.5f, .28f)
            cubicTo(d.x, d.y, e.x, e.y, e.x, e.y)
            val f = at(.58f, .14f)
            val g = at(.7f, .14f)
            cubicTo(e.x, e.y, f.x, f.y, g.x, g.y)
            val h = at(.98f, .12f)
            val i = at(.93f, .53f)
            val j = at(.5f, .88f)
            cubicTo(h.x, h.y, i.x, i.y, j.x, j.y)
            close()
        }
    if (filled) fill(path)
    else scope.drawPath(path, color, style = Stroke(size(.09f, .09f).width, cap = StrokeCap.Round))
}
