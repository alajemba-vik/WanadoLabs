package com.wanadolabs

import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.utils.Sha256
import com.wanadolabs.fields.electronics.ElectronicsField
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Reads every lab file in the content packs, validates it, and replays its solution. Runs on the JVM. */
class LabFilesTest {
    private fun packs(): File {
        val candidates = listOfNotNull(System.getenv("WANADO_PACKS"), "firebase/public/packs", "../firebase/public/packs", "../../firebase/public/packs")
        return candidates.map { File(it) }.firstOrNull { it.isDirectory } ?: error("Content packs folder not found. Set WANADO_PACKS.")
    }

    private fun reactions(): Map<String, String> =
        parseJson(File(packs(), "core/1/fields/electronics/reactions.json").readText()).entries.mapValues { it.value.str() }

    private fun labFiles(): List<File> = packs().walkTopDown().filter { it.isFile && it.parentFile.name == "labs" && it.extension == "json" }.sortedBy { it.path }.toList()

    @Test fun thereAreTwentyLabs() = assertEquals(20, labFiles().size)

    @Test fun everyLabIsValid() {
        val problems = ArrayList<String>()
        for (f in labFiles()) {
            val lab = parseLab(f.readText())
            for (e in LabCheck.validate(lab, ElectronicsField)) problems.add("${lab.id}: $e")
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test fun everyLabCanBeCompleted() {
        val problems = ArrayList<String>()
        val r = reactions()
        for (f in labFiles()) {
            val lab = parseLab(f.readText())
            val variants = if (lab.variants.isEmpty()) listOf(-1) else lab.variants.indices.toList()
            for (v in variants) LabCheck.runSolution(lab, ElectronicsField, r, v)?.let { problems.add("${lab.id} variant $v: $it") }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test fun manifestMatchesFilesOnDisk() {
        val m = parseManifest(File(packs(), "manifest.json").readText())
        for (p in m.packs) for (f in p.files) {
            val file = File(packs(), "${p.id}/${p.version}/${f.path}")
            assertTrue(file.isFile, "missing ${file.path}")
            assertEquals(f.sha256, Sha256.hex(file.readBytes()), "checksum of ${file.path}")
        }
    }

    @Test fun catalogListsEveryLabAndEveryPartHasText() {
        val catalog = parseCatalog(File(packs(), "core/1/catalog.json").readText())
        val listed = catalog.field("electronics")!!.labs
        assertEquals(20, listed.size)
        for (l in listed) assertEquals(l.id, parseLab(File(packs(), "${l.pack}/1/${l.file}").readText()).id)
        val texts = parsePartTexts(File(packs(), "core/1/fields/electronics/parts.json").readText())
        for (type in ElectronicsField.partTypes.keys + "breadboard") assertTrue(texts[type]?.long?.isNotEmpty() == true, "no text for $type")
    }

    @Test fun labOrderIsUniqueAndComplete() = assertEquals((1..20).toList(), labFiles().map { parseLab(it.readText()).order }.sorted())
}
