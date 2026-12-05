package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartSpecKey
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import kotlinx.serialization.json.JsonElement

/**
 * Lays a lab's parts out on [scene] as it begins, and remembers each part as it began, so a broken
 * part can be repaired and a part knows the drawer it came from.
 */
internal class StartingParts(
    private val lab: LabSpec,
    private val field: Field,
    private val scene: Scene,
) {
    private val initial = LinkedHashMap<String, Part>()
    private var unnamedParts = 0

    /**
     * Clears the scene and lays out [version]: the parts on the bench, those in the tray, then the
     * version's own changes. Throws [LabFormatException] for a part of a type the field lacks.
     */
    fun lay(version: Variant) {
        scene.parts.clear()
        initial.clear()
        unnamedParts = 0
        lab.preplaced.forEach { add(it, inTray = false) }
        lab.tray.forEach { add(it, inTray = true) }
        scene.parts.removeAll { it.id in version.remove }
        version.parts.forEach { add(it, inTray = it[PartSpecKey.TRAY]?.boolean == true) }
        for (part in scene.parts) initial[part.id] = part.copy()
    }

    /** Whether a part began the lab in the parts tray (so it has a drawer to go back to). */
    fun startedInTray(partId: String): Boolean = initial[partId]?.inTray == true

    /** Puts [partId]'s properties back as they began. Returns false for a part that did not. */
    fun restore(partId: String): Boolean {
        val fresh = initial[partId] ?: return false
        val part = scene.part(partId) ?: return false
        part.numbers.clear()
        part.numbers.putAll(fresh.numbers)
        part.texts.clear()
        part.texts.putAll(fresh.texts)
        return true
    }

    /**
     * Adds the part [spec] describes, replacing one with the same id. A part with no id is named
     * after its type and a running number ("resistor3").
     */
    private fun add(spec: JsonElement, inTray: Boolean) {
        val type = spec[PartSpecKey.TYPE].str()
        if (field.partTypes[type] == null)
            throw LabFormatException("Unknown part type '$type' in ${lab.id}")
        val id = spec[PartSpecKey.ID].str().ifEmpty { type + (++unnamedParts) }
        val part = field.newPart(id, type, spec)
        part.inTray = inTray
        if (inTray) part.unplug()
        scene.parts.removeAll { it.id == id }
        scene.parts.add(part)
    }
}
