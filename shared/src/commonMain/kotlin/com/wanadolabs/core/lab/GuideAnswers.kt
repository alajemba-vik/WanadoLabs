package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.scene.Scene

/**
 * The learner's answers on the guide card and the bench that are not changes to the build: a
 * prediction, continuing past a step, a pick and a probe tap. Each one is judged here, scored and
 * spoken; [LabRunner] then solves the bench again when something moved on.
 */
internal class GuideAnswers(
    private val progress: StepProgress,
    private val coach: LabCoach,
    private val score: LabScore,
    private val field: Field,
    private val scene: Scene,
) {
    /**
     * Answers the prediction showing with [option]. Returns whether it was right, or null when
     * there is no prediction to answer. With [defer] the step waits for [next].
     */
    fun answer(option: Int, defer: Boolean): Boolean? {
        val step = progress.current ?: return null
        if (
            step.kind != StepKind.PREDICT ||
                progress.predictionAnswered ||
                option !in step.options.indices
        )
            return null
        val right = option == step.answer
        progress.choose(option)
        if (right) coach.say(CoachMessage.Right(step.why), FeedbackKind.GOOD)
        else {
            score.wrongPrediction()
            coach.say(CoachMessage.NotQuite(step.why), FeedbackKind.BAD)
        }
        progress.predictionAnswered = defer
        if (!defer) progress.advance()
        return right
    }

    /** Moves past a say step, or an answered prediction when answers wait ([defer]). */
    fun next(defer: Boolean): Boolean {
        val kind = progress.current?.kind
        if (kind != StepKind.SAY && kind != StepKind.PREDICT) return false
        if (kind == StepKind.PREDICT && (!defer || !progress.predictionAnswered)) return false
        progress.advance()
        return true
    }

    /** Judges a tap on [target] in a pick step; true when it was the right one. */
    fun pick(target: String): Boolean {
        val step = progress.current ?: return false
        if (step.kind != StepKind.PICK) return false
        val round = step.rounds.getOrNull(progress.round) ?: return false
        if (target in round.correct) {
            coach.say(
                CoachMessage.RightPick(scene.part(target)?.let(field::label)),
                FeedbackKind.GOOD,
            )
            progress.nextRound()
            return true
        }
        score.mistake()
        val picked = scene.part(target)?.let { field.label(it) } ?: target.substringAfter(':')
        coach.say(
            if (round.wrong.isEmpty()) CoachMessage.WrongPick(picked)
            else CoachMessage.Text(round.wrong.replace(PICKED, picked)),
            FeedbackKind.BAD,
        )
        return false
    }

    /**
     * Records a tap on [socket] in a probe step into [probes]. Returns whether it is live, or null
     * if the tap did not count.
     */
    fun tapSocket(socket: String, probes: ProbeTaps): Boolean? {
        val step = progress.current ?: return null
        if (step.kind != StepKind.PROBE || !field.socketExists(scene.workspace, socket)) return null
        if (step.filter.isNotEmpty() && !socket.endsWith(":" + step.filter)) {
            coach.say(CoachMessage.StayInColumn(step.filter), FeedbackKind.INFO)
            return null
        }
        val live = field.isLive(scene, socket)
        probes.record(socket, live)
        return live
    }

    private companion object {
        /** Where a lab's words for a wrong pick name the part that was picked. */
        const val PICKED = "{picked}"
    }
}
