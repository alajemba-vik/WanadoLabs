package com.wanadolabs.core.lab

/**
 * What a run has cost the learner so far: mistakes, broken parts, hints and wrong predictions, and
 * the stars they leave. [LabRunner] records into it and reports from it.
 */
internal class LabScore {
    /**
     * Every mistake the runner sees: a wrong prediction, a wrong pick, a bench status the field
     * calls a mistake (a short, a burning or reversed LED) and a part broken. Each costs like a
     * hint ([stars]).
     */
    var mistakes = 0
        private set

    /** Parts broken (an LED burned, a fuse blown). */
    var destroyed = 0
        private set

    var hintsUsed = 0
        private set

    var predictWrong = 0
        private set

    /** Hints taken on each step, by step index, so the next one asked for is the next written. */
    private val hintsByStep = LinkedHashMap<Int, Int>()

    fun reset() {
        mistakes = 0
        destroyed = 0
        hintsUsed = 0
        predictWrong = 0
        hintsByStep.clear()
    }

    fun mistake(count: Int = 1) {
        mistakes += count
    }

    /** A part broke; that is also a mistake. */
    fun broke() {
        destroyed++
        mistakes++
    }

    /** A wrong prediction; that is also a mistake. */
    fun wrongPrediction() {
        predictWrong++
        mistakes++
    }

    /** Records a hint taken on [step]. Returns how many had been taken there before it. */
    fun takeHint(step: Int): Int {
        val before = hintsAt(step)
        hintsUsed++
        hintsByStep[step] = before + 1
        return before
    }

    fun hintsAt(step: Int): Int = hintsByStep[step] ?: 0

    /**
     * The stars a finished run earns: [LabRunner.MAX_STARS] with no hint and no mistake, 2 with one
     * or two of them together, 1 with more. None before the lab is [completed].
     */
    fun stars(completed: Boolean): Int = if (!completed) 0 else starsFor(hintsUsed, mistakes)

    companion object {
        /** Hints and mistakes together that still leave 2 stars. */
        const val TWO_STAR_SLIPS = 2

        /** The stars for a finished run with [hints] taken and [mistakes] made. */
        fun starsFor(hints: Int, mistakes: Int): Int {
            val slips = hints + mistakes
            return when {
                slips == 0 -> LabRunner.MAX_STARS
                slips <= TWO_STAR_SLIPS -> 2
                else -> 1
            }
        }
    }
}
