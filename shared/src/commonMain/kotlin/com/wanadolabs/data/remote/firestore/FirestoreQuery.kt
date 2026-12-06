package com.wanadolabs.data.remote.firestore

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A comparison Firestore can index; the names are Firestore's own. */
enum class Operator {
    EQUAL,
    NOT_EQUAL,
    LESS_THAN,
    LESS_THAN_OR_EQUAL,
    GREATER_THAN,
    GREATER_THAN_OR_EQUAL,
    ARRAY_CONTAINS,
    IN,
    ARRAY_CONTAINS_ANY,
}

enum class Direction {
    ASCENDING,
    DESCENDING,
}

/** `field op value`. [value] is anything [FirestoreValues.of] takes. */
data class Filter(val field: String, val op: Operator, val value: Any?)

data class Order(val field: String, val direction: Direction = Direction.ASCENDING)

/** Which collections a query reads. */
enum class QueryScope {
    /** Only the collection directly under the query's parent. */
    COLLECTION,
    /** Every collection with that id anywhere under the parent: a collection group query. */
    COLLECTION_GROUP,
}

/**
 * One indexed query: the [collection] (an id such as `labs`) under [parent] (a document path such
 * as `users/u1`; empty for the database root), filtered by every one of [filters] and sorted by
 * [orderBy]. At most [limit] documents come back per page.
 *
 * Firestore needs a composite index for most queries that combine filters with a sort; list each in
 * firebase/firestore.indexes.json. An inequality filter's field must also come first in [orderBy].
 * The document name is always added as the last sort key, so pages never skip or repeat a document
 * whose sort values tie with another.
 */
data class FirestoreQuery(
    val collection: String,
    val parent: String = "",
    val scope: QueryScope = QueryScope.COLLECTION,
    val filters: List<Filter> = emptyList(),
    val orderBy: List<Order> = emptyList(),
    val limit: Int = DEFAULT_LIMIT,
) {
    init {
        require(limit in 1..MAX_LIMIT) { "A page holds 1 to $MAX_LIMIT documents, not $limit" }
    }

    /** Every sort key, ending with the document name. */
    internal val sortKeys: List<Order>
        get() =
            if (orderBy.any { it.field == DOCUMENT_NAME }) orderBy
            else
                orderBy +
                    Order(DOCUMENT_NAME, orderBy.lastOrNull()?.direction ?: Direction.ASCENDING)

    /** The `structuredQuery` Firestore's REST API reads, continuing after [after] when given. */
    internal fun toJson(after: PageCursor?): JsonObject = buildJsonObject {
        put(
            "from",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("collectionId", collection)
                        put("allDescendants", scope == QueryScope.COLLECTION_GROUP)
                    }
                )
            },
        )
        whereJson()?.let { put("where", it) }
        put("orderBy", buildJsonArray { sortKeys.forEach { add(it.toJson()) } })
        after?.let {
            put(
                "startAt",
                buildJsonObject {
                    put("values", buildJsonArray { it.values.forEach(::add) })
                    put("before", false)
                },
            )
        }
        put("limit", limit)
    }

    private fun whereJson(): JsonObject? =
        when (filters.size) {
            0 -> null
            1 -> filters.single().toJson()
            else ->
                buildJsonObject {
                    put(
                        "compositeFilter",
                        buildJsonObject {
                            put("op", "AND")
                            put("filters", buildJsonArray { filters.forEach { add(it.toJson()) } })
                        },
                    )
                }
        }

    companion object {
        const val DEFAULT_LIMIT = 20
        /** Firestore's own ceiling is higher; no screen needs more than this at once. */
        const val MAX_LIMIT = 300
        /** The sort key Firestore calls a document's name. */
        const val DOCUMENT_NAME = "__name__"
    }
}

private fun fieldRef(path: String) = buildJsonObject { put("fieldPath", path) }

private fun Filter.toJson() = buildJsonObject {
    put(
        "fieldFilter",
        buildJsonObject {
            put("field", fieldRef(field))
            put("op", op.name)
            put("value", FirestoreValues.of(value))
        },
    )
}

private fun Order.toJson() = buildJsonObject {
    put("field", fieldRef(field))
    put("direction", JsonPrimitive(direction.name))
}

/**
 * Where the next page starts: the last document's sort values, in Firestore's typed form. Opaque to
 * callers; pass it back to [FirestoreClient.query].
 */
class PageCursor internal constructor(internal val values: List<JsonObject>)

/**
 * One page of a query: its documents, and [next] when there may be more (null on the last page).
 */
data class Page<T>(val items: List<FirestoreDocument<T>>, val next: PageCursor?)

/**
 * One page of a list a repository returns (challenges, leagues, community labs, invitations): its
 * [items], and [next] to pass back for the following page (null on the last page).
 */
data class ItemPage<T>(val items: List<T>, val next: PageCursor?)
