package com.wanadolabs.data.remote.firestore

import com.wanadolabs.data.remote.NetworkJson
import kotlin.time.Instant
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.CompositeDecoder.Companion.UNKNOWN_NAME
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.serializer

/**
 * Translates between the plain JSON kotlinx.serialization writes and Firestore's typed values
 * (`{"stringValue": "…"}`, `{"integerValue": "42"}`, …), so documents are ordinary `@Serializable`
 * classes.
 *
 * The class's descriptor decides the type where JSON alone can't: an `Int` or `Long` property is an
 * integer and a `Double` a double, even when its value is whole, and a [kotlin.time.Instant] is a
 * timestamp (rules compare it with `request.time`). Null properties are left out (see
 * [NetworkJson]), so a document never stores a null: an absent field means "none".
 */
internal object FirestoreValues {
    private const val STRING = "stringValue"
    private const val INTEGER = "integerValue"
    private const val DOUBLE = "doubleValue"
    private const val BOOLEAN = "booleanValue"
    private const val TIMESTAMP = "timestampValue"
    private const val NULL = "nullValue"
    private const val MAP = "mapValue"
    private const val ARRAY = "arrayValue"
    private const val FIELDS = "fields"
    private const val VALUES = "values"

    private val INSTANT = serializer<Instant>().descriptor.serialName

    /** A document's `fields` for [value]. */
    fun <T> encode(serializer: SerializationStrategy<T>, value: T): JsonObject {
        val plain = NetworkJson.encodeToJsonElement(serializer, value)
        require(plain is JsonObject) { "A Firestore document must be a class, not $plain" }
        return fieldsOf(plain, serializer.descriptor)
    }

    /** The value a document's `fields` hold, read as [T]. */
    fun <T> decode(deserializer: DeserializationStrategy<T>, fields: JsonObject): T =
        NetworkJson.decodeFromJsonElement(deserializer, plainObject(fields))

    /**
     * One query or transform operand: a string, number, boolean, [Instant] or a list of those.
     * Enums go in as the string they are stored as.
     */
    fun of(value: Any?): JsonObject =
        when (value) {
            null -> tagged(NULL, JsonNull)
            is String -> tagged(STRING, JsonPrimitive(value))
            is Boolean -> tagged(BOOLEAN, JsonPrimitive(value))
            is Int,
            is Long -> tagged(INTEGER, JsonPrimitive(value.toString()))
            is Double -> tagged(DOUBLE, JsonPrimitive(value))
            is Instant -> tagged(TIMESTAMP, JsonPrimitive(value.toString()))
            is List<*> -> array(value.map(::of))
            else -> throw IllegalArgumentException("Firestore can't compare a ${value::class}")
        }

    /** The value at a dotted [path] (`stats.likes`) in a document's raw `fields`, if any. */
    fun at(fields: JsonObject, path: String): JsonObject? {
        val names = path.split('.')
        var value: JsonObject? = fields[names.first()]?.jsonObject
        for (name in names.drop(1)) {
            value = value?.get(MAP)?.jsonObject?.get(FIELDS)?.jsonObject?.get(name)?.jsonObject
        }
        return value
    }

    private fun fieldsOf(plain: JsonObject, descriptor: SerialDescriptor?): JsonObject =
        buildJsonObject {
            plain.forEach { (name, element) ->
                put(name, valueOf(element, descriptor?.childNamed(name)))
            }
        }

    private fun valueOf(element: JsonElement, descriptor: SerialDescriptor?): JsonObject =
        when (element) {
            is JsonNull -> tagged(NULL, JsonNull)
            is JsonObject ->
                tagged(MAP, buildJsonObject { put(FIELDS, fieldsOf(element, descriptor)) })
            is JsonArray -> {
                val item = descriptor?.takeIf { it.kind == StructureKind.LIST }?.elementAt(0)
                array(element.map { valueOf(it, item) })
            }
            is JsonPrimitive -> primitive(element, descriptor)
        }

    private fun primitive(element: JsonPrimitive, descriptor: SerialDescriptor?): JsonObject {
        val kind = descriptor?.kind
        return when {
            element.isString ->
                if (descriptor?.serialName?.removeSuffix("?") == INSTANT) tagged(TIMESTAMP, element)
                else tagged(STRING, element)
            element.booleanOrNull != null -> tagged(BOOLEAN, element)
            kind == PrimitiveKind.DOUBLE || kind == PrimitiveKind.FLOAT -> tagged(DOUBLE, element)
            element.longOrNull != null -> tagged(INTEGER, JsonPrimitive(element.content))
            else -> tagged(DOUBLE, element)
        }
    }

    private fun plainObject(fields: JsonObject): JsonObject =
        JsonObject(fields.mapValues { (_, value) -> plain(value.jsonObject) })

    /** Firestore's typed [value] as plain JSON. */
    fun plain(value: JsonObject): JsonElement {
        val (tag, content) = value.entries.singleOrNull() ?: return JsonNull
        return when (tag) {
            INTEGER -> JsonPrimitive(content.jsonPrimitive.content.toLong())
            NULL -> JsonNull
            MAP -> plainObject(content.jsonObject[FIELDS]?.jsonObject ?: JsonObject(emptyMap()))
            ARRAY ->
                JsonArray(
                    content.jsonObject[VALUES]?.jsonArray.orEmpty().map { plain(it.jsonObject) }
                )
            // Strings, timestamps, references and bytes are text; booleans and doubles are as is.
            else -> content
        }
    }

    private fun array(values: List<JsonObject>): JsonObject =
        tagged(ARRAY, buildJsonObject { put(VALUES, buildJsonArray { values.forEach(::add) }) })

    private fun tagged(tag: String, content: JsonElement) = buildJsonObject { put(tag, content) }

    private fun SerialDescriptor.childNamed(name: String): SerialDescriptor? =
        when (kind) {
            StructureKind.CLASS,
            StructureKind.OBJECT ->
                getElementIndex(name).takeIf { it != UNKNOWN_NAME }?.let(::getElementDescriptor)
            StructureKind.MAP -> elementAt(1)
            else -> null
        }

    private fun SerialDescriptor.elementAt(index: Int): SerialDescriptor? =
        if (elementsCount > index) getElementDescriptor(index) else null
}
