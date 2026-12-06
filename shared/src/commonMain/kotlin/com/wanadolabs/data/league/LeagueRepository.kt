package com.wanadolabs.data.league

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Private leagues and who is in them (docs/SOCIAL_BACKEND.md, "Leagues"). Invitations are
 * [LeagueInvitationRepository]'s and rounds and standings [LeagueRoundRepository]'s.
 *
 * Every call needs a signed-in learner and fails with [LeagueException]
 * ([LeagueProblem.SIGN_IN_FIRST] when signed out), or with a
 * [com.wanadolabs.data.remote.firestore.FirestoreException] or
 * [com.wanadolabs.data.remote.NetworkException] from the database. The security rules check every
 * write again; the checks here only give a clearer reason first.
 */
interface LeagueRepository {
    /**
     * "Start a league": a new league owned by the learner, who is its first member. [memberLimit]
     * is within [LeaguePolicy.MEMBER_LIMIT]. Fails with [LeagueProblem.NAME_INVALID],
     * [LeagueProblem.DESCRIPTION_INVALID] or [LeagueProblem.CREATE_LIMIT].
     */
    suspend fun create(details: LeagueDetails, memberLimit: Int): Result<League>

    /** The owner changes the league's name, description or emblem. */
    suspend fun edit(leagueId: String, details: LeagueDetails): Result<League>

    /** "My leagues": the leagues the learner belongs to, most recently joined first. */
    suspend fun myLeagues(after: PageCursor? = null): Result<ItemPage<League>>

    /** One league the learner belongs to; [LeagueProblem.NOT_A_MEMBER] otherwise. */
    suspend fun league(leagueId: String): Result<League>

    /**
     * The learner leaves. When the owner leaves, ownership passes first to the member who joined
     * longest ago; an owner who is the last member closes the league for good. A league therefore
     * always has an owner among its members. Leaving a league one has already left succeeds.
     */
    suspend fun leave(leagueId: String): Result<Unit>

    /** The owner removes another member. Their past results stay in the rounds they played. */
    suspend fun remove(leagueId: String, uid: String): Result<Unit>

    /**
     * The owner hands the league to another member, [uid], and stays on as a member. The owner's
     * open invitations stop working.
     */
    suspend fun transferOwnership(leagueId: String, uid: String): Result<Unit>
}
