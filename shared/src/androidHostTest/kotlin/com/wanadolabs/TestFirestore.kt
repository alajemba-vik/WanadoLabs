package com.wanadolabs

import com.wanadolabs.data.model.Account
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.repository.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * A [FirestoreClient] against a mock server, for repository tests: every request is kept in
 * [requests], and [reply] answers them (an empty success unless a test sets it).
 */
class TestFirestore(auth: AuthRepository = TestAuth.signedIn()) {
    val requests = ArrayList<HttpRequestData>()
    var reply: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { json("{}") }

    val client =
        FirestoreClient(
            HttpClient(
                MockEngine { request ->
                    requests += request
                    reply(request)
                }
            ) {
                expectSuccess = false
            },
            auth,
            projectId = PROJECT,
        )

    /** The JSON body of [request]. */
    fun body(request: HttpRequestData = requests.last()): JsonObject =
        NetworkJson.parseToJsonElement((request.body as TextContent).text).jsonObject

    companion object {
        const val PROJECT = "demo"
        /** The start of every document name. */
        const val NAME_ROOT = "projects/$PROJECT/databases/(default)/documents"
        const val DOCUMENTS_URL = "https://firestore.googleapis.com/v1/$NAME_ROOT"
        private val JSON_HEADERS = headersOf(HttpHeaders.ContentType, "application/json")

        fun MockRequestHandleScope.json(text: String) =
            respond(text, HttpStatusCode.OK, JSON_HEADERS)

        /** A failure as Firestore words it: Google's error [code] such as PERMISSION_DENIED. */
        fun MockRequestHandleScope.failure(
            status: HttpStatusCode,
            code: String,
            message: String = "Refused",
        ) =
            respond(
                """{"error": {"code": ${status.value}, "message": "$message", "status": "$code"}}""",
                status,
                JSON_HEADERS,
            )
    }
}

/** Accounts for tests: signed in with a token that never expires, or signed out. */
object TestAuth {
    fun signedIn(uid: String = "u1"): AuthRepository = SignedIn(uid)

    val signedOut: AuthRepository = SignedIn(uid = null)

    private class SignedIn(uid: String?) : AuthRepository {
        override val account = uid?.let {
            Account(it, "$it@example.com", "Ada", "id-token", "refresh", Long.MAX_VALUE)
        }
        override val signedIn = account != null

        override suspend fun signUp(name: String, email: String, password: String) = me()

        override suspend fun signIn(email: String, password: String) = me()

        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)

        override fun signOut() = Unit

        override suspend fun deleteAccount() = me().map {}

        override suspend fun token() = me().map(Account::idToken)

        private fun me(): Result<Account> =
            account?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("Signed out"))
    }
}
