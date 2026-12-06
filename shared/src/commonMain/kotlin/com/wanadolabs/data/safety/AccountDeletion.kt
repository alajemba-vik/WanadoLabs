package com.wanadolabs.data.safety

import com.wanadolabs.data.challenge.ChallengePaths
import com.wanadolabs.data.challenge.ChallengeWrites
import com.wanadolabs.data.community.CommunityLabDocument
import com.wanadolabs.data.community.CommunityPaths
import com.wanadolabs.data.community.LibraryQueries
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.league.LeagueRepository
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.OutboxKeys
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.QueryScope
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository

/**
 * Deletes a learner's account from the app, with no server code: the app makes every change itself,
 * as the rules allow while the account is marked `deleting` (docs/SOCIAL_BACKEND.md, "Account
 * deletion"). Each step finds what is left before changing it, so a deletion that stops midway
 * continues where it stopped the next time [delete] runs; [unfinished] tells the app at launch that
 * one is waiting.
 *
 * The policy:
 * - challenge attempts still in play are withdrawn; a challenge only the learner is in is
 *   cancelled. Finished results, and league round attempts (a round takes no withdrawals), stay,
 *   holding only the uid, shown as "Former learner";
 * - each league the learner owns passes to its longest-standing member, or is closed when they are
 *   alone in it; then they leave every league;
 * - every lab they published is withdrawn and made private (nobody remains to consent to it being
 *   shown); their likes and saves are taken back with their counters;
 * - their private data goes: own labs, activity, blocks, settings, progress, rewards, days, the
 *   public profile and the username, which becomes free;
 * - the account record stays as a `deleted` tombstone, and the Firebase Authentication account, the
 *   only place the email ever was, is deleted last;
 * - on this device, the account's progression outbox (completions and reward claims still waiting
 *   for the server, kept in [prefs]) goes with it. The rest of the device is the learner's, as
 *   after Reset WanadoLabs.
 */
