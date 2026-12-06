package com.wanadolabs.league

import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.challenge.AttemptDocument
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.league.InvitationDocument
import com.wanadolabs.data.league.InvitationPreview
import com.wanadolabs.data.league.LeagueDocument
import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.data.league.LeagueInvitationState
import com.wanadolabs.data.league.LeaguePaths
import com.wanadolabs.data.league.LeagueRole
import com.wanadolabs.data.league.LeagueStatus
import com.wanadolabs.data.league.MemberDocument
import com.wanadolabs.data.remote.firestore.FirestoreValues
import io.ktor.http.HttpStatusCode
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/**
 * A Firestore for league tests: documents it holds answer gets and batch gets, [queries] answer
 * queries by collection id, and every commit is recorded ([commits]). [refuseCommit] makes the next
 * commit fail as Firestore would; [afterCommit] lets a test change the documents a commit wrote.
 */
class LeagueServer(uid: String = ME) {
    val firestore = TestFirestore(TestAuth.signedIn(uid))
    val client = firestore.client

    private val documents = mutableMapOf<String, JsonObject>()
    /** Paths whose reads the rules refuse. */
    val refused = mutableSetOf<String>()
    /** Collection id → the paths of the documents a query on it returns, in order. */
    val queries = mutableMapOf<String, List<String>>()
    /** Google's error status for the next commit, such as PERMISSION_DENIED; null to succeed. */
    var refuseCommit: String? = null
    var afterCommit: () -> Unit = {}

    init {
        firestore.reply = { request ->
            val url = request.url.toString()
            val path = url.removePrefix("${TestFirestore.DOCUMENTS_URL}/")
            when {
                url.endsWith(":commit") -> {
                    val refusal = refuseCommit
                    refuseCommit = null
                    val hook = afterCommit
                    afterCommit = {}
                    hook()
                    if (refusal == null) json("{}") else failure(HttpStatusCode.BadRequest, refusal)
                }
                url.endsWith(":runQuery") -> json(queryReply(firestore.body(request)))
                url.endsWith(":batchGet") -> json(batchReply(firestore.body(request)))
                path in refused -> failure(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
                else ->
                    documents[path]?.let { json(document(path, it).toString()) }
                        ?: failure(HttpStatusCode.NotFound, "NOT_FOUND", "Document not found")
            }
        }
    }

    inline fun <reified T> put(path: String, value: T) = store(path, serializer<T>(), value)

    fun <T> store(path: String, serializer: KSerializer<T>, value: T) {
        documents[path] = FirestoreValues.encode(serializer, value)
    }

    fun remove(path: String) {
        documents.remove(path)
    }

    /** The writes of every commit so far, in order. */
    val commits: List<List<Write>>
        get() =
            firestore.requests
                .filter { it.url.toString().endsWith(":commit") }
                .map { request ->
                    firestore.body(request)["writes"]!!.jsonArray.map { Write(it.jsonObject) }
                }

    /** The bodies of every query so far. */
    val sentQueries: List<JsonObject>
        get() =
            firestore.requests
                .filter { it.url.toString().endsWith(":runQuery") }
                .map { firestore.body(it)["structuredQuery"]!!.jsonObject }

    // ---- Fixtures ------------------------------------------------------------------------------

    fun league(
        id: String = LEAGUE,
        owner: String = ME,
        memberCount: Int = 2,
        memberLimit: Int = 10,
        roundCount: Int = 0,
        activeRoundId: String? = null,
    ) =
        put(
            LeaguePaths.league(id),
            LeagueDocument(
                name = "Spark Club",
                description = "Friday circuits",
                emblemId = LeagueEmblem.BOLT,
                ownerId = owner,
                memberLimit = memberLimit,
                memberCount = memberCount,
                memberChangeId = owner,
                status = LeagueStatus.ACTIVE,
                roundCount = roundCount,
                activeRoundId = activeRoundId,
                createdAt = EARLIER,
            ),
        )

    fun member(
        uid: String,
        role: LeagueRole = LeagueRole.MEMBER,
        points: Int = 0,
        leagueId: String = LEAGUE,
    ) =
        put(
            LeaguePaths.member(leagueId, uid),
            MemberDocument(uid, role, points, joinedAt = EARLIER),
        )

    fun attempt(
        roundId: String,
        uid: String,
        state: AttemptState,
        stars: List<Int> = emptyList(),
    ) =
        put(
            LeaguePaths.attempt(LEAGUE, roundId, uid),
            AttemptDocument(
                uid,
                state,
                stars,
                stars.sum(),
                stars.size,
                joinedAt = EARLIER,
                startedAt = EARLIER.takeIf { state != AttemptState.JOINED },
            ),
        )

    fun invitation(
        id: String,
        state: LeagueInvitationState = LeagueInvitationState.ACTIVE,
        uses: Int = 0,
        maxUses: Int = 5,
        recipient: String? = null,
        createdAt: Instant = EARLIER,
        inviter: String = OTHER,
    ) =
        put(
            LeaguePaths.invitation(id),
            InvitationDocument(
                leagueId = LEAGUE,
                inviterId = inviter,
                state = state,
                maxUses = maxUses,
                uses = uses,
                preview = InvitationPreview("Spark Club", LeagueEmblem.BOLT),
                recipientId = recipient,
                createdAt = createdAt,
            ),
        )

    private fun queryReply(body: JsonObject): String {
        val query = body["structuredQuery"]!!.jsonObject
        val collection =
            query["from"]!!.jsonArray[0].jsonObject["collectionId"]!!.jsonPrimitive.content
        val found =
            queries[collection].orEmpty().mapNotNull { path ->
                documents[path]?.let { buildJsonObject { put("document", document(path, it)) } }
            }
        return buildJsonArray { found.forEach(::add) }.toString()
    }

    private fun batchReply(body: JsonObject): String {
        val names = body["documents"]!!.jsonArray.map { it.jsonPrimitive.content }
        return buildJsonArray {
            names.forEach { name ->
                val path = name.removePrefix("${TestFirestore.NAME_ROOT}/")
                add(
                    buildJsonObject {
                        documents[path]?.let { put("found", document(path, it)) }
                            ?: put("missing", name)
                    }
                )
            }
        }
            .toString()
    }

    private fun document(path: String, fields: JsonObject) = buildJsonObject {
        put("name", "${TestFirestore.NAME_ROOT}/$path")
        put("fields", fields)
        put("updateTime", UPDATED.toString())
    }

    companion object {
        const val ME = "u1"
        const val OTHER = "u2"
        const val THIRD = "u3"
        const val LEAGUE = "league000000000000001"
        val NOW = Instant.parse("2026-12-06T12:00:00Z")
        val EARLIER = NOW - 2.hours
        /** When every stored document last changed, for preconditions. */
        val UPDATED = NOW - 1.hours
        val clock =
            object : Clock {
                override fun now() = NOW
            }
    }
}

/** One write of a commit, as Firestore's REST API received it. */
class Write(private val json: JsonObject) {
    val isDelete: Boolean = "delete" in json

