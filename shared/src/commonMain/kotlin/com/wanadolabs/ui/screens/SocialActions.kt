package com.wanadolabs.ui.screens

import com.wanadolabs.ui.components.UiText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

/**
 * Runs a social page's reads and writes one at a time. While one runs the page is busy ([onBusy]);
 * a failure reaches the page as words ([onProblem]), and a new action clears the last failure. An
 * action asked for while another runs is ignored, so a double tap writes once.
 */
internal class SocialActions(
    private val scope: CoroutineScope,
    private val onBusy: (Boolean) -> Unit,
    private val onProblem: (UiText?) -> Unit,
) {
    private var running = false

    /**
     * Runs [action] unless another is running. A [quiet] run refreshes a page that already shows
     * what it read before, as apps do when you come back to a page: the page keeps its content (and
     * its place) with no loading state, the new reading replaces it when it arrives, and a failure
     * leaves the earlier reading in place instead of a problem.
     */
    fun run(quiet: Boolean = false, action: suspend () -> Unit) {
        if (running) return
        running = true
        if (!quiet) {
            onBusy(true)
            onProblem(null)
        }
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!quiet) onProblem(UiText.of(error, Res.string.social_error))
            } finally {
                running = false
                if (!quiet) onBusy(false)
            }
        }
    }
}
