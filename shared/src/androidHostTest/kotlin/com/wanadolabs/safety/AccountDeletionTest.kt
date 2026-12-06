package com.wanadolabs.safety

import com.russhwolf.settings.MapSettings
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.DOCUMENTS_URL
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.AccountDeletion
import com.wanadolabs.safety.DeletionFakes.LeavingLeagues
import com.wanadolabs.safety.DeletionFakes.WithdrawingPublishing
import com.wanadolabs.safety.Replies.collectionOf
import com.wanadolabs.safety.Replies.fields
import com.wanadolabs.safety.Replies.path
import com.wanadolabs.safety.Replies.writes
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Account deletion against a scripted Firestore: which documents each step finds, and the commits
 * it makes from them, in order.
 */
class AccountDeletionTest {
    private val auth = DeletingAuth()
    private val firestore = TestFirestore(auth)
    private val leagues = LeavingLeagues()
    private val publishing = WithdrawingPublishing()
    private val prefs = PreferencesManager(MapSettings())
    private val deletion = AccountDeletion(auth, firestore.client, leagues, publishing, prefs)

    /** Documents by path for gets, query replies by `parent|collection`. */
    private val documents = HashMap<String, String>()
    private val queries = HashMap<String, String>()
    /** Commits whose first write is at one of these paths are refused by the rules. */
    private val refused = HashSet<String>()

    init {
        firestore.reply = { request -> answer(request) }
    }

    @Test
    fun deletesEveryPartOfAnActiveAccountInOrder() = runBlocking {
        account("active")
        queries["|attempts"] =
            Replies.query(
                attempt("challenges/c1/attempts/u1", "playing"),
                attempt("challenges/c2/attempts/u1", "joined"),
                attempt("challenges/c3/attempts/u1", "finished"),
            )
        documents["challenges/c1"] = challenge(creator = "u2", participants = 2)
        documents["challenges/c2"] = challenge(creator = "u1", participants = 1)
        leagues.joined += listOf("l1", "l2")
        queries["|communityLabs"] =
            Replies.query(
                lab("communityLabs/lab1", "published"),
                lab("communityLabs/lab2", "restricted"),
                lab("communityLabs/lab3", "withdrawn"),
            )
        queries["|likes"] = Replies.query(Replies.document("communityLabs/lab9/likes/u1"))
        queries["users/u1|saved"] = Replies.query(Replies.document("users/u1/saved/lab8"))
        queries["users/u1|labs"] = Replies.query(Replies.document("users/u1/labs/own"))
        queries["progress/u1|rewards"] = Replies.query(Replies.document("progress/u1/rewards/r1"))
        documents["profiles/u1"] =
            Replies.document("profiles/u1", "username" to Replies.string("ada"))

        deletion.delete(PASSWORD).getOrThrow()

        assertEquals(
            listOf(
                listOf("accounts/u1"),
                // Withdrawing counts on the challenge, as the rules require.
                listOf("challenges/c1/attempts/u1", "challenges/c1"),
                listOf("challenges/c2"),
                listOf("communityLabs/lab9/likes/u1", "communityLabs/lab9"),
                listOf("users/u1/saved/lab8", "communityLabs/lab8"),
                listOf("users/u1/labs/own"),
                listOf("progress/u1/rewards/r1"),
                listOf("progress/u1"),
                listOf("profiles/u1", "usernames/ada"),
                listOf("accounts/u1"),
            ),
            commits().map { writes -> writes.map { it.path() } },
        )
        val (deleting, withdrawn, cancelled) = commits().map { it.first() }
        assertEquals(Replies.string("deleting").json(), deleting.fields()["status"])
        assertEquals(Replies.string("withdrawn").json(), withdrawn.fields()["state"])
        assertEquals(Replies.string("cancelled").json(), cancelled.fields()["status"])
        // Leagues and labs go through their own areas; restricted and withdrawn labs stay.
        assertEquals(listOf("l1", "l2"), leagues.left)
        assertEquals(listOf("lab1"), publishing.withdrawn)
        assertEquals(Replies.string("deleted").json(), commits().last()[0].fields()["status"])
        // Signed in to check the password, and again just before the account goes.
        assertEquals(listOf("sign in", "sign in", "delete"), auth.calls)
    }

    @Test
    fun anAttemptInAClosedChallengeStaysAsItIs() = runBlocking {
        account("deleting")
        queries["|attempts"] = Replies.query(attempt("challenges/c1/attempts/u1", "playing"))
        documents["challenges/c1"] = challenge(creator = "u2", participants = 2)
        refused += "challenges/c1/attempts/u1"

        deletion.delete(PASSWORD).getOrThrow()

        assertEquals(listOf("delete"), auth.calls.takeLast(1))
        assertEquals(listOf("accounts/u1"), commits().last().map { it.path() })
    }

