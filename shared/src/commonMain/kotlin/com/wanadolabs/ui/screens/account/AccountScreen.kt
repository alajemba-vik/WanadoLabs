package com.wanadolabs.ui.screens.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Space
import androidx.compose.foundation.border
import com.wanadolabs.ui.components.LocalExpanded

/** What the profile page opens on: the overview, or straight into one of the two forms. */
enum class ProfileMode { OVERVIEW, SIGN_UP, SIGN_IN }

/**
 * The profile page, reached from the avatar on Home. Signed out, it offers an account (optional: it
 * only exists so labs made in Lab Studio follow a person to every device) and shows the progress kept
 * on this device. Signed in, it shows who you are, your progress and your labs. Settings live behind
 * the gear at the top right.
 */
@Composable
fun AccountScreen(onBack: () -> Unit, onOpenSettings: () -> Unit, mode: ProfileMode = ProfileMode.OVERVIEW) {
    val auth = AppModule.auth
    val account = auth.account
    var form by remember(account) { mutableStateOf(if (account == null) mode else ProfileMode.OVERVIEW) }
    val wide = LocalExpanded.current
    // Desktop: progress sits in the rail and Settings is in the sidebar.
    WorkshopPage(
        maxWidth = if (wide) 640.dp else 600.dp,
        header = { WorkshopHeader("Profile", onBack) { if (!wide) CircleButton("Settings", Glyph.Settings, onOpenSettings, fill = Ink.paper2) } },
        aside = if (wide) ({ ProgressStats() }) else null
    ) {
        WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.goodLight.copy(alpha = .40f)) {
            Row(Modifier.padding(Space.card), horizontalArrangement = Arrangement.spacedBy(Space.inline), verticalAlignment = Alignment.CenterVertically) {
                Avatar(account?.name?.ifBlank { account.email }, 74.dp, seed = account?.uid)
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Txt(account?.name?.ifBlank { "Builder" } ?: "Your workshop", Type.displayLg)
                    Txt(account?.email ?: "Your lab progress is saved on this device.", Type.body, Ink.ink2)
                }
            }
        }
        if (!wide) ProgressStats()
        when {
            account != null -> {
                val n = AppModule.userLabs.labs.size
                Card {
                    Txt("My labs", Type.title)
                    Txt(if (n == 0) "Labs you save in Lab Studio will appear here." else "$n saved lab${if (n == 1) "" else "s"}", Type.body, Ink.ink2)
                    QuietButton("Sign out", { auth.signOut(); AppModule.userLabs.clear() })
                }
            }
            AppConfig.accountsEnabled && form == ProfileMode.OVERVIEW -> Card {
                Txt("WanadoLabs account", Type.title)
                Txt("An account keeps the labs you make in Lab Studio and shows them on every device. Your progress is saved on this device either way.", Type.body, Ink.ink2)
                // Equal halves of the card, so a short label like "Sign in" doesn't make a stubby button.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    WorkshopAction("Create account", { form = ProfileMode.SIGN_UP }, Modifier.weight(1f))
                    QuietButton("Sign in", { form = ProfileMode.SIGN_IN }, Modifier.weight(1f))
                }
            }
            AppConfig.accountsEnabled -> SignInForm(form == ProfileMode.SIGN_UP, onSwitch = { form = it }, onDone = {})
        }
    }
}

/**
 * A round avatar: a puff, Puff-Puff's cousin, in a colour of its own. Everyone in the community is a
 * puff; the colour comes from the account (so it stays the same on every device), and a person who
 * isn't signed in is an orange puff.
 */
@Composable
fun Avatar(name: String?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, seed: String? = null) {
    val tint = remember(seed) { seed?.let { androidx.compose.ui.graphics.ColorFilter.colorMatrix(puffColour(puffHue(it))) } }
    Box(
        modifier.size(size).clip(CircleShape).background(Ink.paper).semantics { contentDescription = name?.let { "$it's puff" } ?: "Your puff" },
        contentAlignment = Alignment.Center
    ) {
        PuffPortrait(Modifier.size(size * .96f), tint)
    }
}

/** Puff colours, as turns of Puff-Puff's blue around the colour wheel: orange, green, yellow, purple, pink, red. */
private val PUFF_SHIFTS = floatArrayOf(160f, 260f, 200f, 60f, 100f, 130f)

private fun puffHue(seed: String?): Float =
    if (seed.isNullOrEmpty()) PUFF_SHIFTS[0] else PUFF_SHIFTS[(seed.fold(7) { h, c -> h * 31 + c.code } and 0x7fffffff) % PUFF_SHIFTS.size]

