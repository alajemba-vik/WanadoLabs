package com.wanadolabs.data.challenge

import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.PackManifest
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The part of a challenge both direct challenges (area B) and league rounds (area C) share: the
 * ordered labs every participant plays, how they are chosen, and how results are ranked. Both store
 * a sequence in the same shape (docs/SOCIAL_BACKEND.md, "Challenge sequence").
 */

/** The stored names of [ChallengeScope]; a workshop's scope is named as the workshop is. */
private object ScopeName {
    const val ELECTRONICS = "electronics"
    const val HARDWARE = "hardware"
    const val MIXED = "mixed"
    const val CUSTOM = "custom"
}

/**
 * Which labs a challenge draws from: one workshop (its catalog id is [workshop]), both, or one
 * community lab. Stored by its serial name; the rules know these values.
 */
@Serializable
enum class ChallengeScope(val workshop: String?) {
    @SerialName(ScopeName.ELECTRONICS) ELECTRONICS(ScopeName.ELECTRONICS),
    @SerialName(ScopeName.HARDWARE) HARDWARE(ScopeName.HARDWARE),
    @SerialName(ScopeName.MIXED) MIXED(null),
    /** One lab from the community library, played as a friendly unranked challenge. */
    @SerialName(ScopeName.CUSTOM) CUSTOM(null),
}

/** One lab of a sequence, pinned to the version every participant plays. */
@Serializable
data class ChallengeLab(
    /**
     * A catalog lab id (`electronics/p1/01`), or a community lab id for [ChallengeScope.CUSTOM].
     */
    val id: String,
    /** The pack version of a catalog lab, or the published version of a community lab. */
    val version: Int,
)

/**
 * The immutable heart of a challenge: its labs in play order, the [seed] that picks each lab's
 * starting variant, and what it was drawn from. Written once when the challenge is made.
 */
@Serializable
data class ChallengeSequence(
    val scope: ChallengeScope,
    /** 1 (first chapters) to [MAX_DIFFICULTY] (last chapters); see [ChallengeGenerator]. */
    val difficulty: Int,
    val labs: List<ChallengeLab>,
    val seed: Int,
) {
    /**
     * Which of a lab's [variantCount] starting versions participants get at [position], the same
     * for everyone.
     */
    fun variantAt(position: Int, variantCount: Int): Int =
        if (variantCount <= 1) 0 else Random(seed + position).nextInt(variantCount)

    companion object {
        /** The lengths a generated challenge can have. */
        val LENGTHS = listOf(3, 5)
        const val MAX_DIFFICULTY = 4
    }
}

/**
 * Draws a challenge's labs from the catalog, without an AI call or a server: labs of the [scope]'s
 * active workshops, from the chapter matching the difficulty and the one before it (a lab in a
 * later chapter builds on the earlier ones, so nothing comes before what it needs), each at most
 * once, in path order. The result is stored with the challenge, so every participant plays the same
 * labs even after the catalog changes.
 */
object ChallengeGenerator {
    /**
     * A new sequence, or null when the catalog has fewer than [length] labs to offer. [seed] makes
     * the draw repeatable (tests); the app passes a random one.
     */
    fun generate(
        catalog: Catalog,
        manifest: PackManifest,
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
        seed: Int = Random.nextInt(),
    ): ChallengeSequence? {
        require(scope != ChallengeScope.CUSTOM) { "A custom challenge has its lab chosen" }
        require(difficulty in 1..ChallengeSequence.MAX_DIFFICULTY) { "No difficulty $difficulty" }
        require(length in ChallengeSequence.LENGTHS) { "A challenge has 3 or 5 labs, not $length" }
        val candidates =
            catalog.activeFields
                .filter { scope == ChallengeScope.MIXED || it.id == scope.workshop }
                .flatMap { workshop ->
                    workshop.chapters.withIndex().flatMap { (index, chapter) ->
                        val level = index + 1
                        if (level in (difficulty - 1)..difficulty)
                            chapter.labs.map {
                                Candidate(it.id, workshop.id, chapter.pack, level, it.order)
                            }
                        else emptyList()
                    }
                }
        if (candidates.size < length) return null
        val chosen =
            everyWorkshopFirst(candidates.shuffled(Random(seed)))
                .take(length)
                .sortedWith(compareBy(Candidate::level, Candidate::order, Candidate::id))
        val labs = chosen.map { ChallengeLab(it.id, manifest.pack(it.pack)?.version ?: 1) }
        return ChallengeSequence(scope, difficulty, labs, seed)
    }

    /**
     * [shuffled] with the first draw of each workshop moved to the front, so a mixed challenge
     * always has a lab from every workshop it says it draws from. One workshop's draw is unchanged.
     */
    private fun everyWorkshopFirst(shuffled: List<Candidate>): List<Candidate> {
        val firsts = shuffled.distinctBy(Candidate::workshop)
        return firsts + (shuffled - firsts.toSet())
    }

    private class Candidate(
        val id: String,
        val workshop: String,
        val pack: String,
        val level: Int,
        val order: Int,
    )
}

/**
 * One participant's result as standings compare it: [completedLabs] first, then [totalStars], then
 * [time], lower first. [time] is the whole attempt, from starting the first lab to finishing the
 * last, measured between the server's own timestamps ([playTime]), so no device can report it; it
 * is null until the attempt is finished, and only finished attempts can tie on labs and stars.
 */
data class ChallengeScore(
    val completedLabs: Int,
    val totalStars: Int,
    val time: Duration? = null,
) : Comparable<ChallengeScore> {
    override fun compareTo(other: ChallengeScore): Int =
        compareValuesBy(this, other, ChallengeScore::completedLabs, ChallengeScore::totalStars)
            .takeIf { it != 0 }
            // Faster is better, and any time beats none.
            ?: compareValues(other.time ?: Duration.INFINITE, time ?: Duration.INFINITE)
}

/**
 * The time a finished attempt took, from [startedAt] to [finishedAt] (both set by the server), in
 * whole seconds as standings show it, so two results that read the same share a place. Null until
 * both are known.
 */
fun playTime(startedAt: Instant?, finishedAt: Instant?): Duration? =
    if (startedAt == null || finishedAt == null) null
    else (finishedAt - startedAt).inWholeSeconds.coerceAtLeast(0).seconds

/**
 * Places for [scores] sorted best first: equal scores share a place and the next place skips (1, 1,
 * 3), so ties are shown honestly rather than broken by invented precision.
 */
fun standingPlaces(scores: List<ChallengeScore>): List<Int> {
    val places = ArrayList<Int>(scores.size)
    scores.forEachIndexed { index, score ->
        places += if (index > 0 && scores[index - 1] == score) places[index - 1] else index + 1
    }
    return places
}
