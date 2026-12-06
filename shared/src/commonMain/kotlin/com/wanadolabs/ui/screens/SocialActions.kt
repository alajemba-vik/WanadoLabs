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

    /** Runs [action] unless another is running. */
    fun run(action: suspend () -> Unit) {
        if (running) return
        running = true
        onBusy(true)
        onProblem(null)
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onProblem(UiText.of(error, Res.string.social_error))
            } finally {
                running = false
                onBusy(false)
            }
        }
    }
}
