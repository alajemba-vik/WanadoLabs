package com.wanadolabs.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import kotlin.time.Duration.Companion.milliseconds

/**
 * How a phone turns to the next page: the new page pushes in from the right while the old one
 * drifts a little to the left, and going back runs the same move in reverse. Page navigation uses
 * it, and so does anything inside a page that should read as turning a page (the account form's
 * Create account / Sign in switch), so both move exactly alike. These always play: callers show the
 * still version themselves when [Motion.reduced] is on.
 */
object PageSlide {
    /**
     * Fast enough to feel responsive beside real work, slow enough to show where a page came from.
     */
    val DURATION = 280.milliseconds

    /**
     * The covered page moves 1/[DRIFT_DIVISOR] of its width: a hint of depth, not a second slide.
     */
    private const val DRIFT_DIVISOR = 4

    /** Drawn under the content that is leaving, so a page going back slides off over it. */
    private const val UNDER = -1f

    /** The timing of every page move, including a lab rising from below. */
    val move: TweenSpec<IntOffset> = tweenOver(DURATION)

    val forwardEnter: EnterTransition = slideInHorizontally(move) { it }
    val forwardExit: ExitTransition = slideOutHorizontally(move) { -it / DRIFT_DIVISOR }
    val backEnter: EnterTransition = slideInHorizontally(move) { -it / DRIFT_DIVISOR }
    val backExit: ExitTransition = slideOutHorizontally(move) { it }

    /**
     * Content giving way to its neighbour fades as it slides, so the two never sit side by side in
     * full: under a switch, and between the phone capsule's pages.
     */
    val fadeLeaving: ExitTransition = fadeOut(tweenOver(DURATION))

    /**
     * The same move for an `AnimatedContent`. Going back, the content that leaves stays on top as
     * it slides away, the way navigation stacks a page that is popped.
     */
    fun transform(forward: Boolean): ContentTransform =
        if (forward) forwardEnter togetherWith forwardExit
        else ContentTransform(backEnter, backExit, targetContentZIndex = UNDER)
}

/**
 * Content under a switch (the account form's Sign in / Create account, the Library's Explore, Mine
 * and Saved) turning to another choice: the page slide, with the content leaving also fading, since
 * the two overlap as they pass. The page around the switch stays still. Cuts straight across when
 * [Motion.reduced] is on.
 */
fun AnimatedContentTransitionScope<*>.switchContent(forward: Boolean): ContentTransform =
    if (Motion.reduced)
        (EnterTransition.None togetherWith ExitTransition.None).using(
            SizeTransform { _, _ -> snap() }
        )
    else
        PageSlide.transform(forward).let {
            ContentTransform(
                    it.targetContentEnter,
                    it.initialContentExit + PageSlide.fadeLeaving,
                    it.targetContentZIndex,
                )
                .using(SizeTransform { _, _ -> tweenOver(PageSlide.DURATION) })
        }
