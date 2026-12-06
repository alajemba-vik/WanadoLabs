package com.wanadolabs.ui.screens.challenges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wanadolabs.data.challenge.ChallengePolicy
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_challenge_rules
import wanadolabs.shared.generated.resources.social_choose_workshop
import wanadolabs.shared.generated.resources.social_create
import wanadolabs.shared.generated.resources.social_difficulty
import wanadolabs.shared.generated.resources.social_electronics
import wanadolabs.shared.generated.resources.social_friendly
import wanadolabs.shared.generated.resources.social_hardware
import wanadolabs.shared.generated.resources.social_length
import wanadolabs.shared.generated.resources.social_mixed
import wanadolabs.shared.generated.resources.social_players

/** What a new challenge or league round is made of, within the challenge policy's bounds. */
data class ChallengeChoice(
    val scope: ChallengeScope = ChallengeScope.MIXED,
    val difficulty: Int = 1,
    val length: Int = ChallengeSequence.LENGTHS.first(),
    val players: Int = ChallengePolicy.MIN_PARTICIPANTS,
)

/**
 * The workshop, difficulty and number of labs of a new challenge or league round; [players] adds
 * the challenge's own choice of how many may join.
 */
@Composable
fun ChallengeChoices(
    choice: ChallengeChoice,
    change: (ChallengeChoice) -> Unit,
    players: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Txt(stringResource(Res.string.social_choose_workshop), Type.bodyStrong)
        SegmentedSwitch(
            listOf(ChallengeScope.ELECTRONICS, ChallengeScope.HARDWARE, ChallengeScope.MIXED),
            choice.scope,
            { stringResource(it.label()) },
            { change(choice.copy(scope = it)) },
            Modifier.fillMaxWidth(),
        )
        Txt(stringResource(Res.string.social_difficulty), Type.bodyStrong)
        SegmentedSwitch(
            (1..ChallengeSequence.MAX_DIFFICULTY).toList(),
            choice.difficulty,
            { it.toString() },
            { change(choice.copy(difficulty = it)) },
            Modifier.fillMaxWidth(),
        )
        Txt(stringResource(Res.string.social_length), Type.bodyStrong)
        SegmentedSwitch(
            ChallengeSequence.LENGTHS,
            choice.length,
            { it.toString() },
            { change(choice.copy(length = it)) },
            Modifier.fillMaxWidth(),
        )
        players?.invoke()
    }
}

/** What [ChallengeForm] makes. */
enum class ChallengeFormKind {
    /** A challenge, which asks how many may join. */
    CHALLENGE,

    /** A league round, played by the league's members: no number of players to choose. */
    LEAGUE_ROUND,
}

/** The dialog that makes a challenge (or opens a league round) from the learner's choices. */
@Composable
fun ChallengeForm(
    title: String,
    busy: Boolean,
    onClose: () -> Unit,
    kind: ChallengeFormKind = ChallengeFormKind.CHALLENGE,
    onCreate: (ChallengeChoice) -> Unit,
) {
    var choice by remember { mutableStateOf(ChallengeChoice()) }
    WorkshopDialog(title, onClose) {
        ChallengeChoices(choice, { choice = it }) {
            if (kind == ChallengeFormKind.CHALLENGE) {
                Txt(stringResource(Res.string.social_players), Type.bodyStrong)
                SegmentedSwitch(
                    PLAYER_COUNTS,
                    choice.players,
                    { it.toString() },
                    { choice = choice.copy(players = it) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
        Txt(stringResource(Res.string.social_challenge_rules), Type.caption, Ink.ink2)
        PushButton(
            stringResource(Res.string.social_create),
            { onCreate(choice) },
            Modifier.fillMaxWidth(),
            enabled = !busy,
        )
    }
}

/** The sizes a new challenge can have, the creator included. */
private val PLAYER_COUNTS =
    listOf(ChallengePolicy.MIN_PARTICIPANTS, 4, ChallengePolicy.MAX_PARTICIPANTS)

private fun ChallengeScope.label() =
    when (this) {
        ChallengeScope.ELECTRONICS -> Res.string.social_electronics
        ChallengeScope.HARDWARE -> Res.string.social_hardware
        ChallengeScope.MIXED -> Res.string.social_mixed
        ChallengeScope.CUSTOM -> Res.string.social_friendly
    }
