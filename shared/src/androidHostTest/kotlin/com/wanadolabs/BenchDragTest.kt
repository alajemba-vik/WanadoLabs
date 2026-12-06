package com.wanadolabs

import androidx.compose.ui.geometry.Size
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.render.HardwareRenderer
import com.wanadolabs.ui.bench.FieldRenderer
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every lab's recorded solution, played by dragging with a mouse (see [BenchHand]): each part is
 * pressed where it shows, carried to its socket and let go. This is what LabFilesTest's replay
 * can't see: a part hidden under another, a drop that lands a hole off, a cable whose far end comes
 * along.
 */
class BenchDragTest {
    private val fields: Map<String, Pair<Field, FieldRenderer>> =
        mapOf(
            ElectronicsField.id to (ElectronicsField to ElectronicsRenderer),
            HardwareField.id to (HardwareField to HardwareRenderer),
        )

    private fun reactions(field: String): Map<String, String> =
        parseJson(TestPacks.current("core", "fields/$field/reactions.json")).members.mapValues {
            it.value.str()
        }

    private fun playAll(dp: Float, screen: Size): List<String> {
        val problems = ArrayList<String>()
        for (file in TestPacks.labFiles()) {
            val lab = parseLab(file.readText())
            val (field, renderer) = fields.getValue(lab.field)
            val labReactions = reactions(lab.field)
            for (version in lab.versions) {
                val hand = BenchHand(lab, field, renderer, labReactions, version, dp, screen)
                hand.play(version.solution)?.let {
                    problems.add("${lab.id} '${version.name}': $it")
                }
            }
        }
        return problems
    }

    @Test
    fun everyLabCanBeFinishedWithAMouseOnAMonitor() {
        val problems = playAll(1f, Size(1440f, 900f))
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun everyLabCanBeFinishedWithAMouseOnALaptop() {
        val problems = playAll(2f, Size(2560f, 1600f))
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }
}
