package com.wanadolabs

import com.wanadolabs.data.model.ChapterInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.screens.home.HomeUiState
import com.wanadolabs.ui.screens.home.ProgressSummary
import com.wanadolabs.ui.screens.lab.LabFinish
import com.wanadolabs.ui.screens.lab.LabOrigin
import com.wanadolabs.ui.screens.lab.LabRequest
import com.wanadolabs.ui.screens.lab.safetyLabFinish
import com.wanadolabs.ui.screens.lab.safetyLabToOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The safety lab is suggested and offered, never forced: Home suggests it before a first lab, the
 * bench offers it on a refusal, and wherever it is finished it leads somewhere sensible.
 */
class SafetyStartTest {
    private val safety = LabInfo("electronics/p0/00", order = 0, induction = true)
    private val first = LabInfo("electronics/p1/01", order = 1)
    private val second = LabInfo("electronics/p1/02", order = 2)
    private val workshop =
        WorkshopInfo(
            "electronics",
            active = true,
            chapters = listOf(ChapterInfo("p1", labs = listOf(second, first))),
            safety = ChapterInfo("p0", labs = listOf(safety)),
        )
    private val noSafety = workshop.copy(safety = null)
    private val ordinary = LabRequest.Ordinary(first.id)

    @Test
    fun aLabOffersTheSafetyLabOnlyWhileItIsNotDone() {
        assertEquals(safety, safetyLabToOffer(ordinary, first, workshop, safetyDone = false))
        assertNull(safetyLabToOffer(ordinary, first, workshop, safetyDone = true))
        // The safety lab doesn't offer itself.
        assertNull(safetyLabToOffer(ordinary, safety, workshop, safetyDone = false))
    }

    @Test
    fun aLabPlayedForOthersOffersNoDetour() {
        val challenge = LabRequest.Challenge("c1")
        assertNull(safetyLabToOffer(challenge, first, workshop, safetyDone = false))
    }

    @Test
    fun aCatalogWithoutASafetyLabStillOpensLabs() {
        assertNull(safetyLabToOffer(ordinary, first, noSafety, safetyDone = false))
        assertNull(safetyLabToOffer(ordinary, first, null, safetyDone = false))
    }

    @Test
    fun theSafetyLabTakenFromALabGoesBackToIt() {
        assertEquals(LabFinish.BackToLab, safetyLabFinish(LabOrigin.LAB, false, workshop))
        assertEquals(LabFinish.BackToLab, safetyLabFinish(LabOrigin.LAB, true, workshop))
    }

    @Test
    fun aRevisitedSafetyLabGoesBackToItsWorkshop() {
        assertEquals(LabFinish.BackToWorkshop, safetyLabFinish(LabOrigin.PATH, true, workshop))
    }

    @Test
    fun aFirstSafetyLabLeadsOnToLabOne() {
        assertEquals(LabFinish.NextLab(first), safetyLabFinish(LabOrigin.PATH, false, workshop))
        val empty = workshop.copy(chapters = emptyList())
        assertEquals(LabFinish.BackToWorkshop, safetyLabFinish(LabOrigin.PATH, false, empty))
    }

    @Test
    fun homeSuggestsSafetyBeforeTheFirstLabOnly() {
        assertEquals(safety, home().next?.safety)
        assertEquals(first, home().next?.lab)
        assertNull(home(done = setOf("electronics")).next?.safety)
        assertNull(home(stars = mapOf(first.id to 2)).next?.safety)
        assertNull(home(workshops = listOf(noSafety)).next?.safety)
    }

    private fun home(
        workshops: List<WorkshopInfo> = listOf(workshop),
        stars: Map<String, Int> = emptyMap(),
        done: Set<String> = emptySet(),
    ) =
        HomeUiState(
            workshops = workshops,
            progress = ProgressSummary(stars = LabProgress(stars)),
            safetyDone = done,
        )
}
