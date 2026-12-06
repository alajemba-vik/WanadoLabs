package com.wanadolabs.community

import com.wanadolabs.community.CommunityFixtures.LAB
import com.wanadolabs.community.FakeFirestore.Companion.UID
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.CreatorAchievement
import com.wanadolabs.data.community.CreatorTotals
import com.wanadolabs.data.community.Keywords
import com.wanadolabs.data.community.LabStatsDocument
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.LearnerDocument
import com.wanadolabs.data.community.LearnerEvent
import com.wanadolabs.data.community.LearnerState
import com.wanadolabs.data.community.ListingPart
import com.wanadolabs.data.community.PublicationGoal
import com.wanadolabs.data.community.PublicationPlan
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.invalidPart
import com.wanadolabs.data.community.learnerWrites
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The community library's pure decisions: search words, listing limits, how a publication may move,
 * how a learner's record moves the counters, and what creators earn.
 */
class CommunityPolicyTest {
    @Test
    fun keywordsFindTitlesAsTheyAreTypedAndIgnoreAccentsAndCommonWords() {
        val keywords =
            Keywords.forLab("Résistances in Series", "How a PC boots.", description = null)
        assertTrue("resis" in keywords)
        assertTrue("series" in keywords)
        assertTrue("pc" in keywords)
        assertFalse("in" in keywords)
        assertTrue(Keywords.matches(keywords, "SERI resist"))
        assertFalse(Keywords.matches(keywords, "series parallel"))
        assertEquals("resistances", Keywords.queryWord("the résistances pc"))
        assertNull(Keywords.queryWord("the a"))
    }

    @Test
    fun keywordsStayWithinTheirLimit() {
        val long = (1..80).joinToString(" ") { "word$it" }
        assertEquals(
            CommunityLimits.KEYWORDS_MAX,
            Keywords.forLab("Electronics", long, long).size,
        )
    }

    @Test
    fun aListingIsCheckedPartByPartAfterTrimming() {
        val listing = CommunityFixtures.listing
        assertNull(listing.copy(title = "  Ohm  ").invalidPart())
        assertEquals(ListingPart.TITLE, listing.copy(title = "  Oh ").invalidPart())
        assertEquals(ListingPart.SUMMARY, listing.copy(summary = " ").invalidPart())
        assertEquals(
            ListingPart.OBJECTIVES,
            listing
                .copy(objectives = List(CommunityLimits.OBJECTIVES_MAX + 1) { "Aim $it" })
                .invalidPart(),
        )
        assertEquals(ListingPart.DIFFICULTY, listing.copy(difficulty = 5).invalidPart())
        assertEquals(
            ListingPart.ESTIMATED_TIME,
            listing.copy(estimatedTime = CommunityLimits.ESTIMATE_MAX + 1.minutes).invalidPart(),
        )
        assertNull(listing.copy(difficulty = null, estimatedTime = null).invalidPart())
    }

    @Test
    fun anAuthorNeverMakesALabPublic() {
        val draft =
            CommunityFixtures.lab(
                PublicationStatus.DRAFT,
                LabVisibility.PRIVATE,
                approvedVersion = null,
            )
        for (goal in PublicationGoal.entries) {
            for (changed in listOf(true, false)) {
                val plan = runCatching { PublicationPlan.next(draft, changed, goal) }.getOrNull()
                assertTrue(plan == null || plan.visibility != LabVisibility.PUBLIC, "$goal")
            }
        }
        assertEquals(
            PublicationPlan(false, PublicationStatus.PENDING_MODERATION, LabVisibility.PRIVATE),
            PublicationPlan.next(draft, changed = false, PublicationGoal.LIBRARY),
        )
        assertEquals(
            PublicationPlan(true, PublicationStatus.DRAFT, LabVisibility.UNLISTED),
            PublicationPlan.next(draft, changed = true, PublicationGoal.LINK),
        )
    }

    @Test
    fun aChangedLibraryLabGoesBackToModeratorsAndStaysPublic() {
        val published = CommunityFixtures.lab()
        assertEquals(
            PublicationPlan(true, PublicationStatus.PENDING_MODERATION, LabVisibility.PUBLIC),
            PublicationPlan.next(published, changed = true, PublicationGoal.KEEP),
        )
        assertEquals(
            PublicationPlan(false, PublicationStatus.PUBLISHED, LabVisibility.PUBLIC),
            PublicationPlan.next(published, changed = false, PublicationGoal.LINK),
        )
        val withdrawn = PublicationPlan.withdraw(published)
        assertEquals(PublicationStatus.WITHDRAWN to LabVisibility.PRIVATE, withdrawn.state())
    }

    @Test
    fun aRestrictedLabNeverMovesAgain() {
        val restricted = CommunityFixtures.lab(PublicationStatus.RESTRICTED, LabVisibility.PRIVATE)
        for (move in
            listOf(
                { PublicationPlan.next(restricted, true, PublicationGoal.LINK) },
                { PublicationPlan.withdraw(restricted) },
                { PublicationPlan.stopSharing(restricted) },
            )) {
            val failure = assertFailsWith<CommunityException> { move() }
            assertEquals(CommunityProblem.RESTRICTED, failure.problem)
        }
    }

    @Test
    fun eachLearnerCountsOnceInOpensLearnersAndCompletersButEveryStartCounts() {
        fun counters(before: LearnerState?, starts: Int, event: LearnerEvent): List<String> {
            val current = before?.let {
                FirestoreDocument(
                    "communityLabs/$LAB/learners/$UID",
                    LearnerDocument(UID, it, starts),
                    Instant.parse(FakeFirestore.TIME),
                )
            }
            val writes = learnerWrites(LAB, UID, current, event)
            return writes.lastOrNull()?.toJson("counters")?.transforms.orEmpty()
        }
        assertEquals(listOf("stats.opens: 1"), counters(null, 0, LearnerEvent.OPEN))
        assertEquals(emptyList(), counters(LearnerState.OPENED, 0, LearnerEvent.OPEN))
        assertEquals(
            listOf("stats.learners: 1", "stats.starts: 1"),
            counters(LearnerState.OPENED, 0, LearnerEvent.START),
        )
        assertEquals(
            listOf("stats.starts: 1"),
            counters(LearnerState.COMPLETED, 3, LearnerEvent.START),
        )
        assertEquals(
            listOf("stats.opens: 1", "stats.learners: 1", "stats.starts: 1", "stats.completers: 1"),
            counters(null, 0, LearnerEvent.COMPLETE),
        )
        assertEquals(emptyList(), counters(LearnerState.COMPLETED, 1, LearnerEvent.COMPLETE))
    }

    @Test
    fun creatorsAreRecognisedForHelpNotForVolume() {
        val manyUnused = CreatorTotals.of(List(40) { LabStatsDocument().toStats() })
        assertEquals(
            setOf(CreatorAchievement.FIRST_LAB_APPROVED),
            CreatorAchievement.earnedBy(manyUnused),
        )
        val helpful =
            CreatorTotals.of(listOf(LabStatsDocument(completers = 60, saves = 25).toStats()))
        assertEquals(
            setOf(
                CreatorAchievement.FIRST_LAB_APPROVED,
                CreatorAchievement.LEARNERS_10,
                CreatorAchievement.LEARNERS_50,
                CreatorAchievement.SAVES_25,
            ),
            CreatorAchievement.earnedBy(helpful),
        )
        assertEquals(emptySet(), CreatorAchievement.earnedBy(CreatorTotals.of(emptyList())))
    }

    private fun PublicationPlan.state() = status to visibility
}
