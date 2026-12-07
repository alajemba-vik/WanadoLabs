package com.wanadolabs.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 * - Page background: `paper`. Cards and rows: `surface` with a `cardLine` hairline. Quiet fills:
 *   `canvasWarm`, `surfaceMuted`.
 * - Primary action: `apricot` face, `apricotDark` lower edge. Destructive action: `brandDark`.
 * - Interactive ink (links, icons, secondary buttons): `brand`.
 * - Text: `ink`, then `ink2` for secondary, `muted` for captions and labels.
 * - Accents with a meaning: `glow` progress and reward, `electricDark` tools and hints.
 * - A selected or next item in a list (the sidebar, lab tiles, a chapter's next lab):
 *   `selectedFill` with a `selectedLine` edge.
 * - Lilac tint for panels and badges, including a chapter's up-next badge and Lab Studio's open
 *   saved lab: `brandLight`.
 * - `goodLight` says "done", including Lab Studio's note that a new lab is ready to preview.
 * - Error text: `bad`, except My labs' sync error, which is `brandDark` on Home and in Lab Studio.
 * - A destructive button (one that can't be undone): `badDark`.
 * - Workshop tints: `canvasWarm` for Electronics, `mintLight` for PC Hardware, `surfaceMuted` for a
 *   workshop this app version doesn't know.
 */
object Ink {
    // A quiet paper field lets the lilac objects, amber glass and mint casings do the expressive
    // work.
    val brand = Color(0xFF6547A8) // plum accent and primary interactive ink
    val brandLight = Color(0xFFE5D6F7)
    val brandDark = Color(0xFF4A347C)
    val electricDark = Color(0xFF5B4389) // technical moments: tools, hints, documentation links
    val lcd = Color(0xFFF5F0C8) // backlit instrument display
    val glow = Color(0xFFFFC477) // warm illumination, progress and reward
    val glowDark = Color(0xFFC98D51)
    val mint = Color(0xFF8ECAB4)
    val mintDark = Color(0xFF3C7364)
    // The hardware workshop's tint, cooler than goodLight so it never reads as "done".
    val mintLight = Color(0xFFDDEFEA)
    val apricot = glow // the primary button's face
    val apricotDark = glowDark
    val pop = Color(0xFFE78BA8)
    val ink = Color(0xFF30254B)
    val ink2 = Color(0xFF514561)
    val night = ink // physical lab chrome remains purposefully dark
    val nightLine = Color(0xFF7C728C)
    // Drag handles and resize grips: findable, but quieter than any action.
    val handle = Color(0xFF9589A6)
    val canvasWarm = Color(0xFFFFE6C1)
    val surface = Color(0xFFFFFDFA)
    val surfaceMuted = Color(0xFFF0E9F5)
    val surfaceLine = Color(0xFFD9CBEA)
    val muted = Color(0xFF62596F)
    val line = Color(0xFFE1DCE6)
    val paper = Color(0xFFFAF8F4)
    val goodLight = Color(0xFFDAEEE4)
    val bad = Color(0xFFC65D68)
    val badLight = Color(0xFFF9CCD1)
    // The face of a destructive button (Reset, Delete): the error red, deep enough for white text.
    val badDark = Color(0xFF9A3A44)

    // Semantic tints, so the same idea always has the same strength.
    /** The hairline around a card. */
    val cardLine = line.copy(alpha = .72f)
    /** A hairline between rows inside a card or group. */
    val divider = line.copy(alpha = .65f)
    /** Fill and edge of a selected or next item in a list. */
    val selectedFill = brandLight.copy(alpha = .6f)
    val selectedLine = brand.copy(alpha = .45f)
    /** The outline of a secondary button. */
    val quietLine = brand.copy(alpha = .55f)
    /** The red, green and blue channels of an RGB LED in the reading. */
    val channelRed = Color(0xFF9A383D)
    val channelGreen = Color(0xFF28664B)
    val channelBlue = Color(0xFF355693)
}

/**
 * Typefaces. They start as system fonts and are replaced by InstallBundledFonts once the font files
 * are added. They are snapshot state: on the web a bundled font arrives a moment after the first
 * frame, and every text drawn before then has to redraw with it. As plain fields, the first visit
 * showed shapes without words until something else happened to redraw the page.
 */
object Fonts {
    var display: FontFamily by mutableStateOf(FontFamily.Default)
    var body: FontFamily by mutableStateOf(FontFamily.Default)
    var readout: FontFamily by mutableStateOf(FontFamily.Monospace)
    var mono: FontFamily by mutableStateOf(FontFamily.Monospace)
}

object Type {
    val displayXl
        get() =
            TextStyle(
                fontFamily = Fonts.display,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.01).em,
            )

    val displayLg
        get() =
            TextStyle(
                fontFamily = Fonts.display,
                fontSize = 26.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.01).em,
            )

    val title
        get() =
            TextStyle(
                fontFamily = Fonts.display,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
            )

    val button
        get() =
            TextStyle(
                fontFamily = Fonts.display,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )

    val body
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Normal,
            )

    val bodyStrong
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )

    val bubble
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
            )

    val caption
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            )

    /**
     * Caption-sized words as strong as a button's, for small text actions. Keeps [bodyStrong]'s
     * line height, so a row of them sits like a row of buttons.
     */
    val captionStrong
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 13.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )

    /** The labels under the phone's navigation bar icons: five must fit across a phone. */
    val navLabel
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
            )

    val label
        get() =
            TextStyle(
                fontFamily = Fonts.body,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.em,
            )

    /**
     * Any number that changes or sits in a column (lab numbers, XP, stars, counts): equal-width
     * digits. Small numbered badges ([com.wanadolabs.ui.components.NumberBadge], Lab Studio's step
     * numbers) use [label] instead.
     */
    val number
        get() =
            TextStyle(
                fontFamily = Fonts.display,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            )

    val formula
        get() =
            TextStyle(
                fontFamily = Fonts.mono,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            )
}

