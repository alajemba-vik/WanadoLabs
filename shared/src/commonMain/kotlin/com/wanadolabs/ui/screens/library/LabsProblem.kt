package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_load_problem_title
import wanadolabs.shared.generated.resources.problem_community_sign_in
import wanadolabs.shared.generated.resources.social_retry

/**
 * A Library shelf that could not load at all: Puff-Puff, "Could not load labs", what went wrong and
 * Try again, centred in the space the labs would fill. Loading, and a problem that asks the learner
 * to sign in, stay with [SocialProblem].
 */
@Composable
internal fun LabsProblem(problem: UiText?, loading: Boolean, retry: () -> Unit) {
    val signIn = problem is UiText.Resource && problem.id == Res.string.problem_community_sign_in
    if (loading || problem == null || signIn) {
        SocialProblem(problem, loading, retry)
        return
    }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Mascot(MascotPose.Burned, if (LocalSideways.current) PUFF_SIDEWAYS else PUFF)
        Txt(
            stringResource(Res.string.library_load_problem_title),
            Type.title,
            Ink.ink,
            Modifier.fillMaxWidth(),
            TextAlign.Center,
        )
        Txt(problem.resolve(), Type.body, Ink.ink2, Modifier.fillMaxWidth(), TextAlign.Center)
        QuietButton(stringResource(Res.string.social_retry), retry, fillOnCompact = false)
    }
}

private val PUFF = 72.dp
private val PUFF_SIDEWAYS = 56.dp
