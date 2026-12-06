package com.wanadolabs.link

import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.link.PendingLinkStore
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.remote.firestore.DocumentIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Share links: the routes they build, what parses back, and the link kept through sign-in. */
class ShareLinkTest {
    private val token = DocumentIds.newToken()
    private val labId = DocumentIds.newDocumentId()

    @Test
    fun eachLinkBuildsItsRouteAndParsesBack() {
        val links =
            listOf(ShareLink.Challenge(token), ShareLink.League(token), ShareLink.Lab(labId))
        assertEquals(
            listOf(
                "https://wanadolabs.web.app/c/$token",
                "https://wanadolabs.web.app/l/$token",
                "https://wanadolabs.web.app/lab/$labId",
            ),
            links.map { it.url },
        )
        for (link in links) assertEquals(link, ShareLink.parse(link.url))
    }

    @Test
    fun aQueryAFragmentATrailingSlashOrAnotherHostStillParse() {
        val expected = ShareLink.Lab(labId)
        assertEquals(expected, ShareLink.parse("https://wanadolabs.web.app/lab/$labId/?ref=x"))
        assertEquals(expected, ShareLink.parse("  https://wanadolabs.web.app/lab/$labId#top "))
        assertEquals(expected, ShareLink.parse("http://localhost:8080/lab/$labId"))
    }

    @Test
    fun anythingElseIsNoLink() {
        listOf(
                "",
                "https://wanadolabs.web.app/",
                "https://wanadolabs.web.app/c/",
                "https://wanadolabs.web.app/c/short",
                // A lab id is not a token, nor the other way round.
                "https://wanadolabs.web.app/c/$labId",
                "https://wanadolabs.web.app/lab/$token",
                "https://wanadolabs.web.app/x/$token",
                "https://wanadolabs.web.app/c/$token/more",
                "https://wanadolabs.web.app/lab/${labId.dropLast(1)}*",
                "/c/$token",
            )
            .forEach { assertNull(ShareLink.parse(it), it) }
    }

    @Test
    fun thePendingLinkStaysUntilCleared() {
        val prefs = PreferencesManager(MapSettings())
        val store = PendingLinkStore(prefs)
        assertNull(store.pending)

        store.keep(ShareLink.Challenge(token))
        // A new store reads what the device kept, as after a restart during sign-in.
        assertEquals(ShareLink.Challenge(token), PendingLinkStore(prefs).pending)

        store.keep(ShareLink.Lab(labId))
        assertEquals(ShareLink.Lab(labId), store.pending)

        store.clear()
        assertNull(store.pending)
    }
}
