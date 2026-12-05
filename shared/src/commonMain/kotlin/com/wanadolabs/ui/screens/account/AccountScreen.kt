package com.wanadolabs.ui.screens.account

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SavedLabTile
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.koin.compose.viewmodel.koinViewModel

/** What the profile page opens on: the overview, or straight into one of the two forms. */
enum class ProfileMode {
    OVERVIEW,
    SIGN_UP,
    SIGN_IN,
}

/**
 * The profile page, reached from the avatar on Home. Signed out, it offers an account (optional: it
 * only exists so labs made in Lab Studio follow a person to every device) and shows the progress
 * kept on this device. Signed in, it shows who you are, your progress and your labs. Settings live
 * behind the gear at the top right.
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    mode: ProfileMode = ProfileMode.OVERVIEW,
    onOpenLab: (String) -> Unit = {},
    viewModel: AccountViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.refresh() }
    val account = state.account
    var form by
        remember(account) { mutableStateOf(if (account == null) mode else ProfileMode.OVERVIEW) }
    val wide = LocalExpanded.current
    // Desktop and a phone held sideways: progress sits in the rail. On the desktop Settings is in
    // the sidebar.
    val rail = wide || LocalSideways.current
    WorkshopPage(
        maxWidth = if (wide) 640.dp else 600.dp,
        header = {
            WorkshopHeader(
                if (account == null && form != ProfileMode.OVERVIEW) "Account" else "Profile",
                onBack,
            ) {
                if (!wide && (account != null || form == ProfileMode.OVERVIEW))
                    CircleButton(
                        "Settings",
                        Glyph.Settings,
                        onOpenSettings,
                        modifier = Modifier.border(Border.hairline, Ink.line, CircleShape),
                        fill = Ink.surfaceMuted,
                    )
            }
        },
        aside =
            if (rail && (account != null || form == ProfileMode.OVERVIEW))
                ({ ProgressStats(state.journey, state.totalLabs) })
            else null,
    ) {
        if (account != null || form == ProfileMode.OVERVIEW) {
            WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.surfaceMuted) {
                Row(
                    Modifier.padding(Space.card),
                    horizontalArrangement = Arrangement.spacedBy(Space.inline),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(account?.name?.ifBlank { account.email }, 74.dp, seed = account?.uid)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Txt(account?.name?.ifBlank { "Builder" } ?: "Your workshop", Type.displayLg)
                        Txt(
                            account?.email ?: "Your lab progress is saved on this device.",
                            Type.body,
                            Ink.ink2,
                        )
                    }
                }
            }
            if (!rail) ProgressStats(state.journey, state.totalLabs)
            if (state.journey.labsDone > 0) WorkshopsProgress(state.fields, state.journey)
        }
        when {
            account != null -> {
                val labs = state.myLabs
                // The same tiles as Home: a made lab is a lab, and here it opens like one.
                Txt("My labs", Type.title, modifier = Modifier.padding(top = Space.sm))
                if (labs.isEmpty())
                    Card {
                        Txt("Labs you save in Lab Studio will appear here.", Type.body, Ink.ink2)
                    }
                else
                    labs.forEach {
                        SavedLabTile(it, state.progress.stars(USER_LAB_PREFIX + it.id), onOpenLab)
                    }
            }
            AppConfig.accountsEnabled -> {
                // The account choice and form occupy the same place in the page. A short lift and
                // settle
                // makes that progression feel like opening a panel, rather than abruptly replacing
                // a box.
                AnimatedContent(
                    targetState = form,
                    transitionSpec = {
                        // A short, fixed resize. The default spring on the card's height trailed on
                        // for most of a second.
                        if (Motion.reduced)
                            (EnterTransition.None togetherWith ExitTransition.None).using(
                                SizeTransform { _, _ -> snap() }
                            )
                        else {
                            ((fadeIn(tween(140, delayMillis = 60)) +
                                    scaleIn(tween(200), initialScale = .98f)) togetherWith
                                    fadeOut(tween(90)))
                                .using(SizeTransform(clip = false) { _, _ -> tween(200) })
                        }
                    },
                    label = "account-form",
                ) { shown ->
                    if (shown == ProfileMode.OVERVIEW)
                        Card {
                            Txt("WanadoLabs account", Type.title)
                            Txt(
                                "An account keeps the labs you make in Lab Studio and shows them on every device. Your progress is saved on this device either way.",
                                Type.body,
                                Ink.ink2,
                            )
                            // Equal halves of the card, so a short label like "Sign in" doesn't
                            // make a stubby button.
                            Box {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                                ) {
                                    WorkshopAction(
                                        "Create account",
                                        { form = ProfileMode.SIGN_UP },
                                        Modifier.fillMaxWidth(),
                                    )
                                    QuietButton(
                                        "Sign in",
                                        { form = ProfileMode.SIGN_IN },
                                        Modifier.fillMaxWidth(),
                                    )
                                }
                                WarmTextInput()
                            }
                        }
                    else {
                        SignInForm(
                            shown == ProfileMode.SIGN_UP,
                            state,
                            viewModel,
                            onSwitch = { form = it },
                            onClose = { form = ProfileMode.OVERVIEW },
                            onDone = { form = ProfileMode.OVERVIEW },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A round avatar: a puff, Puff-Puff's cousin, in a colour of its own. Everyone in the community is
 * a puff; the colour comes from the account (so it stays the same on every device), and a person
 * who isn't signed in is an orange puff.
 */
