package com.wanadolabs.ui.screens.home

import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.labId
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository

/** The learner's stars as Home and Profile show them. */
data class ProgressSummary(
    /** Stars for catalog labs and the learner's own labs, for every tile. */
    val stars: LabProgress = LabProgress(),
    /** Catalog labs only: the learning journey in the progress card. */
    val journey: LabProgress = LabProgress(),
    /** How many labs the catalog has. */
    val totalLabs: Int = 0,
)

/**
 * Reads the learner's progress again. Their own labs earn stars too, shown on their tiles, but
 * don't count towards the journey or the catalog total.
 */
fun ProgressRepository.summary(
    content: ContentRepository,
    userLabs: UserLabsRepository,
): ProgressSummary {
    val catalogIds = content.catalog?.labs.orEmpty().map { it.id }
    val ownIds = userLabs.labs.map { it.labId }
    return ProgressSummary(
        stars = snapshot(catalogIds + ownIds),
        journey = snapshot(catalogIds),
        totalLabs = catalogIds.size,
    )
}
