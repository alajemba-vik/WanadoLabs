package com.wanadolabs.core.json

/** Writes [J] back to JSON text. The pair of the reader in Json.kt, with no dependencies either. */
fun J.toJson(pretty: Boolean = false): String = StringBuilder().also { write(it, this, pretty, 0) }.toString()

fun jsonOf(map: Map<String, J>): J = J.Obj(map)
fun jsonOf(vararg pairs: Pair<String, Any?>): J = J.Obj(pairs.filter { it.second != null }.associate { it.first to toJ(it.second) })

/** Converts plain Kotlin values (String, Number, Boolean, List, Map, J) to [J]. */
fun toJ(v: Any?): J = when (v) {
    null -> J.Null
    is J -> v
    is String -> J.Str(v)
    is Boolean -> J.Bool(v)
    is Number -> J.Num(v.toDouble())
    is List<*> -> J.Arr(v.map { toJ(it) })
    is Map<*, *> -> J.Obj(v.entries.associate { it.key.toString() to toJ(it.value) })
    else -> J.Str(v.toString())
}

fun quoteJson(s: String): String = StringBuilder().also { quote(it, s) }.toString()

private fun write(out: StringBuilder, j: J, pretty: Boolean, depth: Int) {
    when (j) {
        is J.Null -> out.append("null")
        is J.Bool -> out.append(if (j.value) "true" else "false")
        is J.Num -> {
            val d = j.value
            if (d.isNaN() || d.isInfinite()) out.append("null")
            else if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e15) out.append(d.toLong().toString())
            else out.append(d.toString())
        }
        is J.Str -> quote(out, j.value)
        is J.Arr -> {
            if (j.list.isEmpty()) { out.append("[]"); return }
            out.append('[')
            j.list.forEachIndexed { i, item ->
                if (i > 0) out.append(',')
                if (pretty) newline(out, depth + 1)
                write(out, item, pretty, depth + 1)
            }
            if (pretty) newline(out, depth)
            out.append(']')
        }
        is J.Obj -> {
            if (j.map.isEmpty()) { out.append("{}"); return }
            out.append('{')
            var first = true
            for ((k, v) in j.map) {
                if (!first) out.append(',')
                first = false
                if (pretty) newline(out, depth + 1)
                quote(out, k); out.append(if (pretty) ": " else ":")
                write(out, v, pretty, depth + 1)
            }
            if (pretty) newline(out, depth)
            out.append('}')
        }
    }
}

private fun newline(out: StringBuilder, depth: Int) { out.append('\n'); repeat(depth) { out.append("  ") } }

private fun quote(out: StringBuilder, s: String) {
    out.append('"')
    for (c in s) when (c) {
        '"' -> out.append("\\\"")
        '\\' -> out.append("\\\\")
        '\n' -> out.append("\\n")
        '\r' -> out.append("\\r")
        '\t' -> out.append("\\t")
        '\b' -> out.append("\\b")
        '\u000C' -> out.append("\\f")
        else -> if (c < ' ') out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
    }
    out.append('"')
}
