package com.wanadolabs.data.league

import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * League rounds, the attempts members play in them, the points they earn and the standings
 * (docs/SOCIAL_BACKEND.md, "Rounds", "League points", "Standings"). Everything here is for members
 * only; anyone else gets [LeagueProblem.NOT_A_MEMBER]. Failures are as in [LeagueRepository].
 *
 * Results are reported by the learner's own app: the rules check that they are in order, one lab at
 * a time, 1 to 3 stars, from an eligible member, while the round is open, but they can't replay the
 * lab to confirm the stars.
 */
interface LeagueRoundRepository {
    /**
     * "Start a league challenge": the owner opens round number `roundCount + 1`, drawn by the
     * foundation's [com.wanadolabs.data.challenge.ChallengeGenerator] from the official labs of
     * [scope] (not [ChallengeScope.CUSTOM]) at [difficulty], [length] labs long. Everyone who is a
     * member now is eligible; a later member joins the round as they start it, while it is open.
     * Fails with [LeagueProblem.NOT_OWNER], [LeagueProblem.ROUND_ACTIVE] while the last round is
     * open, or [LeagueProblem.NO_LABS].
     */
    suspend fun openRound(
        leagueId: String,
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
    ): Result<LeagueRound>

    /**
     * "Current round": the latest round, open or ended ([LeagueRound.isOpenAt] says which), or null
     * before the first.
     */
    suspend fun currentRound(leagueId: String): Result<LeagueRound?>

    /** "Round history": the league's rounds, newest first. */
    suspend fun rounds(leagueId: String, after: PageCursor? = null): Result<ItemPage<LeagueRound>>

    /** [uid]'s attempt at a round, or null when they haven't entered it. */
    suspend fun attempt(leagueId: String, roundId: String, uid: String): Result<RoundAttempt?>

    /**
     * The learner enters the round, if they haven't, and starts playing it. Safe to call again: it
     * returns the attempt as it stands. A member who joined after the round opened joins it here.
     * Fails with [LeagueProblem.ROUND_CLOSED].
     */
    suspend fun start(leagueId: String, roundId: String): Result<RoundAttempt>

    /**
     * Records [stars] (1 to 3) for the lab at [position] in the round's sequence, which must be the
     * next one to play. The last lab finishes the attempt and, in the same commit, writes the
     * member's league points for the round ([com.wanadolabs.data.progression.LeaguePointsPolicy]),
     * once and for good. Sending a result already recorded (a retry) returns the attempt unchanged.
     * Fails with [LeagueProblem.OUT_OF_ORDER] or [LeagueProblem.ROUND_CLOSED].
     */
    suspend fun submitResult(
        leagueId: String,
        roundId: String,
        position: Int,
        stars: Int,
    ): Result<RoundAttempt>

    /**
     * "Round standings": the round's attempts, most labs completed then most stars first, equal
     * results sharing a place. Unfinished attempts show in their place as in progress. Eligible
     * members who never entered are in [LeagueRound.eligible] but not here.
     */
    suspend fun roundStandings(
        leagueId: String,
        roundId: String,
        after: StandingsCursor? = null,
    ): Result<StandingsPage<RoundAttempt>>

    /**
     * "League standings": the members by league points, most first, equal points sharing a place.
     */
    suspend fun leagueStandings(
        leagueId: String,
        after: StandingsCursor? = null,
    ): Result<StandingsPage<LeagueMember>>

    /** "A member's results": the points [uid] earned round by round, newest first. */
    suspend fun pointsOf(
        leagueId: String,
        uid: String,
        after: PageCursor? = null,
    ): Result<ItemPage<RoundPoints>>
}
