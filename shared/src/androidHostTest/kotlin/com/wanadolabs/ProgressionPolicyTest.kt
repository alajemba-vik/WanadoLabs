package com.wanadolabs

import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.progression.LevelPolicy
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.progression.RewardPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Levels and ranks follow from XP, and the ranks are balanced against the real catalog. */
class ProgressionPolicyTest {
    @Test
    fun levelsGrowByOneStepMoreEachTime() {
        assertEquals(listOf(0, 50, 150, 300, 500), (1..5).map(LevelPolicy::xpFor))
        assertEquals(1, LevelPolicy.levelOf(0))
        assertEquals(1, LevelPolicy.levelOf(49))
        assertEquals(2, LevelPolicy.levelOf(50))
        assertEquals(7, LevelPolicy.levelOf(1_080))
    }

    @Test
    fun ranksComeFromXpInOrder() {
        assertEquals(Rank.APPRENTICE, Rank.of(0))
        assertEquals(Rank.CURIOUS_EXPLORER, Rank.of(100))
        assertEquals(Rank.EXPERIMENTER, Rank.of(599))
        assertEquals(Rank.SCIENCE_LEGEND, Rank.of(1_000_000))
        assertEquals(Rank.entries.sortedBy { it.minXp }, Rank.entries)
        assertEquals(null, Rank.SCIENCE_LEGEND.next)
    }

    @Test
    fun officialLabsAloneReachMasterScientist() {
        val catalog = parseCatalog(TestPacks.current("core", "catalog.json"))
        val officialXp = catalog.activeFields.sumOf { it.labs.size } * 3 * RewardPolicy.XP_PER_STAR
        assertEquals(Rank.MASTER_SCIENTIST, Rank.of(officialXp))
        // The ranks past it are reached by ranked challenges, without a league.
        val challengeXpPerDay =
            RewardPolicy.CHALLENGE_REWARDS_PER_DAY * 5 * RewardPolicy.CHALLENGE_XP_PER_LAB
        val daysToLegend = (Rank.SCIENCE_LEGEND.minXp - officialXp) / challengeXpPerDay
        assertTrue(daysToLegend in 7..60, "Science Legend is $daysToLegend days of challenges away")
    }
}
