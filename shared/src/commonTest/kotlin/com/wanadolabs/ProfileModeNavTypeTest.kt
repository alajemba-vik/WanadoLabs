package com.wanadolabs

import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.navigation.ProfileModeNavType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProfileModeNavTypeTest {
    @Test
    fun modesReadAsTheirWebAddressNames() {
        assertEquals("signup", ProfileModeNavType.serializeAsValue(ProfileMode.SIGN_UP))
        assertEquals("signin", ProfileModeNavType.serializeAsValue(ProfileMode.SIGN_IN))
        // Addresses shared before the route carried the enum still open the same form.
        assertEquals(ProfileMode.SIGN_UP, ProfileModeNavType.parseValue("signup"))
        ProfileMode.entries.forEach {
            assertEquals(it, ProfileModeNavType.parseValue(ProfileModeNavType.serializeAsValue(it)))
        }
    }

    @Test
    fun anUnknownModeIsRejected() {
        assertFailsWith<IllegalArgumentException> { ProfileModeNavType.parseValue("admin") }
    }
}
