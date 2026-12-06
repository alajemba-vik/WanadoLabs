package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.model.LabTooLargeException
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.oversizedPart
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.dto.UserLabDocument
import com.wanadolabs.data.remote.dto.toDocument
import com.wanadolabs.data.remote.dto.toUserLab
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import kotlin.time.Clock
import kotlinx.serialization.builtins.ListSerializer

/**
 * A signed-in person's own labs, kept in Cloud Firestore at users/{uid}/labs/{labId} through
 * [FirestoreClient] (the rules in firebase/firestore.rules let only that person read or write
 * them). A copy is kept on the device so labs already synced still open with no connection.
 */
class UserLabsRepositoryImpl(
    private val auth: AuthRepository,
    private val prefs: PreferencesManager,
    private val firestore: FirestoreClient,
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

    private fun labPath(uid: String, id: String) = "users/$uid/$LABS/$id"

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
        val query = FirestoreQuery(LABS, parent = "users/$uid", limit = PAGE_SIZE)
        val all = ArrayList<UserLab>()
        var cursor: PageCursor? = null
        do {
            val page = firestore.query<UserLabDocument>(query, after = cursor)
            page.items.mapNotNullTo(all) { it.data.toUserLab(it.id) }
            cursor = page.next
        } while (cursor != null)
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
                id = lab.id.ifBlank { DocumentIds.newDocumentId() },
                updatedAt = Clock.System.now().toEpochMilliseconds(),
                communityLabId = lab.communityLabId ?: get(lab.id)?.communityLabId,
            )
        // Merged, so a publication link written from another device stays even when this copy
        // has none: every other field is written whole (none is null).
        firestore.commit(
            DocumentWrite.set(labPath(account.uid, saved.id), saved.toDocument(), SetMode.MERGE)
        )
        remember(account.uid, saved)
        saved
    }

    override fun linkPublication(id: String, communityLabId: String) {
        val account = auth.account ?: return
        val lab = labs.firstOrNull { it.id == id } ?: return
        remember(account.uid, lab.copy(communityLabId = communityLabId))
    }

    /** Puts [lab] in the list in place of its older copy, newest first, and on the device. */
    private fun remember(uid: String, lab: UserLab) {
        labs = (listOf(lab) + labs.filter { it.id != lab.id }).sortedByDescending { it.updatedAt }
        writeCache(uid, labs)
    }

    override suspend fun delete(id: String): Result<Unit> = networkResult {
        val account = auth.account ?: return@networkResult
        // Deleting a lab that is already gone succeeds: as good as deleted.
        firestore.commit(DocumentWrite.delete(labPath(account.uid, id)))
        labs = labs.filter { it.id != id }
        writeCache(account.uid, labs)
    }

    override fun clear() {
        labs = emptyList()
        cachedFor = ""
        draft = null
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
        private const val LABS = "labs"
        private const val PAGE_SIZE = 100
        private const val PREF_CACHE_PREFIX = "userlabs."
        private val cacheSerializer = ListSerializer(UserLab.serializer())
    }
}
