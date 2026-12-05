package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.ui.screens.lab.Workspace
import com.wanadolabs.ui.screens.lab.workspaceShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceTest {
    private val prefs = PreferencesManager(MapSettings())

    private fun newWorkspace() = Workspace(prefs)

    @Test
    fun eachPanelKeepsItsOwnPlace() {
        val workspace =
            newWorkspace().apply {
                use("test-independent", 2f)
                reset()
            }
        workspace.trayAt = Offset(100f, 200f)
        workspace.trayScale = 1.4f
        workspace.guidePin = Offset(40f, 60f)
        // Moving and resizing the guide leaves the organiser and the reading exactly where they
        // were.
        workspace.guidePin = Offset(400f, 300f)
        workspace.guideSize = DpSize(320.dp, 240.dp)
        assertEquals(Offset(100f, 200f), workspace.trayAt)
        assertEquals(1.4f, workspace.trayScale)
        assertEquals(Offset.Zero, workspace.readoutShift)
        workspace.reset()
    }

    @Test
    fun arrangementsAreSavedPerShapeOfScreenAndRestored() {
        val workspace = newWorkspace()
        workspace.use("test-upright", 2f)
        workspace.reset()
        workspace.trayAt = Offset(100f, 200f)
        workspace.guideSize = DpSize(300.dp, 200.dp)
        workspace.readoutScale = 1.5f
        workspace.save()
        workspace.use("test-sideways", 2f)
        workspace.reset()
        assertNull(workspace.trayAt)
        workspace.guidePin = Offset(10f, 20f)
        workspace.save()

        val again = newWorkspace()
        again.use("test-upright", 2f)
        assertEquals(Offset(100f, 200f), again.trayAt)
        assertEquals(DpSize(300.dp, 200.dp), again.guideSize)
        assertEquals(1.5f, again.readoutScale)
        assertNull(again.guidePin)
        // Saved in dp: a screen with another density gets the same physical place.
        again.use("test-upright", 3f)
        assertEquals(Offset(150f, 300f), again.trayAt)
        again.reset()
        again.use("test-sideways", 2f)
        assertEquals(Offset(10f, 20f), again.guidePin)
        again.reset()
    }

    @Test
    fun resetPutsEveryPanelHome() {
        val workspace = newWorkspace().apply { use("test-reset", 1f) }
        workspace.trayAt = Offset(1f, 2f)
        workspace.readoutShift = Offset(3f, 4f)
        workspace.guidePin = Offset(5f, 6f)
        workspace.trayScale = 1.2f
        assertTrue(workspace.moved)
        workspace.reset()
        assertFalse(workspace.moved)
        assertFalse(newWorkspace().apply { use("test-reset", 1f) }.moved)
    }

    @Test
    fun shapesOfScreen() {
        assertEquals("upright", workspaceShape(390.dp, 800.dp))
        assertEquals("sideways", workspaceShape(800.dp, 390.dp))
        assertEquals("wide", workspaceShape(1280.dp, 800.dp))
    }
}
