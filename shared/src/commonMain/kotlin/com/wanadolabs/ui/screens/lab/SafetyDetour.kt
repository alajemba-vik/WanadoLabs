package com.wanadolabs.ui.screens.lab

import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.WorkshopInfo

/**
 * The safety lab a lab offers when the bench refuses an unsafe change: [workshop]'s, while it isn't
 * done. Nothing is offered in the safety lab itself, in a lab played for others ([request] isn't
 * ordinary: a challenge's clock keeps running), or when the catalog has no safety lab (a missing
 * one never blocks a lab).
 */
internal fun safetyLabToOffer(
    request: LabRequest,
    lab: LabInfo,
    workshop: WorkshopInfo?,
    safetyDone: Boolean,
): LabInfo? =
    if (request !is LabRequest.Ordinary || lab.induction || safetyDone) null
    else workshop?.safety?.labs?.singleOrNull()

/**
 * Where a safety lab leads once done: back to the lab it was taken from ([origin]); back to
 * [workshop] when it was already done before (a revisit from its card); else on to the workshop's
 * first lab.
 */
internal fun safetyLabFinish(
    origin: LabOrigin,
    doneBefore: Boolean,
    workshop: WorkshopInfo?,
): LabFinish =
    when {
        origin == LabOrigin.LAB -> LabFinish.BackToLab
        doneBefore -> LabFinish.BackToWorkshop
        else ->
            workshop?.labs?.minByOrNull { it.order }?.let { LabFinish.NextLab(it) }
                ?: LabFinish.BackToWorkshop
    }
