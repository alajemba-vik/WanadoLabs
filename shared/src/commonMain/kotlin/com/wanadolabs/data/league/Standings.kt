package com.wanadolabs.data.league

import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Places for one page of [entries], already sorted best first by the query, continuing from [after]
 * (null on the first page). Equal results, as [scoreOf] gives them, share a place and the next
 * place skips (1, 1, 3), across pages too, so ties are shown honestly rather than broken by the
 * order Firestore happened to return. The same rule as the foundation's `standingPlaces`, which
 * places one whole list.
 */
internal fun <T> placed(
    entries: List<T>,
    scoreOf: (T) -> Any,
    after: StandingsCursor?,
): List<Standing<T>> {
    var lastScore = after?.lastScore
    var lastPlace = after?.lastPlace ?: 0
    var counted = after?.counted ?: 0
    return entries.map { entry ->
        val score = scoreOf(entry)
        counted++
        val place = if (score == lastScore) lastPlace else counted
        lastScore = score
        lastPlace = place
        Standing(place, entry)
    }
}

/** A page of standings for [entries], with a cursor after them when [next] says there is more. */
internal fun <T> standingsPage(
    entries: List<T>,
    scoreOf: (T) -> Any,
    after: StandingsCursor?,
    next: PageCursor?,
): StandingsPage<T> {
    val standings = placed(entries, scoreOf, after)
    val last = standings.lastOrNull()
    val cursor =
        if (next == null || last == null) null
        else
            StandingsCursor(
                page = next,
                lastScore = scoreOf(last.entry),
                lastPlace = last.place,
                counted = (after?.counted ?: 0) + standings.size,
            )
    return StandingsPage(standings, cursor)
}
