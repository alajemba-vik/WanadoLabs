package com.wanadolabs.core.field

import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.string
import com.wanadolabs.core.scene.Part
import kotlinx.serialization.json.JsonElement

/**
 * The keys of a part spec (in "preplaced", "tray" or a variant's "parts") that say which part it is
 * and where it starts, rather than setting one of its properties.
 */
object PartSpecKey {
    const val ID = "id"
    const val TYPE = "type"
    /** In a variant's parts: true puts the part in the tray rather than on the bench. */
    const val TRAY = "tray"
    /** The socket a one-piece part's first connector goes into. */
    const val AT = "at"
}

/** Keys of a part spec that describe the part itself rather than its properties. */
private val IDENTITY_KEYS = setOf(PartSpecKey.ID, PartSpecKey.TYPE, PartSpecKey.TRAY)

/**
 * Builds a part the way every field does: its pins start empty, [defaults] set its usual values,
 * then the lab file's [spec] overrides them. A pin named in the spec is plugged in (after
 * [pinValue] tidies the socket name), [PartSpecKey.AT] places the whole part with [Field.pinsFor]
 * in [workspace], and any other number, flag or text becomes a property. [special] can claim a key
 * first, for a field's own shorthand; it returns true when it handled the key.
 */
fun Field.buildPart(
    id: String,
    type: String,
    spec: JsonElement,
    workspace: String,
    pinValue: (String) -> String = { it },
    special: (part: Part, key: String, value: JsonElement) -> Boolean = { _, _, _ -> false },
    defaults: Part.() -> Unit,
): Part {
    val partType = partTypes.getValue(type)
    val part = Part(id, type)
    for (pin in partType.pins) part.pins[pin] = null
    part.defaults()
    var anchor: String? = null
    for ((key, value) in spec.members) {
        val number = value.number
        val flag = value.boolean
        val text = value.string
        when {
            key in IDENTITY_KEYS -> {}
            key == PartSpecKey.AT -> anchor = text
            key in partType.pins -> part.pins[key] = text?.let(pinValue)
            special(part, key, value) -> {}
            number != null -> part.numbers[key] = number
            flag != null -> part.numbers[key] = if (flag) 1.0 else 0.0
            text != null -> part.texts[key] = text
        }
    }
    anchor?.let { at ->
        val pins =
            pinsFor(part, at, workspace)
                ?: throw IllegalArgumentException("Part '$id' does not fit at '$at'")
        part.pins.putAll(pins)
    }
    return part
}
