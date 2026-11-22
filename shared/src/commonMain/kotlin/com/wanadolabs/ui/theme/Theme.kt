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

/** Colour tokens. See SPEC.md section 15. */
object Ink {
    // Sunny workshop palette — drawn from the supplied game references. It uses warm cream and cocoa
    // as the canvas, with coral, aqua, marigold and garden green as purposeful game-state accents.
    // This avoids the cold neon/navy language that made the app feel like a generic tech dashboard.
    val brand = Color(0xFFF27E68)       // coral: primary actions and a friendly sense of motion
    val brandLight = Color(0xFFFFDED2)
    val brandDark = Color(0xFFAA4E40)
    val electric = Color(0xFF35BDB9)    // aqua: tools, signals, interactive technical moments
    val electricDark = Color(0xFF117773)
    val forest = Color(0xFF234B40)
    val forestEdge = Color(0xFF16332B)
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
    val reading get() = TextStyle(fontFamily = Fonts.readout, fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
    val formula get() = TextStyle(fontFamily = Fonts.mono, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

object Dim {
    val radiusSm = 10.dp
    val radiusMd = 18.dp
    val radiusLg = 28.dp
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
