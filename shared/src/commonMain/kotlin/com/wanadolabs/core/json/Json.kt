package com.wanadolabs.core.json

/** A small JSON reader with no dependencies, so lab files parse the same on every platform. */
sealed class J {
    data class Obj(val map: Map<String, J>) : J()
    data class Arr(val list: List<J>) : J()
    data class Str(val value: String) : J()
    data class Num(val value: Double) : J()
    data class Bool(val value: Boolean) : J()
    object Null : J()

    operator fun get(key: String): J? = (this as? Obj)?.map?.get(key)
    val string: String? get() = (this as? Str)?.value
    val number: Double? get() = (this as? Num)?.value
    val boolean: Boolean? get() = (this as? Bool)?.value
    val items: List<J> get() = (this as? Arr)?.list ?: emptyList()
    val entries: Map<String, J> get() = (this as? Obj)?.map ?: emptyMap()
}

fun J?.str(default: String = ""): String = this?.string ?: default
fun J?.num(default: Double = 0.0): Double = this?.number ?: default
fun J?.int(default: Int = 0): Int = this?.number?.toInt() ?: default
fun J?.bool(default: Boolean = false): Boolean = this?.boolean ?: default
fun J?.strings(): List<String> = this?.items?.mapNotNull { it.string } ?: emptyList()

class JsonException(message: String) : Exception(message)

fun parseJson(text: String): J = JsonParser(text).parseDocument()

private class JsonParser(private val s: String) {
    private var i = 0

    fun parseDocument(): J {
        val v = value()
        ws()
        if (i != s.length) fail("Unexpected text after the end of the document")
        return v
    }

    private fun fail(msg: String): Nothing = throw JsonException("$msg at character $i")
    private fun ws() { while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++ }

    private fun value(): J {
        ws()
        if (i >= s.length) fail("Unexpected end")
        return when (val c = s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> J.Str(string())
            't' -> word("true", J.Bool(true))
            'f' -> word("false", J.Bool(false))
            'n' -> word("null", J.Null)
            else -> if (c == '-' || c in '0'..'9') number() else fail("Unexpected character '$c'")
        }
    }

    private fun word(w: String, v: J): J {
        if (!s.startsWith(w, i)) fail("Expected $w")
        i += w.length
        return v
    }

    private fun number(): J {
        val start = i
        if (s[i] == '-') i++
        while (i < s.length && (s[i] in '0'..'9' || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
        return J.Num(s.substring(start, i).toDoubleOrNull() ?: fail("Bad number"))
    }

    private fun string(): String {
        i++ // opening quote
        val sb = StringBuilder()
        while (true) {
            if (i >= s.length) fail("Unterminated string")
            val c = s[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (i >= s.length) fail("Unterminated escape")
                    when (val e = s[i++]) {
                        '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 4 > s.length) fail("Bad unicode escape")
                            sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4
                        }
                        else -> fail("Bad escape '\\$e'")
                    }
                }
                else -> sb.append(c)
            }
        }
    }

    private fun arr(): J {
        i++
        val out = ArrayList<J>()
        ws()
        if (i < s.length && s[i] == ']') { i++; return J.Arr(out) }
        while (true) {
            out.add(value())
            ws()
            if (i >= s.length) fail("Unterminated array")
            when (s[i++]) { ',' -> {}; ']' -> return J.Arr(out); else -> fail("Expected , or ]") }
        }
    }

    private fun obj(): J {
        i++
        val out = LinkedHashMap<String, J>()
        ws()
        if (i < s.length && s[i] == '}') { i++; return J.Obj(out) }
        while (true) {
            ws()
            if (i >= s.length || s[i] != '"') fail("Expected a key")
            val k = string()
            ws()
            if (i >= s.length || s[i] != ':') fail("Expected :")
            i++
            out[k] = value()
            ws()
            if (i >= s.length) fail("Unterminated object")
            when (s[i++]) { ',' -> {}; '}' -> return J.Obj(out); else -> fail("Expected , or }") }
        }
    }
}
