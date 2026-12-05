package com.wanadolabs.core.lab

/**
 * What a run has cost the learner so far: mistakes, broken parts, hints and wrong predictions, and
 * the stars they leave. [LabRunner] records into it and reports from it.
 */
internal class LabScore {
    /** Every slip: a wrong answer or pick, a status that is a mistake, a part broken. */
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
     * One star for finishing, one for breaking nothing, one for needing no hint or second guess:
     * [LabRunner.MAX_STARS] in all. None before the lab is [completed].
     */
    fun stars(completed: Boolean): Int =
        if (!completed) 0
        else
            1 + (if (destroyed == 0) 1 else 0) + (if (hintsUsed == 0 && predictWrong == 0) 1 else 0)
}
