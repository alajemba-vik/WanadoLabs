package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.utils.Sha256
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Reads every lab file in the content packs, validates it, and replays its solution. Runs on the
 * JVM.
 */
class LabFilesTest {
    private val fields: Map<String, Field> =
        listOf(ElectronicsField, HardwareField).associateBy { it.id }
    private val expected = mapOf("electronics" to 20, "hardware" to 16)

    private fun reactions(field: String): Map<String, String> =
        parseJson(TestPacks.current("core", "fields/$field/reactions.json")).members.mapValues {
            it.value.str()
        }

    private fun labsOf(field: String) =
        TestPacks.labFiles().filter {
            val lab = parseLab(it.readText())
            lab.field == field && lab.order > 0
        }

    @Test
    fun everyFieldHasItsLabs() {
        for ((field, count) in expected) assertEquals(count, labsOf(field).size, field)
    }

    @Test
    fun everyLabIsValid() {
        val problems = ArrayList<String>()
        for (labFile in TestPacks.labFiles()) {
            val lab = parseLab(labFile.readText())
            val field =
                fields[lab.field]
                    ?: run {
                        problems.add("${lab.id}: unknown field ${lab.field}")
                        continue
                    }
            for (problem in LabCheck.validate(lab, field)) problems.add("${lab.id}: $problem")
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    /**
     * T144: wrong moves now cost stars, so every Electronics lab's recorded solution, played as
     * written, must make none and earn every star.
     */
    @Test
    fun everyElectronicsSolutionEarnsEveryStar() {
        val problems = ArrayList<String>()
        for (labFile in TestPacks.labFiles()) {
            val lab = parseLab(labFile.readText())
            if (lab.field != ElectronicsField.id) continue
            for (version in lab.versions) LabCheck.runSolution(
                lab,
                ElectronicsField,
                reactions(lab.field),
                version,
            ) {
                if (it.stars != LabRunner.MAX_STARS)
                    problems.add(
                        "${lab.id} '${version.name}': ${it.stars} stars, ${it.mistakes} mistakes"
                    )
            }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun everyLabCanBeCompleted() {
        val problems = ArrayList<String>()
        for (labFile in TestPacks.labFiles()) {
            val lab = parseLab(labFile.readText())
            val field = fields.getValue(lab.field)
            val labReactions = reactions(lab.field)
            for (version in lab.versions) LabCheck.runSolution(lab, field, labReactions, version)
                ?.let {
                    problems.add("${lab.id} variant '${version.name}': $it")
                }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun aSingleEightPinCableCannotSupplyThe320WCard() {
        val lab = parseLab(TestPacks.current("hardware-p3", "labs/10.json"))
        val runner = LabRunner(lab, HardwareField, reactions("hardware")).also { it.start() }
        runner.answer(0)
        assertTrue(runner.power(PowerCommand.SHUT_DOWN))
        assertTrue(runner.power(PowerCommand.DISCONNECT))
        val cable = checkNotNull(runner.scene.part("cpcie"))
        assertTrue(runner.setPin(cable.id, "a", "PSU_PCIE"))
        assertTrue(runner.setPin(cable.id, "b", "GPU1_PWR"))
        assertEquals(true, HardwareField.simulator.solve(runner.scene).facts[PcFacts.GPU_POWERED])
        cable.texts["kind"] = "pcie8"
        assertEquals(false, HardwareField.simulator.solve(runner.scene).facts[PcFacts.GPU_POWERED])
    }

    @Test
    fun guidanceKeepsTheBenchStepActiveUntilTheMeterTurns() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/12.json"))
        val runner = LabRunner(lab, ElectronicsField, reactions("electronics")).also { it.start() }

        assertFalse(runner.next())
        assertFalse(runner.answer(0))
        assertTrue((runner.takeHint() as? CoachMessage.Text)?.text.orEmpty().isNotBlank())
        assertEquals(0, runner.stepIndex)

        assertTrue(runner.act("meter", ActionKind.TURN))
        assertEquals(1, runner.stepIndex)
    }

    @Test
    fun manifestMatchesFilesOnDisk() {
        val manifest = parseManifest(TestPacks.text("manifest.json"))
        for (pack in manifest.packs) for (packFile in pack.files) {
            val file = File(TestPacks.root, "${pack.id}/${pack.version}/${packFile.path}")
            assertTrue(file.isFile, "missing ${file.path}")
            assertEquals(packFile.sha256, Sha256.hex(file.readBytes()), "checksum of ${file.path}")
        }
    }

    @Test
    fun catalogListsEveryLabAndEveryPartHasText() {
        val catalog = parseCatalog(TestPacks.current("core", "catalog.json"))
        assertEquals(expected.keys, catalog.fields.map { it.id }.toSet())
        for ((id, count) in expected) {
            val workshop = checkNotNull(catalog.field(id))
            val induction = checkNotNull(workshop.safety).labs.single()
            assertTrue(induction.induction)
            assertEquals(0, induction.order)
            assertEquals(
                induction.id,
                parseLab(TestPacks.current(induction.pack, induction.file)).id,
            )
            val listed = workshop.labs
            assertEquals(count, listed.size, id)
            for (info in listed) assertEquals(
                info.id,
                parseLab(TestPacks.current(info.pack, info.file)).id,
            )
            val texts = parsePartTexts(TestPacks.current("core", "fields/$id/parts.json"))
            for (type in fields.getValue(id).partTypes.keys + "breadboard") assertTrue(
                texts[type]?.long?.isNotEmpty() == true,
                "no text for $id/$type",
            )
        }
    }

    @Test
    fun labOrderIsUniqueAndComplete() {
        for ((field, count) in expected) assertEquals(
            (1..count).toList(),
            labsOf(field).map { parseLab(it.readText()).order }.sorted(),
            field,
        )
    }
}
