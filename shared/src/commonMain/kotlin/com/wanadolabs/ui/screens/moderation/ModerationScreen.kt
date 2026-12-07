package com.wanadolabs.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.community.Publication
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.LearnerName
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.ListRow
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ReasonChooser
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.moderation_approve
import wanadolabs.shared.generated.resources.moderation_empty
import wanadolabs.shared.generated.resources.moderation_empty_title
import wanadolabs.shared.generated.resources.moderation_only
import wanadolabs.shared.generated.resources.moderation_play
import wanadolabs.shared.generated.resources.moderation_queue
import wanadolabs.shared.generated.resources.moderation_reason
import wanadolabs.shared.generated.resources.moderation_reject
import wanadolabs.shared.generated.resources.moderation_restrict
import wanadolabs.shared.generated.resources.moderation_restrict_note
import wanadolabs.shared.generated.resources.moderation_restrict_title
import wanadolabs.shared.generated.resources.moderation_title
import wanadolabs.shared.generated.resources.moderation_version
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_steps

/**
 * Moderation, for moderators only: the labs waiting for review, and the one open for review with
 * its waiting version, a way to try it on the bench ([onPlay]), and the decision. On a desktop the
 * open lab sits in the rail beside the queue.
 */
@Composable
fun ModerationScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    model: ModerationViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    val selected = state.selected
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.moderation_title), onBack) },
        aside = selected?.let { lab -> { ReviewCard(lab, state, model, onPlay) } },
        asideFirstWhenStacked = true,
    ) {
        SocialProblem(state.problem, state.busy, model::refresh)
        state.notice?.let { Txt(it.resolve(), Type.caption, Ink.mintDark) }
        when (state.moderator) {
            null -> Unit
            false -> Txt(stringResource(Res.string.moderation_only), Type.body, Ink.ink2)
            true -> Queue(state, model)
        }
    }
}

@Composable
private fun Queue(state: ModerationState, model: ModerationViewModel) {
    if (state.queue.isEmpty()) {
        if (!state.busy && state.problem == null)
            EmptyState(
                art = null,
                text = stringResource(Res.string.moderation_empty),
                title = stringResource(Res.string.moderation_empty_title),
            )
        return
    }
    ListGroup(stringResource(Res.string.moderation_queue)) {
        state.queue.forEachIndexed { index, lab ->
            if (index > 0) HairlineDivider()
            val open = lab.id == state.selected?.id
            ListRow(
                Modifier.background(if (open) Ink.selectedFill else Ink.surface).clickable(
                    enabled = !state.busy,
                    role = Role.Button,
                ) {
                    model.select(lab)
                }
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Txt(lab.listing.title, Type.bodyStrong)
                    LearnerName(state.authors[lab.authorId])
                }
            }
        }
    }
    if (state.next != null)
        QuietButton(stringResource(Res.string.social_more), model::more, enabled = !state.busy)
}

/** The lab open for review: its listing, the waiting version, trying it, and the decision. */
@Composable
private fun ReviewCard(
    lab: Publication,
    state: ModerationState,
    model: ModerationViewModel,
    onPlay: (String) -> Unit,
) {
    // No reason is picked for the moderator: turning a lab down starts with choosing why.
    var reason by remember(lab.id) { mutableStateOf<ModerationReason?>(null) }
    var restricting by remember(lab.id) { mutableStateOf(false) }
    PaddedCard {
        Txt(lab.listing.title, Type.title)
        Txt(lab.listing.summary, Type.body, Ink.ink2)
        lab.listing.description?.let { Txt(it, Type.caption, Ink.ink2) }
        Txt(
            pluralStringResource(Res.plurals.social_steps, lab.stepCount, lab.stepCount),
            Type.caption,
            Ink.ink2,
        )
        val version = state.version
        if (version != null) {
            Txt(stringResource(Res.string.moderation_version, version.number), Type.captionStrong)
            QuietButton(
                stringResource(Res.string.moderation_play),
                { onPlay(lab.id) },
                Modifier.fillMaxWidth(),
                enabled = !state.busy,
            )
        }
        PushButton(
            stringResource(Res.string.moderation_approve),
            model::approve,
            Modifier.fillMaxWidth(),
            enabled = !state.busy && version != null,
        )
        HairlineDivider(start = 0.dp)
        Txt(stringResource(Res.string.moderation_reason), Type.bodyStrong)
        ReasonChooser<ModerationReason?>(
            ModerationReason.entries,
            reason,
            { requireNotNull(it).label() },
        ) {
            reason = it
        }
        val chosen = reason
        // Approving is the main action; rejecting and the rarer restricting are quiet, and both
        // wait for a reason. Restricting still asks before it takes the lab down.
        QuietButton(
            stringResource(Res.string.moderation_reject),
            { chosen?.let(model::reject) },
            Modifier.fillMaxWidth(),
            enabled = !state.busy && chosen != null,
        )
        QuietButton(
            stringResource(Res.string.moderation_restrict),
            { restricting = true },
            Modifier.fillMaxWidth(),
            enabled = !state.busy && chosen != null,
        )
    }
    if (restricting)
        WorkshopDialog(
            stringResource(Res.string.moderation_restrict_title),
            { restricting = false },
        ) {
            Txt(stringResource(Res.string.moderation_restrict_note), Type.body, Ink.ink2)
            DialogActions(
                stringResource(Res.string.moderation_restrict),
                {
                    restricting = false
                    reason?.let(model::restrict)
                },
                stringResource(Res.string.social_cancel),
                { restricting = false },
                destructive = true,
            )
        }
}
