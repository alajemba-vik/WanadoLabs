package com.wanadolabs.safety

import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.NAME_ROOT
import io.ktor.client.request.HttpRequestData
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Firestore replies and request readers for the activity and safety tests. */
object Replies {
    const val TIME = "2026-12-06T10:00:00Z"

    fun string(value: String) = """{"stringValue": "$value"}"""

    fun integer(value: Int) = """{"integerValue": "$value"}"""

    fun boolean(value: Boolean) = """{"booleanValue": $value}"""

    fun timestamp(value: String = TIME) = """{"timestampValue": "$value"}"""

    fun map(vararg fields: Pair<String, String>) =
        """{"mapValue": {"fields": ${fieldsOf(fields)}}}"""

    /** A document at [path] holding [fields] (name to typed value). */
    fun document(path: String, vararg fields: Pair<String, String>) =
        """{"name": "$NAME_ROOT/$path", "fields": ${fieldsOf(fields)}, "updateTime": "$TIME"}"""

    /** A query reply with [documents] (from [document]); none is an empty page. */
    fun query(vararg documents: String) =
        if (documents.isEmpty()) """[{"readTime": "$TIME"}]"""
        else
            documents.joinToString(prefix = "[", postfix = "]") {
                """{"document": $it, "readTime": "$TIME"}"""
            }

    fun count(value: Int) =
        """[{"result": {"aggregateFields": {"count": {"integerValue": "$value"}}},
        "readTime": "$TIME"}]"""

    /** The writes of a commit request. */
    fun TestFirestore.writes(request: HttpRequestData): List<JsonObject> =
        body(request)["writes"]!!.jsonArray.map { it.jsonObject }

    /** The document path a write changes or deletes. */
    fun JsonObject.path(): String =
        (this["update"]?.jsonObject?.get("name") ?: this["delete"]!!)
            .jsonPrimitive
            .content
            .removePrefix("$NAME_ROOT/")

    /** The fields a write sets, as their typed JSON text. */
    fun JsonObject.fields(): JsonObject = this["update"]!!.jsonObject["fields"]!!.jsonObject

    /** The `collectionId` a query request reads. */
    fun TestFirestore.collectionOf(request: HttpRequestData): String? =
        body(request)["structuredQuery"]
            ?.jsonObject
            ?.get("from")
            ?.jsonArray
            ?.get(0)
            ?.jsonObject
            ?.get("collectionId")
            ?.jsonPrimitive
            ?.content

    private fun fieldsOf(fields: Array<out Pair<String, String>>) =
        fields.joinToString(prefix = "{", postfix = "}") { (name, value) -> "\"$name\": $value" }
}
