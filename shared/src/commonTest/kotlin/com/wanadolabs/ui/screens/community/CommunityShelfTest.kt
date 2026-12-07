package com.wanadolabs.ui.screens.community

import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LibraryShelf
import kotlin.test.Test
import kotlin.test.assertEquals

class CommunityShelfTest {
    @Test
    fun disciplineAndOrderAreIndependent() {
        val categories =
            listOf(
                CommunityFilter.ALL to null,
                CommunityFilter.ELECTRONICS to CommunityWorkshop.ELECTRONICS,
                CommunityFilter.HARDWARE to CommunityWorkshop.HARDWARE,
            )
        categories.forEach { (filter, workshop) ->
            assertEquals(
                LibraryShelf.Recent(workshop),
                CommunityUiState(filter = filter, sort = CommunitySort.RECENT).shelf(),
            )
            assertEquals(
                LibraryShelf.Popular(workshop),
                CommunityUiState(filter = filter, sort = CommunitySort.POPULAR).shelf(),
            )
        }
    }

    @Test
    fun globalSearchRetainsBrowsePreferences() {
        val state =
            CommunityUiState(
                filter = CommunityFilter.HARDWARE,
                sort = CommunitySort.POPULAR,
                query = "  cooling  ",
            )
        assertEquals(LibraryShelf.Search("cooling"), state.shelf())
        assertEquals(
            LibraryShelf.Popular(CommunityWorkshop.HARDWARE),
            state.copy(query = "").shelf(),
        )
    }
}
