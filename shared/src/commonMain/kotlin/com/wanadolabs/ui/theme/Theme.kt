package com.wanadolabs.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Colour tokens. Roles, so every screen uses them the same way:
 * - Page background: `paper`. Cards and rows: `surface` with a `line` hairline. Quiet fills: `canvasWarm`, `paper2`.
 * - Primary action: `forest` face, `forestEdge` lower edge. Destructive action: `brandDark`.
 * - Text: `ink`, then `ink2` for secondary, `muted` for captions and labels.
 * - Accents with a meaning: `glow`/`star` progress and reward, `electricDark` tools and hints, `goodLight` success, `bad` danger.
 */
object Ink {
    // Sunny workshop palette: warm cream and cocoa as the canvas, deep forest for actions, and coral,
    // aqua, marigold and garden green kept for game-state accents.
    val brand = Color(0xFFF27E68)       // coral accent
    val brandLight = Color(0xFFFFDED2)
    val brandDark = Color(0xFFAA4E40)
    val electric = Color(0xFF35BDB9)    // aqua: tools, signals, interactive technical moments
    val electricDark = Color(0xFF117773)
    val forest = Color(0xFF234B40)
    val forestEdge = Color(0xFF16332B)
    val lcd = Color(0xFFE5EDCF)        // backlit instrument display
    val glow = Color(0xFFF6C94C)        // marigold: progress and celebration
    val glowDark = Color(0xFFB77A17)
    val mint = Color(0xFF78C79B)        // garden green: healthy / completed
    val mintDark = Color(0xFF347A55)
    val apricot = Color(0xFFFFA85C)
    val pop = Color(0xFFF47D9C)
    val ink = Color(0xFF40372E)         // cocoa rather than blue-black
    val ink2 = Color(0xFF66584B)
    val night = Color(0xFF3D443E)       // workshop charcoal, reserved for physical lab chrome
    val nightRaised = Color(0xFF535D54)
    val nightLine = Color(0xFF768173)
    val canvas = Color(0xFFFFF0C8)
    val canvasWarm = Color(0xFFF8F1E3)
    val surface = Color(0xFFFFFDF8)
    val surfaceMuted = Color(0xFFF6E3B7)
    val surfaceLine = Color(0xFFE3C887)
    val navy = Color(0xFF3C514C)
    val muted = Color(0xFF796D5E)
    val line = Color(0xFFD9CDB7)
    val paper2 = Color(0xFFFFEDC9)
    val paper = Color(0xFFFFFCF3)
    val good = Color(0xFF52B878)
    val goodLight = Color(0xFFBEEBCF)
    val warn = Color(0xFFEEA149)
    val bad = Color(0xFFE56D5E)
    val badLight = Color(0xFFFFB9AF)
    val star = Color(0xFFF6C94C)
}

/** Typefaces. They start as system fonts and are replaced by InstallBundledFonts once the font files are added. */
object Fonts {
    var display: FontFamily = FontFamily.Default
    var body: FontFamily = FontFamily.Default
    var readout: FontFamily = FontFamily.Monospace
    var mono: FontFamily = FontFamily.Monospace
}

object Type {
    val displayXl get() = TextStyle(fontFamily = Fonts.display, fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.01).em)
    val displayLg get() = TextStyle(fontFamily = Fonts.display, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.01).em)
    val title get() = TextStyle(fontFamily = Fonts.display, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
    val button get() = TextStyle(fontFamily = Fonts.display, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold)
    val body get() = TextStyle(fontFamily = Fonts.body, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
    val bodyStrong get() = TextStyle(fontFamily = Fonts.body, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val bubble get() = TextStyle(fontFamily = Fonts.body, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val caption get() = TextStyle(fontFamily = Fonts.body, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val label get() = TextStyle(fontFamily = Fonts.body, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.em)
    val reading get() = TextStyle(fontFamily = Fonts.readout, fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    /** Any number that changes or sits in a column (lab numbers, XP, stars, counts): equal-width digits. */
    val number get() = TextStyle(fontFamily = Fonts.display, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    val formula get() = TextStyle(fontFamily = Fonts.mono, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

/**
 * The spacing scale. Every padding, margin and gap in app chrome comes from here, so every screen has
 * the same rhythm. Use the named roles first; fall back to the raw steps only inside a component.
 * Drawing code on the bench (renderers, BenchView) works in millimetres and is exempt.
 */
object Space {
    // Raw steps, on a 4dp grid.
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** Left and right margin of every full screen. */
    val screen = xl
    /** Space above a screen's content, below the safe area. */
    val screenTop = lg
    /** Between the sections of a screen (header, cards, lists). */
    val section = xxl
    /** Between a section heading and its content, and between stacked rows or cards in a list. */
    val stack = sm
    /** Inside a card or panel. */
    val card = lg
    /** Inside a large hero card (onboarding, home's next lab). */
    val cardLg = xxl
    /** Horizontal and vertical padding of a list row (settings, lab options, chapter labs). */
    val rowH = lg
    val rowV = md
    /** Between items sitting side by side (icon and text, two buttons). */
    val inline = md
    /** Gap between the safe area and floating HUD on the bench (top bar, corner buttons). */
    val hud = sm
}

/** Stroke widths. Cards and rows are separated by a hairline border, never a drop shadow. */
object Border {
    val hairline = 1.dp
    val outline = 1.5.dp
    /** How far the darker lower edge of a PushButton shows beneath its face. */
    val buttonEdge = 5.dp
    val buttonPress = 3.dp
}

object Dim {
    /** Small things: chips' inner boxes, formula boxes, list rows inside a group. */
    val radiusSm = 10.dp
    /** Buttons, grouped lists, inputs. */
    val radiusMd = 18.dp
    /** Cards and panels. */
    val radiusCard = 22.dp
    /** Dialogs, sheets and the large hero card. */
    val radiusLg = 28.dp
    /** Minimum height of a tappable list row. */
    val row = 56.dp
    val tray = 88.dp
    val touch = 44.dp
    /** Minimum hit target for a standalone icon button (Material: 48dp, Apple HIG: 44pt) — bigger than SPEC.md's 42dp. */
    val iconButton = 48.dp
}

/**
 * Elevation per SPEC.md section 15. `raised` is for things resting on the paper (the pocket meter, cards);
 * `floating` is for things hovering over the bench (speech bubble, detail panel, dialogs).
 */
fun Modifier.raisedShadow(shape: Shape = RoundedCornerShape(Dim.radiusMd)): Modifier =
    shadow(6.dp, shape, ambientColor = Ink.ink.copy(alpha = 0.18f), spotColor = Ink.ink.copy(alpha = 0.18f))

fun Modifier.floatingShadow(shape: Shape = RoundedCornerShape(Dim.radiusLg)): Modifier =
    shadow(18.dp, shape, ambientColor = Ink.ink.copy(alpha = 0.45f), spotColor = Ink.ink.copy(alpha = 0.45f))