/**
 * The spacing scale. Every padding, margin and gap in app chrome comes from here, so every screen
 * has the same rhythm. Use the named roles first; fall back to the raw steps only inside a
 * component. Drawing code on the bench (renderers, BenchView) works in millimetres and is exempt.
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
    val section = xl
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
    val buttonEdge = 4.dp
    val buttonPress = 3.dp
    /** The ring around a focused or invalid input and a keyboard-focused control. */
    val focus = 2.dp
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
    /**
     * Minimum height of a tappable list row in a grouped list. Compact rows inside a card are the
     * exception: a chapter's lab rows are at least 48dp, padded [Space.md] by [Space.sm], and
     * Profile's workshop progress rows are padded [Space.rowH] by [Space.sm].
     */
    val row = 56.dp
    /** Depth of the bench's parts rack. */
    val tray = 80.dp
    /**
     * How much bigger the lab's floating chrome (the parts rack, the reading, the guide card and
     * the tucked Puff-Puff) is on a wide screen, where the default sizes read as tiny beside a big
     * bench.
     */
    const val LAB_CHROME_WIDE = 1.15f
    /**
     * How much bigger a dialog is drawn on a desktop (its width, words, buttons and margins), where
     * the default size read as small in a browser window. The same step as [LAB_CHROME_WIDE].
     */
    const val DIALOG_WIDE = LAB_CHROME_WIDE
    /** Minimum hit target of any control (Apple HIG: 44pt). */
    val touch = 44.dp
    /** Minimum hit target for a standalone icon button (Material: 48dp). */
    val iconButton = 48.dp
    /** Icon sizes: inline with a caption, in a row or button, and the tinted tile behind one. */
    val iconSm = 16.dp
    val icon = 20.dp
    val iconTile = 30.dp
}

/**
 * The two shadows, for things lifted off what they cover (cards resting on the paper have none,
 * only a hairline). `raised` is a little above the bench (the guide card and its tuck, a part's
 * spotlight); `floating` is the highest layer (the end-of-lab result sheet).
 */
fun Modifier.raisedShadow(shape: Shape = RoundedCornerShape(Dim.radiusMd)): Modifier =
    shadow(
        6.dp,
        shape,
        ambientColor = Ink.ink.copy(alpha = 0.18f),
        spotColor = Ink.ink.copy(alpha = 0.18f),
    )

fun Modifier.floatingShadow(shape: Shape = RoundedCornerShape(Dim.radiusLg)): Modifier =
    shadow(
        18.dp,
        shape,
        ambientColor = Ink.ink.copy(alpha = 0.45f),
        spotColor = Ink.ink.copy(alpha = 0.45f),
    )
