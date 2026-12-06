package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** The link's destination survives a trip to sign in and back. */
@Composable
fun InvitationScreen(
    link: ShareLink,
    onBack: () -> Unit,
    onAccount: () -> Unit,
    navigate: (ActivityResource) -> Unit,
    model: InvitationViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(link) { model.preview(link) }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_invitation), onBack)
        }
    ) {
        SocialProblem(state.problem, state.loading) { model.preview(link) }
        val preview = state.preview ?: return@WorkshopPage
        PaddedCard(tint = Ink.brandLight) {
            when (preview) {
                is InvitationPreview.Challenge -> {
                    val invite = preview.invite.preview
                    val words =
                        challengeWords(
                            invite.theme,
                            invite.kind,
                            invite.labCount,
                            invite.difficulty,
                        )
                    WorkshopArt(Illustration.Challenge, Modifier.size(112.dp))
                    Txt(words.title.resolve(), Type.displayLg)
                    Txt(words.description.resolve(), Type.body, Ink.ink2)
                }
                is InvitationPreview.League -> {
                    WorkshopArt(Illustration.League, Modifier.size(112.dp))
                    Txt(preview.invite.leagueName, Type.displayLg)
                    Txt(stringResource(Res.string.social_leagues), Type.body)
                }
            }
            PushButton(
                stringResource(
                    when {
                        !state.signedIn -> Res.string.social_sign_in_continue
                        !state.hasIdentity -> Res.string.social_identity
                        else -> Res.string.social_join
                    }
                ),
                { if (state.hasIdentity) model.accept(navigate) else onAccount() },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
        }
    }
}
