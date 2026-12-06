package com.wanadolabs

import androidx.compose.ui.geometry.Size
import com.wanadolabs.ui.bench.Tray
import com.wanadolabs.ui.bench.TrayDock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fix 41: a tray with more drawers than fit says so on the side where they are, and pages. */
class TrayPagerTest {
    private val tray = Tray(Size(800f, 600f), TrayDock.Bottom, thickness = 120f, dp = 1f)

    @Test
    fun theButtonsShowOnlyOnASideWithMore() {
        val count = 20
        assertTrue(tray.maxScroll(count) > 0f)
        assertEquals(true, tray.pagerAt(tray.pager(count, forward = true), count, 0f))
        assertNull(tray.pagerAt(tray.pager(count, forward = false), count, 0f))
        val end = tray.maxScroll(count)
        assertNull(tray.pagerAt(tray.pager(count, forward = true), count, end))
        assertEquals(false, tray.pagerAt(tray.pager(count, forward = false), count, end))
    }

    @Test
    fun aTrayThatFitsHasNoButtons() {
        assertNull(tray.pagerAt(tray.pager(2, forward = true), 2, 0f))
        assertNull(tray.pagerAt(tray.pager(2, forward = false), 2, 0f))
    }
}
