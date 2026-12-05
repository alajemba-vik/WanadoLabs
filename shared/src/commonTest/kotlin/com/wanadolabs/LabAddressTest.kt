package com.wanadolabs

import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.navigation.NavDestinations.Lab
import kotlin.test.Test
import kotlin.test.assertEquals

class LabAddressTest {
    @Test
    fun aLabsAddressReadsCleanlyAndLeadsBackToIt() {
        assertEquals("electronics-p1-05", Lab.address("electronics/p1/05"))
        for (id in
            listOf(
                "electronics/p1/05",
                "hardware/p3/11",
                USER_LAB_PREFIX + "studio-draft",
                USER_LAB_PREFIX + "aB3xY",
            )) {
            assertEquals(id, Lab.idFromAddress(Lab.address(id)))
            // An id passed straight through (an in-app link) is left alone.
            assertEquals(id, Lab.idFromAddress(id))
        }
    }
}
