package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.model.LabTooLargeException
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.oversizedPart
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.bodyOr
import com.wanadolabs.data.remote.dto.FirestoreListDto
import com.wanadolabs.data.remote.dto.toFirestoreDocument
import com.wanadolabs.data.remote.dto.toUserLab
import com.wanadolabs.data.remote.errorMessage
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.remote.send
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.random.Random
import kotlin.time.Clock
import kotlinx.serialization.builtins.ListSerializer

/**
 * A signed-in person's own labs, kept in Cloud Firestore at users/{uid}/labs/{labId} (the rules in
 * firebase/firestore.rules let only that person read or write them). A copy is kept on the device
 * so labs already synced still open with no connection.
 */
class UserLabsRepositoryImpl(
    private val auth: AuthRepository,
    private val prefs: PreferencesManager,
    private val http: HttpClient,
) : UserLabsRepository {
    override var labs by mutableStateOf(emptyList<UserLab>())
        private set

    override var syncing by mutableStateOf(false)
        private set

    override var error by mutableStateOf<Throwable?>(null)
        private set

    override var draft: UserLab? = null

    /** Whose labs [labs] holds, so the device copy is read once per account. */
    private var cachedFor = ""

    private fun collection(uid: String) =
        "https://firestore.googleapis.com/v1/projects/${BuildKonfig.FIREBASE_PROJECT_ID}" +
            "/databases/(default)/documents/users/$uid/labs"

    override suspend fun refresh() {
        val account =
            auth.account
                ?: run {
                    labs = emptyList()
                    return
                }
        if (cachedFor != account.uid) {
            labs = readCache(account.uid)
            cachedFor = account.uid
        }
        syncing = true
        error = null
        try {
            networkResult { fetchAll(account.uid) }
                .onSuccess {
                    labs = it.sortedByDescending(UserLab::updatedAt)
                    writeCache(account.uid, labs)
                }
                .onFailure { error = it }
        } finally {
            syncing = false
        }
    }

    /** Every lab on the server, page by page. */
    private suspend fun fetchAll(uid: String): List<UserLab> {
        val all = ArrayList<UserLab>()
        var pageToken = ""
        do {
            val page =
                call(HttpMethod.Get, collection(uid)) {
                        url.parameters.append("pageSize", PAGE_SIZE.toString())
                        if (pageToken.isNotEmpty()) url.parameters.append("pageToken", pageToken)
                    }
                    .let { response ->
                        response.bodyOr<FirestoreListDto> {
                            AccountException(
                                AccountProblem.LABS_UNREACHABLE,
                                response.status.value,
                            )
                        }
                    }
            page.documents.mapNotNullTo(all) { it.toUserLab() }
            pageToken = page.nextPageToken
        } while (pageToken.isNotEmpty())
        return all
    }

    override fun get(id: String): UserLab? =
        if (draft?.id == id) draft else labs.firstOrNull { it.id == id }

    override suspend fun save(lab: UserLab): Result<UserLab> = networkResult {
        val account = auth.account ?: throw AccountException(AccountProblem.SIGN_IN_TO_SAVE)
        // Checked here so a long lab gets a clear reason rather than the database's bare refusal.
        lab.oversizedPart()?.let { throw LabTooLargeException(it) }
        val saved =
            lab.copy(
                id = lab.id.ifBlank { newId() },
                updatedAt = Clock.System.now().toEpochMilliseconds(),
            )
        call(HttpMethod.Patch, "${collection(account.uid)}/${saved.id}") {
            contentType(ContentType.Application.Json)
            setBody(saved.toFirestoreDocument())
        }
        labs =
            (listOf(saved) + labs.filter { it.id != saved.id }).sortedByDescending {
                it.updatedAt
            }
        writeCache(account.uid, labs)
        saved
    }

    override suspend fun delete(id: String): Result<Unit> = networkResult {
        val account = auth.account ?: return@networkResult
        // Already gone is as good as deleted.
        call(HttpMethod.Delete, "${collection(account.uid)}/$id", allowNotFound = true)
        labs = labs.filter { it.id != id }
        writeCache(account.uid, labs)
    }

    override fun clear() {
        labs = emptyList()
        cachedFor = ""
        draft = null
    }

    /** One Firestore call on the person's behalf. A failure throws an [AccountException]. */
    private suspend fun call(
        method: HttpMethod,
        url: String,
        allowNotFound: Boolean = false,
        build: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val token = auth.token().getOrThrow()
        val response =
            http.send(url) {
                this.method = method
                bearerAuth(token)
                build()
            }
        val status = response.status
        if (!status.isSuccess() && !(allowNotFound && status == HttpStatusCode.NotFound))
            throw firestoreError(response)
        return response
    }

    private suspend fun firestoreError(response: HttpResponse): AccountException {
        val message = response.errorMessage()
        val status = response.status.value
        return when (status) {
            401,
            403 -> AccountException(AccountProblem.NOT_ALLOWED)
            404 ->
                AccountException(
                    if (message.contains("database", ignoreCase = true)) AccountProblem.NO_DATABASE
                    else AccountProblem.LAB_NOT_FOUND
                )
            else ->
                if (message.isBlank()) AccountException(AccountProblem.LABS_UNREACHABLE, status)
                else AccountException(AccountProblem.SERVER_MESSAGE, detail = message)
        }
    }

    private fun cacheKey(uid: String) = "$PREF_CACHE_PREFIX$uid"

    private fun readCache(uid: String): List<UserLab> = runCatching {
        NetworkJson.decodeFromString(
            cacheSerializer,
            prefs.getString(cacheKey(uid)) ?: return emptyList(),
        )
    }
        // An unreadable device copy is only a cache: the server copy replaces it.
        .getOrDefault(emptyList())

    private fun writeCache(uid: String, list: List<UserLab>) =
        prefs.putString(cacheKey(uid), NetworkJson.encodeToString(cacheSerializer, list))

    companion object {
        private const val PAGE_SIZE = 100
        private const val PREF_CACHE_PREFIX = "userlabs."
        private const val ID_LENGTH = 20
        private const val ALPHABET =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        private val cacheSerializer = ListSerializer(UserLab.serializer())

        /** A Firestore-style random document id. */
        private fun newId(): String =
            (1..ID_LENGTH).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")
    }
}
