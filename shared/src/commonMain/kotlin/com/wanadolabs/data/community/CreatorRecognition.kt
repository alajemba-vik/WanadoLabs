package com.wanadolabs.data.community

/**
 * Recognition for making labs that help others. Each asks for something other learners did with the
 * creator's labs (completed them, kept them) or a moderator's approval, never for how many labs
 * were made, so publishing more doesn't earn more by itself.
 */
enum class CreatorAchievement {
    /** Moderators approved one of their labs for the library. */
    FIRST_LAB_APPROVED,
    LEARNERS_10,
    LEARNERS_50,
    LEARNERS_200,
    /** Learners kept their labs in their libraries 25 times. */
    SAVES_25;

    companion object {
        /** Completions by others that each learners' achievement asks for. */
        private val COMPLETERS_NEEDED =
            mapOf(LEARNERS_10 to 10, LEARNERS_50 to 50, LEARNERS_200 to 200)
        private const val SAVES_NEEDED = 25

        /** The achievements [totals] have earned. */
        fun earnedBy(totals: CreatorTotals): Set<CreatorAchievement> = buildSet {
            if (totals.publishedLabs > 0) add(FIRST_LAB_APPROVED)
            COMPLETERS_NEEDED.forEach { (achievement, needed) ->
                if (totals.completers >= needed) add(achievement)
            }
            if (totals.saves >= SAVES_NEEDED) add(SAVES_25)
        }
    }
}

/**
 * What a creator's public labs add up to. Each lab counts a learner once, so a learner who
 * completed two of their labs counts twice in [completers]; across labs the app can't tell learners
 * apart without reading every learner record.
 */
data class CreatorTotals(
    val publishedLabs: Int,
    /** Learners who started one of the labs: the learners the creator reached. */
    val learners: Int,
    /** Learners who completed one of the labs: completions by others. */
    val completers: Int,
    val saves: Int,
    val likes: Int,
) {
    companion object {
        /** The totals of [labs], each a public lab's counters. */
        fun of(labs: List<LabStats>) =
            CreatorTotals(
                publishedLabs = labs.size,
                learners = labs.sumOf { it.learners },
                completers = labs.sumOf { it.completers },
                saves = labs.sumOf { it.saves },
                likes = labs.sumOf { it.likes },
            )
    }
}

/**
 * A creator's summary: their [totals] over their newest [CommunityLimits.CREATOR_LABS_COUNTED]
 * public labs, and the [achievements] those earned.
 */
data class CreatorSummary(val totals: CreatorTotals, val achievements: Set<CreatorAchievement>)