@Composable
fun Avatar(
    name: String?,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    seed: String? = null,
) {
    val tint =
        remember(seed) {
            seed?.let {
                androidx.compose.ui.graphics.ColorFilter.colorMatrix(puffColour(puffHue(it)))
            }
        }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Ink.brandLight.copy(alpha = .45f))
            .border(Border.outline, Ink.surface, CircleShape)
            .semantics { contentDescription = name?.let { "$it's puff" } ?: "Your puff" },
        contentAlignment = Alignment.Center,
    ) {
        PuffPortrait(Modifier.size(size * .96f), tint)
    }
}

/**
 * Puff colours, as turns of Puff-Puff's blue around the colour wheel: orange, green, yellow,
 * purple, pink, red.
 */
private val PUFF_SHIFTS = floatArrayOf(160f, 260f, 200f, 60f, 100f, 130f)

private fun puffHue(seed: String?): Float =
    if (seed.isNullOrEmpty()) PUFF_SHIFTS[0]
    else PUFF_SHIFTS[(seed.fold(7) { h, c -> h * 31 + c.code } and 0x7fffffff) % PUFF_SHIFTS.size]

/**
 * Turns Puff-Puff's hues by [shift], then restores the vividness a hue turn loses (blue to orange
 * goes brown otherwise).
 */
private fun puffColour(shift: Float): androidx.compose.ui.graphics.ColorMatrix =
    androidx.compose.ui.graphics.ColorMatrix().apply {
        setToSaturation(1.7f)
        timesAssign(hueRotation(shift))
    }

/**
 * A colour matrix that turns hues by [degrees] and keeps brightness (the standard
 * luminance-preserving rotation).
 */
private fun hueRotation(degrees: Float): androidx.compose.ui.graphics.ColorMatrix {
    val r = degrees * kotlin.math.PI.toFloat() / 180f
    val c = kotlin.math.cos(r)
    val s = kotlin.math.sin(r)
    val lr = 0.213f
    val lg = 0.715f
    val lb = 0.072f
    return androidx.compose.ui.graphics.ColorMatrix(
        floatArrayOf(
            lr + c * (1 - lr) + s * (-lr),
            lg + c * (-lg) + s * (-lg),
            lb + c * (-lb) + s * (1 - lb),
            0f,
            0f,
            lr + c * (-lr) + s * 0.143f,
            lg + c * (1 - lg) + s * 0.140f,
            lb + c * (-lb) + s * (-0.283f),
            0f,
            0f,
            lr + c * (-lr) + s * (-(1 - lr)),
            lg + c * (-lg) + s * lg,
            lb + c * (1 - lb) + s * lb,
            0f,
            0f,
            0f,
            0f,
            0f,
            1f,
            0f,
        )
    )
}

/**
 * Progress kept on this device: builds, XP, stars and streak. Shared by Profile and Home's desktop
 * rail.
 */
