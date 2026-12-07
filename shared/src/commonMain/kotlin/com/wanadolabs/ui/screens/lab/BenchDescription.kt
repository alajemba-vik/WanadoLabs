package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.bench.hasPartsStorage
import com.wanadolabs.ui.bench.homes
import org.jetbrains.compose.resources.getString
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.bench_described
import wanadolabs.shared.generated.resources.bench_described_empty
import wanadolabs.shared.generated.resources.bench_described_part
import wanadolabs.shared.generated.resources.bench_described_rack

/**
 * Whether the rack's drawers show their parts' names, the rule the parts rack draws by. Where they
 * don't (a lab that asks which part is which), a screen reader mustn't say them either.
 */
private val LabSession.namesShown: Boolean
    get() = !lab.hideValues || namesOn

/**
 * Each part's name as its tag shows it (without its value when the lab hides values), with how many
 * of it there are, in the order they first appear. Where names are hidden, a part from the rack is
 * "Part 2" by its drawer, on the bench as in the rack, so choices can still be told apart.
 */
private suspend fun LabSession.named(parts: List<Part>, drawers: List<Part>): String {
    if (parts.isEmpty()) return getString(Res.string.bench_described_empty)
    val names = parts.map { part ->
        val drawer = drawers.indexOf(part)
        if (!namesShown && drawer >= 0) getString(Res.string.bench_described_part, drawer + 1)
        else renderer.tagName(part, lab.hideValues)
    }
    return names
        .groupingBy { it }
        .eachCount()
        .entries
        .joinToString(", ") { (name, n) -> if (n == 1) name else "$name ($n)" }
}

/**
 * What a screen reader hears for the bench, which is drawn rather than built from components: the
 * parts on it and the parts in its rack ("Bench: Battery, Breadboard, Resistor 470 Ω. Parts rack:
 * Jumper (3), LED."). It is worked out again only when the parts change, not every frame.
 */
@Composable
internal fun benchDescription(session: LabSession): String {
    val description by
        produceState("", session) {
            snapshotFlow { session.partsKey to session.namesShown }
                .collect {
                    val drawers = homes(session)
                    val placed =
                        session.named(session.runner.scene.parts.filter { !it.inTray }, drawers)
                    value =
                        if (!hasPartsStorage(session)) getString(Res.string.bench_described, placed)
                        else
                            getString(
                                Res.string.bench_described_rack,
                                placed,
                                session.named(drawers.filter { it.inTray }, drawers),
                            )
                }
        }
    return description
}
