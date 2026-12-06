package com.wanadolabs.data.league

import com.wanadolabs.data.challenge.ChallengeScore
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.remote.firestore.PageCursor
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * What the league screens show. Firestore's own document classes stay inside the data layer
 * (LeagueDocuments.kt); these are what the repositories return.
 */

/**
 * The approved league emblems; nothing else can be a league's picture (no uploads). Stored by its
 * serial name, an asset id the rules list in `leagueEmblems()`.
 */
@Serializable
enum class LeagueEmblem {
    @SerialName("league-atom") ATOM,
    @SerialName("league-bolt") BOLT,
    @SerialName("league-flask") FLASK,
    @SerialName("league-gear") GEAR,
    @SerialName("league-magnet") MAGNET,
    @SerialName("league-chip") CHIP,
    @SerialName("league-rocket") ROCKET,
    @SerialName("league-prism") PRISM,
}

/** What the owner writes about a league: [name], [description] and [emblem]. */
data class LeagueDetails(val name: String, val description: String, val emblem: LeagueEmblem)

/**
 * A private league, as its members see it. Only members can read it, and only an invitation lets
 * someone in. [activeRoundId] names the latest round, which may have closed since; [roundCount] is
 * how many rounds have opened.
 */
data class League(
    val id: String,
    val details: LeagueDetails,
    val ownerId: String,
    val memberLimit: Int,
    val memberCount: Int,
    val roundCount: Int,
    val activeRoundId: String?,
    val createdAt: Instant,
) {
    val isFull: Boolean
        get() = memberCount >= memberLimit
}

/** A member's part in a league: exactly one member, the owner, runs it. */
@Serializable
enum class LeagueRole {
    @SerialName("owner") OWNER,
    @SerialName("member") MEMBER,
}

/**
 * One member of a league. [points] are their league points so far (never XP); a member who leaves
 * and comes back starts again from 0.
 */
data class LeagueMember(
    val uid: String,
    val role: LeagueRole,
    val joinedAt: Instant,
    val points: Int,
)

/**
 * One competitive round of a league: every eligible member plays the same [sequence]. [eligible]
 * holds the members when the owner opened it; anyone who joined later waits for the next round.
 */
data class LeagueRound(
    val id: String,
    val number: Int,
    val sequence: ChallengeSequence,
    val openedAt: Instant,
    val eligible: List<String>,
    val participantCount: Int,
    val finishedCount: Int,
) {
    /** When the round ends unless every eligible member finishes first. */
    val closesAt: Instant
        get() = openedAt + LeaguePolicy.ROUND_TIME

    /** Whether results can still be sent at [now]; the rules decide by the server's clock. */
    fun isOpenAt(now: Instant): Boolean = now < closesAt && finishedCount < eligible.size
}

/** Where a learner stands in one attempt: the same states as a challenge's attempt. */
@Serializable
enum class AttemptState {
    /** Entered the round, no lab started yet. */
    @SerialName("joined") JOINED,
    @SerialName("playing") PLAYING,
    @SerialName("finished") FINISHED,
    @SerialName("withdrawn") WITHDRAWN,
}

/**
 * One member's attempt at a round: [stars] per lab played, in sequence order. The next lab to play
 * is at position `stars.size`.
 */
data class RoundAttempt(
    val uid: String,
    val state: AttemptState,
    val stars: List<Int>,
    val totalStars: Int,
    val completedLabs: Int,
    val joinedAt: Instant,
    val startedAt: Instant?,
    val finishedAt: Instant?,
) {
    /** How standings compare this attempt with the others. */
    val score: ChallengeScore
        get() = ChallengeScore(completedLabs, totalStars)
}

/** The league points one member earned in one round, final once written. */
data class RoundPoints(
    val roundId: String,
    val uid: String,
    val points: Int,
    val createdAt: Instant,
)

/** One page of a list, and [next] when there may be more (null on the last page). */
data class LeaguePage<T>(val items: List<T>, val next: PageCursor?)

/** One row of standings: [entry] holds [place]; equal results share a place (1, 1, 3). */
data class Standing<T>(val place: Int, val entry: T)

/** One page of standings, and [next] when there may be more. */
data class StandingsPage<T>(val entries: List<Standing<T>>, val next: StandingsCursor?)

/**
 * Where the next page of standings starts. It remembers the last result and its place, so a tie
 * across two pages still shares one place. Opaque to callers.
 */
class StandingsCursor
internal constructor(
    internal val page: PageCursor,
    /** The last entry's result, compared only for equality with the next page's first. */
    internal val lastScore: Any,
    internal val lastPlace: Int,
    /** How many entries came before the next page. */
    internal val counted: Int,
)
