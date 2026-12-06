package com.wanadolabs.activity

import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.DOCUMENTS_URL
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.activity.ActivityAction
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.ActivityException
import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.activity.ActivityProblem
import com.wanadolabs.data.activity.ActivityRepositoryImpl
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.safety.Replies
import com.wanadolabs.safety.Replies.fields
import com.wanadolabs.safety.Replies.path
import com.wanadolabs.safety.Replies.writes
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The activity feed and the activity writer against a mock Firestore. */
class ActivityRepositoryTest {
    private val firestore = TestFirestore()
    private val activity = ActivityRepositoryImpl(TestAuth.signedIn("u1"), firestore.client)

    @Test
    fun feedReadsTheLearnersOwnEntriesNewestFirst() = runBlocking {
        firestore.reply = {
            json(
                Replies.query(
                    Replies.document(
                        "users/u1/activity/challenge_invitation~c1~-~u2",
                        "category" to Replies.string("challenge_invitation"),
                        "resourceKind" to Replies.string("challenge"),
                        "resourceId" to Replies.string("c1"),
                        "actorId" to Replies.string("u2"),
                        "createdAt" to Replies.timestamp(),
                        "read" to Replies.boolean(false),
                        "action" to Replies.string("pending"),
                    )
                )
            )
        }
        val entry = activity.feed().getOrThrow().entries.single()

        assertEquals(ActivityCategory.CHALLENGE_INVITATION, entry.category)
        assertEquals(ResourceKind.CHALLENGE, entry.resource.kind)
        assertEquals("c1", entry.resource.id)
        assertEquals("u2", entry.actorId)
        assertEquals(ActivityAction.PENDING, entry.action)
        assertFalse(entry.read)
        // The direct invitation it answers is `{challenge}~{reader}`.
        assertEquals("c1~u1", entry.invitationId)

        val request = firestore.requests.single()
        assertEquals("$DOCUMENTS_URL/users/u1:runQuery", request.url.toString())
        val sent = firestore.body(request)["structuredQuery"]!!.jsonObject
        assertEquals(
            "createdAt",
            sent["orderBy"]!!
                .jsonArray[0]
                .jsonObject["field"]!!
                .jsonObject["fieldPath"]!!
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun unreadCountCountsUnreadEntriesOnly() = runBlocking {
        firestore.reply = { json(Replies.count(4)) }
        assertEquals(4, activity.unreadCount().getOrThrow())

        val request = firestore.requests.single()
        assertEquals("$DOCUMENTS_URL/users/u1:runAggregationQuery", request.url.toString())
        assertEquals(
            NetworkJson.parseToJsonElement(
                """{"fieldFilter": {"field": {"fieldPath": "read"}, "op": "EQUAL",
                "value": {"booleanValue": false}}}"""
            ),
            firestore
                .body(request)["structuredAggregationQuery"]!!
                .jsonObject["structuredQuery"]!!
                .jsonObject["where"],
        )
    }

    @Test
    fun markReadChangesOnlyReadOnAnExistingEntry() = runBlocking {
        activity.markRead("e1").getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals("users/u1/activity/e1", write.path())
        assertEquals(Replies.boolean(true).json(), write.fields()["read"])
        assertEquals("""{"fieldPaths":["read"]}""", write["updateMask"].toString())
        assertEquals("""{"exists":true}""", write["currentDocument"].toString())
    }

    @Test
    fun markAllReadMarksEveryUnreadEntryUntilNoneAreLeft() = runBlocking {
        firestore.reply = { request ->
            if (request.url.toString().endsWith(":runQuery"))
                json(
                    Replies.query(
                        Replies.document(
                            "users/u1/activity/e1",
                            "category" to Replies.string("challenge_completed"),
                            "resourceKind" to Replies.string("challenge"),
                            "resourceId" to Replies.string("c1"),
                            "read" to Replies.boolean(false),
                        )
                    )
                )
            else json("{}")
        }
        activity.markAllRead().getOrThrow()

        // One page smaller than a full page: one query, one commit.
        val (query, commit) = firestore.requests
        assertEquals(
            "300",
            firestore.body(query)["structuredQuery"]!!.jsonObject["limit"].toString(),
        )
        assertEquals(listOf("users/u1/activity/e1"), firestore.writes(commit).map { it.path() })
    }

    @Test
    fun recordAnswerSetsTheActionOnly() = runBlocking {
        activity.recordAnswer("e1", ActivityAction.ACCEPTED).getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals(Replies.string("accepted").json(), write.fields()["action"])
        assertEquals("""{"fieldPaths":["action"]}""", write["updateMask"].toString())
    }

    @Test
    fun aPeerNoticeNamesTheActorAndLandsOnItsDedupId() = runBlocking {
        activity.deliver(listOf(ActivityNotice.challengeInvitation("u2", "c1"))).getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals("users/u2/activity/challenge_invitation~c1~-~u1", write.path())
        val fields = write.fields()
        assertEquals(Replies.string("challenge_invitation").json(), fields["category"])
        assertEquals(Replies.string("challenge").json(), fields["resourceKind"])
        assertEquals(Replies.string("u1").json(), fields["actorId"])
        assertEquals(Replies.string("pending").json(), fields["action"])
        assertEquals(Replies.boolean(false).json(), fields["read"])
        assertEquals("""{"exists":false}""", write["currentDocument"].toString())
        assertEquals(
            "createdAt",
            write["updateTransforms"]!!
                .jsonArray[0]
                .jsonObject["fieldPath"]!!
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun selfAndModeratorNoticesNameNoActor() = runBlocking {
        activity
            .deliver(
                listOf(
                    ActivityNotice.rankPromotion(Rank.INVENTOR),
                    ActivityNotice.publicationApproved("u3", "lab1", 2),
                    ActivityNotice.leagueRoundStarted("u4", "l1", "r1"),
                )
            )
            .getOrThrow()

        val (rank, publication, round) = firestore.requests.map { firestore.writes(it).single() }
        assertEquals("users/u1/activity/rank_promotion~u1~INVENTOR~self", rank.path())
        assertEquals(Replies.string("profile").json(), rank.fields()["resourceKind"])
        assertNull(rank.fields()["actorId"])
        assertNull(rank.fields()["action"])
        assertEquals("users/u3/activity/publication_approved~lab1~2~self", publication.path())
        assertNull(publication.fields()["actorId"])
        assertEquals("users/u4/activity/league_round_started~l1~r1~u1", round.path())
    }

    @Test
    fun deliverySkipsEntriesAlreadyThereOrRefusedByTheRecipient() = runBlocking {
        var call = 0
        firestore.reply = {
            when (call++) {
                0 -> failure(HttpStatusCode.Conflict, "ALREADY_EXISTS")
                1 -> failure(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
                else -> json("{}")
            }
        }
        val notices = listOf("u2", "u3", "u4").map { ActivityNotice.challengeCompleted(it, "c1") }
        assertTrue(activity.deliver(notices).isSuccess)
        assertEquals(3, firestore.requests.size)
    }

    @Test
    fun deliveryStopsAtAnyOtherFailure() = runBlocking {
        firestore.reply = { failure(HttpStatusCode.ServiceUnavailable, "UNAVAILABLE") }
        val failure =
            activity
                .deliver(listOf(ActivityNotice.leagueMemberJoined("u2", "l1")))
                .exceptionOrNull()
        assertEquals(FirestoreProblem.UNAVAILABLE, assertIs<FirestoreException>(failure).problem)
    }

    @Test
    fun signedOutTheFeedAsksToSignIn() = runBlocking {
        val signedOut = ActivityRepositoryImpl(TestAuth.signedOut, firestore.client)
        val failure = assertIs<ActivityException>(signedOut.feed().exceptionOrNull())
        assertEquals(ActivityProblem.SIGN_IN_FIRST, failure.problem)
        assertTrue(firestore.requests.isEmpty())
    }

    private fun String.json() = NetworkJson.parseToJsonElement(this)
}
