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
    // The product is a workshop, not a white productivity dashboard. These dark layers create a
    // tangible, night-time "mission control" shell while the actual workbench can stay physical.
    // Ink-and-amethyst is the product's recognizable workshop signature. Cyan is kept out of the
    // primary system: it made neutral surfaces read like a generic generated "future app".
    val brand = Color(0xFF7657C8)
    val brandLight = Color(0xFFE9E1FF)
    val brandDark = Color(0xFF4C318F)
    val electric = Color(0xFFB99BFF)
    val glow = Color(0xFFD5C5FF)
    val mint = Color(0xFFC4F1E1)
    val pop = Color(0xFFFF6CA8)
    val ink = Color(0xFF0A1020)
    val ink2 = Color(0xFF202A45)
    val night = Color(0xFF111A31)
    val nightRaised = Color(0xFF1A2644)
    val nightLine = Color(0xFF31415F)
    // Daylight workshop surfaces: the navigation/product shell should feel like a well-made field
    // notebook, not a generic dark dashboard. Ink remains reserved for text, tools and the bench tray.
    val canvas = Color(0xFFF5F0E6)
    val canvasWarm = Color(0xFFFFF9EF)
    val surface = Color(0xFFFFFCF7)
    val surfaceMuted = Color(0xFFECE4D7)
    val surfaceLine = Color(0xFFD8CCBA)
    val navy = Color(0xFF243651)
    val muted = Color(0xFF5B6480)
    val line = Color(0xFFC9D0E3)
    val paper2 = Color(0xFFE6EAF5)
    val paper = Color(0xFFF7F8FE)
    val good = Color(0xFF12A56B)
    val goodLight = Color(0xFF9EEBB5)
    val warn = Color(0xFFF08A1D)
    val bad = Color(0xFFE5334B)
    val badLight = Color(0xFFFFB3BE)
    val star = Color(0xFFFFC83D)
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
    val topBar = 52.dp
    val rail = 220.dp
    val tray = 72.dp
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
