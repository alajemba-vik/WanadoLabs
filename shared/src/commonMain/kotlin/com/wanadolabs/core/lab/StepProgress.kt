package com.wanadolabs.core.lab

/**
 * Where a run is in its lab's steps: the step and pick round showing, whether a prediction has been
 * answered (and with which option), and the state timed conditions keep while a step or the goal is
 * being worked on. [LabRunner] moves it on; it has no bench and no coach.
 */
internal class StepProgress(private val lab: LabSpec) {
    var index = 0
        private set

    var round = 0
        private set

    /** A prediction stays visible with its feedback until the learner deliberately continues. */
    var predictionAnswered = false

    /** The option chosen for each answered prediction, by step index, for review later. */
    private val choices = LinkedHashMap<Int, Int>()

    /** What the current step's timed conditions remember; cleared when the step changes. */
    val stepState = LinkedHashMap<Int, Double>()

    /** What the goal's timed conditions remember. */
    val goalState = LinkedHashMap<Int, Double>()

    /** The hint of the current step showing, by its index; -1 before the first. */
    var hintShown = -1
        private set

    val current: StepSpec?
        get() = lab.steps.getOrNull(index)

    /** True once every step is done; the goal may still be unmet. */
    val done: Boolean
        get() = index >= lab.steps.size

    fun reset() {
        index = 0
        round = 0
        predictionAnswered = false
        choices.clear()
        stepState.clear()
        goalState.clear()
        hintShown = -1
    }

    fun advance() {
        index++
        round = 0
        predictionAnswered = false
        stepState.clear()
        hintShown = -1
    }

    /** Moves past the current pick round; returns true when that finished the step too. */
    fun nextRound(): Boolean {
        round++
        val finished = round >= (current?.rounds?.size ?: 0)
        if (finished) advance()
        return finished
    }

    fun choose(option: Int) {
        choices[index] = option
    }

    /** The option chosen for the prediction at [step], or null if it has not been answered. */
    fun choice(step: Int): Int? = choices[step]

    /**
     * What the learner is asked to do now: the step's words (or its pick round's), and once every
     * step is done, the lab's words for its goal. Without those it names the goal, never going
     * quiet, and asks the learner to check their work once they have [stalled].
     */
    fun guidance(stalled: Boolean): CoachMessage {
        val step =
            current
                ?: return when {
                    lab.goalSay.isNotBlank() -> CoachMessage.Text(lab.goalSay)
                    stalled -> CoachMessage.GoalNotMet(lab.goalLabel)
                    else -> CoachMessage.Goal(lab.goalLabel)
                }
        return CoachMessage.Text(
            if (step.kind == StepKind.PICK) step.rounds.getOrNull(round)?.say ?: step.say
            else step.say
        )
    }

    /** The current step's own hints, or the lab's when it has none. */
    fun hints(): List<String> = current?.hints?.takeIf { it.isNotEmpty() } ?: lab.hints

    /**
     * The next hint worth showing after the one showing: one whose advice is not followed yet, as
     * [followed] judges the lab's [LabSpec.hintsDone]. Null when there is none.
     */
    fun nextHint(followed: (Condition) -> Boolean): Int? {
        val own = current?.hints?.isNotEmpty() == true
        return (hintShown + 1 until hints().size).firstOrNull { index ->
            own || lab.hintsDone.getOrNull(index)?.let(followed) != true
        }
    }

    /** Moves on to the next hint worth showing, or stays on the last; returns its index. */
    fun takeHint(followed: (Condition) -> Boolean): Int {
        hintShown = nextHint(followed) ?: hintShown.takeIf { it >= 0 } ?: hints().lastIndex
        return hintShown
    }
}
