package com.wanadolabs.core.json

import kotlin.math.abs
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Reading and writing JSON trees with kotlinx.serialization: lab files (whose parts and steps are
 * open-ended, so they are read as trees rather than fixed classes), answers from an AI, and REST
 * replies. Fixed shapes, like the pack manifest and the catalog, are @Serializable classes in
 * data/model instead.
 *
 * The accessors are forgiving on purpose: a missing or mistyped value reads as "absent", and the
 * lab checker reports what a lab file is missing in words a person can act on.
 */
val ContentJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

@OptIn(ExperimentalSerializationApi::class)
private val PrettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

/** Parses [text]; throws kotlinx.serialization's SerializationException when it is not JSON. */
fun parseJson(text: String): JsonElement = Json.parseToJsonElement(text)

fun JsonElement.toJson(pretty: Boolean = false): String =
    if (pretty) PrettyJson.encodeToString(JsonElement.serializer(), this) else toString()

/** A member of an object; null for a missing key or anything that isn't an object. */
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

val JsonElement?.string: String?
    get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
val JsonElement?.number: Double?
    get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
val JsonElement?.boolean: Boolean?
    get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
val JsonElement?.items: List<JsonElement>
    get() = (this as? JsonArray).orEmpty()
/** An object's members by name; empty for anything that isn't an object. */
val JsonElement?.members: Map<String, JsonElement>
    get() = (this as? JsonObject).orEmpty()

fun JsonElement?.str(default: String = ""): String = string ?: default

fun JsonElement?.num(default: Double = 0.0): Double = number ?: default

fun JsonElement?.int(default: Int = 0): Int = number?.toInt() ?: default

fun JsonElement?.bool(default: Boolean = false): Boolean = boolean ?: default

fun JsonElement?.strings(): List<String> = items.mapNotNull { it.string }

/** Builds an object from plain Kotlin values; null values are left out. */
fun jsonOf(vararg pairs: Pair<String, Any?>): JsonObject =
    JsonObject(
        pairs.filter { it.second != null }.associate { it.first to toJsonElement(it.second) }
    )

/**
 * Converts plain Kotlin values (String, Number, Boolean, List, Map, JsonElement) to a JSON tree.
 */
fun toJsonElement(value: Any?): JsonElement =
    when (value) {
        null -> JsonNull
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        // Whole numbers are written without a fraction (3, not 3.0), as people and lab files write
        // them. Beyond 1e15 a Double no longer holds every whole number exactly.
        is Double ->
            if (value % 1.0 == 0.0 && abs(value) < 1e15) JsonPrimitive(value.toLong())
            else JsonPrimitive(value)
        is Float -> toJsonElement(value.toDouble())
        is Number -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { toJsonElement(it) })
        is Map<*, *> ->
            JsonObject(value.entries.associate { it.key.toString() to toJsonElement(it.value) })
        // Anything else is written as its text, so a stray value never breaks a whole answer.
        else -> JsonPrimitive(value.toString())
    }
