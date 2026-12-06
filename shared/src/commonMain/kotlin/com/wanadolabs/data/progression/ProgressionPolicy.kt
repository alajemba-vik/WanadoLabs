package com.wanadolabs.data.progression

import kotlin.time.Duration.Companion.days

/**
 * Every number in WanadoLabs' progression: what earns XP, how XP becomes a level and a rank, and
 * how a league round earns points. Nothing else in the app writes these numbers.
 *
 * The security rules check every reward against the same numbers (functions such as `xpPerStar()`
 * in firebase/firestore.rules), and RulesMirrorTest fails when the two differ. Change a number in
 * both places at once.
 *
 * The economy, balanced against the 36 official labs (3 stars each, so 108 stars):
 * - Official labs alone give 1,080 XP: level 7 and Master Scientist.
 * - A ranked challenge of 5 labs gives 50 XP, at most [CHALLENGE_REWARDS_PER_DAY] a day; a lab
 *   someone else published gives 10 XP once. With these a learner keeps progressing after the
 *   official labs: Science Legend is about three weeks of daily challenges past them.
 * - League points never become XP, so ranks never need a league.
 */
object RewardPolicy {
    /** XP for each star newly earned in an official lab: a first completion or an improvement. */
    const val XP_PER_STAR = 10

    /** XP for each lab of a ranked challenge, once, when the learner finishes the challenge. */
    const val CHALLENGE_XP_PER_LAB = 10

    /** Ranked challenges that earn XP per learner per day; more can be played for fun. */
    const val CHALLENGE_REWARDS_PER_DAY = 3

    /** XP for the first completion of a lab another learner published. */
    const val COMMUNITY_LAB_XP = 10

    /** Community labs that earn XP per learner per day, so friends can't farm each other's labs. */
    const val COMMUNITY_REWARDS_PER_DAY = 5

    /** XP for the author when moderators approve their lab for the public library, once per lab. */
    const val CONTRIBUTION_XP = 50

    /** The window the daily limits above count in. */
    val REWARD_WINDOW = 1.days
}

/**
 * Levels come from XP alone and never end: reaching level `n` takes [STEP_XP] × n(n−1)/2 XP, so
 * each level asks [STEP_XP] more than the one before (50, 150, 300, 500, 750, 1,050, …).
 */
object LevelPolicy {
    const val STEP_XP = 50

    /** The XP that reaching [level] (1 or more) takes. */
    fun xpFor(level: Int): Int {
        require(level >= 1) { "Levels start at 1, not $level" }
        return STEP_XP * level * (level - 1) / 2
    }

    /** The level [xp] reaches. */
    fun levelOf(xp: Int): Int {
        var level = 1
        while (xpFor(level + 1) <= xp) level++
        return level
    }
}

/**
 * A learner's scientific rank, from their XP alone; never stored or set by the app. [insignia] is
 * the stable asset id of its badge.
 */
enum class Rank(val minXp: Int, val insignia: String) {
    APPRENTICE(0, "rank-apprentice"),
    CURIOUS_EXPLORER(100, "rank-curious-explorer"),
    EXPERIMENTER(300, "rank-experimenter"),
    INVENTOR(600, "rank-inventor"),
    MASTER_SCIENTIST(1_000, "rank-master-scientist"),
    GRAND_MASTER(2_000, "rank-grand-master"),
    SCIENCE_LEGEND(4_000, "rank-science-legend");

    /** The next rank up, or null at the top. */
    val next: Rank?
        get() = entries.getOrNull(ordinal + 1)

    companion object {
        /** The rank [xp] earns. */
        fun of(xp: Int): Rank = entries.last { xp >= it.minXp }
    }
}

/**
 * League points, separate from XP. A member earns them once per league round, when they finish the
 * round's challenge, from their own result only, so they are final the moment they are written and
 * the rules can check them without seeing anyone else's result. Relative performance shows in the
 * standings, which sort by these points.
 */
object LeaguePointsPolicy {
    /** For finishing every lab of the round. */
    const val FINISH_POINTS = 5

    /** For each star earned in the round. */
    const val POINTS_PER_STAR = 1

    /** The points a finished round with [totalStars] earns. */
    fun pointsFor(totalStars: Int): Int = FINISH_POINTS + POINTS_PER_STAR * totalStars
}
