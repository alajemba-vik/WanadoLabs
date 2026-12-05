package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.bench.RackStyle
import com.wanadolabs.ui.bench.Tray
import com.wanadolabs.ui.bench.TrayDock
import com.wanadolabs.ui.bench.trayDockFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PartsStorageLayoutTest {
    @Test
    fun storageUsesOnlyItsPhysicalFootprint() {
        val tray = Tray(Size(760f, 340f), TrayDock.End, 116f, 1f, lead = 76f)
        val bounds = tray.rackBounds(1)
        assertTrue(bounds.height < 100f)
        assertTrue(bounds.top >= 76f)
        assertFalse(tray.contains(Offset(20f, 200f), 1))
        assertFalse(tray.contains(bounds.center, 0))
        assertTrue(tray.contains(bounds.center, 1))
        assertTrue(tray.canDrop(tray.rackBounds(0).center, 0))
    }

    @Test
    fun storageHitTestingMatchesSlotGeometryAcrossOrientationsAndPositions() {
        for (style in RackStyle.entries) {
            for (density in listOf(1f, 2f, 3f)) {
                val upright = Size(390f * density, 800f * density)
                val sideways = Size(760f * density, 340f * density)
                val layouts =
                    listOf(
                        Tray(
                            upright,
                            TrayDock.Bottom,
                            80f * density,
                            density,
                            inset = 12f * density,
                            style = style,
                        ),
                        Tray(
                            sideways,
                            TrayDock.End,
                            116f * density,
                            density,
                            lead = 94f * density,
                            style = style,
                        ),
                        // Moved by the learner: to the centre and to each corner of the bench.
                        Tray(
                            upright,
                            TrayDock.Bottom,
                            80f * density,
                            density,
                            lead = 60f * density,
                            at = Offset(100f, 300f) * density,
                            style = style,
                        ),
                        Tray(
                            sideways,
                            TrayDock.End,
                            116f * density,
                            density,
                            lead = 94f * density,
                            at = Offset.Zero,
                            style = style,
                        ),
                        Tray(
                            sideways,
                            TrayDock.End,
                            116f * density,
                            density,
                            lead = 94f * density,
                            at = Offset(1e6f, 1e6f),
                            style = style,
                        ),
                    )
                for (tray in layouts) {
                    for (count in listOf(1, 2, 4, 12)) {
                        for (scroll in
                            listOf(0f, tray.maxScroll(count) / 2f, tray.maxScroll(count))) {
                            val bounds = tray.rackBounds(count)
                            for (i in 0 until count) {
                                val center = tray.slotCenter(i, count, scroll)
                                assertEquals(i, tray.slotAt(center, count, scroll))
                                assertTrue(tray.pocket(i, count, scroll).contains(center))
                                if (bounds.contains(center))
                                    assertTrue(tray.contains(center, count))
                            }
                            assertFalse(
                                tray.contains(
                                    Offset(bounds.left - 10f * density, bounds.center.y),
                                    count,
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun movingTheOrganiserMovesItsContentsWithIt() {
        val home = Tray(Size(800f, 600f), TrayDock.Bottom, 80f, 1f, lead = 60f)
        val shift = Offset(-150f, -300f)
        val moved =
            Tray(
                Size(800f, 600f),
                TrayDock.Bottom,
                80f,
                1f,
                lead = 60f,
                at = home.rackOrigin(3) + shift,
            )
        for (i in 0 until 3) {
            // A part goes back to the drawer where the organiser is now, not where it used to be.
            assertEquals(home.slotCenter(i, 3, 0f) + shift, moved.slotCenter(i, 3, 0f))
            assertEquals(i, moved.slotAt(home.slotCenter(i, 3, 0f) + shift, 3, 0f))
            assertFalse(moved.contains(home.slotCenter(i, 3, 0f), 3))
        }
    }

    @Test
    fun theOrganiserStaysWholeAndBelowTheTopBar() {
        val size = Size(800f, 600f)
        for (at in
            listOf(
                Offset(-500f, -500f),
                Offset(5000f, 5000f),
                Offset(-500f, 5000f),
                Offset(5000f, -500f),
                Offset(300f, 250f),
            )) {
            val tray = Tray(size, TrayDock.Bottom, 80f, 1f, lead = 60f, at = at)
            val rack = tray.rackBounds(4)
            assertTrue(rack.left >= 0f && rack.right <= size.width, "x kept on the bench for $at")
            assertTrue(
                rack.top >= 60f && rack.bottom <= size.height,
                "y kept below the top bar for $at",
            )
        }
    }

    @Test
    fun scrollRemainsBoundedAfterRotation() {
        val tray =
            Tray(Size(760f, 340f), TrayDock.End, 116f, 1f, lead = 100f, style = RackStyle.Mat)
        val limit = tray.maxScroll(12)
        assertTrue(limit > 0f)
        assertEquals(0f, tray.scrolled(0f, Offset(700f, 400f), Offset(700f, 200f), 12))
        assertEquals(limit, tray.scrolled(limit, Offset(700f, 100f), Offset(700f, 200f), 12))
        assertEquals(tray.slotCenter(0, 1, 0f), tray.slotCenter(0, 1, limit))
    }

    @Test
    fun organiserStartsAlongTheBottomExceptOnAPhoneHeldSideways() {
        assertEquals(TrayDock.Bottom, trayDockFor(390.dp, 800.dp))
        assertEquals(TrayDock.End, trayDockFor(760.dp, 340.dp))
        assertEquals(TrayDock.Bottom, trayDockFor(1280.dp, 800.dp))
    }
}
