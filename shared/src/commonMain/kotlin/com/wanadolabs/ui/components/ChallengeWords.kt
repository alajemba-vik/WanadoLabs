package com.wanadolabs.ui.components

import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeTheme
import com.wanadolabs.data.progression.RewardPolicy
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.challenge_circuit_sprint_description
import wanadolabs.shared.generated.resources.challenge_circuit_sprint_mission
import wanadolabs.shared.generated.resources.challenge_circuit_sprint_summary
import wanadolabs.shared.generated.resources.challenge_circuit_sprint_title
import wanadolabs.shared.generated.resources.challenge_custom_description
import wanadolabs.shared.generated.resources.challenge_custom_mission
import wanadolabs.shared.generated.resources.challenge_custom_summary
import wanadolabs.shared.generated.resources.challenge_custom_title
import wanadolabs.shared.generated.resources.challenge_friendly_note
import wanadolabs.shared.generated.resources.challenge_operation_overheat_description
import wanadolabs.shared.generated.resources.challenge_operation_overheat_mission
import wanadolabs.shared.generated.resources.challenge_operation_overheat_summary
import wanadolabs.shared.generated.resources.challenge_operation_overheat_title
import wanadolabs.shared.generated.resources.challenge_ranked_note
import wanadolabs.shared.generated.resources.challenge_science_gauntlet_description
import wanadolabs.shared.generated.resources.challenge_science_gauntlet_mission
import wanadolabs.shared.generated.resources.challenge_science_gauntlet_summary
import wanadolabs.shared.generated.resources.challenge_science_gauntlet_title
import wanadolabs.shared.generated.resources.lab_outdated_challenge
import wanadolabs.shared.generated.resources.problem_challenge_already_finished
import wanadolabs.shared.generated.resources.problem_challenge_already_invited
import wanadolabs.shared.generated.resources.problem_challenge_already_joined
import wanadolabs.shared.generated.resources.problem_challenge_cancelled
import wanadolabs.shared.generated.resources.problem_challenge_expired
import wanadolabs.shared.generated.resources.problem_challenge_full
import wanadolabs.shared.generated.resources.problem_challenge_has_results
import wanadolabs.shared.generated.resources.problem_challenge_limit
import wanadolabs.shared.generated.resources.problem_challenge_link_limit
import wanadolabs.shared.generated.resources.problem_challenge_not_creator
import wanadolabs.shared.generated.resources.problem_challenge_not_enough_labs
import wanadolabs.shared.generated.resources.problem_challenge_not_participant
import wanadolabs.shared.generated.resources.problem_challenge_out_of_order
import wanadolabs.shared.generated.resources.problem_challenge_recipient_not_allowed
import wanadolabs.shared.generated.resources.problem_challenge_recipient_unavailable
import wanadolabs.shared.generated.resources.problem_challenge_sign_in
import wanadolabs.shared.generated.resources.problem_challenge_withdrawn
import wanadolabs.shared.generated.resources.problem_challenge_wrong_lab_version

/**
 * How a challenge is presented: its theme's template ([ChallengeTheme]), filled with the
 * challenge's own numbers. Nothing here is stored; documents hold only the theme's id.
 */
class ChallengeWords(
    val title: UiText,
    /** One line that sets the goal. */
    val mission: UiText,
    /** For a card: the labs and their difficulty. */
    val summary: UiText,
    /** For the challenge and invitation screens. */
    val description: UiText,
    /** Whether it is ranked and what finishing earns. */
    val kindNote: UiText,
)

/**
 * The words for a challenge of [theme] and [kind] with [labCount] labs at [difficulty] (0 when a
 * community lab's author gave none), as a challenge or an invitation preview carries them.
 */
