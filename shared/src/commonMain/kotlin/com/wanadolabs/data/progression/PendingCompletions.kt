package com.wanadolabs.data.progression

import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The outbox: completions finished on this device and not yet confirmed by the server, kept in
 * [PreferencesManager] so they survive a closed app or a dead connection, one lab per entry.
 *
 * A signed-in learner's completions wait under their account. Completions made signed out wait
 * under the device ([LearnerKeys.PENDING_ON_DEVICE]) and go to the next account that syncs here, as
 * the progress made before syncing existed does.
 *
 * Each call reads, changes and writes the list in one step with no suspension, and callers make
 * them on the main thread, so a completion recorded while a sync runs is never lost.
 */
internal class PendingCompletions(private val prefs: PreferencesManager) {
    /** What waits for [uid], or for the device when [uid] is null, oldest first. */
    fun of(uid: String?): List<PendingCompletion> =
        prefs.getString(key(uid))?.let { stored ->
            // Only this class writes the list; one it can't read (a format from another version
            // of the app) is dropped rather than blocking every later completion. The stars on
            // the device are untouched, and the next completion of each lab is queued again.
            runCatching { json.decodeFromString(serializer, stored) }.getOrNull()
        } ?: emptyList()

    /** Adds [completion], merged with one waiting for its lab ([PendingCompletion.mergedWith]). */
    fun add(uid: String?, completion: PendingCompletion) {
        val waiting = of(uid)
        val same = waiting.firstOrNull { it.labKey == completion.labKey }
        save(uid, waiting - listOfNotNull(same) + (same?.mergedWith(completion) ?: completion))
    }

    /** Removes [sent] once confirmed, unless the lab was finished again since it was read. */
    fun remove(uid: String, sent: PendingCompletion) = save(uid, of(uid) - sent)

    /** Moves everything waiting under the device to [uid]. */
    fun claimDevice(uid: String) {
        val unclaimed = of(null)
        if (unclaimed.isEmpty()) return
        unclaimed.forEach { add(uid, it) }
        prefs.removeAll { it == LearnerKeys.PENDING_ON_DEVICE }
    }

    private fun save(uid: String?, completions: List<PendingCompletion>) =
        prefs.putString(key(uid), json.encodeToString(serializer, completions))

    private fun key(uid: String?) = uid?.let { ACCOUNT_KEY + it } ?: LearnerKeys.PENDING_ON_DEVICE

    private companion object {
        /**
         * Completions owed to an account. Not learner state: resetting the device keeps them, since
         * they were earned by that account and are only waiting to be sent.
         */
        const val ACCOUNT_KEY = "progression.pending.account."
        val serializer = ListSerializer(PendingCompletion.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
