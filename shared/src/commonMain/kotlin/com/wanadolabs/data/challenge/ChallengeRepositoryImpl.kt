package com.wanadolabs.data.challenge

import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.QueryScope
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.social.FollowUps
import kotlin.random.Random
import kotlin.time.Clock

/**
 * [ChallengeRepository] on Cloud Firestore. The rules in firebase/firestore.rules (area B) check
 * every write; this class checks the same things first where it can, so people read a clear reason
 * rather than a bare refusal.
 */
class ChallengeRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val content: ContentRepository,
    prefs: PreferencesManager,
    followUps: FollowUps,
    private val clock: Clock = Clock.System,
) : ChallengeRepository {
    private val results = ChallengeResults(firestore, prefs, followUps, clock)

    override suspend fun create(
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
        maxParticipants: Int,
        kind: ChallengeKind,
    ): Result<Challenge> = networkResult {
        val uid = signedInUid()
        open(uid, kind, draw(scope, difficulty, length), maxParticipants)
    }

    override suspend fun createCustom(
        communityLabId: String,
        version: Int,
        difficulty: Int?,
        maxParticipants: Int,
    ): Result<Challenge> = networkResult {
        val uid = signedInUid()
        val sequence =
            ChallengeSequence(
                ChallengeScope.CUSTOM,
                // 0 stands for "not given": the author's difficulty is never invented.
                difficulty ?: 0,
                listOf(ChallengeLab(communityLabId, version)),
                seed = Random.nextInt(),
            )
        open(uid, ChallengeKind.FRIENDLY, sequence, maxParticipants)
    }

    override suspend fun challenge(id: String): Result<Challenge?> = networkResult {
        signedInUid()
        firestore.challengeOrNull(id)
    }

    override suspend fun myAttempt(challengeId: String): Result<Attempt?> = networkResult {
        val uid = signedInUid()
        firestore
            .get<AttemptDocument>(ChallengePaths.attempt(challengeId, uid))
            ?.toAttempt(challengeId)
    }

    override suspend fun play(challengeId: String): Result<ChallengePlay> = networkResult {
        val uid = signedInUid()
        val challenge = firestore.requireChallenge(challengeId)
        val attempt = firestore.requireAttempt(challengeId, uid)
        val state = attempt.data.state
        if (state == AttemptState.WITHDRAWN) throw ChallengeException(ChallengeProblem.WITHDRAWN)
        if (state != AttemptState.FINISHED)
            challenge.closedProblem(clock.now())?.let { throw ChallengeException(it) }
        val playing =
            if (state == AttemptState.JOINED) {
                firestore.commit(ChallengeWrites.start(challengeId, uid))
                firestore.requireAttempt(challengeId, uid)
            } else attempt
        ChallengePlay(challenge, playing.toAttempt(challengeId), this)
    }

    override suspend fun submitResult(
        challengeId: String,
        position: Int,
        stars: Int,
    ): Result<Attempt> = networkResult {
        results.submit(signedInUid(), PendingResult(challengeId, position, stars))
    }

    override fun pendingResults(challengeId: String): List<PendingResult> =
        auth.account?.let { results.pending(it.uid, challengeId) } ?: emptyList()

    override suspend fun syncPending(): Result<Unit> = networkResult {
        // Signed out, nothing of this account can be sent; its results wait for sign-in.
        auth.account?.let { results.sendAll(it.uid) }
    }

    override suspend fun withdraw(challengeId: String): Result<Attempt> = networkResult {
        val uid = signedInUid()
        val attempt = firestore.requireAttempt(challengeId, uid)
        when (attempt.data.state) {
            AttemptState.FINISHED -> throw ChallengeException(ChallengeProblem.ALREADY_FINISHED)
            AttemptState.WITHDRAWN -> return@networkResult attempt.toAttempt(challengeId)
            else -> Unit
        }
        // Leaving stays possible after the challenge was cancelled or its time ran out, so no
        // attempt is left in play.
        firestore.commit(ChallengeWrites.withdraw(challengeId, uid))
        firestore.requireAttempt(challengeId, uid).toAttempt(challengeId)
    }

    override suspend fun standings(
        challengeId: String,
        after: StandingsCursor?,
    ): Result<StandingsPage> = networkResult {
        signedInUid()
        val query =
            FirestoreQuery(
                ChallengePaths.ATTEMPTS,
                parent = ChallengePaths.challenge(challengeId),
                orderBy =
                    listOf(
                        Order(ChallengeFields.COMPLETED_LABS, Direction.DESCENDING),
                        Order(ChallengeFields.TOTAL_STARS, Direction.DESCENDING),
                    ),
                // Every attempt on one page: the time that breaks a tie on stars is worked out
                // from two timestamps, which no query can sort by, so the app sorts the page.
                limit = ChallengePolicy.MAX_PARTICIPANTS,
            )
        val page = firestore.query<AttemptDocument>(query, after?.page)
        val attempts =
            page.items.map { it.toAttempt(challengeId) }.sortedByDescending(Attempt::score)
        val places = placesAfter(after, attempts.map(Attempt::score))
        val standings = attempts.zip(places) { attempt, place -> Standing(place, attempt) }
        val next =
            page.next?.let { cursor ->
                StandingsCursor(
                    cursor,
                    attempts.last().score,
                    places.last(),
                    (after?.count ?: 0) + attempts.size,
                )
            }
        StandingsPage(standings, next)
    }

    override suspend fun history(after: PageCursor?): Result<ItemPage<ChallengeEntry>> =
        networkResult {
            val uid = signedInUid()
            // League rounds keep attempts of the same name; the group query finds those too, and
            // they are left out here, so a page can hold fewer than 20 challenges.
            val query =
                FirestoreQuery(
                    ChallengePaths.ATTEMPTS,
                    scope = QueryScope.COLLECTION_GROUP,
                    filters = listOf(Filter(ChallengeFields.ATTEMPT_UID, Operator.EQUAL, uid)),
                    orderBy = listOf(Order(ChallengeFields.JOINED_AT, Direction.DESCENDING)),
                )
            val page = firestore.query<AttemptDocument>(query, after)
            val mine =
                page.items.mapNotNull { attempt ->
                    ChallengePaths.challengeIdOfAttempt(attempt.path)?.let { it to attempt }
                }
            val challenges =
                firestore.getAll(
                    mine.map { (id, _) -> ChallengePaths.challenge(id) },
                    ChallengeDocument.serializer(),
                )
            val entries = mine.mapNotNull { (id, attempt) ->
                challenges[ChallengePaths.challenge(id)]?.let {
                    ChallengeEntry(it.toChallenge(), attempt.toAttempt(id))
                }
            }
            ItemPage(entries, page.next)
        }

    override suspend fun rematch(previousId: String, mode: RematchMode): Result<Challenge> =
        networkResult {
            val uid = signedInUid()
            val previous = firestore.requireChallenge(previousId)
            // Only someone who took part in it may ask for a rematch.
            firestore.requireAttempt(previousId, uid)
            val sequence = previous.sequence
            when (mode) {
                RematchMode.NEW_LABS -> {
                    require(sequence.scope != ChallengeScope.CUSTOM) {
                        "A community lab challenge can only be replayed"
                    }
                    val labs = draw(sequence.scope, sequence.difficulty, previous.labCount)
                    open(uid, ChallengeKind.RANKED, labs, previous.maxParticipants, previousId)
                }
                RematchMode.FRIENDLY_REPLAY ->
                    open(
                        uid,
                        ChallengeKind.FRIENDLY,
                        sequence,
                        previous.maxParticipants,
                        previousId,
                    )
            }
        }

    override suspend fun cancel(challengeId: String): Result<Challenge> = networkResult {
        val uid = signedInUid()
        val challenge = firestore.requireChallenge(challengeId)
        when {
            challenge.creatorId != uid -> throw ChallengeException(ChallengeProblem.NOT_CREATOR)
            challenge.status == ChallengeStatus.CANCELLED -> return@networkResult challenge
            challenge.finishedCount > 0 -> throw ChallengeException(ChallengeProblem.HAS_RESULTS)
            clock.now() >= challenge.expiresAt -> throw ChallengeException(ChallengeProblem.EXPIRED)
        }
        firestore.commit(ChallengeWrites.cancel(challengeId))
        firestore.requireChallenge(challengeId)
    }

    private fun signedInUid(): String =
        auth.account?.uid ?: throw ChallengeException(ChallengeProblem.SIGN_IN_FIRST)

    /**
     * A new draw from the catalog on this device; refused when the catalog can't be read or can't
     * fill [length] labs.
     */
    private suspend fun draw(
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
    ): ChallengeSequence {
        if (content.catalog == null || content.manifest == null) content.load()
        val catalog = content.catalog
        val manifest = content.manifest
        val sequence =
            if (catalog == null || manifest == null) null
            else ChallengeGenerator.generate(catalog, manifest, scope, difficulty, length)
        return sequence ?: throw ChallengeException(ChallengeProblem.NOT_ENOUGH_LABS)
    }

    /**
     * Writes a new challenge with its creator's attempt in one commit, counted against the
     * creator's daily limit, and returns it as stored.
     */
    private suspend fun open(
        uid: String,
        kind: ChallengeKind,
        sequence: ChallengeSequence,
        maxParticipants: Int,
        rematchOf: String? = null,
    ): Challenge {
        val allowed = ChallengePolicy.MIN_PARTICIPANTS..ChallengePolicy.MAX_PARTICIPANTS
        require(maxParticipants in allowed) { "A challenge is for $allowed learners" }
        val action = ChallengePolicy.CHALLENGE_ACTION
        val window = firestore.get<RateWindow>(RateLimits.path(uid, action))
        val now = clock.now()
        if (RateLimits.isSpent(window, now, ChallengePolicy.CHALLENGES_PER_DAY))
            throw ChallengeException(ChallengeProblem.CHALLENGE_LIMIT)
        val id = DocumentIds.newDocumentId()
        val challenge =
            ChallengeDocument(
                creatorId = uid,
                kind = kind,
                sequence = sequence,
                theme = ChallengeTheme.of(sequence.scope),
                maxParticipants = maxParticipants,
                participantCount = 1,
                finishedCount = 0,
                withdrawnCount = 0,
                status = ChallengeStatus.OPEN,
                rematchOf = rematchOf,
            )
        firestore.commit(
            ChallengeWrites.newChallenge(id, challenge),
            ChallengeWrites.join(id, uid, invitationId = null),
            RateLimits.countOne(uid, action, window, now),
        )
        return firestore.requireChallenge(id)
    }
}

/**
 * Places for [scores], the next page of standings after [after] (null for the first page): equal
 * scores share a place, also across the page break, and the place after a tie skips (1, 1, 3).
 */
internal fun placesAfter(after: StandingsCursor?, scores: List<ChallengeScore>): List<Int> {
    if (after == null) return standingPlaces(scores)
    // Ranked behind the last row before: that row is place 1 here, and a row tied with it keeps
    // its place; any other row is as far down as the rows before it put it.
    val relative = standingPlaces(listOf(after.lastScore) + scores).drop(1)
    return relative.map { place -> if (place == 1) after.lastPlace else after.count + place - 1 }
}
