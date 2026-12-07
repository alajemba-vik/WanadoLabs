package com.wanadolabs.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink

/**
 * Icons drawn with strokes rather than Unicode glyphs, so they render crisp and identical on every
 * platform. Each one's drawing is in GlyphShapes.kt.
 */
enum class Glyph {
    Back,
    Close,
    Restart,
    Undo,
    More,
    // The desktop sidebar's toggle: three lines
    Menu,
    Profile,
    Settings,
    ChevronDown,
    ChevronRight,
    Home,
    Pencil,
    Rotate,
    ZoomOut,
    ZoomIn,
    // Stats and settings
    Hammer,
    Star,
    Sparkle,
    Tag,
    Vibrate,
    Motion,
    Check,
    SignOut,
    // Camera
    Frame,
    Expand,
    // A link that leaves the app
    External,
    // Play a lab: a triangle in a ring
    Play,
    // A password field's show and hide
    Eye,
    EyeOff,
    Community,
    Trophy,
    Bell,
    Bookmark,
    Heart,
    HeartFilled,
    Share,
    Flask,
    Search,
    Bolt,
    Flame,
    Atom,
    Magnet,
    Chip,
    Rocket,
    Prism,
}

/**
 * A [Glyph] on its own, for rows and accordions. [rotation] turns it, e.g. 180 for an open
 * accordion.
 */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    size: Dp = Dim.icon,
    color: Color = Ink.brand,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
) {
    // Offscreen, so a glyph's holes (the gear's hub) clear to the background.
    Canvas(
        modifier.size(size).graphicsLayer {
            rotationZ = rotation
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        drawGlyph(glyph, color, hole = null)
    }
}

/** A glyph inside a line of small text: a pill's star, a link's arrow. */
internal val INLINE_GLYPH = Dim.iconSm * .75f

/**
 * Draws [glyph] in [color]. Its holes are painted [hole] when the background is known (a filled
 * button), or cleared to transparent when [hole] is null (the layer must then be offscreen).
 */
internal fun DrawScope.drawGlyph(
    glyph: Glyph,
    color: Color,
    hole: Color?,
) {
    GlyphPen(this, color, hole, size.minDimension, weightOf(glyph)).draw(glyph)
}

/**
 * Line width as a share of the glyph's side. The small utility icons are optically lighter than
 * navigation symbols: at the regular weight Restart and the zooms look stamped into their round
 * buttons instead of quietly available.
 */
private fun weightOf(glyph: Glyph): Float =
    when (glyph) {
        Glyph.Restart,
        Glyph.ZoomOut,
        Glyph.ZoomIn -> LIGHT_WEIGHT
        Glyph.Home,
        Glyph.Community,
        Glyph.Trophy,
        Glyph.Profile,
        Glyph.Bell,
        Glyph.Bookmark,
        Glyph.Share,
        Glyph.Search,
        Glyph.Back,
        Glyph.Close,
        Glyph.Menu,
        Glyph.ChevronDown,
        Glyph.ChevronRight -> NAV_WEIGHT
        Glyph.Eye,
        Glyph.EyeOff -> EYE_WEIGHT
        else -> REGULAR_WEIGHT
    }

private const val NAV_WEIGHT = .072f
private const val REGULAR_WEIGHT = .13f
private const val LIGHT_WEIGHT = .105f
private const val EYE_WEIGHT = .09f
