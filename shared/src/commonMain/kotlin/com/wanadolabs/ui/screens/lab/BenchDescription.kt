package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.bench.hasPartsStorage
import com.wanadolabs.ui.bench.homes
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.bench_described
import wanadolabs.shared.generated.resources.bench_described_empty
import wanadolabs.shared.generated.resources.bench_described_rack

/** The parts a screen reader names: those out on the bench, and those waiting in the rack. */
private data class BenchParts(
    val placed: List<Pair<String, Int>>,
    val rack: List<Pair<String, Int>>?,
)

/**
 * Each part's name as its tag shows it (without its value when the lab hides values), with how many
 * of it there are, in the order they first appear.
 */
private fun LabSession.named(parts: List<Part>): List<Pair<String, Int>> =
    parts.map { renderer.tagName(it, lab.hideValues) }.groupingBy { it }.eachCount().toList()

private fun LabSession.benchParts(): BenchParts =
    BenchParts(
        named(runner.scene.parts.filter { !it.inTray }),
        if (hasPartsStorage(this)) named(homes(this).filter { it.inTray }) else null,
    )

/**
 * What a screen reader hears for the bench, which is drawn rather than built from components: the
 * parts on it and the parts in its rack ("Bench: Battery, Breadboard, Resistor 470 Ω. Parts rack:
 * Jumper (3), LED."). It follows the bench as parts move, without recomposing every frame.
 */
@Composable
internal fun benchDescription(session: LabSession): String {
    val parts by
        produceState(session.benchParts(), session) {
            snapshotFlow {
                session.frame
                session.benchParts()
            }
                .collect { value = it }
        }
    val empty = stringResource(Res.string.bench_described_empty)
    fun list(names: List<Pair<String, Int>>): String =
        if (names.isEmpty()) empty
        else
            names.joinToString(", ") { (name, n) ->
                if (n == 1) name else "$name ($n)"
            }
    val placed = list(parts.placed)
    val rack = parts.rack
    return if (rack == null) stringResource(Res.string.bench_described, placed)
    else stringResource(Res.string.bench_described_rack, placed, list(rack))
}
