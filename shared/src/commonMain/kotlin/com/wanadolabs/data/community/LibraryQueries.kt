package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order

/**
 * The queries behind the community library's lists. Each one matches an index in
 * firebase/firestore.indexes.json, and each list query of public labs filters on `visibility ==
 * public` itself, which is what lets the rules allow it.
 */
internal object LibraryQueries {
    // Field paths as stored (CommunityLabDocument).
    const val VISIBILITY = "visibility"
    const val AUTHOR = "authorId"
    const val STATUS = "status"
    const val WORKSHOP = "listing.workshop"
    const val KEYWORDS = "listing.keywords"
    const val PUBLISHED_AT = "publishedAt"
    const val UPDATED_AT = "updatedAt"
    const val LIKES = "stats.likes"
    const val SAVED_AT = "savedAt"

    private val newestFirst = Order(PUBLISHED_AT, Direction.DESCENDING)

    private val isPublic =
        Filter(
            VISIBILITY,
            Operator.EQUAL,
            LabVisibility.serializer().storedName(LabVisibility.PUBLIC),
        )

    /**
     * The query for [shelf], or null for a search with no word to search by. A search asks for one
     * word ([Keywords.queryWord]); the caller narrows the page by the others.
     */
    fun of(shelf: LibraryShelf): FirestoreQuery? =
        when (shelf) {
            is LibraryShelf.Recent -> publicLabs(workshopFilter(shelf.workshop), newestFirst)
            is LibraryShelf.Popular ->
                publicLabs(workshopFilter(shelf.workshop), Order(LIKES, Direction.DESCENDING))
            is LibraryShelf.Search ->
                Keywords.queryWord(shelf.text)?.let { word ->
                    publicLabs(listOf(Filter(KEYWORDS, Operator.ARRAY_CONTAINS, word)), newestFirst)
                }
            is LibraryShelf.ByCreator ->
                publicLabs(listOf(Filter(AUTHOR, Operator.EQUAL, shelf.authorId)), newestFirst)
        }

    /** The newest [limit] public labs of [authorId], for their creator summary. */
    fun creatorLabs(authorId: String, limit: Int): FirestoreQuery =
        publicLabs(listOf(Filter(AUTHOR, Operator.EQUAL, authorId)), newestFirst)
            .copy(limit = limit)

    /** Every lab [authorId] shared, most recently changed first: their own list, any state. */
    fun authorLabs(authorId: String): FirestoreQuery =
        FirestoreQuery(
            CommunityPaths.LABS,
            filters = listOf(Filter(AUTHOR, Operator.EQUAL, authorId)),
            orderBy = listOf(Order(UPDATED_AT, Direction.DESCENDING)),
        )

    /** Labs waiting for a moderator, oldest first, so none waits forever. */
    fun moderationQueue(): FirestoreQuery =
        FirestoreQuery(
            CommunityPaths.LABS,
            filters =
                listOf(
                    Filter(
                        STATUS,
                        Operator.EQUAL,
                        PublicationStatus.serializer()
                            .storedName(PublicationStatus.PENDING_MODERATION),
                    )
                ),
            orderBy = listOf(Order(UPDATED_AT)),
        )

    /** The labs [uid] saved, newest first. */
    fun saved(uid: String): FirestoreQuery =
        FirestoreQuery(
            CommunityPaths.SAVED,
            parent = CommunityPaths.userParent(uid),
            orderBy = listOf(Order(SAVED_AT, Direction.DESCENDING)),
        )

    private fun workshopFilter(workshop: CommunityWorkshop?): List<Filter> =
        listOfNotNull(
            workshop?.let {
                Filter(WORKSHOP, Operator.EQUAL, CommunityWorkshop.serializer().storedName(it))
            }
        )

    private fun publicLabs(filters: List<Filter>, order: Order) =
        FirestoreQuery(
            CommunityPaths.LABS,
            filters = listOf(isPublic) + filters,
            orderBy = listOf(order),
        )
}
