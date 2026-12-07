package com.wanadolabs

import com.wanadolabs.navigation.WebAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebAddressTest {
    @Test
    fun aPathNamesItsPage() {
        assertEquals("lab/electronics-p1-01", WebAddress.page("", "/lab/electronics-p1-01", ""))
        assertEquals("library", WebAddress.page("", "/library/", ""))
        assertEquals("workshop/electronics", WebAddress.page("", "/workshop/electronics", ""))
        assertEquals("profile?mode=signup", WebAddress.page("", "/profile", "?mode=signup"))
        assertEquals("", WebAddress.page("", "/", ""))
        assertEquals("", WebAddress.page("", "/index.html", ""))
    }

    @Test
    fun anOlderHashAddressStillNamesItsPage() {
        assertEquals("lab/electronics-p1-05", WebAddress.page("#lab/electronics-p1-05", "/", ""))
        assertEquals("library", WebAddress.page("#library", "/library-mine", ""))
        // A bare # is no address.
        assertEquals("library", WebAddress.page("#", "/library", ""))
    }

    @Test
    fun homeOpensNothingAndOtherPagesTryTheirRoutes() {
        assertTrue(WebAddress.isHome(""))
        assertTrue(WebAddress.isHome("home"))
        assertTrue(WebAddress.isHome("?utm_source=x"))
        assertFalse(WebAddress.isHome("library"))
        assertEquals(emptyList(), WebAddress.routes("home"))
        assertEquals(listOf("library"), WebAddress.routes("community"))
        assertEquals(listOf("library?x=1", "library"), WebAddress.routes("library?x=1"))
        assertEquals(listOf("lab/electronics-p1-01"), WebAddress.routes("lab/electronics-p1-01"))
    }

    @Test
    fun aReloadRebuildsThePagesBetweenHomeAndTheShownPage() {
        val state = "home\nworkshop/electronics\nlab/electronics%2Fp1%2F01"
        assertEquals(listOf("workshop/electronics"), WebAddress.beneath(state))
        assertEquals(emptyList(), WebAddress.beneath("home"))
        assertEquals(emptyList(), WebAddress.beneath("home\nlibrary"))
    }
}