@Composable
fun ProgressStats(progress: LabProgress, totalLabs: Int) {
    val xp = progress.xp
    val builds = progress.labsDone
    if (builds == 0 && xp == 0) {
        // Four tiles of zeros read as a report card before anything has happened. Until the first
        // build, show what's ahead instead.
        WorkshopCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(Space.card),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.inline),
            ) {
                WorkshopArt(WorkshopObject.Badge, Modifier.size(56.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Txt("Lab progress", Type.bodyStrong)
                    Txt("Finish a lab to earn your first stars.", Type.caption, Ink.ink2)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Ink.canvasWarm)
                        .border(Border.hairline, Ink.line, RoundedCornerShape(50))
                        .padding(horizontal = Space.sm, vertical = Space.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xxs),
                    ) {
                        Txt("0", Type.caption, Ink.glowDark)
                        GlyphIcon(Glyph.Star, 12.dp, Ink.glowDark)
                    }
                }
            }
        }
        return
    }
    WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.brandLight) {
        Column(
            Modifier.fillMaxWidth().padding(Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Txt("Your learning journey", Type.caption, Ink.brandDark)
            Txt("$builds of $totalLabs", Type.displayXl)
            Txt("Labs completed", Type.body, Ink.ink2)
            WorkshopProgress(builds.toFloat() / totalLabs.coerceAtLeast(1), Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                Column(Modifier.weight(1f)) {
                    Txt("$xp XP", Type.title)
                    Txt("Experience", Type.caption, Ink.ink2)
                }
                Column(Modifier.weight(1f)) {
                    Txt("${progress.totalStars} stars", Type.title)
                    Txt("Achievements", Type.caption, Ink.ink2)
                }
            }
            val streak = progress.streak
            if (streak > 0) Txt("$streak-day streak", Type.caption, Ink.brandDark)
        }
    }
}

/** How far the learner is in each workshop, with the stars earned there. */
@Composable
private fun WorkshopsProgress(fields: List<FieldInfo>, progress: LabProgress) {
    if (fields.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    // One card: a header row that opens and closes it, then one row per workshop below hairlines.
    WorkshopCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = Dim.row)
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (open) "Hide workshop progress" else "Show workshop progress",
                ) {
                    open = !open
                }
                .padding(horizontal = Space.rowH, vertical = Space.rowV),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("Workshop progress", Type.bodyStrong, modifier = Modifier.weight(1f))
            val turn by animateFloatAsState(if (open) 180f else 0f, Motion.tween(200))
            GlyphIcon(Glyph.ChevronDown, 20.dp, Ink.brand, rotation = turn)
        }
        if (open)
            fields.forEach { field ->
                val look = BenchLook.forField(field.id)
                val done = progress.doneIn(field.labs)
                val stars = field.labs.sumOf { progress.stars(it.id) }
                Box(
                    Modifier.fillMaxWidth()
                        .padding(start = Space.rowH)
                        .height(Border.hairline)
                        .background(Ink.line.copy(alpha = .6f))
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.rowH, vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Box(
                        Modifier.size(64.dp, 56.dp)
                            .clip(RoundedCornerShape(Dim.radiusMd))
                            .background(look.tint),
                        contentAlignment = Alignment.Center,
                    ) {
                        WorkshopArt(look.objectArt, Modifier.size(56.dp, 46.dp))
                    }
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Txt(
                                look.let {
                                    org.jetbrains.compose.resources.stringResource(it.title)
                                },
                                Type.bodyStrong,
                                modifier = Modifier.weight(1f),
                            )
                            Txt("$stars of ${field.labs.size * 3}", Type.caption, Ink.glowDark)
                            GlyphIcon(Glyph.Star, 12.dp, Ink.glowDark)
                        }
                        BenchProgress(done, field.labs.size, Modifier.fillMaxWidth())
                    }
                }
            }
    }
}