/** Turns Puff-Puff's hues by [shift], then restores the vividness a hue turn loses (blue to orange goes brown otherwise). */
private fun puffColour(shift: Float): androidx.compose.ui.graphics.ColorMatrix =
    androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(1.7f); timesAssign(hueRotation(shift)) }

/** A colour matrix that turns hues by [degrees] and keeps brightness (the standard luminance-preserving rotation). */
private fun hueRotation(degrees: Float): androidx.compose.ui.graphics.ColorMatrix {
    val r = degrees * kotlin.math.PI.toFloat() / 180f
    val c = kotlin.math.cos(r); val s = kotlin.math.sin(r)
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    return androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        lr + c * (1 - lr) + s * (-lr), lg + c * (-lg) + s * (-lg), lb + c * (-lb) + s * (1 - lb), 0f, 0f,
        lr + c * (-lr) + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb + c * (-lb) + s * (-0.283f), 0f, 0f,
        lr + c * (-lr) + s * (-(1 - lr)), lg + c * (-lg) + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    ))
}

/** Progress kept on this device: builds, XP, stars and streak. Shared by Profile and Home's desktop rail. */
@Composable
fun ProgressStats() {
    val progress = AppModule.progress
    val ids = AppModule.content.catalog?.fields.orEmpty().flatMap { it.labs }.map { it.id }
    val xp = progress.xp(ids)
    val builds = ids.count { progress.completed(it) }
    if (builds == 0 && xp == 0) {
        // Four tiles of zeros read as a report card before anything has happened. Until the first
        // build, show what's ahead instead.
        WorkshopCard(Modifier.fillMaxWidth()) { Row(
            Modifier.fillMaxWidth().padding(Space.card),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.inline)
        ) {
            WorkshopArt(WorkshopObject.Badge, Modifier.size(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("Lab progress", Type.bodyStrong)
                Txt("Finish a lab to earn your first stars.", Type.caption, Ink.ink2)
            }
        } }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Stat("${ids.count { progress.completed(it) }}", "Builds", Modifier.weight(1f))
        Stat("$xp", "XP", Modifier.weight(1f))
        Stat("${ids.sumOf { progress.stars(it) }}", "Stars", Modifier.weight(1f))
        // A zero streak reads as a failure; a dash just means "not yet".
        Stat(progress.streak().let { if (it == 0) "–" else "$it" }, "Streak", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(
        modifier.clip(shape).background(Ink.surface).border(Border.hairline, Ink.line, shape).padding(vertical = Space.md, horizontal = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxs)
    ) {
        Txt(value, Type.number, Ink.ink, maxLines = 1)
        Txt(label.uppercase(), Type.label, Ink.muted, maxLines = 1)
    }
}

@Composable
private fun SignInForm(signUp: Boolean, onSwitch: (ProfileMode) -> Unit, onDone: () -> Unit) {
    val auth = AppModule.auth
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var good by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return
        if (email.isBlank() || password.isBlank()) { message = "Enter your email and a password."; good = false; return }
        busy = true; message = ""
        scope.launch {
            try {
                if (signUp) auth.signUp(name, email, password) else auth.signIn(email, password)
                AppModule.userLabs.refresh()
                onDone()
            } catch (e: Exception) { message = e.message ?: "Something went wrong."; good = false }
            busy = false
        }
    }

    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Chip("Create account", signUp, { onSwitch(ProfileMode.SIGN_UP); message = "" })
            Chip("Sign in", !signUp, { onSwitch(ProfileMode.SIGN_IN); message = "" })
        }
        if (signUp) TextInput("Your name (optional)", name, { name = it }, Modifier.fillMaxWidth(), placeholder = "What should Puff-Puff call you?")
        TextInput("Email", email, { email = it }, Modifier.fillMaxWidth(), email = true, placeholder = "you@example.com")
        TextInput("Password", password, { password = it }, Modifier.fillMaxWidth(), password = true, placeholder = if (signUp) "At least 6 characters" else "")
        if (message.isNotEmpty()) Txt(message, Type.caption, if (good) Ink.mintDark else Ink.bad)
        PushButton(if (busy) "One moment…" else if (signUp) "Create account" else "Sign in", ::submit, Modifier.fillMaxWidth(), enabled = !busy)
        if (!signUp) Txt("Forgot your password?", Type.caption, Ink.brandDark, Modifier.clip(RoundedCornerShape(Dim.radiusSm)).clickable {
            if (email.isBlank()) { message = "Type your email above first."; good = false; return@clickable }
            scope.launch {
                message = try { auth.sendPasswordReset(email); good = true; "We sent a reset link to $email." } catch (e: Exception) { good = false; e.message ?: "Could not send the email." }
            }
        }.padding(Space.xs))
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.md)) { content() }
    }
}
