package com.wanadolabs.data.league

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.challenge.AttemptDocument
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.AttemptStep
import com.wanadolabs.data.challenge.ChallengeGenerator
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.progression.LeaguePointsPolicy
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.social.FollowUps
import kotlin.time.Clock

/**
 * [LeagueRoundRepository] on Firestore. A round opens in one commit with the league's
 * `activeRoundId`; an attempt's last result, the round's `finishedCount`, the points record and the
 * member's points total go in one commit too, so points exist exactly when an attempt finished.
 */
class LeagueRoundRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val content: ContentRepository,
    private val followUps: FollowUps,
    private val clock: Clock = Clock.System,
) : LeagueRoundRepository {
    override suspend fun openRound(
        leagueId: String,
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
    ): Result<LeagueRound> = networkResult {
        val uid = auth.leagueUid()
        require(scope != ChallengeScope.CUSTOM) { "League rounds are drawn from official labs" }
        val league = firestore.leagueOf(leagueId)
        if (league.data.ownerId != uid) throw LeagueException(LeagueProblem.NOT_OWNER)
        league.data.activeRoundId?.let { latest ->
            if (roundOf(leagueId, latest).isOpenAt(clock.now()))
                throw LeagueException(LeagueProblem.ROUND_ACTIVE)
        }
        val sequence = draw(scope, difficulty, length)
        val roundId = DocumentIds.newDocumentId()
        val round = RoundDocument(league.data.roundCount + 1, sequence, memberIds(league))
        firestore.commit(
            DocumentWrite.set(
                LeaguePaths.round(leagueId, roundId),
                round,
                transforms = listOf(FieldTransform.ServerTime(RoundDocument::openedAt.name)),
                precondition = Precondition.Exists(false),
            ),
            // Unchanged since read, so the eligible list is still every member.
            mergeFields(
                league.path,
                mapOf(LeagueDocument::activeRoundId.name to roundId),
                listOf(FieldTransform.Increment(LeagueDocument::roundCount.name, 1)),
                Precondition.UpdatedAt(league.updateTime),
            ),
        )
        val opened = roundOf(leagueId, roundId)
        val members = opened.eligible.filter { it != uid }
        followUps.notify(members.map { ActivityNotice.leagueRoundStarted(it, leagueId, roundId) })
        opened
    }

    override suspend fun currentRound(leagueId: String): Result<LeagueRound?> = networkResult {
        auth.leagueUid()
        firestore.leagueOf(leagueId).data.activeRoundId?.let { roundOf(leagueId, it) }
    }

    override suspend fun rounds(
        leagueId: String,
        after: PageCursor?,
    ): Result<ItemPage<LeagueRound>> = networkResult {
        auth.leagueUid()
        val page = asMember {
            firestore.query<RoundDocument>(
                FirestoreQuery(
                    LeaguePaths.ROUNDS,
                    parent = LeaguePaths.league(leagueId),
                    orderBy = listOf(Order(RoundDocument::number.name, Direction.DESCENDING)),
                ),
                after,
            )
        }
        ItemPage(page.items.map { it.toRound() }, page.next)
    }

    override suspend fun attempt(
        leagueId: String,
        roundId: String,
        uid: String,
    ): Result<RoundAttempt?> = networkResult {
        auth.leagueUid()
        attemptOf(leagueId, roundId, uid)?.data?.toAttempt()
    }

    override suspend fun start(leagueId: String, roundId: String): Result<RoundAttempt> =
        networkResult {
            val uid = auth.leagueUid()
            val entered = attemptOf(leagueId, roundId, uid) ?: enter(leagueId, roundId, uid)
            if (entered.data.state == AttemptState.JOINED) {
                val playing =
                    mergeFields(
                        entered.path,
                        mapOf(AttemptDocument::state.name to AttemptState.PLAYING.storedName()),
                        listOf(FieldTransform.ServerTime(AttemptDocument::startedAt.name)),
                        Precondition.UpdatedAt(entered.updateTime),
                    )
                firestore.commitUnlessApplied(listOf(playing)) {
                    attemptOf(leagueId, roundId, uid)?.data?.state != AttemptState.JOINED
                }
            }
            currentAttempt(leagueId, roundId, uid)
        }

    override suspend fun submitResult(
        leagueId: String,
        roundId: String,
        position: Int,
        stars: Int,
    ): Result<RoundAttempt> = networkResult {
        require(stars in STARS) { "A lab earns 1 to 3 stars, not $stars" }
        val uid = auth.leagueUid()
        val attempt = attemptOf(leagueId, roundId, uid)
        val step = AttemptStep(position, stars)
        if (attempt != null && step.isRecordedIn(attempt.data))
            return@networkResult attempt.data.toAttempt()
        if (attempt == null || !step.follows(attempt.data))
            throw LeagueException(LeagueProblem.OUT_OF_ORDER)
        val round = roundOf(leagueId, roundId)
        if (!round.isOpenAt(clock.now())) throw LeagueException(LeagueProblem.ROUND_CLOSED)
        firestore.commitUnlessApplied(resultWrites(leagueId, round, attempt, step)) {
            attemptOf(leagueId, roundId, uid)?.data?.let(step::isRecordedIn) == true
        }
        // Rounds earn league points, not XP; the day still counts in the streak.
        followUps.labPlayed(reward = null)
        val after = roundOf(leagueId, roundId)
        if (after.finishedCount == after.eligible.size) {
            val others = after.eligible.filter { it != uid }
            followUps.notify(
                others.map { ActivityNotice.leagueRoundCompleted(it, leagueId, roundId) }
            )
        }
        currentAttempt(leagueId, roundId, uid)
    }

    override suspend fun roundStandings(
        leagueId: String,
        roundId: String,
        after: StandingsCursor?,
    ): Result<StandingsPage<RoundAttempt>> = networkResult {
        auth.leagueUid()
        val page = asMember {
            firestore.query<AttemptDocument>(
                FirestoreQuery(
                    LeaguePaths.ATTEMPTS,
                    parent = LeaguePaths.round(leagueId, roundId),
                    orderBy =
                        listOf(
                            Order(AttemptDocument::completedLabs.name, Direction.DESCENDING),
                            Order(AttemptDocument::totalStars.name, Direction.DESCENDING),
                        ),
                    // Every attempt on one page: the time that breaks a tie on stars is worked
                    // out from two timestamps, which no query can sort by, so the app sorts it.
                    limit = LeaguePolicy.MEMBER_LIMIT.last,
                ),
                after?.page,
            )
        }
        val attempts =
            page.items.map { it.data.toAttempt() }.sortedByDescending(RoundAttempt::score)
        standingsPage(attempts, RoundAttempt::score, after, page.next)
    }

    override suspend fun leagueStandings(
        leagueId: String,
        after: StandingsCursor?,
    ): Result<StandingsPage<LeagueMember>> = networkResult {
        auth.leagueUid()
        val page = asMember {
            firestore.query<MemberDocument>(
                FirestoreQuery(
                    LeaguePaths.MEMBERS,
                    parent = LeaguePaths.league(leagueId),
                    orderBy = listOf(Order(MemberDocument::points.name, Direction.DESCENDING)),
                ),
                after?.page,
            )
        }
        standingsPage(page.items.map { it.data.toMember() }, LeagueMember::points, after, page.next)
    }

    override suspend fun pointsOf(
        leagueId: String,
        uid: String,
        after: PageCursor?,
    ): Result<ItemPage<RoundPoints>> = networkResult {
        auth.leagueUid()
        val page = asMember {
            firestore.query<PointsDocument>(
                FirestoreQuery(
                    LeaguePaths.POINTS,
                    parent = LeaguePaths.league(leagueId),
                    filters = listOf(Filter(PointsDocument::uid.name, Operator.EQUAL, uid)),
                    orderBy = listOf(Order(PointsDocument::createdAt.name, Direction.DESCENDING)),
                ),
                after,
            )
        }
        ItemPage(page.items.map { it.data.toPoints() }, page.next)
    }

    /**
     * The learner's new attempt at an open round. A member who joined after it opened adds
     * themselves to its eligible list in the same commit: a round is scored on labs, stars and
     * time, not on when someone starts.
     */
    private suspend fun enter(
        leagueId: String,
        roundId: String,
        uid: String,
    ): FirestoreDocument<AttemptDocument> {
        val round = roundOf(leagueId, roundId)
        if (!round.isOpenAt(clock.now())) throw LeagueException(LeagueProblem.ROUND_CLOSED)
        val joining =
            if (uid in round.eligible) emptyList()
            else listOf(FieldTransform.AppendMissing(RoundDocument::eligible.name, listOf(uid)))
        val entry =
            listOf(
                DocumentWrite.set(
                    LeaguePaths.attempt(leagueId, roundId, uid),
                    AttemptDocument(uid, AttemptState.JOINED),
                    transforms = listOf(FieldTransform.ServerTime(AttemptDocument::joinedAt.name)),
                    precondition = Precondition.Exists(false),
                ),
                DocumentWrite.transform(
                    LeaguePaths.round(leagueId, roundId),
                    listOf(FieldTransform.Increment(RoundDocument::participantCount.name, 1)) +
                        joining,
                ),
            )
        firestore.commitUnlessApplied(entry) { attemptOf(leagueId, roundId, uid) != null }
        return attemptOf(leagueId, roundId, uid)
            ?: throw FirestoreException(FirestoreProblem.NOT_FOUND)
    }

    /**
     * The writes that record [step] in [attempt]. Finishing adds the round's count, the points
     * record and the member's total: the rules accept a finish only with all four.
     */
    private fun resultWrites(
        leagueId: String,
        round: LeagueRound,
        attempt: FirestoreDocument<AttemptDocument>,
        step: AttemptStep,
    ): List<DocumentWrite> {
        val result = step.applyTo(attempt.data, round.sequence.labs.size)
        val finished = result.state == AttemptState.FINISHED
        val attemptWrite =
            DocumentWrite.set(
                attempt.path,
                result,
                SetMode.MERGE,
                transforms =
                    if (finished)
                        listOf(FieldTransform.ServerTime(AttemptDocument::finishedAt.name))
                    else emptyList(),
                precondition = Precondition.UpdatedAt(attempt.updateTime),
            )
        if (!finished) return listOf(attemptWrite)
        val uid = attempt.data.uid
        val points = PointsDocument(uid, round.id, LeaguePointsPolicy.pointsFor(result.totalStars))
        return listOf(
            attemptWrite,
            DocumentWrite.transform(
                LeaguePaths.round(leagueId, round.id),
                listOf(FieldTransform.Increment(RoundDocument::finishedCount.name, 1)),
            ),
            DocumentWrite.set(
                LeaguePaths.points(leagueId, round.id, uid),
                points,
                transforms = listOf(FieldTransform.ServerTime(PointsDocument::createdAt.name)),
                precondition = Precondition.Exists(false),
            ),
            mergeFields(
                LeaguePaths.member(leagueId, uid),
                mapOf(MemberDocument::lastPointsId.name to LeaguePaths.pointsId(round.id, uid)),
                listOf(
                    FieldTransform.Increment(MemberDocument::points.name, points.points.toLong())
                ),
            ),
        )
    }

    /** A new sequence of official labs; [LeagueProblem.NO_LABS] when there are too few. */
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
        return sequence ?: throw LeagueException(LeagueProblem.NO_LABS)
    }

    /** Every member's uid; a league never has more than one page of them. */
    private suspend fun memberIds(league: FirestoreDocument<LeagueDocument>): List<String> =
        firestore
            .query<MemberDocument>(
                FirestoreQuery(
                    LeaguePaths.MEMBERS,
                    parent = league.path,
                    limit = LeaguePolicy.MEMBER_LIMIT.last,
                )
            )
            .items
            .map { it.data.uid }

    private suspend fun roundOf(leagueId: String, roundId: String): LeagueRound =
        asMember { firestore.get<RoundDocument>(LeaguePaths.round(leagueId, roundId)) }?.toRound()
            ?: throw FirestoreException(FirestoreProblem.NOT_FOUND)

    private suspend fun attemptOf(
        leagueId: String,
        roundId: String,
        uid: String,
    ): FirestoreDocument<AttemptDocument>? = asMember {
        firestore.get<AttemptDocument>(LeaguePaths.attempt(leagueId, roundId, uid))
    }

    /** The attempt as the server holds it after a commit, with its server-set times. */
    private suspend fun currentAttempt(leagueId: String, roundId: String, uid: String) =
        attemptOf(leagueId, roundId, uid)?.data?.toAttempt()
            ?: throw FirestoreException(FirestoreProblem.NOT_FOUND)

    private companion object {
        val STARS = 1..LabRunner.MAX_STARS
    }
}
