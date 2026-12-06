package com.wanadolabs

import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The electronics safety lab ends with the battery off, and its power status says so: a snap lifted
 * and dropped back on the battery doesn't finish it on the moment it was off.
 */
class SafetyLabEndTest {
    private val lab = parseLab(TestPacks.current("electronics-p0", "labs/00.json"))
    private val version = lab.versions.first()
    private val hand =
        BenchHand(
            lab,
            ElectronicsField,
            ElectronicsRenderer,
            parseJson(TestPacks.current("core", "fields/electronics/reactions.json"))
                .members
                .mapValues { it.value.str() },
            version,
        )

    @Test
    fun aSnapPutBackOnTheBatteryDoesNotFinishTheLab() {
        // Everything up to the last step: the LED is tested with the battery on.
        assertNull(hand.play(version.solution, version.solution.size - 1))
        assertNull(hand.liftAndReturn("conn", "cap"))
        assertFalse(hand.session.ui.completed)
        assertEquals(SupplyState.CONNECTED, hand.session.ui.power?.state)

        assertNull(hand.play(version.solution.takeLast(1)))
        assertTrue(hand.session.ui.completed)
        assertEquals(SupplyState.ISOLATED, hand.session.ui.power?.state)
        assertNull(hand.session.ui.safetyProblem)
    }
}
