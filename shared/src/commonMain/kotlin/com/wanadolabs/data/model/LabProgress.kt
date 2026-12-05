package com.wanadolabs.data.model

/** What the learner has done so far: stars for each lab they finished, and their daily streak. */
data class LabProgress(val starsByLab: Map<String, Int> = emptyMap(), val streak: Int = 0) {
    fun stars(labId: String): Int = starsByLab[labId] ?: 0

    fun completed(labId: String): Boolean = stars(labId) > 0

    fun doneIn(labs: List<LabInfo>): Int = labs.count { completed(it.id) }

    val labsDone: Int
        get() = starsByLab.values.count { it > 0 }

    val totalStars: Int
        get() = starsByLab.values.sum()

    val xp: Int
        get() = totalStars * XP_PER_STAR

    companion object {
        /** Experience points are stars, scaled up so progress feels bigger. */
        const val XP_PER_STAR = 10
    }
}
