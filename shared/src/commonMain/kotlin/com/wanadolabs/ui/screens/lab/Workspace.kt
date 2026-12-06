package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.ui.components.EXPANDED_WIDTH

/** The three things floating over the bench that the learner can arrange. */
internal enum class Panel {
    Guide,
    Readout,
    Tray,
}

/**
 * The learner's arrangement of the lab, like the things on a real workbench: where the guide card,
 * the reading and the parts organiser sit, and how big each one is. Every panel owns its own
 * position and size; moving or resizing one never moves another, and never touches the bench camera
 * or the experiment.
 *
 * Positions are in screen space (pixels while the lab runs), so zooming or panning the bench moves
 * the equipment and not the panels. They are saved in dp, one arrangement per shape of screen (a
 * phone held upright, a phone held sideways, a wide screen), and brought back inside the screen
 * whenever it changes size.
 */
internal class Workspace(private val prefs: PreferencesManager) {
    /** Puff-Puff's centre in the guide's overlay; null keeps the guide card in its home corner. */
    var guidePin by mutableStateOf<Offset?>(null)
    /**
     * The guide card's size as the learner set it; null lets the card size itself to its content.
     */
    var guideSize by mutableStateOf<DpSize?>(null)
    /** How far the reading has been dragged from its home under the top bar. */
    var readoutShift by mutableStateOf(Offset.Zero)
    var readoutScale by mutableStateOf(1f)
    /** The organiser's top-left corner on the bench; null keeps it in its home spot. */
    var trayAt by mutableStateOf<Offset?>(null)
    var trayScale by mutableStateOf(1f)
    /** The panel last touched, drawn above the others. Nothing else moves when it comes forward. */
    var front by mutableStateOf(Panel.Guide)

    /**
     * Arrange workspace mode: resize grips and outlines show on the panels, and the experiment
     * ignores touches so nothing on the bench changes by accident. Moving panels works in both
     * modes; resizing only here.
     */
    var arranging by mutableStateOf(false)
        private set

    /** The shape of screen the arrangement belongs to; empty until [use] is first called. */
    private var key = ""
    /** Pixels per dp on that screen; 0 until [use] is first called. */
    private var density = 0f

    val moved: Boolean
        get() =
            guidePin != null ||
                guideSize != null ||
                readoutShift != Offset.Zero ||
                readoutScale != 1f ||
                trayAt != null ||
                trayScale != 1f

    fun startArranging() {
        arranging = true
    }

    fun finishArranging() {
        save()
        arranging = false
    }

    /**
     * Sets the organiser's size, within [SCALE_MIN] to [SCALE_MAX]; [save] when the gesture ends.
     */
    fun scaleTray(scale: Float, save: Boolean = true) {
        trayScale = scale.coerceIn(SCALE_MIN, SCALE_MAX)
        if (save) this.save()
    }

    /** Sets the reading's size, within [SCALE_MIN] to [SCALE_MAX]; [save] when the gesture ends. */
    fun scaleReadout(scale: Float, save: Boolean = true) {
        readoutScale = scale.coerceIn(SCALE_MIN, SCALE_MAX)
        if (save) this.save()
    }

    /** Sets the guide card's size, or null to fit its content; [save] when the gesture ends. */
    fun sizeGuide(size: DpSize?, save: Boolean = true) {
        guideSize = size
        if (save) this.save()
    }

    /**
     * Switches to the arrangement saved for this shape of screen ([shape]), loading it the first
     * time.
     */
    fun use(shape: String, density: Float) {
        if (shape == key && density == this.density) return
        key = shape
        this.density = density
        clear()
        // An arrangement saved in another format is ignored: every panel starts at home.
        val saved = prefs.getString(prefKey())?.split(SEPARATOR) ?: return
        if (saved.size != SAVED_FIELDS || saved[0] != FORMAT) return
        fun pairAt(index: Int) =
            saved[index].split(',').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 2 }
        fun offsetAt(index: Int) = pairAt(index)?.let { Offset(it[0] * density, it[1] * density) }
        fun scaleAt(index: Int) = saved[index].toFloatOrNull()?.coerceIn(SCALE_MIN, SCALE_MAX) ?: 1f
        guidePin = offsetAt(1)
        guideSize = pairAt(2)?.let { DpSize(Dp(it[0]), Dp(it[1])) }
        readoutShift = offsetAt(3) ?: Offset.Zero
        readoutScale = scaleAt(4)
        trayAt = offsetAt(5)
        trayScale = scaleAt(6)
    }

    /**
     * Saves the arrangement for the current shape of screen. Called when a gesture ends, not on
     * every frame.
     */
    fun save() {
        if (key.isEmpty() || density <= 0f) return
        fun dp(offset: Offset?) = offset?.let { "${it.x / density},${it.y / density}" }.orEmpty()
        prefs.putString(
            prefKey(),
            listOf(
                    FORMAT,
                    dp(guidePin),
                    guideSize?.let { "${it.width.value},${it.height.value}" }.orEmpty(),
                    dp(readoutShift.takeIf { it != Offset.Zero }),
                    readoutScale.toString(),
                    dp(trayAt),
                    trayScale.toString(),
                )
                .joinToString(SEPARATOR),
        )
    }

    /** Puts every panel back in its home spot at its own size. The experiment is not touched. */
    fun reset() {
        clear()
        save()
    }

    private fun clear() {
        guidePin = null
        guideSize = null
        readoutShift = Offset.Zero
        readoutScale = 1f
        trayAt = null
        trayScale = 1f
    }

    private fun prefKey() = LearnerKeys.workspace("$FORMAT.$key")

    private companion object {
        /**
         * How an arrangement is saved: this version, then the guide's pin and size, the reading's
         * shift and scale, and the organiser's place and scale, separated by [SEPARATOR].
         */
        const val FORMAT = "v2"
        const val SEPARATOR = "|"
        const val SAVED_FIELDS = 7
    }
}

/** How far the organiser and the reading can be shrunk or grown. */
internal const val SCALE_MIN = .8f
internal const val SCALE_MAX = 1.8f

/** The shape of screen a saved arrangement belongs to. */
internal fun workspaceShape(width: Dp, height: Dp): String =
    when {
        width >= EXPANDED_WIDTH -> WIDE
        width > height -> SIDEWAYS
        else -> UPRIGHT
    }

private const val WIDE = "wide"
private const val SIDEWAYS = "sideways"
private const val UPRIGHT = "upright"