    @Test
    fun aDeletionAlreadyMarkedDeletedOnlyDeletesTheSignIn() = runBlocking {
        account("deleted")
        assertTrue(deletion.unfinished().getOrThrow())

        deletion.delete(PASSWORD).getOrThrow()

        assertTrue(commits().isEmpty())
        assertEquals(listOf("sign in", "sign in", "delete"), auth.calls)
    }

    @Test
    fun withoutAPublicIdentityOnlyTheOwnCollectionsGo() = runBlocking {
        queries["users/u1|labs"] = Replies.query(Replies.document("users/u1/labs/own"))

        deletion.delete(PASSWORD).getOrThrow()

        assertEquals(
            listOf(listOf("users/u1/labs/own")),
            commits().map { w -> w.map { it.path() } },
        )
        assertTrue(firestore.requests.none { firestore.collectionOfOrNull(it) == "attempts" })
    }

    @Test
    fun aWrongPasswordChangesNothing() = runBlocking {
        auth.wrongPassword = true
        prefs.putString(CLAIMS, "[]")
        val failure = deletion.delete("nope").exceptionOrNull()
        assertEquals(AccountProblem.WRONG_CREDENTIALS, assertIs<AccountException>(failure).problem)
        assertTrue(firestore.requests.isEmpty())
        assertEquals("[]", prefs.getString(CLAIMS))
    }

    @Test
    fun theAccountsWaitingCompletionsAndClaimsGoWithIt() = runBlocking {
        val kept =
            listOf(
                "progression.pending.device",
                "progression.pending.account.u2",
                "progression.claims.account.u2",
            )
        (kept + COMPLETIONS + CLAIMS).forEach { prefs.putString(it, "[]") }

        deletion.delete(PASSWORD).getOrThrow()

        assertNull(prefs.getString(COMPLETIONS))
        assertNull(prefs.getString(CLAIMS))
        kept.forEach { assertEquals("[]", prefs.getString(it)) }
    }

    private fun account(status: String) {
        documents["accounts/u1"] =
            Replies.document("accounts/u1", "status" to Replies.string(status))
    }

    private fun commits() =
        firestore.requests
            .filter { it.url.toString().endsWith(":commit") }
            .map { firestore.writes(it) }

    private fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val url = request.url.toString()
        return when {
            request.method == HttpMethod.Get ->
                documents[url.removePrefix("$DOCUMENTS_URL/")]?.let { json(it) }
                    ?: respond("", HttpStatusCode.NotFound)
            url.endsWith(":runQuery") -> {
                val parent =
                    url.removePrefix(DOCUMENTS_URL).removePrefix("/").removeSuffix(":runQuery")
                json(queries["$parent|${firestore.collectionOf(request)}"] ?: Replies.query())
            }
            firestore.writes(request).first().path() in refused ->
                failure(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
            else -> json("{}")
        }
    }

    private fun TestFirestore.collectionOfOrNull(request: HttpRequestData) =
        if (request.url.toString().endsWith(":runQuery")) collectionOf(request) else null

    private fun String.json() = com.wanadolabs.data.remote.NetworkJson.parseToJsonElement(this)

    /** Signed in as u1; records sign-ins and the account's deletion. */
    private class DeletingAuth : AuthRepository {
        val calls = ArrayList<String>()
        var wrongPassword = false
        override val account =
            Account("u1", "ada@example.com", "Ada", "id-token", "r", Long.MAX_VALUE)
        override val signedIn = true

        override suspend fun signUp(name: String, email: String, password: String) =
            Result.success(account)

        override suspend fun signIn(email: String, password: String): Result<Account> {
            if (wrongPassword)
                return Result.failure(AccountException(AccountProblem.WRONG_CREDENTIALS))
            calls += "sign in"
            return Result.success(account)
        }

        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)

        override fun signOut() = Unit

        override suspend fun token() = Result.success(account.idToken)

        override suspend fun deleteAccount(): Result<Unit> {
            calls += "delete"
            return Result.success(Unit)
        }
    }

    private companion object {
        const val PASSWORD = "secret"
        /** u1's outbox on the device. */
        const val COMPLETIONS = "progression.pending.account.u1"
        const val CLAIMS = "progression.claims.account.u1"

        fun attempt(path: String, state: String) =
            Replies.document(path, "uid" to Replies.string("u1"), "state" to Replies.string(state))

        fun lab(path: String, status: String) =
            Replies.document(path, "status" to Replies.string(status))

        fun challenge(creator: String, participants: Int) =
            Replies.document(
                "challenges/x",
                "creatorId" to Replies.string(creator),
                "status" to Replies.string("open"),
                "participantCount" to Replies.integer(participants),
            )
    }
}
