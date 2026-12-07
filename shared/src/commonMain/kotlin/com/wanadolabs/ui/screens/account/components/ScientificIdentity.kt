package com.wanadolabs.ui.screens.account.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.RankArt
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.account.IdentityUiState
import com.wanadolabs.ui.screens.account.IdentityViewModel
import com.wanadolabs.ui.theme.AvatarPalette
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_default_name
import wanadolabs.shared.generated.resources.action_skip
import wanadolabs.shared.generated.resources.social_at_username
import wanadolabs.shared.generated.resources.social_avatar
import wanadolabs.shared.generated.resources.social_display_name
import wanadolabs.shared.generated.resources.social_done
import wanadolabs.shared.generated.resources.social_edit_identity
import wanadolabs.shared.generated.resources.social_identity
import wanadolabs.shared.generated.resources.social_identity_note
import wanadolabs.shared.generated.resources.social_level
import wanadolabs.shared.generated.resources.social_rank_up
import wanadolabs.shared.generated.resources.social_username
import wanadolabs.shared.generated.resources.social_username_hint

/**
 * Profile's identity card: the learner's Puff-Puff avatar, display name and @username, and their
 * rank and level (which open the list of ranks). A new rank is announced once, in a dialog. Right
 * after sign-up ([setupDue]) the profile setup opens by itself, once ([onSetupShown]); it can be
 * skipped.
 */
