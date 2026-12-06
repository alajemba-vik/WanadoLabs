package com.wanadolabs.data.safety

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
 *   cancelled. Finished results stay, holding only the uid, shown as "Former learner";
 * - each league the learner owns passes to its longest-standing member, or is deleted when they are
 *   alone in it; then they leave every league;
 * - every lab they published is withdrawn and made private (nobody remains to consent to it being
 *   shown); their likes and saves are taken back with their counters;
 * - their private data goes: own labs, activity, blocks, settings, progress, rewards, days, the
 *   public profile and the username, which becomes free;
 * - the account record stays as a `deleted` tombstone, and the Firebase Authentication account, the
 *   only place the email ever was, is deleted last.
 */
class AccountDeletion(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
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
                leaveLeagues(uid)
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

    /** Withdraws every attempt still in play, or cancels a challenge only this learner is in. */
    private suspend fun leaveChallenges(uid: String) =
        forEachPage<AttemptView>(byLearner(ATTEMPTS, uid, JOINED_AT)) { attempt ->
            if (!attempt.data.unfinished) return@forEachPage
            val challengePath = attempt.path.substringBefore("/$ATTEMPTS/")
            val challenge =
                if (challengePath.startsWith("$CHALLENGES/"))
                    firestore.get<ChallengeView>(challengePath)
                else null // a league round's attempt, withdrawn like a challenge's
            unlessClosed {
                if (challenge?.data?.isOnlyWith(uid) == true)
                    firestore.commit(
                        DocumentWrite.set(
                            challengePath,
                            ChallengeStatusChange(ChallengeStatus.CANCELLED),
                            SetMode.MERGE,
                            precondition = Precondition.UpdatedAt(challenge.updateTime),
                        )
                    )
                else
                    firestore.commit(
                        DocumentWrite.set(
                            attempt.path,
                            AttemptView(AttemptState.WITHDRAWN),
                            SetMode.MERGE,
                            precondition = Precondition.UpdatedAt(attempt.updateTime),
                        )
                    )
            }
        }

    /** Hands on or deletes each league this learner owns, then leaves every league. */
    private suspend fun leaveLeagues(uid: String) =
        forEachPage<MemberView>(byLearner(MEMBERS, uid, JOINED_AT)) { membership ->
            val leaguePath = membership.path.substringBefore("/$MEMBERS/")
            val leave =
                listOf(
                    DocumentWrite.delete(membership.path, Precondition.Exists(true)),
                    DocumentWrite.transform(
                        leaguePath,
                        listOf(FieldTransform.Increment(MEMBER_COUNT, -1)),
                    ),
                )
            if (membership.data.role != MemberRole.OWNER) return@forEachPage firestore.commit(leave)
            val successor = longestStandingOther(leaguePath, uid)
            if (successor == null) {
                firestore.commit(
                    DocumentWrite.delete(membership.path, Precondition.Exists(true)),
                    DocumentWrite.delete(leaguePath),
                )
            } else {
                firestore.commit(
                    DocumentWrite.set(leaguePath, LeagueOwner(successor), SetMode.MERGE),
                    DocumentWrite.set(
                        "$leaguePath/$MEMBERS/$successor",
                        MemberView(MemberRole.OWNER),
                        SetMode.MERGE,
                        precondition = Precondition.Exists(true),
                    ),
                    DocumentWrite.set(
                        membership.path,
                        MemberView(MemberRole.MEMBER),
                        SetMode.MERGE,
                    ),
                )
                firestore.commit(leave)
            }
        }

    /** The member of [leaguePath] who joined first, other than [uid]; null when nobody else. */
    private suspend fun longestStandingOther(leaguePath: String, uid: String): String? {
        val query =
            FirestoreQuery(
                MEMBERS,
                parent = leaguePath,
                orderBy = listOf(Order(JOINED_AT)),
                limit = 2,
            )
        return firestore.query<MemberView>(query).items.map { it.id }.firstOrNull { it != uid }
    }

    private suspend fun withdrawLabs(uid: String) {
        val mine =
            FirestoreQuery(
                COMMUNITY_LABS,
                filters = listOf(Filter(AUTHOR_ID, Operator.EQUAL, uid)),
                orderBy = listOf(Order(UPDATED_AT, Direction.DESCENDING)),
            )
        forEachPage<LabPublication>(mine) { lab ->
            if (lab.data == LabPublication.WITHDRAWN) return@forEachPage
            firestore.commit(
                DocumentWrite.set(
                    lab.path,
                    LabPublication.WITHDRAWN,
                    SetMode.MERGE,
                    transforms = listOf(FieldTransform.ServerTime(UPDATED_AT)),
                    precondition = Precondition.UpdatedAt(lab.updateTime),
                )
            )
        }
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
                    "$COMMUNITY_LABS/${saved.id}",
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
        const val CHALLENGES = "challenges"
        const val MEMBERS = "members"
        const val LIKES = "likes"
        const val SAVED = "saved"
        const val COMMUNITY_LABS = "communityLabs"
        const val PROFILES = "profiles"
        const val USERNAMES = "usernames"
        const val UID = "uid"
        const val JOINED_AT = "joinedAt"
        const val AUTHOR_ID = "authorId"
        const val UPDATED_AT = "updatedAt"
        const val MEMBER_COUNT = "memberCount"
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
