package com.wanadolabs

import com.wanadolabs.data.challenge.ChallengeGenerator
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeScore
import com.wanadolabs.data.challenge.playTime
import com.wanadolabs.data.challenge.standingPlaces
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Challenges are drawn from the real catalog: the same for everyone, in path order, no repeats. */
class ChallengeSequenceTest {
    private val catalog = parseCatalog(TestPacks.current("core", "catalog.json"))
    private val manifest = parseManifest(TestPacks.text("manifest.json"))

    @Test
    fun theSameSeedDrawsTheSameLabs() {
        val first = generate(ChallengeScope.MIXED, difficulty = 2, length = 5, seed = 7)
        assertEquals(first, generate(ChallengeScope.MIXED, difficulty = 2, length = 5, seed = 7))
    }

    @Test
    fun everyDrawIsDistinctOrderedAndWithinItsChapters() {
        for (scope in
            listOf(
                ChallengeScope.ELECTRONICS,
                ChallengeScope.HARDWARE,
                ChallengeScope.MIXED,
            )) for (difficulty in 1..4) for (seed in 0 until 20) {
            val labs = generate(scope, difficulty, length = 3, seed).labs
            assertEquals(labs.size, labs.map { it.id }.toSet().size)
            val levels = labs.map { chapterLevel(it.id) }
            assertEquals(levels.sorted(), levels)
            assertTrue(levels.all { it in (difficulty - 1)..difficulty })
            assertTrue(labs.none { "/p0/" in it.id })
            scope.workshop?.let { workshop ->
                assertTrue(labs.all { it.id.startsWith("$workshop/") })
            }
            assertTrue(labs.all { it.version >= 1 })
        }
    }

    @Test
    fun aMixedDrawVariesAndReachesBothWorkshops() {
        val draws =
            (0 until 50).map { seed ->
                generate(ChallengeScope.MIXED, difficulty = 1, length = 3, seed).labs.map { it.id }
            }
        assertTrue(draws.toSet().size > 1, "Every seed drew the same labs: ${draws.first()}")
        assertTrue(draws.flatten().any { it.startsWith("hardware/") }, "No PC Hardware lab drawn")
        assertTrue(draws.flatten().any { it.startsWith("electronics/") })
    }

    @Test
    fun everyMixedDrawHasALabFromEachWorkshop() {
        for (difficulty in 1..4) for (length in listOf(3, 5)) for (seed in 0 until 40) {
            val ids = generate(ChallengeScope.MIXED, difficulty, length, seed).labs.map { it.id }
            assertTrue(ids.any { it.startsWith("electronics/") }, "No Electronics lab in $ids")
            assertTrue(ids.any { it.startsWith("hardware/") }, "No PC Hardware lab in $ids")
        }
    }

    @Test
    fun aFasterFinishBreaksATieOnStars() {
        val slow = ChallengeScore(3, 9, 5.minutes)
        val fast = ChallengeScore(3, 9, 4.minutes)
        val unfinished = ChallengeScore(2, 9)
        val scores = listOf(slow, unfinished, fast).sortedDescending()
        assertEquals(listOf(fast, slow, unfinished), scores)
        assertEquals(listOf(1, 2, 3), standingPlaces(scores))
        // More stars still beat a faster time.
        assertTrue(ChallengeScore(3, 8, 1.minutes) < slow)
        assertEquals(listOf(1, 1), standingPlaces(listOf(fast, ChallengeScore(3, 9, 4.minutes))))
    }

    @Test
    fun playTimeIsWholeSecondsBetweenServerTimes() {
        val start = Instant.fromEpochSeconds(1_000)
        assertEquals(null, playTime(start, null))
        assertEquals(252.seconds, playTime(start, start + 252.seconds + 900.milliseconds))
    }

    @Test
    fun equalScoresShareAPlace() {
        val scores =
            listOf(
                ChallengeScore(5, 14),
                ChallengeScore(5, 12),
                ChallengeScore(5, 12),
                ChallengeScore(3, 9),
            )
        assertEquals(scores, scores.sortedDescending())
        assertEquals(listOf(1, 2, 2, 4), standingPlaces(scores))
    }

    private fun generate(scope: ChallengeScope, difficulty: Int, length: Int, seed: Int) =
        assertNotNull(
            ChallengeGenerator.generate(catalog, manifest, scope, difficulty, length, seed)
        )

    private fun chapterLevel(labId: String): Int =
        catalog.fields.firstNotNullOf { workshop -> workshop.chapterIndexOf(labId) } + 1
}
