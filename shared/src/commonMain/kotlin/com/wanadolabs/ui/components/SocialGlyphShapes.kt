package com.wanadolabs.ui.components

import androidx.compose.ui.graphics.drawscope.rotate

/*
 * The glyphs of the social pages (Community, challenges, leagues, the library and activity) and
 * the league emblems, drawn like every other glyph: see [GlyphPen].
 */

/** A globe: the world of other learners' labs. */
internal fun GlyphPen.globe() {
    ring(.37f, .5f, .5f)
    line(.15f, .5f, .85f, .5f, width = .08f)
    polyline(.5f, .13f, .32f, .31f, .28f, .5f, .32f, .69f, .5f, .87f, round = true)
    polyline(.5f, .13f, .68f, .31f, .72f, .5f, .68f, .69f, .5f, .87f, round = true)
}

/** A trophy cup on a stand: challenges. */
internal fun GlyphPen.trophy() {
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

/** A bell: activity. */
internal fun GlyphPen.bell() {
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

/** A bookmark ribbon: the library. */
internal fun GlyphPen.bookmark() {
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
}

/** Three rings joined by two lines: share a link. */
internal fun GlyphPen.share() {
    ring(.11f, .72f, .18f)
    ring(.11f, .27f, .5f)
    ring(.11f, .72f, .82f)
    line(.36f, .44f, .62f, .24f)
    line(.36f, .56f, .62f, .76f)
}

/** A lab flask: Lab Studio. */
internal fun GlyphPen.flask() {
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

/** An atom: a league emblem. */
internal fun GlyphPen.atom() {
    repeat(3) { axis ->
        scope.rotate(axis * 60f, at(.5f, .5f)) {
            drawOval(
                this@atom.color,
                at(.12f, .33f),
                this@atom.size(.76f, .34f),
                style = stroke,
            )
        }
    }
    dot(.08f, .5f, .5f)
}

/** A horseshoe magnet: a league emblem. */
internal fun GlyphPen.magnet() {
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

/** A chip with pins: a league emblem. */
internal fun GlyphPen.chip() {
    frame(.27f, .27f, .46f, .46f, .07f, .09f)
    for (p in listOf(.34f, .5f, .66f)) {
        line(p, .13f, p, .26f)
        line(p, .74f, p, .87f)
        line(.13f, p, .26f, p)
        line(.74f, p, .87f, p)
    }
}

/** A rocket: a league emblem. */
internal fun GlyphPen.rocket() {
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

/** A prism: a league emblem. */
internal fun GlyphPen.prism() {
    polyline(.45f, .15f, .12f, .77f, .82f, .77f, .45f, .15f, closed = true, round = true)
    line(.05f, .48f, .37f, .52f, width = .07f)
    line(.37f, .52f, .93f, .37f, width = .07f)
    line(.37f, .52f, .93f, .59f, width = .07f)
}

/** A lightning bolt: XP, and a league emblem. */
internal fun GlyphPen.bolt() {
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
}

/** A flame: a day streak. */
internal fun GlyphPen.flame() {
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
}
