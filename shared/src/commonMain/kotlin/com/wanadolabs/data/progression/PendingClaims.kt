package com.wanadolabs.data.progression

import com.wanadolabs.data.local.PreferencesManager
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The second half of the outbox: [RewardClaim]s an account earned and the server hasn't answered
 * for good yet, kept in [PreferencesManager] like [PendingCompletions], one list per account. A
 * claim needs a signed-in learner (its result is on the server), so there is no device list.
 *
 * A claim is kept before it is sent and removed only on a definite answer, so XP earned just before
 * the connection dropped is paid at a later sync. Each call reads, changes and writes the list in
 * one step with no suspension, on the main thread, as [PendingCompletions] does.
 */
internal class PendingClaims(private val prefs: PreferencesManager) {
    /** What waits for [uid], oldest first. */
    fun of(uid: String): List<RewardClaim> =
        prefs.getString(OutboxKeys.claims(uid))?.let { stored ->
            // Only this class writes the list; one it can't read (a format from another version
            // of the app) is dropped rather than blocking every later claim.
            runCatching { json.decodeFromString(serializer, stored) }.getOrNull()
        } ?: emptyList()

    /** Adds [claim] unless it already waits: a result followed up twice claims once. */
    fun add(uid: String, claim: RewardClaim) {
        val waiting = of(uid)
        if (claim !in waiting) save(uid, waiting + claim)
    }

    /** Removes [claim] once the server answered it for good. */
    fun remove(uid: String, claim: RewardClaim) = save(uid, of(uid) - claim)

    private fun save(uid: String, claims: List<RewardClaim>) =
        prefs.putString(OutboxKeys.claims(uid), json.encodeToString(serializer, claims))

    private companion object {
        val serializer = ListSerializer(RewardClaim.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * The device keys of an account's outbox: what it earned that the server hasn't confirmed. Not
 * learner state: Reset WanadoLabs keeps them, since they were earned by the account and are only
 * waiting to be sent. Account deletion removes them ([isOutboxOf]): nobody is left to receive them.
 */
internal object OutboxKeys {
    /** Completions waiting for an account ([PendingCompletions]). */
    private const val COMPLETIONS = "progression.pending.account."
    /** Reward claims waiting for an account ([PendingClaims]). */
    private const val CLAIMS = "progression.claims.account."

    fun completions(uid: String) = COMPLETIONS + uid

    fun claims(uid: String) = CLAIMS + uid

    /** Whether [key] holds part of [uid]'s outbox. */
    fun isOutboxOf(uid: String, key: String) = key == completions(uid) || key == claims(uid)
}
