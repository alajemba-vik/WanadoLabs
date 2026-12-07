package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import com.wanadolabs.core.scene.Part

// What a gesture on the bench holds, and what the bench remembers between gestures. BenchGestures
// changes it; BenchInteraction and the drawing read it.

/** What a press took hold of. */
internal sealed interface Grab {
    /** A one-piece part, held at [anchorOffset] from its [anchorPin]. */
    class Whole(
        val part: Part,
        val anchorPin: String,
        val anchorOffset: Offset,
        val fromTray: Boolean,
    ) : Grab

    /** One end of a lead or probe. */
    class Pin(val part: Part, val pin: String, val fromTray: Boolean) : Grab

    /** A dial, turned from its position [start] (0 to 1). */
    class Turn(val part: Part, val start: Double) : Grab

    /**
     * A fixed part's rotary selector (a multimeter's dial), turned by dragging round it: it clicks
     * to the setting the finger points at. [mark] is the last setting it clicked to.
     */
    class Dial(val part: Part, var mark: Double? = null) : Grab

    /** A push button, held down until the press ends. */
    class Press(val part: Part) : Grab

    /** A part that cannot be moved, such as the battery or the meter's body. */
    class Fixed(val part: Part) : Grab

    /** The bench itself. */
    object Pan : Grab

    /** The parts rack's contents, scrolled. */
    object TrayPan : Grab

    /** One of the rack's page buttons: [forward] shows the drawers further along. */
    class TrayPage(val forward: Boolean) : Grab

    /** The rack itself, carried by its handle to another edge of the bench. */
    object TrayMove : Grab

    /**
     * The rack's outer corner, dragged to make the rack (and the parts in it) bigger or smaller.
     */
    object TrayResize : Grab
}

/** What the current gesture is doing, and what the bench remembers between gestures. */
internal class DragState {
    /** What the press took hold of; null between gestures and when it took nothing. */
    var grab: Grab? = null
    /** Where the pointer is now. */
    var pos = Offset.Zero
    /** Whether the press has travelled far enough to be a drag rather than a tap. */
    var moved = false
    /** Whether the gesture is a finger on a touch screen (which gets the magnifier). */
    var touch = false
    /** The socket a carried part or lead end would go into if let go now. */
    var candidate: String? = null
    /** Every socket the carried part would occupy at [candidate], for the guide rings. */
    var candidatePins: Collection<String> = emptyList()
    var trayScroll = 0f
    var trayScrollAtDown = 0f
    var trayScrolling = false
    /** Whether the organiser has been opened at its first full drawer yet. */
    var trayPrimed = false
    /** Where the organiser's corner was when it was picked up by its handle. */
    var trayAtDown = Offset.Zero
    /** The rack's scale when a resize began. */
    var scaleAtDown = 1f
    /** A part tapped to be placed by a second tap on a socket; see [currentPlacement]. */
    var placement: PendingPlacement? = null
    var snap: PlacementSnap? = null
    /**
     * Where each loose lead end is drawn, keyed "partId.pin". They chase their target so wires
     * swing and settle.
     */
    val trail = HashMap<String, Offset>()
    /** The lab clock when [trail] last moved; null before the first frame. */
    var trailTime: Float? = null
}

/** A part (or lead end) tapped during lab step [step], waiting for a tap on a socket. */
internal class PendingPlacement(val grab: Grab, val step: Int)

/** A part that just went into [sockets] at time [at], for the burst drawn there. */
internal data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

/** Whether the grab took a part (or a lead end) from its drawer in the parts tray. */
internal val Grab?.takenFromTray: Boolean
    get() =
        when (this) {
            is Grab.Whole -> fromTray
            is Grab.Pin -> fromTray
            else -> false
        }

/** The part a grab carries to a socket, or null for grabs that don't carry anything. */
internal fun Grab?.partForPlacement(): Part? =
    when (this) {
        is Grab.Whole -> part
        is Grab.Pin -> part
        else -> null
    }

/**
 * Whether Puff-Puff's eyes follow the grab as it is dragged: a part or lead end being carried, a
 * dial being turned or a button held, but not the bench, the rack or a fixed part.
 */
internal val Grab?.catchesPuffsEye: Boolean
    get() =
        partForPlacement() != null || this is Grab.Turn || this is Grab.Dial || this is Grab.Press
