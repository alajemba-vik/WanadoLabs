package com.wanadolabs.data.league

import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.QueryScope
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.social.FollowUps
import kotlin.time.Clock

/**
 * [LeagueRepository] on Firestore. Each change is one atomic commit that the rules in
 * firebase/firestore.rules check as a whole: a member document never appears or disappears without
 * the league's `memberCount` moving with it, and ownership never leaves the members.
 */
class LeagueRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val followUps: FollowUps,
    private val clock: Clock = Clock.System,
) : LeagueRepository {
    override suspend fun create(details: LeagueDetails, memberLimit: Int): Result<League> =
        networkResult {
            val uid = auth.leagueUid()
            require(memberLimit in LeaguePolicy.MEMBER_LIMIT) { "No member limit $memberLimit" }
            checkDetails(details)
            val counted =
                firestore.countAction(
                    uid,
                    LeagueActions.CREATE,
                    LeaguePolicy.CREATES_PER_WINDOW,
                    clock.now(),
                    LeagueProblem.CREATE_LIMIT,
                )
            val leagueId = DocumentIds.newDocumentId()
            val league =
                LeagueDocument(
                    name = details.name,
                    description = details.description,
                    emblemId = details.emblem,
                    ownerId = uid,
                    memberLimit = memberLimit,
                    memberCount = 1,
                    memberChangeId = uid,
                    status = LeagueStatus.ACTIVE,
                    roundCount = 0,
                )
            firestore.commit(
                DocumentWrite.set(
                    LeaguePaths.league(leagueId),
                    league,
                    transforms = listOf(FieldTransform.ServerTime(LeagueDocument::createdAt.name)),
                    precondition = Precondition.Exists(false),
                ),
                DocumentWrite.set(
                    LeaguePaths.member(leagueId, uid),
                    MemberDocument(uid, LeagueRole.OWNER),
                    transforms = listOf(FieldTransform.ServerTime(MemberDocument::joinedAt.name)),
                    precondition = Precondition.Exists(false),
                ),
                counted,
            )
            firestore.leagueOf(leagueId).toLeague()
        }

    override suspend fun edit(leagueId: String, details: LeagueDetails): Result<League> =
        networkResult {
            val uid = auth.leagueUid()
            checkDetails(details)
            val league = firestore.leagueOf(leagueId)
            if (league.data.ownerId != uid) throw LeagueException(LeagueProblem.NOT_OWNER)
            firestore.commit(
                mergeFields(
                    league.path,
                    mapOf(
                        LeagueDocument::name.name to details.name,
                        LeagueDocument::description.name to details.description,
                        LeagueDocument::emblemId.name to details.emblem.storedName(),
                    ),
                )
            )
            league.toLeague().copy(details = details)
        }

    override suspend fun myLeagues(after: PageCursor?): Result<ItemPage<League>> = networkResult {
        val uid = auth.leagueUid()
        val memberships =
            firestore.query<MemberDocument>(
                FirestoreQuery(
                    LeaguePaths.MEMBERS,
                    scope = QueryScope.COLLECTION_GROUP,
                    filters = listOf(Filter(MemberDocument::uid.name, Operator.EQUAL, uid)),
                    orderBy = listOf(Order(MemberDocument::joinedAt.name, Direction.DESCENDING)),
                ),
                after,
            )
        // leagues/{leagueId}/members/{uid}: the league is the membership's grandparent.
        val paths =
            memberships.items.map { it.path.substringBeforeLast("/${LeaguePaths.MEMBERS}/") }
        val leagues = firestore.getAll(paths, LeagueDocument.serializer())
        ItemPage(paths.mapNotNull { leagues[it]?.toLeague() }, memberships.next)
    }

    override suspend fun league(leagueId: String): Result<League> = networkResult {
        auth.leagueUid()
        firestore.leagueOf(leagueId).toLeague()
    }

    override suspend fun leave(leagueId: String): Result<Unit> = networkResult {
        val uid = auth.leagueUid()
        // Already gone: leaving again changes nothing.
        firestore.membershipOf(leagueId, uid) ?: return@networkResult
        val league = firestore.leagueOf(leagueId)
        val departure = DocumentWrite.delete(LeaguePaths.member(leagueId, uid), EXISTS)
        val changes = mutableMapOf(LeagueDocument::memberChangeId.name to uid)
        val writes = mutableListOf(departure)
        var heir: String? = null
        if (league.data.ownerId == uid) {
            heir = heirOf(leagueId, uid)
            if (heir == null) {
                changes[LeagueDocument::status.name] = LeagueStatus.CLOSED.storedName()
            } else {
                changes[LeagueDocument::ownerId.name] = heir
                writes += roleWrite(leagueId, heir, LeagueRole.OWNER)
            }
        }
        writes += countDown(league, changes)
        firestore.commitUnlessApplied(writes) { firestore.membershipOf(leagueId, uid) == null }
        // The new owner hears it from the one who left (the rules check the handover happened).
        heir?.let { followUps.notify(listOf(ActivityNotice.leagueOwnership(it, leagueId))) }
    }

    override suspend fun remove(leagueId: String, uid: String): Result<Unit> = networkResult {
        val me = auth.leagueUid()
        require(uid != me) { "An owner leaves rather than removing themselves" }
        val league = firestore.leagueOf(leagueId)
        if (league.data.ownerId != me) throw LeagueException(LeagueProblem.NOT_OWNER)
        // Already gone: removing again changes nothing.
        firestore.membershipOf(leagueId, uid) ?: return@networkResult
        val removal =
            listOf(
                DocumentWrite.delete(LeaguePaths.member(leagueId, uid), EXISTS),
                countDown(league, mapOf(LeagueDocument::memberChangeId.name to uid)),
            )
        firestore.commitUnlessApplied(removal) { firestore.membershipOf(leagueId, uid) == null }
    }

    override suspend fun transferOwnership(leagueId: String, uid: String): Result<Unit> =
        networkResult {
            val me = auth.leagueUid()
            val league = firestore.leagueOf(leagueId)
            if (league.data.ownerId == uid) return@networkResult
            if (league.data.ownerId != me) throw LeagueException(LeagueProblem.NOT_OWNER)
            firestore.membershipOf(leagueId, uid)
                ?: throw LeagueException(LeagueProblem.NOT_A_MEMBER)
            firestore.commit(
                mergeFields(league.path, mapOf(LeagueDocument::ownerId.name to uid)),
                roleWrite(leagueId, uid, LeagueRole.OWNER),
                roleWrite(leagueId, me, LeagueRole.MEMBER),
            )
        }

    /** The member other than [ownerId] who joined longest ago, or null when there is none. */
    private suspend fun heirOf(leagueId: String, ownerId: String): String? {
        val oldest =
            firestore.query<MemberDocument>(
                FirestoreQuery(
                    LeaguePaths.MEMBERS,
                    parent = LeaguePaths.league(leagueId),
                    orderBy = listOf(Order(MemberDocument::joinedAt.name)),
                    limit = 2,
                )
            )
        return oldest.items.map { it.data.uid }.firstOrNull { it != ownerId }
    }

    private fun roleWrite(leagueId: String, uid: String, role: LeagueRole) =
        mergeFields(
            LeaguePaths.member(leagueId, uid),
            mapOf(MemberDocument::role.name to role.storedName()),
        )

    /** The league's side of a member leaving: one fewer, and who it was. */
    private fun countDown(
        league: FirestoreDocument<LeagueDocument>,
        changes: Map<String, String>,
    ): DocumentWrite =
        mergeFields(
            league.path,
            changes,
            listOf(FieldTransform.Increment(LeagueDocument::memberCount.name, -1)),
        )

    private fun checkDetails(details: LeagueDetails) {
        if (!LeaguePolicy.isValidName(details.name))
            throw LeagueException(LeagueProblem.NAME_INVALID)
        if (!LeaguePolicy.isValidDescription(details.description))
            throw LeagueException(LeagueProblem.DESCRIPTION_INVALID)
    }

    private companion object {
        val EXISTS = Precondition.Exists(true)
    }
}
