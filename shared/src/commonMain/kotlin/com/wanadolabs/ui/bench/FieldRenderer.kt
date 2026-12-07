package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.ui.components.UiText
import kotlinx.serialization.json.JsonElement

/**
 * What every drawing call needs this frame: the bench's facts, pictures, clock and text measurer.
 */
class RenderCtx(
    val facts: Map<String, Any>,
    /** Pictures by the keys in [FieldRenderer.imageKeys]; null for one that did not load. */
    val images: Map<String, ImageBitmap?>,
    /** The lab's clock, in seconds, for anything that moves (a glow's flicker, a fan). */
    val timeSec: Float,
    val measurer: TextMeasurer,
    val hideValues: Boolean,
    /** Pixels per dp. */
    val density: Float,
)

/**
 * How one field draws itself on the bench. The bench view handles gestures, camera, tray and tags
 * for every field.
 */
interface FieldRenderer {
    val workspaceBounds: RectMm

    /**
     * What the camera keeps to when its view is not clearly wider than tall (a phone held upright),
     * or null for no limit. Framing a lab or a step there never reaches past it, so the PC case
     * fills an upright phone and the monitor on the desk beside it is a pan away.
     */
    val narrowViewBounds: RectMm?
        get() = null

    /** Where a lab's reference card and target chip lie on the bench. */
    val cardRect: RectMm
    val chipPos: PointMm

    /**
     * Pictures to load before the bench is shown, as "packId/path". Missing ones fall back to drawn
     * shapes.
     */
    fun imageKeys(scene: Scene): List<String> = emptyList()

    fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx)

    /** Highlights the sockets that are joined together (used when a lab asks to reveal them). */
    fun DrawScope.drawConnections(cam: Camera, scene: Scene, ctx: RenderCtx) {}

    /**
     * A fixed layer that moving a part never changes: an instrument's probes lie over the circuit,
     * a CPU stays under its cooler. Within a layer, parts lie in the order they were last moved
     * (see [BenchStack]). Renderers that do not need fixed layers use the default single layer.
     */
    fun partRenderLayer(part: Part): Int = 1

    /**
     * Where a part nobody has moved yet lies within its layer: lower numbers lie under higher ones,
     * so a lab's ready-made circuit starts with its leads under the parts beside them.
     */
    fun settledDepth(part: Part): Int = 0

    /**
     * Whether [at] (screen pixels) is on [part] as it is drawn, give or take [slop] pixels. A touch
     * takes the topmost part it is on, so this follows the drawing, not a box round it. The default
     * uses [bounds].
     */
    fun touches(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
        at: Offset,
        slop: Float,
    ): Boolean = bounds(part, pins, s, cam, inTray).inflate(slop).contains(at)

    /**
     * [pins] are screen positions of each connector; [s] is pixels per millimetre. [inTray] is true
     * for a part drawn in the parts organiser, where it sits in no socket and [cam] places nothing;
     * on the bench, [cam] places the parts fixed to it (a battery, a monitor).
     */
    fun DrawScope.drawPart(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
        ctx: RenderCtx,
    )

    /** Physical effects such as LED light drawn over the parts. */
    fun DrawScope.drawEffects(part: Part, pins: Map<String, Offset>, s: Float, ctx: RenderCtx) {}

    /** The reference card beside the bench (colour code, circuit symbols). None by default. */
    fun DrawScope.drawCard(card: JsonElement, rect: Rect, highlight: String, ctx: RenderCtx) {}

    /** The tappable symbols on the card, for "which part is this?" steps. */
    fun cardTargets(card: JsonElement, rect: Rect): List<Pair<String, Rect>> = emptyList()

    fun DrawScope.drawChip(spec: String, center: Offset, radius: Float, ctx: RenderCtx) {}

    /**
     * Connector positions for [part] lying in its drawer: by default as on the bench, but a part
     * whose detail is small (a resistor's colour bands) can fold its legs in so it is drawn bigger.
     */
    fun trayPins(part: Part): Map<String, PointMm> = naturalPins(part)

    /** How much bigger than the usual drawer size [part] may be drawn there. */
    fun trayZoom(part: Part): Float = 1f

    /** Connector positions around the part's centre, for drawing it in the tray. */
    fun naturalPins(part: Part): Map<String, PointMm>

    /** Where a free connector rests when it is not in a socket. */
    fun restPin(part: Part, pin: String, scene: Scene): PointMm

    /** The part's outline on screen, for touches, the selection and name tags; as [drawPart]. */
    fun bounds(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
    ): Rect

    /**
     * Where the handle ends on screen of [part]'s free lead [pin], its tip being at [tip]; null for
     * a lead with no handle. The bench grabs a lead that is off the circuit anywhere along it.
     */
    fun leadHandleEnd(
        part: Part,
        pin: String,
        tip: Offset,
        pxPerMm: Float,
        cam: Camera,
    ): Offset? = null

    /**
     * The socket whose part covers [at] (mm) for [part]'s [pin], such as the battery a snap is
     * dropped on: there it goes into that socket, not down on the part. Null by default.
     */
    fun socketCovering(part: Part, pin: String, at: PointMm): String? = null

    /**
     * The end of [part] that is fixed at its source, and that source's socket: a PC power cable's
     * PSU end. The learner carries only the other end; the fixed end goes in by itself when the
     * part comes out of the tray, and is never picked up on its own. Null by default.
     */
    fun anchoredEnd(part: Part): Pair<String, String>? = null

    /**
     * The sockets [part] carries where it sits now, such as a graphics card's power and display
     * sockets, in a fixed order so the same socket can be found after a move. Cables plugged into
     * them go where the part goes. None by default.
     */
    fun carriedSockets(part: Part): List<String> = emptyList()

    /**
     * The dial position a tap at [at] on a fixed part's printed range marks picks, or null for a
     * tap on the knob itself, which clicks it one position round.
     */
    fun fixedDialTurn(part: Part, at: Offset, camera: Camera): Double? = null

    /**
     * The socket on a fixed part that a tap at [at] moves its lead to (a multimeter's red lead to
     * mA), as the value of a CONNECT action; null when the tap is on no such socket.
     */
    fun fixedSocketAt(part: Part, at: Offset, camera: Camera): Double? = null

    /**
     * While a fixed part's dial is dragged: the setting nearest the direction from its centre to
     * [at], as the value of a TURN action; null when [at] is too near the centre to point anywhere.
     */
    fun fixedDialPointedAt(part: Part, at: Offset, camera: Camera): Double? = null

    /** Whether [at] is on a fixed part's dial or switch, which a tap then clicks. */
    fun hitsFixedDial(part: Part, at: Offset, camera: Camera): Boolean = false

    /** The part's name on its tag, without its value when [hideValues]. */
    fun tagName(part: Part, hideValues: Boolean): String

    /** The label on the drawer that holds [part]. Its tag name unless the field says otherwise. */
    fun drawerLabel(part: Part, hideValues: Boolean): String = tagName(part, hideValues)

    /** What a drawer of parts of [type] holds, as the learner would say it ("resistors"). */
    fun drawerName(type: String): String

    /** How the field's parts organiser looks and how much room its drawers give. */
    val rackStyle: RackStyle
        get() = RackStyle.Case

    /**
     * Half the distance between the two studs of a socket a connector lands on at once (a battery's
     * terminals), in millimetres, so its placement target outlines both. Null for an ordinary hole.
     */
    fun studsHalfSpan(socket: String): Float? = null

    /**
     * A region the camera must keep on screen whenever it frames a step, such as an instrument's
     * display: a measurement step is pointless if the reading is out of view. Null when there is
     * nothing to keep.
     */
    fun keepInView(scene: Scene): RectMm? = null

    /**
     * Why [part] does not go in [socket], a socket made for another kind of part; null for the
     * bench's general word.
     */
    fun wrongSlotNote(part: Part, socket: String): UiText? = null

    /** Where an effect such as smoke should appear for an event like "led1.burned", or null. */
    fun eventPos(event: String, scene: Scene): PointMm? = null
}

/** The renderer for each field, registered by the field at start-up. */
object RendererRegistry {
    private val renderers = HashMap<String, FieldRenderer>()

    fun register(fieldId: String, renderer: FieldRenderer) {
        renderers[fieldId] = renderer
    }

    fun get(fieldId: String): FieldRenderer? = renderers[fieldId]
}
