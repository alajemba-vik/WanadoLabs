package com.wanadolabs.ui.screens.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.layout.Box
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
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlinx.coroutines.launch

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
    Column(
        Modifier.fillMaxSize().background(Ink.canvas).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircleButton("Back", Glyph.Back, onBack, fill = Ink.surfaceMuted, color = Ink.ink)
            Txt("Profile", Type.title, Ink.ink, Modifier.weight(1f))
            CircleButton("Settings", Glyph.Settings, onOpenSettings, fill = Ink.surfaceMuted, color = Ink.ink)
        }
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Who you are (or the invitation to sign in).
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(account?.name?.ifBlank { account.email }, 88.dp, seed = account?.uid)
                if (account != null) {
                    Txt(account.name.ifBlank { "Builder" }, Type.displayLg, Ink.ink, align = TextAlign.Center)
                    Txt(account.email, Type.body, Ink.ink2, align = TextAlign.Center)
                } else {
                    Txt("You're not signed in", Type.displayLg, Ink.ink, align = TextAlign.Center)
                    Txt("Sign in to save the labs you make and use them on any device. Every built-in lab works without an account.", Type.body, Ink.ink2, align = TextAlign.Center)
                }
            }
            when {
                account != null -> {}
                !AppConfig.accountsEnabled -> Card { Txt("Accounts aren't switched on in this version of the app yet.", Type.body, Ink.ink2) }
                form == ProfileMode.OVERVIEW -> {
                    PushButton("Create account", { form = ProfileMode.SIGN_UP }, Modifier.fillMaxWidth())
                    QuietButton("Sign in", { form = ProfileMode.SIGN_IN }, Modifier.fillMaxWidth())
                }
                else -> SignInForm(form == ProfileMode.SIGN_UP, onSwitch = { form = it }, onDone = {})
            }
            Stats()
            if (account != null) {
                val n = AppModule.userLabs.labs.size
                Card {
                    Txt("MY LABS", Type.label, Ink.muted)
                    Txt(if (n == 0) "No saved labs yet. Make one in Lab Studio on the web." else "$n saved lab${if (n == 1) "" else "s"}, on every device you sign in to.", Type.body, Ink.ink2)
                }
                QuietButton("Sign out", { auth.signOut(); AppModule.userLabs.clear() }, Modifier.fillMaxWidth())
            }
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
    var puff by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(Unit) { puff = com.wanadolabs.ui.mascot.MascotImages.load("calm") }
    val shift = puffHue(seed)
    Box(
        modifier.size(size).clip(CircleShape).background(Ink.paper).semantics { contentDescription = name?.let { "$it's puff" } ?: "Your puff" },
        contentAlignment = Alignment.Center
    ) {
        puff?.let {
            androidx.compose.foundation.Image(
                it, null, Modifier.size(size * 0.86f).offset(y = size * 0.04f),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(puffColour(shift))
            )
        }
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

/** Progress kept on this device. */
@Composable
private fun Stats() {
    val progress = AppModule.progress
    val ids = AppModule.content.catalog?.fields.orEmpty().flatMap { it.labs }.map { it.id }
    val xp = progress.xp(ids)
    val builds = ids.count { progress.completed(it) }
    if (builds == 0 && xp == 0) {
        // Four tiles of zeros read as a report card before anything has happened. Until the first
        // build, show what's ahead instead.
        val shape = RoundedCornerShape(Dim.radiusMd)
        Row(
            Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.surface).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            com.wanadolabs.ui.mascot.Mascot("cheer", 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt("Your workshop story starts here", Type.bodyStrong, Ink.ink)
                Txt("Finish your first mission to earn stars and XP, and start a streak.", Type.caption, Ink.ink2)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("${ids.count { progress.completed(it) }}", "Builds", Modifier.weight(1f))
        Stat("$xp", "XP", Modifier.weight(1f))
        Stat("${ids.sumOf { progress.stars(it) }}", "Stars", Modifier.weight(1f))
        Stat("${progress.streak()}", "Streak", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(
        modifier.raisedShadow(shape).clip(shape).background(Ink.surface).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Txt(value, Type.title, Ink.ink, maxLines = 1)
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Create account", signUp, { onSwitch(ProfileMode.SIGN_UP); message = "" })
            Chip("Sign in", !signUp, { onSwitch(ProfileMode.SIGN_IN); message = "" })
        }
        if (signUp) TextInput("Your name (optional)", name, { name = it }, Modifier.fillMaxWidth(), placeholder = "What should Puff-Puff call you?")
        TextInput("Email", email, { email = it }, Modifier.fillMaxWidth(), email = true, placeholder = "you@example.com")
        TextInput("Password", password, { password = it }, Modifier.fillMaxWidth(), password = true, placeholder = if (signUp) "At least 6 characters" else "")
        if (message.isNotEmpty()) Txt(message, Type.caption, if (good) Ink.mintDark else Ink.bad)
        PushButton(if (busy) "One moment…" else if (signUp) "Create account" else "Sign in", ::submit, Modifier.fillMaxWidth(), enabled = !busy)
        if (!signUp) Txt("Forgot your password?", Type.caption, Ink.brandDark, Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            if (email.isBlank()) { message = "Type your email above first."; good = false; return@clickable }
            scope.launch {
                message = try { auth.sendPasswordReset(email); good = true; "We sent a reset link to $email." } catch (e: Exception) { good = false; e.message ?: "Could not send the email." }
            }
        }.padding(4.dp))
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusLg)
    Column(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
}
