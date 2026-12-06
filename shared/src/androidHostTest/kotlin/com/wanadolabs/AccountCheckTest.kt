package com.wanadolabs

import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AccountEnding
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.repository.AuthRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/**
 * An account deleted on another device is signed out here when the app checks it, with a notice; a
 * check that can't reach the server changes nothing.
 */
class AccountCheckTest {
    @Test
    fun anAccountDeletedElsewhereIsSignedOutWithANotice() = runBlocking {
        val auth = signedIn(HttpStatusCode.BadRequest, """{"error":{"message":"USER_NOT_FOUND"}}""")
        auth.verify()
        assertNull(auth.account)
        assertEquals(AccountEnding.ENDED_ELSEWHERE, auth.ending)
        auth.dismissEnding()
        assertNull(auth.ending)
    }

    @Test
    fun aLiveAccountStaysSignedIn() = runBlocking {
        val auth = signedIn(HttpStatusCode.OK, """{"users":[{"localId":"u1"}]}""")
        auth.verify()
        assertNotNull(auth.account)
        assertNull(auth.ending)
    }

    @Test
    fun aServerProblemDoesNotSignAnyoneOut() = runBlocking {
        val auth = signedIn(HttpStatusCode.ServiceUnavailable, "")
        auth.verify()
        assertNotNull(auth.account)
        assertNull(auth.ending)
    }

    /** A learner signed in on this device, and the accounts service answering [status], [body]. */
    private fun signedIn(status: HttpStatusCode, body: String): AuthRepositoryImpl {
        val prefs = PreferencesManager(MapSettings())
        val account =
            Account("u1", "a@example.com", "Ada", "token", "refresh", expiresAt = Long.MAX_VALUE)
        prefs.putString("account", NetworkJson.encodeToString(Account.serializer(), account))
        val http =
            HttpClient(
                MockEngine {
                    respond(
                        body,
                        status,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            ) {
                expectSuccess = false
                install(ContentNegotiation) { json(NetworkJson) }
            }
        return AuthRepositoryImpl(prefs, http)
    }
}
