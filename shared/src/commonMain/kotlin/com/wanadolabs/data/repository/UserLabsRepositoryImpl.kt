package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.AppConfig
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.jsonOf
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.toJson
import com.wanadolabs.data.httpRequest
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.AuthException
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.nowMillis
import kotlin.random.Random
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/**
 * A signed-in person's own labs, kept in Cloud Firestore at users/{uid}/labs/{labId} (the rules in
 * firebase/firestore.rules let only that person read or write them). A copy is kept on the device
 * so labs already synced still open with no connection.
 */
class UserLabsRepositoryImpl(
    private val auth: AuthRepository,
    private val prefs: PreferencesManager,
) : UserLabsRepository {
    override var labs by mutableStateOf(emptyList<UserLab>())
        private set

    override var syncing by mutableStateOf(false)
        private set

    override var error by mutableStateOf("")
        private set

    /** An unsaved lab from Lab Studio, so "Try it" can open it on the bench before it is saved. */
    override var draft: UserLab? = null

    private var cachedFor = ""

    private fun base(uid: String) =
        "https://firestore.googleapis.com/v1/projects/${AppConfig.FIREBASE_PROJECT_ID}/databases/(default)/documents/users/$uid/labs"

    /** Shows the device copy at once, then replaces it with what the server has. */
    override suspend fun refresh() {
        val a =
            auth.account
                ?: run {
                    labs = emptyList()
                    return
                }
        if (cachedFor != a.uid) {
            labs = readCache(a.uid)
            cachedFor = a.uid
        }
        syncing = true
        error = ""
        try {
            val all = ArrayList<UserLab>()
            var page = ""
            do {
                val r =
                    httpRequest(
                        "GET",
                        base(a.uid) +
                            "?pageSize=100" +
                            (if (page.isEmpty()) "" else "&pageToken=$page"),
                        headers(),
                        null,
                    )
                if (!r.ok) throw AuthException(firestoreError(r.body, r.status))
                val j = parseJson(r.body)
                j["documents"]?.items.orEmpty().mapNotNullTo(all) { fromDocument(it) }
                page = j["nextPageToken"].str("")
            } while (page.isNotEmpty())
            labs = all.sortedByDescending { it.updatedAt }
            writeCache(a.uid, labs)
        } catch (e: Exception) {
            error = e.message ?: "Could not load your labs."
        } finally {
            syncing = false
        }
    }

    override fun get(id: String): UserLab? =
        if (draft?.id == id) draft else labs.firstOrNull { it.id == id }

    /** Creates or overwrites a lab. Returns the saved copy. */
    override suspend fun save(lab: UserLab): UserLab {
        val a = auth.account ?: throw AuthException("Sign in to save labs to your account.")
        val saved = lab.copy(id = lab.id.ifBlank { newId() }, updatedAt = nowMillis())
        val doc =
            jsonOf(
                "fields" to
                    jsonOf(
                        "title" to str(saved.title),
                        "field" to str(saved.field),
                        "activity" to str(saved.activity),
                        "json" to str(saved.json),
                        "updatedAt" to jsonOf("integerValue" to saved.updatedAt.toString()),
                        "blurb" to str(saved.blurb),
                        "picture" to str(saved.picture),
                    )
            )
        val r =
            httpRequest(
                "PATCH",
                "${base(a.uid)}/${saved.id}",
                headers() + ("Content-Type" to "application/json"),
                doc.toJson(),
            )
        if (!r.ok) throw AuthException(firestoreError(r.body, r.status))
        labs =
            (listOf(saved) + labs.filter { it.id != saved.id }).sortedByDescending { it.updatedAt }
        writeCache(a.uid, labs)
        return saved
    }

    override suspend fun delete(id: String) {
        val a = auth.account ?: return
        val r = httpRequest("DELETE", "${base(a.uid)}/$id", headers(), null)
        if (!r.ok && r.status != 404) throw AuthException(firestoreError(r.body, r.status))
        labs = labs.filter { it.id != id }
        writeCache(a.uid, labs)
    }

    override fun clear() {
        labs = emptyList()
        cachedFor = ""
        draft = null
    }

    private suspend fun headers() = mapOf("Authorization" to "Bearer ${auth.token()}")

    private fun str(v: String) = jsonOf("stringValue" to v)

    private fun fromDocument(d: JsonElement): UserLab? {
        val f = d["fields"] ?: return null
        val id = d["name"].str().substringAfterLast('/')
        val json = f["json"]?.get("stringValue").str()
        if (id.isBlank() || json.isBlank()) return null
        return UserLab(
            id,
            f["title"]?.get("stringValue").str("Untitled lab"),
            f["field"]?.get("stringValue").str(),
            f["activity"]?.get("stringValue").str("build"),
            json,
            f["updatedAt"]?.get("integerValue").str("0").toLongOrNull() ?: 0L,
            f["blurb"]?.get("stringValue").str(),
            f["picture"]?.get("stringValue").str(),
        )
    }

    private fun readCache(uid: String): List<UserLab> = runCatching {
        parseJson(prefs.getString("userlabs.$uid") ?: return emptyList()).items.map {
            UserLab(
                it["id"].str(),
                it["title"].str(),
                it["field"].str(),
                it["activity"].str(),
                it["json"].str(),
                it["updatedAt"].str("0").toLong(),
                it["blurb"].str(),
                it["picture"].str(),
            )
        }
    }
        .getOrDefault(emptyList())

    private fun writeCache(uid: String, list: List<UserLab>) =
        prefs.putString(
            "userlabs.$uid",
            JsonArray(
                    list.map {
                        jsonOf(
                            "id" to it.id,
                            "title" to it.title,
                            "field" to it.field,
                            "activity" to it.activity,
                            "json" to it.json,
                            "updatedAt" to it.updatedAt.toString(),
                            "blurb" to it.blurb,
                            "picture" to it.picture,
                        )
                    }
                )
                .toJson(),
        )

    private fun firestoreError(body: String, status: Int): String {
        val msg = runCatching { parseJson(body)["error"]?.get("message").str() }.getOrDefault("")
        return when (status) {
            401,
            403 -> "Your account isn't allowed to do that. Try signing out and in again."
            404 ->
                if (msg.contains("database", true))
                    "The labs database isn't set up yet (Firestore)."
                else "That lab wasn't found."
            else -> msg.ifBlank { "Could not reach your labs ($status)." }
        }
    }

    companion object {
        private const val ALPHABET =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

        fun newId(): String =
            (1..20).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")
    }
}