class AccountDeletion(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val leagues: LeagueRepository,
    private val publishing: PublishingRepository,
    private val prefs: PreferencesManager,
) {
    /** At launch: whether this learner started deleting their account and it didn't finish. */
    suspend fun unfinished(): Result<Boolean> = networkResult {
        val uid = auth.account?.uid ?: return@networkResult false
        firestore.get<AccountRecord>(accountPath(uid))?.data?.status in STARTED
    }

    /**
     * Deletes the signed-in learner's account, or finishes deleting it. [password] is asked for
     * because Firebase deletes an account only after a recent sign-in; it is checked before
     * anything changes, and used again just before the last step.
     */
    suspend fun delete(password: String): Result<Unit> = networkResult {
        val account = auth.account ?: throw SafetyException(SafetyProblem.SIGN_IN_FIRST)
        auth.signIn(account.email, password).getOrThrow()
        val uid = account.uid
        val record = firestore.get<AccountRecord>(accountPath(uid))
        when {
            // Never set up a public identity: only Lab Studio's labs and settings can exist.
            record == null -> removeOwnData(uid)
            record.data.status == AccountStatus.DELETED -> Unit
            else -> {
                if (record.data.status == AccountStatus.ACTIVE) mark(record, AccountStatus.DELETING)
                leaveChallenges(uid)
                leaveLeagues()
                withdrawLabs(uid)
                takeBackLikes(uid)
                takeBackSaves(uid)
                removeOwnData(uid)
                removeIdentity(uid)
                firestore.get<AccountRecord>(accountPath(uid))?.let {
                    mark(it, AccountStatus.DELETED)
                }
            }
        }
        auth.signIn(account.email, password).getOrThrow()
        auth.deleteAccount().getOrThrow()
        prefs.removeAll { OutboxKeys.isOutboxOf(uid, it) || LearnerKeys.isPutAsideFor(uid, it) }
    }

    private suspend fun mark(record: FirestoreDocument<AccountRecord>, status: AccountStatus) =
        firestore.commit(
            DocumentWrite.set(
                record.path,
                AccountRecord(status),
                SetMode.MERGE,
                precondition = Precondition.UpdatedAt(record.updateTime),
            )
        )

    /**
     * Withdraws every challenge attempt still in play, or cancels a challenge only this learner is
     * in, with the same writes as [com.wanadolabs.data.challenge.ChallengeRepository]. League round
     * attempts stay as they are: a round takes no withdrawals and closes by its time.
     */
    private suspend fun leaveChallenges(uid: String) =
        forEachPage<AttemptView>(byLearner(ATTEMPTS, uid, JOINED_AT)) { attempt ->
            val challengeId = ChallengePaths.challengeIdOfAttempt(attempt.path)
            if (!attempt.data.unfinished || challengeId == null) return@forEachPage
            val challenge =
                firestore.get<ChallengeView>(ChallengePaths.challenge(challengeId))
                    ?: return@forEachPage
            unlessClosed {
                if (challenge.data.isOnlyWith(uid))
                    firestore.commit(ChallengeWrites.cancel(challengeId))
                else firestore.commit(ChallengeWrites.withdraw(challengeId, uid))
            }
        }

    /**
     * Leaves every league through [leagues], which hands a league the learner owns to its
     * longest-standing member, or closes it when they are alone in it. Each departure takes the
     * membership out of the list, so the first page is read again until it is empty.
     */
    private suspend fun leaveLeagues() {
        do {
            val joined = leagues.myLeagues().getOrThrow().items
            for (league in joined) leagues.leave(league.id).getOrThrow()
        } while (joined.isNotEmpty())
    }

    /** Withdraws each lab the learner shared, through [publishing]; restricted labs stay locked. */
    private suspend fun withdrawLabs(uid: String) =
        forEachPage<CommunityLabDocument>(LibraryQueries.authorLabs(uid)) { lab ->
            val status = lab.data.status
            if (status == PublicationStatus.WITHDRAWN || status == PublicationStatus.RESTRICTED)
                return@forEachPage
            publishing.withdraw(lab.id).getOrThrow()
        }

    private suspend fun takeBackLikes(uid: String) =
        forEachPage<DocumentRef>(byLearner(LIKES, uid, orderedBy = null)) { like ->
            firestore.commit(
                DocumentWrite.delete(like.path, Precondition.Exists(true)),
                DocumentWrite.transform(
                    like.path.substringBefore("/$LIKES/"),
                    listOf(FieldTransform.Increment(LIKES_COUNT, -1)),
                ),
            )
        }

    private suspend fun takeBackSaves(uid: String) =
        forEachPage<DocumentRef>(FirestoreQuery(SAVED, parent = userPath(uid))) { saved ->
            firestore.commit(
                DocumentWrite.delete(saved.path, Precondition.Exists(true)),
                DocumentWrite.transform(
                    CommunityPaths.lab(saved.id),
                    listOf(FieldTransform.Increment(SAVES_COUNT, -1)),
                ),
            )
        }

    /** The learner's own collections under users/{uid}. */
    private suspend fun removeOwnData(uid: String) {
        for (collection in USER_COLLECTIONS) deleteAll(FirestoreQuery(collection, userPath(uid)))
    }

    /** Progress, the reward ledger and days, then the public profile and its username. */
    private suspend fun removeIdentity(uid: String) {
        for (collection in PROGRESS_COLLECTIONS) deleteAll(
            FirestoreQuery(collection, progressPath(uid))
        )
        firestore.commit(DocumentWrite.delete(progressPath(uid)))
        val profilePath = "$PROFILES/$uid"
        val username = firestore.get<ProfileView>(profilePath)?.data?.username ?: return
        firestore.commit(
            DocumentWrite.delete(profilePath),
            DocumentWrite.delete("$USERNAMES/$username", Precondition.Exists(true)),
        )
    }

    /** Deletes every document [query] finds, a page per commit. */
    private suspend fun deleteAll(query: FirestoreQuery) {
        val page = query.copy(limit = FirestoreQuery.MAX_LIMIT)
        // Deleted documents no longer match, so each pass reads the first page again.
        do {
            val found = firestore.query<DocumentRef>(page).items
            if (found.isNotEmpty()) firestore.commit(found.map { DocumentWrite.delete(it.path) })
        } while (found.size == page.limit)
    }

    /** Runs [action] for every document [query] finds, page after page. */
    private suspend inline fun <reified T> forEachPage(
        query: FirestoreQuery,
        action: (FirestoreDocument<T>) -> Unit,
    ) {
        var cursor: PageCursor? = null
        do {
            val page = firestore.query<T>(query, cursor)
            page.items.forEach { action(it) }
            cursor = page.next
        } while (cursor != null)
    }

    private companion object {
        const val ATTEMPTS = "attempts"
        const val LIKES = "likes"
        const val SAVED = "saved"
        const val PROFILES = "profiles"
        const val USERNAMES = "usernames"
        const val UID = "uid"
        const val JOINED_AT = "joinedAt"
        const val LIKES_COUNT = "stats.likes"
        const val SAVES_COUNT = "stats.saves"
        val STARTED = setOf(AccountStatus.DELETING, AccountStatus.DELETED)

        /** users/{uid} collections removed whole; `saved` is taken back first, with counters. */
        val USER_COLLECTIONS = listOf("labs", "activity", "blocks", "settings")
        /** progress/{uid} collections, the reward ledger included. */
        val PROGRESS_COLLECTIONS = listOf("labs", "rewards", "days")

        fun accountPath(uid: String) = "accounts/$uid"

        fun userPath(uid: String) = "users/$uid"

        fun progressPath(uid: String) = "progress/$uid"

        /** Every [collection] document anywhere that carries [uid] as its `uid` field. */
        fun byLearner(collection: String, uid: String, orderedBy: String?) =
            FirestoreQuery(
                collection,
                scope = QueryScope.COLLECTION_GROUP,
                filters = listOf(Filter(UID, Operator.EQUAL, uid)),
                orderBy = listOfNotNull(orderedBy?.let { Order(it, Direction.DESCENDING) }),
            )

        /**
         * Runs a write the rules refuse once a challenge or round has closed (expired, cancelled or
         * over). Such an attempt can no longer change and holds only the uid, so a refusal leaves
         * it as it is and the deletion goes on. Every other failure stops the deletion.
         */
        inline fun unlessClosed(write: () -> Unit) {
            try {
                write()
            } catch (refused: FirestoreException) {
                if (refused.problem != FirestoreProblem.PERMISSION_DENIED) throw refused
            }
        }
    }
}