    /** The document's path from the database root. */
    val path: String =
        (json["delete"]?.jsonPrimitive?.content
                ?: json["update"]!!.jsonObject["name"]!!.jsonPrimitive.content)
            .removePrefix("${TestFirestore.NAME_ROOT}/")

    /** The plain value of a written field, or null when the write doesn't carry it. */
    fun field(name: String): JsonElement? =
        json["update"]?.jsonObject?.get("fields")?.jsonObject?.get(name)?.let {
            FirestoreValues.plain(it.jsonObject)
        }

    /** The field mask of a partial write; null when the write replaces the document. */
    val mask: List<String>? =
        json["updateMask"]?.jsonObject?.get("fieldPaths")?.jsonArray?.map {
            it.jsonPrimitive.content
        }

    /** Field → amount, for every increment. */
    val increments: Map<String, Long> =
        transforms()
            .filter { "increment" in it }
            .associate {
                it["fieldPath"]!!.jsonPrimitive.content to
                    FirestoreValues.plain(it["increment"]!!.jsonObject)
                        .jsonPrimitive
                        .content
                        .toLong()
            }

    /** Fields set to the commit's time. */
    val serverTimes: List<String> =
        transforms()
            .filter { "setToServerValue" in it }
            .map { it["fieldPath"]!!.jsonPrimitive.content }

    /** `exists=true`, `exists=false`, `updateTime=…`, or null. */
    val precondition: String? =
        json["currentDocument"]?.jsonObject?.entries?.single()?.let { (key, value) ->
            "$key=${value.jsonPrimitive.content}"
        }

    private fun transforms(): List<JsonObject> =
        json["updateTransforms"]?.jsonArray?.map { it.jsonObject }.orEmpty()

    override fun toString() = json.toString()
}
