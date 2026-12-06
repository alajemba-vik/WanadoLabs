package com.wanadolabs.ui.screens

import com.wanadolabs.ui.components.UiText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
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
    private var running: Job? = null
    private var runningQuietly = false

    /**
     * Runs [action] unless another is running. A [quiet] run refreshes a page that already shows
     * what it read before, as apps do when you come back to a page: the page keeps its content (and
     * its place) with no loading state, the new reading replaces it when it arrives, and a failure
     * leaves the earlier reading in place instead of a problem. Something the learner does while a
     * quiet run is reading stops that run and goes ahead, so a refresh never swallows a tap.
     */
    fun run(quiet: Boolean = false, action: suspend () -> Unit) {
        if (running != null) {
            if (quiet || !runningQuietly) return
            running?.cancel()
        }
        runningQuietly = quiet
        if (!quiet) {
            onBusy(true)
            onProblem(null)
        }
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (!quiet) onProblem(UiText.of(error, Res.string.social_error))
                } finally {
                    // A quiet run stopped for a tap leaves the state to the run that replaced it.
                    if (running === coroutineContext[Job]) {
                        running = null
                        runningQuietly = false
                        if (!quiet) onBusy(false)
                    }
                }
            }
        running = job
        job.start()
    }
}
