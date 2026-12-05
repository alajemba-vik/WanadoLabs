package com.wanadolabs

// This import must match your project's generated resources package. It is
// <rootProject.name lower-cased>.shared.generated.resources (the module that holds this file is
// "shared"). If the build cannot
// find "Res", open any generated file under build/generated/compose/resourceGenerator and copy its
// package.
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.ui.theme.Fonts
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.Font
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.jetbrains_mono
import wanadolabs.shared.generated.resources.onest
import wanadolabs.shared.generated.resources.pixelify_sans
import wanadolabs.shared.generated.resources.sora

/**
 * The only file that touches generated resources. Everything else asks for bundled files through
 * here.
 */
@OptIn(ExperimentalResourceApi::class)
suspend fun bundledBytes(path: String): ByteArray = Res.readBytes(path)

/**
 * Called once at start-up to install the app's typefaces: Sora for display text, Onest for body
 * text, Pixelify Sans for the pocket meter's digits, JetBrains Mono for formulas. Each is a single
 * variable font file referenced at several weights.
 */
@Composable
fun InstallBundledFonts() {
    Fonts.display =
        FontFamily(
            Font(Res.font.sora, FontWeight.SemiBold),
            Font(Res.font.sora, FontWeight.Bold),
            Font(Res.font.sora, FontWeight.ExtraBold),
        )
    Fonts.body =
        FontFamily(
            Font(Res.font.onest, FontWeight.Normal),
            Font(Res.font.onest, FontWeight.Medium),
            Font(Res.font.onest, FontWeight.SemiBold),
            Font(Res.font.onest, FontWeight.Bold),
        )
    Fonts.readout = FontFamily(Font(Res.font.pixelify_sans, FontWeight.Bold))
    Fonts.mono = FontFamily(Font(Res.font.jetbrains_mono, FontWeight.Medium))
}
