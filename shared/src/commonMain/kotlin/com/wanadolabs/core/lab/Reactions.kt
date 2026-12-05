package com.wanadolabs.core.lab

import com.wanadolabs.utils.fixed
import com.wanadolabs.utils.trimZero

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

    /**
     * Replaces each {name} with the owner's fact of that name, or a bench-wide fact; a name with no
     * fact stays as written. Numbers are shown to one decimal place, without a trailing ".0".
     */
    private fun fill(text: String, owner: String, facts: Map<String, Any>): String =
        PLACEHOLDER.replace(text) { match ->
            val name = match.groupValues[1]
            when (val value = facts["$owner.$name"] ?: facts[name]) {
                null -> match.value
                is Number -> trimZero(fixed(value.toDouble(), 1))
                else -> value.toString()
            }
        }

    private companion object {
        /** A {name} in a reaction's text. */
        val PLACEHOLDER = Regex("""\{([^}]*)\}""")
    }
}