@Composable
fun ScientificIdentity(
    account: Account,
    state: IdentityUiState,
    model: IdentityViewModel,
    onRanks: () -> Unit,
    setupDue: Boolean = false,
    onSetupShown: () -> Unit = {},
) {
    var editing by remember(account.uid) { mutableStateOf(false) }
    LaunchedEffect(setupDue) {
        if (!setupDue) return@LaunchedEffect
        editing = true
        onSetupShown()
    }
    val profile = state.profile
    val avatar = profile?.avatar ?: Avatar.PUFF_ORANGE
    val palette = AvatarPalette.forAvatar(avatar)
    val tint by animateColorAsState(palette.surface, Motion.tween(TINT_CHANGE))
    PaddedCard(tint = tint) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.inline),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuffAvatar(profile?.displayName ?: account.name, IDENTITY_AVATAR, avatar = avatar)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(
                    profile?.displayName
                        ?: account.name.ifBlank {
                            stringResource(Res.string.account_default_name)
                        },
                    Type.displayLg,
                )
                if (profile != null)
                    Txt(
                        stringResource(Res.string.social_at_username, profile.username),
                        Type.body,
                        Ink.ink2,
                    )
                else Txt(stringResource(Res.string.social_identity_note), Type.caption, Ink.ink2)
            }
            // A quiet pencil in the card's own colour: editing is there when wanted, not an
            // invitation the card keeps making.
            CircleButton(
                stringResource(Res.string.social_edit_identity),
                Glyph.Pencil,
                { editing = true },
                fill = tint,
                color = Ink.ink2,
            )
        }
        if (profile != null) {
            val rank = state.progression?.rank ?: profile.rank
            val level = state.progression?.level ?: profile.level
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(Ink.surface.copy(alpha = RANK_SURFACE_ALPHA))
                    .clickable(role = Role.Button, onClick = onRanks)
                    .padding(horizontal = Space.md, vertical = Space.sm),
                horizontalArrangement = Arrangement.spacedBy(Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RankArt(rank, Modifier.size(RANK_ART))
                Column(Modifier.weight(1f)) {
                    Txt(stringResource(rank.label()), Type.bodyStrong)
                    Txt(
                        stringResource(Res.string.social_level, level),
                        Type.caption,
                        Ink.ink2,
                    )
                }
                // A quiet chevron: the row opens the ranks, without calling for attention.
                GlyphIcon(Glyph.ChevronRight, color = Ink.muted)
            }
        } else
            QuietButton(
                stringResource(Res.string.social_identity),
                { editing = true },
                Modifier.fillMaxWidth(),
                enabled = !state.busy,
            )
        if (!editing) state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
    }
    if (editing) IdentityEditor(account, state, model) { editing = false }
    state.progression?.newRank?.let { rank ->
        WorkshopDialog(stringResource(Res.string.social_rank_up), { model.acknowledge(rank) }) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                RankPromotionArt(rank)
            }
            // The new rank sits centred under its badge.
            Txt(
                stringResource(rank.label()),
                Type.displayLg,
                modifier = Modifier.fillMaxWidth(),
                align = TextAlign.Center,
            )
            PushButton(
                stringResource(Res.string.social_done),
                { model.acknowledge(rank) },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

private val IDENTITY_AVATAR = 74.dp
private val RANK_ART = 52.dp
private const val RANK_SURFACE_ALPHA = .78f
private val PROMOTION_ART = 120.dp
private val TINT_CHANGE = 240.milliseconds
private const val PROMOTION_FROM = .76f
private const val PROMOTION_OVERSHOOT = 1.12f
private val PROMOTION_GROW = 240.milliseconds
private val PROMOTION_SETTLE = 220.milliseconds

/** Editing the display name, username and avatar (the avatars the rules accept). */
@Composable
private fun IdentityEditor(
    account: Account,
    state: IdentityUiState,
    model: IdentityViewModel,
    onClose: () -> Unit,
) {
    val profile = state.profile
    var name by remember { mutableStateOf(profile?.displayName ?: account.name) }
    var username by remember { mutableStateOf(profile?.username.orEmpty()) }
    var avatar by remember { mutableStateOf(profile?.avatar ?: Avatar.PUFF_ORANGE) }
    WorkshopDialog(
        stringResource(Res.string.social_edit_identity),
        {
            if (!state.busy) onClose()
        },
    ) {
        TextInput(
            stringResource(Res.string.social_display_name),
            name,
            { name = it },
            Modifier.fillMaxWidth(),
            enabled = !state.busy,
        )
        TextInput(
            stringResource(Res.string.social_username),
            username,
            { username = it },
            Modifier.fillMaxWidth(),
            placeholder = stringResource(Res.string.social_username_hint),
            enabled = !state.busy,
        )
        Txt(stringResource(Res.string.social_avatar), Type.bodyStrong)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Avatar.entries.forEach { option ->
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (avatar == option) Ink.brandLight else Ink.paper)
                        .selectable(
                            avatar == option,
                            enabled = !state.busy,
                            role = Role.RadioButton,
                        ) {
                            avatar = option
                        }
                        .padding(Space.xs),
                ) {
                    PuffAvatar(null, Dim.iconButton, avatar = option)
                }
            }
        }
        state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
        PushButton(
            stringResource(Res.string.social_done),
            { model.save(name.trim(), username.trim(), avatar, onClose) },
            Modifier.fillMaxWidth(),
            enabled = !state.busy && name.isNotBlank() && username.isNotBlank(),
        )
        // Setting up for the first time can wait: the profile keeps offering it.
        if (profile == null)
            QuietButton(
                stringResource(Res.string.action_skip),
                onClose,
                Modifier.fillMaxWidth(),
                enabled = !state.busy,
            )
    }
}

/** The unlocked badge settles once; reduced motion shows exactly the same finished artwork. */
@Composable
private fun RankPromotionArt(rank: Rank) {
    val scale = remember(rank) { Animatable(1f) }
    LaunchedEffect(rank, Motion.reduced) {
        if (Motion.reduced) scale.snapTo(1f)
        else {
            scale.snapTo(PROMOTION_FROM)
            scale.animateTo(PROMOTION_OVERSHOOT, Motion.tween(PROMOTION_GROW))
            scale.animateTo(1f, Motion.tween(PROMOTION_SETTLE))
        }
    }
    RankArt(
        rank,
        Modifier.size(PROMOTION_ART).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
    )
}
