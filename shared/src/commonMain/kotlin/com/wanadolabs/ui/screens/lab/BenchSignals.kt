package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * What the bench reports to the rest of the lab screen as it draws and as the pointer moves: where
 * it is on screen, where the selected part is, where Puff-Puff should look, and whether a press is
 * held. The bench writes these; the session and the screen read them.
 */
class BenchSignals {
    /**
     * Where the selected part sits on screen this frame, in bench pixels. BenchView sets it while
     * drawing.
     */
    var selectedScreenRect: Rect? = null

    /**
     * Where Puff-Puff looks, in root coordinates: the part, lead end, dial or button being dragged,
     * or null when nothing is. The bench sets it during a drag and clears it when the drag ends.
     */
    internal var puffGazeTarget by mutableStateOf<Offset?>(null)

    /**
     * True while a finger or the mouse is down on the bench. The camera never reframes under a
     * drag: it waits until the pointer lifts.
     */
    internal var gestureHeld = false

    /** Counts presses on the bench, so the changes one drag makes count as one move. */
    internal var gesture = 0

    /** Where the bench's top left is, in root coordinates, to turn a pointer into a gaze target. */
    internal var benchInRoot = Offset.Zero
}
