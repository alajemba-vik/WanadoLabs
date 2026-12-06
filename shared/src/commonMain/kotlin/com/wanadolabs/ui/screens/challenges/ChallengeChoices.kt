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
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

/** A generation request, bounded by the actual backend policy. */
data class ChallengeChoice(
    val scope: ChallengeScope = ChallengeScope.MIXED,
    val difficulty: Int = 1,
    val length: Int = ChallengeSequence.LENGTHS.first(),
    val players: Int = ChallengePolicy.MIN_PARTICIPANTS,
)

/** The same scope, difficulty and length controls configure a direct challenge or league round. */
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

@Composable
fun ChallengeForm(
    title: String,
    busy: Boolean,
    onClose: () -> Unit,
    onCreate: (ChallengeChoice) -> Unit,
) {
    var choice by remember { mutableStateOf(ChallengeChoice()) }
    WorkshopDialog(title, onClose) {
        ChallengeChoices(choice, { choice = it }) {
            Txt(stringResource(Res.string.social_players), Type.bodyStrong)
            SegmentedSwitch(
                listOf(2, 4, ChallengePolicy.MAX_PARTICIPANTS),
                choice.players,
                { it.toString() },
                { choice = choice.copy(players = it) },
                Modifier.fillMaxWidth(),
            )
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

private fun ChallengeScope.label() =
    when (this) {
        ChallengeScope.ELECTRONICS -> Res.string.social_electronics
        ChallengeScope.HARDWARE -> Res.string.social_hardware
        ChallengeScope.MIXED -> Res.string.social_mixed
        ChallengeScope.CUSTOM -> Res.string.social_friendly
    }
