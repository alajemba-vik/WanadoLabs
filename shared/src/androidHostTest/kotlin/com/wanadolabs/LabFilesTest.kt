package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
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
    private fun packs(): File {
        val candidates =
            listOfNotNull(
                System.getenv("WANADO_PACKS"),
                "firebase/public/packs",
                "../firebase/public/packs",
                "../../firebase/public/packs",
            )
        return candidates.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("Content packs folder not found. Set WANADO_PACKS.")
    }

    private val fields: Map<String, Field> =
        listOf(ElectronicsField, HardwareField).associateBy { it.id }
    private val expected = mapOf("electronics" to 20, "hardware" to 16)

    private fun reactions(field: String): Map<String, String> =
        parseJson(File(packs(), "core/1/fields/$field/reactions.json").readText())
            .members
            .mapValues { it.value.str() }

    private fun labFiles(): List<File> =
        packs()
            .walkTopDown()
            .filter { it.isFile && it.parentFile.name == "labs" && it.extension == "json" }
            .sortedBy { it.path }
            .toList()

    private fun labsOf(field: String) = labFiles().filter { parseLab(it.readText()).field == field }

    @Test
    fun everyFieldHasItsLabs() {
        for ((field, n) in expected) assertEquals(n, labsOf(field).size, field)
    }

    @Test
    fun everyLabIsValid() {
        val problems = ArrayList<String>()
        for (labFile in labFiles()) {
            val lab = parseLab(labFile.readText())
            val field =
                fields[lab.field]
                    ?: run {
                        problems.add("${lab.id}: unknown field ${lab.field}")
                        continue
                    }
            for (e in LabCheck.validate(lab, field)) problems.add("${lab.id}: $e")
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun everyLabCanBeCompleted() {
        val problems = ArrayList<String>()
        for (labFile in labFiles()) {
            val lab = parseLab(labFile.readText())
            val field = fields.getValue(lab.field)
            val labReactions = reactions(lab.field)
            val variants = if (lab.variants.isEmpty()) listOf(-1) else lab.variants.indices.toList()
            for (variant in variants) LabCheck.runSolution(lab, field, labReactions, variant)?.let {
                problems.add("${lab.id} variant $variant: $it")
            }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun aSingleEightPinCableCannotSupplyThe320WCard() {
        val lab = parseLab(File(packs(), "hardware-p3/1/labs/10.json").readText())
        val runner = LabRunner(lab, HardwareField, reactions("hardware")).also { it.start() }
        val cable = checkNotNull(runner.scene.part("cpcie"))
        assertTrue(runner.setPin(cable.id, "a", "PSU_PCIE"))
        assertTrue(runner.setPin(cable.id, "b", "GPU1_PWR"))
        assertEquals(true, HardwareField.simulator.solve(runner.scene).facts["gpu.powered"])
        cable.str["kind"] = "pcie8"
        assertEquals(false, HardwareField.simulator.solve(runner.scene).facts["gpu.powered"])
    }

    @Test
    fun guidanceKeepsTheBenchStepActiveUntilTheMeterTurns() {
        val lab = parseLab(File(packs(), "electronics-p3/1/labs/12.json").readText())
        val runner = LabRunner(lab, ElectronicsField, reactions("electronics")).also { it.start() }

        assertFalse(runner.next())
        assertFalse(runner.answer(0))
        assertTrue(runner.hint().isNotBlank())
        assertEquals(0, runner.stepIndex)

        assertTrue(runner.act("meter", ActionKind.TURN))
        assertEquals(1, runner.stepIndex)
    }

    @Test
    fun manifestMatchesFilesOnDisk() {
        val manifest = parseManifest(File(packs(), "manifest.json").readText())
        for (pack in manifest.packs) for (packFile in pack.files) {
            val file = File(packs(), "${pack.id}/${pack.version}/${packFile.path}")
            assertTrue(file.isFile, "missing ${file.path}")
            assertEquals(packFile.sha256, Sha256.hex(file.readBytes()), "checksum of ${file.path}")
        }
    }

    @Test
    fun catalogListsEveryLabAndEveryPartHasText() {
        val catalog = parseCatalog(File(packs(), "core/1/catalog.json").readText())
        assertEquals(expected.keys, catalog.fields.map { it.id }.toSet())
        for ((id, n) in expected) {
            val listed = catalog.field(id)!!.labs
            assertEquals(n, listed.size, id)
            for (l in listed) assertEquals(
                l.id,
                parseLab(File(packs(), "${l.pack}/1/${l.file}").readText()).id,
            )
            val texts = parsePartTexts(File(packs(), "core/1/fields/$id/parts.json").readText())
            for (type in fields.getValue(id).partTypes.keys + "breadboard") assertTrue(
                texts[type]?.long?.isNotEmpty() == true,
                "no text for $id/$type",
            )
        }
    }

    @Test
    fun labOrderIsUniqueAndComplete() {
        for ((field, n) in expected) assertEquals(
            (1..n).toList(),
            labsOf(field).map { parseLab(it.readText()).order }.sorted(),
            field,
        )
    }
}
