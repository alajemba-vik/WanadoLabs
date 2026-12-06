package com.wanadolabs.ui.screens.account.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.screens.account.IdentityUiState
import com.wanadolabs.ui.screens.account.IdentityViewModel
import com.wanadolabs.ui.theme.*
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

/** Personal identity is distinct from the universal learning journey. */
@Composable
fun ScientificIdentity(
    account: Account,
    state: IdentityUiState,
    model: IdentityViewModel,
    onRanks: () -> Unit,
) {
    var editing by remember(account.uid) { mutableStateOf(false) }
    val profile = state.profile
    val avatar = profile?.avatar ?: Avatar.PUFF_ORANGE
    val palette = AvatarPalette.forAvatar(avatar)
    val tint by animateColorAsState(palette.surface, Motion.tween(240.milliseconds))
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
                if (profile != null) Txt("@${profile.username}", Type.body, Ink.ink2)
                else Txt(stringResource(Res.string.social_identity_note), Type.caption, Ink.ink2)
            }
            CircleButton(
                stringResource(Res.string.social_edit_identity),
                Glyph.Pencil,
                { editing = true },
                fill = Ink.surface.copy(alpha = .7f),
            )
        }
        if (profile != null) {
            val rank = state.progression?.rank ?: profile.rank
            val level = state.progression?.level ?: profile.level
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(Ink.surface.copy(alpha = .65f))
                    .clickable(role = Role.Button, onClick = onRanks)
                    .padding(Space.md),
                horizontalArrangement = Arrangement.spacedBy(Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RankArt(rank, Modifier.size(RANK_ART))
                Column(Modifier.weight(1f)) {
                    Txt(stringResource(rank.label()), Type.bodyStrong)
                    Txt(
                        stringResource(Res.string.social_level, level),
                        Type.caption,
                        palette.accent,
                    )
                }
                GlyphIcon(Glyph.ChevronRight, color = palette.accent)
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
            Txt(stringResource(rank.label()), Type.displayLg)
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
private val PROMOTION_ART = 120.dp

/** The identity editor supports the exact avatar catalogue accepted by the security rules. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
    }
}

/** The unlocked badge settles once; reduced motion shows exactly the same finished artwork. */
@Composable
private fun RankPromotionArt(rank: Rank) {
    val scale =
        androidx.compose.runtime.remember(rank) {
            androidx.compose.animation.core.Animatable(1f)
        }
    androidx.compose.runtime.LaunchedEffect(rank, Motion.reduced) {
        if (Motion.reduced) scale.snapTo(1f)
        else {
            scale.snapTo(.76f)
            scale.animateTo(1.12f, Motion.tween(240.milliseconds))
            scale.animateTo(1f, Motion.tween(220.milliseconds))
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
