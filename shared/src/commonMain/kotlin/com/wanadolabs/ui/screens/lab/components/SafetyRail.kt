package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyKind
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.safety_battery_connected
import wanadolabs.shared.generated.resources.safety_battery_disconnected
import wanadolabs.shared.generated.resources.safety_disconnect_battery
import wanadolabs.shared.generated.resources.safety_disconnect_mains
import wanadolabs.shared.generated.resources.safety_install_psu
import wanadolabs.shared.generated.resources.safety_mains_connected
import wanadolabs.shared.generated.resources.safety_mains_disconnected
import wanadolabs.shared.generated.resources.safety_meter_power_off
import wanadolabs.shared.generated.resources.safety_offer
import wanadolabs.shared.generated.resources.safety_pc_running
import wanadolabs.shared.generated.resources.safety_reconnect
import wanadolabs.shared.generated.resources.safety_shut_down
import wanadolabs.shared.generated.resources.safety_shut_down_first
import wanadolabs.shared.generated.resources.safety_unplug
import wanadolabs.shared.generated.resources.safety_unsupported
import wanadolabs.shared.generated.resources.safety_wire_first

/**
 * Safety feedback remains visible even when Puff-Puff, the guide or motion is disabled. While the
 * learner hasn't done the workshop's safety lab, a refusal offers it ([onTakeSafetyLab]).
 */
@Composable
internal fun SafetyRail(
    session: LabSession,
    power: BenchPower,
    problem: SafetyProblem?,
    onTakeSafetyLab: (() -> Unit)? = null,
) {
    val isolated = power.state == SupplyState.ISOLATED
    val accent = if (isolated) Ink.mint else Ink.glow
    // A status pill centred under the lab's top bar, as a status chip or snackbar sits, rather
    // than a strip across the whole window; a refusal under it rounds it into a small card.
    val shape = if (problem == null) CircleShape else RoundedCornerShape(Dim.radiusMd)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = RAIL_MAX)
                .clip(shape)
                .background(Ink.night)
                .padding(horizontal = Space.md, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(if (isolated) Glyph.Check else Glyph.Bolt, Dim.iconSm, accent)
                Txt(
                    stringResource(power.label),
                    Type.captionStrong,
                    accent,
                    Modifier.weight(1f, fill = false),
                )
                if (power.kind == SupplyKind.MAINS && !session.arranging) {
                    val command = power.nextCommand
                    LinkButton(
                        stringResource(command.label),
                        { session.power(command) },
                        color = Ink.paper,
                        style = Type.captionStrong,
                    )
                }
            }
            problem?.let {
                Txt(
                    stringResource(it.label),
                    Type.caption,
                    // The refusal in the "bad" colour; its light tint, since Ink.bad itself is too
                    // dark
                    // to read on the rail's night background (3.5:1).
                    Ink.badLight,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                onTakeSafetyLab?.let { take ->
                    LinkButton(
                        stringResource(Res.string.safety_offer),
                        take,
                        color = Ink.paper,
                        style = Type.captionStrong,
                        trailing = Glyph.ChevronRight,
                    )
                }
            }
        }
    }
}

/** The widest the status pill grows, so a refusal wraps instead of crossing a desktop window. */
private val RAIL_MAX = 560.dp

private val BenchPower.label: StringResource
    get() =
        when (kind) {
            SupplyKind.BATTERY ->
                if (state == SupplyState.ISOLATED) Res.string.safety_battery_disconnected
                else Res.string.safety_battery_connected
            SupplyKind.MAINS ->
                when (state) {
                    SupplyState.ISOLATED -> Res.string.safety_mains_disconnected
                    SupplyState.CONNECTED -> Res.string.safety_mains_connected
                    SupplyState.RUNNING -> Res.string.safety_pc_running
                }
        }

private val BenchPower.nextCommand: PowerCommand
    get() =
        when (state) {
            SupplyState.RUNNING -> PowerCommand.SHUT_DOWN
            SupplyState.CONNECTED -> PowerCommand.DISCONNECT
            SupplyState.ISOLATED -> PowerCommand.CONNECT
        }

private val PowerCommand.label: StringResource
    get() =
        when (this) {
            PowerCommand.SHUT_DOWN -> Res.string.safety_shut_down
            PowerCommand.DISCONNECT -> Res.string.safety_unplug
            PowerCommand.CONNECT -> Res.string.safety_reconnect
        }

private val SafetyProblem.label: StringResource
    get() =
        when (this) {
            SafetyProblem.DISCONNECT_BATTERY -> Res.string.safety_disconnect_battery
            SafetyProblem.WIRE_BEFORE_BATTERY -> Res.string.safety_wire_first
            SafetyProblem.METER_POWER_OFF -> Res.string.safety_meter_power_off
            SafetyProblem.SHUT_DOWN_PC -> Res.string.safety_shut_down_first
            SafetyProblem.DISCONNECT_MAINS -> Res.string.safety_disconnect_mains
            SafetyProblem.INSTALL_PSU -> Res.string.safety_install_psu
            SafetyProblem.UNSUPPORTED_POWER_CONTROL -> Res.string.safety_unsupported
        }
