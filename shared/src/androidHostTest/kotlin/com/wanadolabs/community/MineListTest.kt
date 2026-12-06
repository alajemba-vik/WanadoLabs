package com.wanadolabs.community

import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.ui.screens.library.MineStatus
import com.wanadolabs.ui.screens.library.mineEntries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Library's Mine tab: each lab once, with where it stands. */
class MineListTest {
    private fun userLab(id: String, json: String = CommunityFixtures.SPEC, updatedAt: Long = 1) =
        UserLab(id, "Lab $id", "electronics", "build", json, updatedAt)

    private fun publication(
        status: PublicationStatus = PublicationStatus.PUBLISHED,
        visibility: LabVisibility = LabVisibility.PUBLIC,
        source: String = "private1",
    ) =
        CommunityFixtures.lab(status, visibility)
            .copy(sourceLabId = source)
            .toPublication(CommunityFixtures.LAB)

    @Test
    fun aSharedLabIsListedOnceWithItsPublicationsStatus() {
        val entries = mineEntries(listOf(userLab("private1")), listOf(publication()))
        assertEquals(1, entries.size)
        assertEquals(MineStatus.PUBLISHED, entries.single().status)
        assertFalse(entries.single().olderVersionShared)
    }

    @Test
    fun aLabNeverSharedIsADraft() {
        val entry = mineEntries(listOf(userLab("private2")), emptyList()).single()
        assertEquals(MineStatus.DRAFT, entry.status)
        assertNull(entry.publication)
    }

    @Test
    fun changesSavedSinceSharingMeanOthersSeeAnOlderVersion() {
        val changed = userLab("private1", json = """{"id": "user/series", "title": "New"}""")
        assertTrue(mineEntries(listOf(changed), listOf(publication())).single().olderVersionShared)
    }

    @Test
    fun statusesReadAsTheAuthorSeesThem() {
        fun statusOf(status: PublicationStatus, visibility: LabVisibility) =
            mineEntries(listOf(userLab("private1")), listOf(publication(status, visibility)))
                .single()
                .status
        assertEquals(
            MineStatus.LINK_ONLY,
            statusOf(PublicationStatus.DRAFT, LabVisibility.UNLISTED),
        )
        assertEquals(
            MineStatus.IN_REVIEW,
            statusOf(PublicationStatus.PENDING_MODERATION, LabVisibility.PUBLIC),
        )
        assertEquals(
            MineStatus.WITHDRAWN,
            statusOf(PublicationStatus.WITHDRAWN, LabVisibility.PRIVATE),
        )
    }

    @Test
    fun aPublicationWhoseLabWasDeletedStillShowsAfterTheLabs() {
        val entries =
            mineEntries(
                listOf(userLab("private2")),
                listOf(publication(source = "gone")),
            )
        assertEquals(listOf("private2", CommunityFixtures.LAB), entries.map { it.id })
        assertNull(entries.last().lab)
    }
}
