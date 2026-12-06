package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import com.wanadolabs.data.community.LabArtwork
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.screens.account.components.PuffAvatar
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

/** Approved artwork from the publication metadata, not arbitrary uploaded community pictures. */
fun LabArtwork.illustration(): Illustration =
    when (this) {
        LabArtwork.CIRCUIT -> Illustration.Circuit
        LabArtwork.METER -> Illustration.Meter
        LabArtwork.COMPUTER -> Illustration.Computer
    }

/** The rank labels follow the progression policy, with artwork keyed by the stable rank id. */
fun Rank.label(): StringResource =
    when (this) {
        Rank.APPRENTICE -> Res.string.social_rank_apprentice
        Rank.CURIOUS_EXPLORER -> Res.string.social_rank_cur_explorer
        Rank.EXPERIMENTER -> Res.string.social_rank_experimenter
        Rank.INVENTOR -> Res.string.social_rank_inventor
        Rank.MASTER_SCIENTIST -> Res.string.social_rank_master_scientist
        Rank.GRAND_MASTER -> Res.string.social_rank_grand_master
        Rank.SCIENCE_LEGEND -> Res.string.social_rank_science_legend
    }

/** A specific rank's sculptural badge. The rank name accompanies it as text. */
@Composable
fun RankArt(rank: Rank, modifier: Modifier = Modifier) {
    val bitmap = rememberIllustration(rank.insignia + ".png")
    if (bitmap == null) Box(modifier) else androidx.compose.foundation.Image(bitmap, null, modifier)
}

/** A public name and approved mascot, never account email or an internal identifier. */
@Composable
fun LearnerName(learner: LearnerSummary?, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        PuffAvatar(learner?.displayName, Dim.iconTile, avatar = learner?.avatar)
        Txt(learner?.displayName ?: stringResource(Res.string.social_former), Type.bodyStrong)
    }
}

/** Loading, failure and retry use the same presentation across social destinations. */
@Composable
fun SocialProblem(problem: UiText?, loading: Boolean, retry: () -> Unit) {
    when {
        loading -> Txt(stringResource(Res.string.social_loading), Type.body, Ink.ink2)
        problem != null -> {
            Txt(problem.resolve(), Type.body, Ink.bad)
            QuietButton(stringResource(Res.string.social_retry), retry)
        }
    }
}

/** A confirmed, readable link that can be copied without requiring a platform share service. */
@Composable
fun ShareLinkDialog(link: String, onClose: () -> Unit) {
    var copied by remember(link) { mutableStateOf(false) }
    var failure by remember(link) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    WorkshopDialog(stringResource(Res.string.social_share), onClose) {
        androidx.compose.foundation.text.selection.SelectionContainer {
            Txt(link, Type.body, Ink.brand)
        }
        PushButton(
            stringResource(if (copied) Res.string.social_copied else Res.string.social_copy_link),
            {
                try {
                    clipboard.setText(AnnotatedString(link))
                    copied = true
                    failure = false
                } catch (_: Exception) {
                    failure = true
                }
            },
            Modifier.fillMaxWidth(),
        )
        if (failure) Txt(stringResource(Res.string.social_copy_failed), Type.caption, Ink.bad)
    }
}

/** A heart's state changes visually and semantically, and only a local confirmed like plays. */
@Composable
fun LabLikeButton(
    liked: Boolean,
    count: Int,
    moment: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(moment) }
    LaunchedEffect(moment, liked, Motion.reduced) {
        if (!liked || Motion.reduced) {
            seen = moment
            scale.snapTo(1f)
            burst.snapTo(1f)
            return@LaunchedEffect
        }
        if (moment == seen) return@LaunchedEffect
        seen = moment
        launch {
            scale.snapTo(.86f)
            scale.animateTo(1.28f, Motion.tween(150.milliseconds))
            scale.animateTo(1f, Motion.tween(270.milliseconds))
        }
        burst.snapTo(0f)
        burst.animateTo(1f, Motion.tween(420.milliseconds))
    }
    val title = stringResource(if (liked) Res.string.social_unlike else Res.string.social_like)
    Row(
        Modifier.heightIn(min = Dim.iconButton)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = title
                selected = liked
            }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Box(Modifier.size(Dim.iconTile), contentAlignment = Alignment.Center) {
            if (!Motion.reduced && burst.value < 1f)
                Canvas(Modifier.matchParentSize()) {
                    repeat(6) { index ->
                        val angle = index * PI.toFloat() / 3
                        val radius = size.minDimension * (.25f + burst.value * .37f)
                        drawCircle(
                            if (index % 2 == 0) Ink.pop else Ink.glow,
                            radius = size.minDimension * .065f * (1f - burst.value),
                            center = center + Offset(cos(angle) * radius, sin(angle) * radius),
                            alpha = 1f - burst.value,
                        )
                    }
                }
            GlyphIcon(
                if (liked) Glyph.HeartFilled else Glyph.Heart,
                Dim.icon,
                if (liked) Ink.bad else Ink.muted,
                Modifier.graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
            )
        }
        Txt(count.toString(), Type.captionStrong, if (liked) Ink.bad else Ink.ink2)
    }
}