@Composable
private fun Stat(
    icon: Glyph,
    value: String,
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(
        modifier
            .clip(shape)
            .background(Ink.surface)
            .border(Border.hairline, Ink.line, shape)
            .padding(vertical = Space.md, horizontal = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        // The icon sits on a soft tint of its colour, the same treatment as the settings rows.
        Box(
            Modifier.size(28.dp)
                .clip(RoundedCornerShape(Dim.radiusSm))
                .background(accent.copy(alpha = .14f)),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(icon, 16.dp, accent)
        }
        Txt(value, Type.number, Ink.ink, maxLines = 1)
        Txt(label.uppercase(), Type.label, Ink.muted, maxLines = 1)
    }
}

@Composable
private fun SignInForm(
    signUp: Boolean,
    state: AccountUiState,
    viewModel: AccountViewModel,
    onSwitch: (ProfileMode) -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
) {
    // What is typed stays in the form; the result of sending it comes from the ViewModel.
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val busy = state.formBusy
    val message = state.formMessage
    val good = state.formMessageIsGood
    // Signing in replaces the form with the profile.
    androidx.compose.runtime.LaunchedEffect(state.account) { if (state.account != null) onDone() }
    fun submit() = viewModel.submit(signUp, name, email, password)

    Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Txt(
                if (signUp) "Create account" else "Welcome back",
                Type.displayLg,
                modifier = Modifier.weight(1f),
            )
            Txt(
                "Cancel",
                Type.caption,
                Ink.ink2,
                Modifier.clip(RoundedCornerShape(Dim.radiusSm))
                    .clickable { onClose() }
                    .padding(Space.sm),
            )
        }
        Txt(
            if (signUp) "Save and revisit your own experiments."
            else "Sign in to find your saved labs.",
            Type.caption,
            Ink.ink2,
        )
        AccountModeSwitch(signUp, onSwitch, Modifier.fillMaxWidth(), viewModel::clearFormMessage)
        if (signUp)
            TextInput(
                "Your name (optional)",
                name,
                { name = it },
                Modifier.fillMaxWidth(),
                placeholder = "What should Puff-Puff call you?",
            )
        TextInput(
            "Email",
            email,
            {
                email = it
                if (!good) viewModel.clearFormMessage()
            },
            Modifier.fillMaxWidth(),
            email = true,
            placeholder = "you@example.com",
        )
        TextInput(
            "Password",
            password,
            { password = it },
            Modifier.fillMaxWidth(),
            password = true,
            placeholder = if (signUp) "At least 6 characters" else "Enter your password",
            error =
                if (signUp && password.isNotEmpty() && password.length < 6)
                    "Use at least 6 characters."
                else null,
        )
        if (!signUp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Txt(
                    "Forgot your password?",
                    Type.caption,
                    Ink.electricDark,
                    Modifier.clip(RoundedCornerShape(Dim.radiusSm))
                        .clickable {
                            viewModel.sendPasswordReset(email)
                        }
                        .padding(Space.xs),
                )
            }
        if (message.isNotEmpty()) Txt(message, Type.caption, if (good) Ink.mintDark else Ink.bad)
        PushButton(
            if (busy) "One moment…" else if (signUp) "Create account" else "Sign in",
            ::submit,
            Modifier.fillMaxWidth(),
            enabled = !busy,
        )
    }
}

/** A mode switch, not a second pair of competing primary buttons. */
@Composable
private fun AccountModeSwitch(
    signUp: Boolean,
    onSwitch: (ProfileMode) -> Unit,
    modifier: Modifier = Modifier,
    clearMessage: () -> Unit,
) {
    val track = RoundedCornerShape(Dim.radiusMd)
    Row(
        modifier.clip(track).background(Ink.canvasWarm).padding(Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        listOf(true to "Create account", false to "Sign in").forEach { (selected, label) ->
            val active = selected == signUp
            Box(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(Dim.radiusSm))
                    .background(if (active) Ink.surface else Ink.canvasWarm)
                    .then(
                        if (active)
                            Modifier.border(
                                Border.hairline,
                                Ink.line,
                                RoundedCornerShape(Dim.radiusSm),
                            )
                        else Modifier
                    )
                    .clickable {
                        onSwitch(if (selected) ProfileMode.SIGN_UP else ProfileMode.SIGN_IN)
                        clearMessage()
                    }
                    .padding(vertical = Space.sm),
                contentAlignment = Alignment.Center,
            ) {
                Txt(
                    label,
                    if (active) Type.bodyStrong else Type.caption,
                    if (active) Ink.brand else Ink.muted.copy(alpha = .65f),
                )
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            content()
        }
    }
}

/**
 * The first text field a session shows is slow to build on iOS: the text-input machinery loads
 * then, and tapping Sign in froze the page for a moment while it did. One invisible, disabled field
 * built just after the page appears does that work early, so the form opens straight away.
 */
@Composable
private fun WarmTextInput() {
    var warm by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos {}
        warm = true
    }
    if (warm)
        Box(Modifier.size(1.dp).alpha(0f).clearAndSetSemantics {}) {
            androidx.compose.foundation.text.BasicTextField(
                "",
                {},
                enabled = false,
                textStyle = Type.body,
            )
        }
}
