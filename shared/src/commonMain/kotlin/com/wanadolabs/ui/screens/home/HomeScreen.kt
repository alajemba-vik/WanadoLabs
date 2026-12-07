package com.wanadolabs.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.ui.components.BrandLockup
import com.wanadolabs.ui.components.ChapterSection
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalShellActions
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.MyLabsSection
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.ProgressStats
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.screens.home.components.HomeHero
import com.wanadolabs.ui.screens.home.components.HomeWorkshops
import com.wanadolabs.ui.screens.studio.components.MyLabsSyncError
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_sign_in
import wanadolabs.shared.generated.resources.home_chapter
import wanadolabs.shared.generated.resources.home_complete_body
import wanadolabs.shared.generated.resources.home_complete_title
import wanadolabs.shared.generated.resources.home_invite_body
import wanadolabs.shared.generated.resources.home_invite_title
import wanadolabs.shared.generated.resources.home_no_labs
import wanadolabs.shared.generated.resources.home_open_studio
import wanadolabs.shared.generated.resources.home_workshops
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.settings_title
import wanadolabs.shared.generated.resources.sidebar_profile
import wanadolabs.shared.generated.resources.social_challenges

/**
 * Home: the next lab, the road ahead in its chapter (on a wide screen), the workshops, progress,
 * and the learner's own labs. On a desktop progress and My labs live in the right-hand rail, and
 * the sidebar carries the name and profile.
 */
@Composable
fun HomeScreen(
    onOpenField: (String) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: (ProfileMode) -> Unit,
    onOpenStudio: () -> Unit,
    onOpenCommunity: () -> Unit,
    onOpenChallenges: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back from a lab: show the stars just earned and the new next lab.
    LaunchedEffect(Unit) { viewModel.refresh() }
    val next = state.next
    val wide = LocalExpanded.current
    val myLabs: @Composable (TextStyle) -> Unit = { titleStyle ->
        MyLabs(
            state,
            onOpenLab,
            { onOpenProfile(ProfileMode.SIGN_IN) },
            onOpenStudio,
            titleStyle,
        )
    }
    WorkshopPage(
        puffMoments = true,
        aside =
            if (wide)
                ({
                    ProgressStats(
                        state.progress.journey,
                        state.progress.totalLabs,
                        state.progress.confirmedXp,
                        state.progress.pendingXp,
                    )
                    myLabs(Type.title)
                })
            else null,
    ) {
        if (!wide)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                BrandLockup(Modifier.weight(1f))
                // The Activity bell, as on every main page.
                LocalShellActions.current?.invoke(this)
                // Profile is a page of the capsule (or its rail sideways); without accounts there
                // is no capsule, so Home keeps a way there.
                if (!AppConfig.accountsEnabled)
                    CircleButton(
                        stringResource(Res.string.sidebar_profile),
                        Glyph.Profile,
                        { onOpenProfile(ProfileMode.OVERVIEW) },
                        fill = Ink.surfaceMuted,
                        outlined = true,
                    )
            }
        when {
            next != null -> HomeHero(next, onOpenLab)
            state.allDone ->
                PaddedCard(padding = Space.xl, spacing = Space.sm) {
                    Txt(stringResource(Res.string.home_complete_title), Type.displayLg)
                    Txt(stringResource(Res.string.home_complete_body), Type.body, Ink.ink2)
                }
            else -> {
                EmptyState(Illustration.Circuit, stringResource(Res.string.home_no_labs))
                WorkshopAction(stringResource(Res.string.settings_title), onOpenSettings)
            }
        }
        // On a wide screen the chapter you are in is laid out as cards, so Home shows the road
        // ahead instead of one hero and a lot of empty paper.
        val chapter = next?.chapter
        if (wide && next != null && chapter != null)
            ChapterSection(
                stringResource(
                    Res.string.home_chapter,
                    chapter.number,
                    WorkshopLook.forField(next.workshop.id).title(next.workshop.title),
                ),
                chapter.info.title,
                chapter.labs,
                state.progress.stars,
                next.lab.id,
                onOpenLab,
                titleStyle = Type.displayLg,
            )
        if (state.workshops.isNotEmpty()) {
            Txt(stringResource(Res.string.home_workshops), Type.displayLg)
            HomeWorkshops(state.workshops, state.progress.stars, onOpenField)
        }
        if (AppConfig.accountsEnabled && LocalSideways.current) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                QuietButton(
                    stringResource(Res.string.library_title),
                    onOpenCommunity,
                    Modifier.weight(1f),
                    fillOnCompact = false,
                )
                QuietButton(
                    stringResource(Res.string.social_challenges),
                    onOpenChallenges,
                    Modifier.weight(1f),
                    fillOnCompact = false,
                )
            }
        }
        if (!wide) myLabs(Type.displayLg)
    }
}

/**
 * My labs on Home. Signed out it invites the learner into Lab Studio; signed in it lists their labs
 * and, since Home's one primary action is the next lab, offers Studio as a quiet button.
 */
@Composable
private fun MyLabs(
    state: HomeUiState,
    onOpenLab: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenStudio: () -> Unit,
    titleStyle: TextStyle,
) {
    val myLabs = state.myLabs
    val signedIn = myLabs.signedIn
    val openStudio = stringResource(Res.string.home_open_studio)
    MyLabsSection(
        myLabs.labs,
        state.progress.stars,
        onOpenLab,
        titleStyle = titleStyle,
        syncing = myLabs.syncing,
        instead = if (signedIn) null else ({ StudioInvite(onOpenStudio, onSignIn) }),
    ) {
        if (signedIn) QuietButton(openStudio, onOpenStudio, Modifier.fillMaxWidth())
        MyLabsSyncError(myLabs)
    }
}

/** Signed out: what Lab Studio is for, the way in, and signing in to keep what you make. */
@Composable
private fun StudioInvite(onOpenStudio: () -> Unit, onSignIn: () -> Unit) {
    val openStudio = stringResource(Res.string.home_open_studio)
    val signIn = stringResource(Res.string.account_sign_in)
    PaddedCard(spacing = Space.sm) {
        Txt(stringResource(Res.string.home_invite_title), Type.title)
        Txt(stringResource(Res.string.home_invite_body), Type.caption, Ink.ink2)
        // Two actions: stacked and full width on a phone and in the narrow desktop rail; side by
        // side with equal widths anywhere in between, never two ragged widths stacked.
        if (LocalExpanded.current || LocalCompact.current || !AppConfig.accountsEnabled) {
            QuietButton(openStudio, onOpenStudio, Modifier.fillMaxWidth())
            if (AppConfig.accountsEnabled) QuietButton(signIn, onSignIn, Modifier.fillMaxWidth())
        } else
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                QuietButton(openStudio, onOpenStudio, Modifier.weight(1f))
                QuietButton(signIn, onSignIn, Modifier.weight(1f))
            }
    }
}
