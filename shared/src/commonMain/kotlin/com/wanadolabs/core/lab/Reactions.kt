package com.wanadolabs.core.lab

import com.wanadolabs.utils.fixed
import kotlin.math.abs
import kotlin.math.roundToLong

/** Reaction keys for an event start with this: "event:led1.burned". */
internal const val EVENT_PREFIX = "event:"

/**
 * What Puff-Puff says when something happens on the bench. A reaction is looked up by its exact key
 * ("led1.status=BURNING", "event:led1.burned"), then by the same key for any part
 * ("*.status=BURNING"), in each of [sources] in turn: the lab's own reactions first, then the
 * workshop's defaults. Its {placeholders} are filled from the bench's facts.
 */
internal class Reactions(private val sources: List<Map<String, String>>) {
    /** The reaction text for [key], or null when no source has one. */
    fun find(key: String): String? {
        val anyPart = anyPartKey(key)
        for (source in sources) (source[key] ?: source[anyPart])?.let {
            return it
        }
        return null
    }

    /**
     * The reaction for [key] about [owner] (a part id), filled in from [facts]; null when there is
     * none or it is deliberately empty.
     */
    fun text(key: String, owner: String, facts: Map<String, Any>): String? =
        find(key)
            ?.takeIf { it.isNotEmpty() }
            ?.let { fill(it, owner.removePrefix(EVENT_PREFIX), facts) }

    private fun anyPartKey(key: String): String {
        val name = key.substringBefore('=')
        val prefix = if (name.startsWith(EVENT_PREFIX)) EVENT_PREFIX else ""
        val value = if (key.contains('=')) "=" + key.substringAfter('=') else ""
        return prefix + "*." + name.substringAfterLast('.') + value
    }

    /** Replaces each {name} with the owner's fact of that name, or a bench-wide fact. */
    private fun fill(text: String, owner: String, facts: Map<String, Any>): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val char = text[i]
            val end = if (char == '{') text.indexOf('}', i) else -1
            if (end > 0) {
                val name = text.substring(i + 1, end)
                val value = facts["$owner.$name"] ?: facts[name]
                out.append(
                    when (value) {
                        null -> "{$name}"
                        is Number -> short(value.toDouble())
                        else -> value.toString()
                    }
                )
                i = end + 1
            } else {
                out.append(char)
                i++
            }
        }
        return out.toString()
    }

    /** A whole number without decimals, anything else to one decimal place. */
    private fun short(value: Double): String =
        if (abs(value - value.roundToLong()) < WHOLE) value.roundToLong().toString()
        else fixed(value, 1)

    private companion object {
        /** Within this of a whole number, a value is shown without decimals. */
        const val WHOLE = 0.05
    }
}
