package com.wanadolabs.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.isWeb
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.WorkshopSwitch
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.koin.compose.viewmodel.koinViewModel

/**
 * A real settings home lets learners shape the coaching instead of hiding preferences in lab
 * chrome.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The about card is the rail on a desktop and on a phone held sideways, so the switches keep
    // the main column.
    val wide = LocalExpanded.current || LocalSideways.current
    WorkshopPage(
        maxWidth = 680.dp,
        header = { WorkshopHeader("Settings", onBack) },
        aside = if (wide) ({ AboutCard() }) else null,
    ) {
        SettingsGroup("Guidance") {
            SettingRow(
                null,
                Ink.brand,
                "Show Puff-Puff",
                "Your lab guide explains each step.",
                state.puffPuffOn,
                onClick = viewModel::togglePuffPuff,
            )
            SettingDivider()
            SettingRow(
                Glyph.Sparkle,
                Ink.glowDark,
                "Introduce new controls",
                "Puff-Puff shows a control the first time it appears.",
                state.walkthroughsOn,
                enabled = state.puffPuffOn,
                onClick = viewModel::toggleWalkthroughs,
            )
        }
        SettingsGroup("Lab bench") {
            SettingRow(
                Glyph.Tag,
                Ink.electricDark,
                "Label components",
                "Names like \"LED\" or \"Resistor\" on the bench.",
                state.namesOn,
                onClick = viewModel::toggleNames,
            )
            // A browser has nothing to vibrate, so the switch only appears on phones.
            if (!isWeb) {
                SettingDivider()
                SettingRow(
                    Glyph.Vibrate,
                    Ink.mintDark,
                    "Haptic feedback",
                    "Feel connections and dial clicks.",
                    state.hapticsOn,
                    onClick = viewModel::toggleHaptics,
                )
            }
        }
        SettingsGroup("Accessibility") {
            SettingRow(
                Glyph.Motion,
                Ink.ink2,
                "Reduce motion",
                "Still illustrations and simpler transitions.",
                state.reduceMotion,
                onClick = viewModel::toggleReduceMotion,
            )
        }
        // Signing out changes where a learner's saved labs live, so it belongs with account
        // preferences rather than beside the profile summary.
        state.signedInAs?.let { email ->
            SettingsGroup("Account") {
                // Who is signed in is information, not a setting, so it has no switch. Signing out
                // is an
                // action row in the same group: full width, no chevron, in the destructive colour.
                SettingInfoRow(Glyph.Profile, Ink.mintDark, "Signed in", email)
                SettingDivider()
                SettingActionRow(Glyph.SignOut, "Sign out", viewModel::signOut)
            }
        }
        if (!wide) AboutCard()
    }
}

/** What the app is and how it is made: the same code on Android, iOS and the web. */
@Composable
private fun AboutCard() {
    WorkshopCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                PuffPortrait(Modifier.size(36.dp))
                Txt("About WanadoLabs", Type.bodyStrong)
            }
            Txt(
                "A pocket workshop for learning electronics and PC building by doing: real parts, real mistakes, nothing to buy or break.",
                Type.caption,
                Ink.ink2,
            )
            Txt(
                "Built once with Kotlin Multiplatform and Compose Multiplatform. The same app runs on Android, iOS and the web.",
                Type.caption,
                Ink.ink2,
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Txt(title.uppercase(), Type.caption, Ink.muted, Modifier.padding(start = Space.xs))
        Column(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(Ink.surface)
                .border(Border.hairline, Ink.line, shape),
            content = content,
        )
    }
}

@Composable
private fun SettingDivider() =
    Box(
        Modifier.fillMaxWidth()
            .padding(start = Space.xl)
            .height(Border.hairline)
            .background(Ink.line.copy(alpha = .65f))
    )

@Composable
private fun SettingRow(
    icon: Glyph?,
    accent: androidx.compose.ui.graphics.Color,
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(Ink.surface)
            .then(if (enabled) Modifier else Modifier.alpha(.45f))
            // A real switch to screen readers: its role and on/off state are announced, not just
            // its text.
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { onClick() },
            )
            .heightIn(min = Dim.row)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            Modifier.size(30.dp)
                .clip(RoundedCornerShape(Dim.radiusSm))
                .background(accent.copy(alpha = .14f)),
            contentAlignment = Alignment.Center,
        ) {
            if (icon == null) PuffPortrait(Modifier.size(25.dp)) else GlyphIcon(icon, 16.dp, accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(title, Type.bodyStrong)
            // Never cut a description short; the card grows to fit it.
            if (detail.isNotBlank()) Txt(detail, Type.caption, Ink.muted)
        }
        WorkshopSwitch(checked && enabled)
    }
}

@Composable
private fun SettingIcon(icon: Glyph, accent: androidx.compose.ui.graphics.Color) =
    Box(
        Modifier.size(30.dp)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .background(accent.copy(alpha = .14f)),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(icon, 16.dp, accent)
    }

/** A row that only shows something, like the signed-in account. */
@Composable
private fun SettingInfoRow(
    icon: Glyph,
    accent: androidx.compose.ui.graphics.Color,
    title: String,
    detail: String,
) {
    Row(
        Modifier.fillMaxWidth().background(Ink.surface).padding(Space.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SettingIcon(icon, accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(title, Type.bodyStrong)
            Txt(detail, Type.caption, Ink.muted)
        }
    }
}

/** An action in a settings group: the whole row is the button. Actions get no chevron. */
@Composable
private fun SettingActionRow(icon: Glyph, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Dim.row)
            .background(Ink.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SettingIcon(icon, Ink.brandDark)
        Txt(title, Type.bodyStrong, Ink.brandDark, Modifier.weight(1f))
    }
}
