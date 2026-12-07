package com.wanadolabs.data.remote.firestore

import kotlin.time.Instant
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/** What must be true of a document for a write to it to happen. */
sealed interface Precondition {
    /** The document must exist ([exists] true) or must not ([exists] false). */
    data class Exists(val exists: Boolean) : Precondition

    /** The document must not have changed since it was read at [time]. */
    data class UpdatedAt(val time: Instant) : Precondition
}

/** A change Firestore works out itself, so the client never supplies the value. */
sealed interface FieldTransform {
    /** A dotted field path such as `stats.likes`. */
    val field: String

    /** The commit's own time; the rules see it as `request.time`. */
    data class ServerTime(override val field: String) : FieldTransform

    /** Adds [by] (negative to subtract) to an integer, starting from 0 when absent. */
    data class Increment(override val field: String, val by: Long) : FieldTransform

    /** Adds each of [values] to the end of an array that doesn't hold it yet. */
    data class AppendMissing(override val field: String, val values: List<String>) : FieldTransform
}

/** How a [DocumentWrite.set] treats the fields the value does not carry. */
enum class SetMode {
    /** The document becomes exactly the value: fields it doesn't carry are removed. */
    REPLACE,
    /**
     * Only the value's top-level fields change; others stay. A top-level map is replaced whole, so
     * change one entry of a map with a [FieldTransform] instead.
     */
    MERGE,
}

/**
 * One write in a [FirestoreClient.commit]. A commit applies all its writes or none, and the rules
 * see every write's result together (`getAfter`), which is how cross-document invariants hold.
 * Build one with [set], [transform] or [delete]. [path] is the document's path from the database
 * root, such as `users/u1/labs/abc`.
 */
class DocumentWrite
private constructor(
    val path: String,
    /** The fields to write; null when the write deletes the document. */
    private val fields: JsonObject?,
    private val mask: Collection<String>?,
    private val transforms: List<FieldTransform>,
    private val precondition: Precondition?,
) {
    /** The write as Firestore's REST API reads it, with [name] the document's full name. */
    internal fun toJson(name: String): JsonObject = buildJsonObject {
        if (fields == null) put("delete", name)
        else
            put(
                "update",
                buildJsonObject {
                    put("name", name)
                    put("fields", fields)
                },
            )
        mask?.let { paths ->
            put(
                "updateMask",
                buildJsonObject {
                    put("fieldPaths", buildJsonArray { paths.forEach { add(JsonPrimitive(it)) } })
                },
            )
        }
        if (transforms.isNotEmpty())
            put("updateTransforms", buildJsonArray { transforms.forEach { add(it.toJson()) } })
        precondition?.let { put("currentDocument", it.toJson()) }
    }

    companion object {
        /**
         * Writes [value] to the document at [path]. [remove] lists top-level fields to delete as
         * well ([SetMode.MERGE] only), since a document never stores nulls.
         */
        fun <T> set(
            path: String,
            value: T,
            serializer: SerializationStrategy<T>,
            mode: SetMode = SetMode.REPLACE,
            transforms: List<FieldTransform> = emptyList(),
            precondition: Precondition? = null,
            remove: List<String> = emptyList(),
        ): DocumentWrite {
            require(mode == SetMode.MERGE || remove.isEmpty()) { "REPLACE already removes fields" }
            val fields = FirestoreValues.encode(serializer, value)
            val mask = (fields.keys + remove).takeIf { mode == SetMode.MERGE }
            return DocumentWrite(path, fields, mask, transforms, precondition)
        }

        inline fun <reified T> set(
            path: String,
            value: T,
            mode: SetMode = SetMode.REPLACE,
            transforms: List<FieldTransform> = emptyList(),
            precondition: Precondition? = null,
            remove: List<String> = emptyList(),
        ): DocumentWrite = set(path, value, serializer<T>(), mode, transforms, precondition, remove)

        /**
         * Applies [transforms] alone (a counter, a timestamp) to the document at [path], which must
         * already exist unless [precondition] says otherwise.
         */
        fun transform(
            path: String,
            transforms: List<FieldTransform>,
            precondition: Precondition? = Precondition.Exists(true),
        ): DocumentWrite {
            require(transforms.isNotEmpty()) { "A transform write needs a transform" }
            return DocumentWrite(
                path,
                JsonObject(emptyMap()),
                emptyList(),
                transforms,
                precondition,
            )
        }

        /** Deletes the document at [path]; deleting one that isn't there succeeds. */
        fun delete(path: String, precondition: Precondition? = null): DocumentWrite =
            DocumentWrite(path, null, null, emptyList(), precondition)
    }
}

private fun Precondition.toJson() = buildJsonObject {
    when (this@toJson) {
        is Precondition.Exists -> put("exists", exists)
        is Precondition.UpdatedAt -> put("updateTime", time.toString())
    }
}

private fun FieldTransform.toJson() = buildJsonObject {
    put("fieldPath", field)
    when (this@toJson) {
        is FieldTransform.ServerTime -> put("setToServerValue", "REQUEST_TIME")
        is FieldTransform.Increment -> put("increment", FirestoreValues.of(by))
        is FieldTransform.AppendMissing ->
            put(
                "appendMissingElements",
                buildJsonObject {
                    put("values", JsonArray(values.map { FirestoreValues.of(it) }))
                },
            )
    }
}
