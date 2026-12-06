package com.wanadolabs

import com.wanadolabs.data.challenge.ChallengeGenerator
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeScore
import com.wanadolabs.data.challenge.standingPlaces
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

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
