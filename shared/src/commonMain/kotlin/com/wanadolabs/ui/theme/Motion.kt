package com.wanadolabs.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween as composeTween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.local.PreferencesManager
import kotlin.time.Duration
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The "Reduce motion" setting, readable from any composable and applied the moment it changes:
 * screens switch without sliding, and Puff-Puff uses still poses.
 */
object Motion : KoinComponent {
    private const val PREF_KEY = "settings.reduce-motion"
    private val prefs: PreferencesManager by inject()
    var reduced by mutableStateOf(prefs.getString(PREF_KEY) == "1")
        private set

    fun reduce(on: Boolean) {
        reduced = on
        prefs.putString(PREF_KEY, if (on) "1" else "0")
    }

    /** A tween that becomes instant when motion is reduced: every animation's still version. */
    fun <T> tween(duration: Duration, easing: Easing = FastOutSlowInEasing): TweenSpec<T> =
        composeTween(if (reduced) 0 else duration.millis, easing = easing)
}

/**
 * A tween over [duration] that always plays, for an animation that already shows its still version
 * some other way when motion is reduced (it is not composed, or it snaps to its end).
 */
fun <T> tweenOver(duration: Duration, easing: Easing = FastOutSlowInEasing): TweenSpec<T> =
    composeTween(duration.millis, easing = easing)

/** Compose's animation specs count whole milliseconds. */
private val Duration.millis: Int
    get() = inWholeMilliseconds.toInt()