fun challengeWords(
    theme: ChallengeTheme,
    kind: ChallengeKind,
    labCount: Int,
    difficulty: Int,
): ChallengeWords {
    val template = templateOf(theme)
    val kindNote =
        when (kind) {
            ChallengeKind.RANKED ->
                UiText.Resource(
                    Res.string.challenge_ranked_note,
                    labCount * RewardPolicy.CHALLENGE_XP_PER_LAB,
                )
            ChallengeKind.FRIENDLY -> UiText.Resource(Res.string.challenge_friendly_note)
        }
    return ChallengeWords(
        title = UiText.Resource(template.title),
        mission = UiText.Resource(template.mission),
        summary = UiText.Resource(template.summary, labCount, difficulty),
        description = UiText.Resource(template.description, labCount, difficulty),
        kindNote = kindNote,
    )
}

/** One theme's strings; the custom theme's take no numbers. */
private class Template(
    val title: StringResource,
    val mission: StringResource,
    val summary: StringResource,
    val description: StringResource,
)

private fun templateOf(theme: ChallengeTheme): Template =
    when (theme) {
        ChallengeTheme.CIRCUIT_SPRINT ->
            Template(
                Res.string.challenge_circuit_sprint_title,
                Res.string.challenge_circuit_sprint_mission,
                Res.string.challenge_circuit_sprint_summary,
                Res.string.challenge_circuit_sprint_description,
            )
        ChallengeTheme.OPERATION_OVERHEAT ->
            Template(
                Res.string.challenge_operation_overheat_title,
                Res.string.challenge_operation_overheat_mission,
                Res.string.challenge_operation_overheat_summary,
                Res.string.challenge_operation_overheat_description,
            )
        ChallengeTheme.SCIENCE_GAUNTLET ->
            Template(
                Res.string.challenge_science_gauntlet_title,
                Res.string.challenge_science_gauntlet_mission,
                Res.string.challenge_science_gauntlet_summary,
                Res.string.challenge_science_gauntlet_description,
            )
        ChallengeTheme.CUSTOM ->
            Template(
                Res.string.challenge_custom_title,
                Res.string.challenge_custom_mission,
                Res.string.challenge_custom_summary,
                Res.string.challenge_custom_description,
            )
    }

/** The words for a [ChallengeException], for [dataProblemWords]. */
internal fun ChallengeException.words(): UiText =
    UiText.Resource(
        when (problem) {
            ChallengeProblem.SIGN_IN_FIRST -> Res.string.problem_challenge_sign_in
            ChallengeProblem.NOT_ENOUGH_LABS -> Res.string.problem_challenge_not_enough_labs
            ChallengeProblem.CHALLENGE_LIMIT -> Res.string.problem_challenge_limit
            ChallengeProblem.LINK_LIMIT -> Res.string.problem_challenge_link_limit
            ChallengeProblem.NOT_CREATOR -> Res.string.problem_challenge_not_creator
            ChallengeProblem.NOT_PARTICIPANT -> Res.string.problem_challenge_not_participant
            ChallengeProblem.FULL -> Res.string.problem_challenge_full
            ChallengeProblem.EXPIRED -> Res.string.problem_challenge_expired
            ChallengeProblem.CANCELLED -> Res.string.problem_challenge_cancelled
            ChallengeProblem.HAS_RESULTS -> Res.string.problem_challenge_has_results
            ChallengeProblem.ALREADY_INVITED -> Res.string.problem_challenge_already_invited
            ChallengeProblem.ALREADY_JOINED -> Res.string.problem_challenge_already_joined
            ChallengeProblem.RECIPIENT_NOT_ALLOWED ->
                Res.string.problem_challenge_recipient_not_allowed
            ChallengeProblem.RECIPIENT_UNAVAILABLE ->
                Res.string.problem_challenge_recipient_unavailable
            ChallengeProblem.OUT_OF_ORDER -> Res.string.problem_challenge_out_of_order
            ChallengeProblem.WRONG_LAB_VERSION -> Res.string.problem_challenge_wrong_lab_version
            ChallengeProblem.OLDER_LAB_VERSION -> Res.string.lab_outdated_challenge
            ChallengeProblem.ALREADY_FINISHED -> Res.string.problem_challenge_already_finished
            ChallengeProblem.WITHDRAWN -> Res.string.problem_challenge_withdrawn
        }
    )
