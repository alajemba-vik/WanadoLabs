package com.wanadolabs.ui.mascot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path

/**
 * One of Puff-Puff's eyes in a face of the sprite sheet: its [outline], which the moving iris is
 * clipped to, and the box round it that the lids close over, meeting at the [seam].
 */
internal class Eye(points: List<Offset>) {
    val left = points.minOf { it.x } - LID_MARGIN
    val right = points.maxOf { it.x } + LID_MARGIN
    val top = points.minOf { it.y } - LID_MARGIN
    val bottom = points.maxOf { it.y } + LID_MARGIN
    val middle = (left + right) / 2f
    /** Where the lids meet: a little below the middle, as the lower lid moves less. */
    val seam = (top + bottom) / 2f + SEAM_DROP
    val outline =
        Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
}

/** How far the lids reach past the eye's outline, so no white shows round a closed eye. */
private const val LID_MARGIN = 4f

/** How far below the eye's middle the lids meet. */
private const val SEAM_DROP = 5f

/**
 * The outlines of [pose]'s eyes, left then right, traced round each eye in the sprite sheet's face
 * cell, in its pixels. The cheering face has none: its eyes are closed in a smile.
 */
internal fun eyesOf(pose: PuffPose): List<Eye> =
    when (pose) {
        PuffPose.Calm ->
            listOf(
                Eye(
                    listOf(
                        Offset(92f, 161f),
                        Offset(94f, 149f),
                        Offset(100f, 141f),
                        Offset(108f, 136f),
                        Offset(117f, 134f),
                        Offset(125f, 136f),
                        Offset(133f, 141f),
                        Offset(139f, 150f),
                        Offset(141f, 160f),
                        Offset(140f, 171f),
                        Offset(137f, 182f),
                        Offset(132f, 189f),
                        Offset(125f, 193f),
                        Offset(118f, 193f),
                        Offset(110f, 189f),
                        Offset(100f, 187f),
                        Offset(95f, 181f),
                        Offset(92f, 173f),
                    ),
                ),
                Eye(
                    listOf(
                        Offset(196f, 163f),
                        Offset(198f, 151f),
                        Offset(204f, 143f),
                        Offset(213f, 139f),
                        Offset(222f, 137f),
                        Offset(231f, 139f),
                        Offset(241f, 146f),
                        Offset(247f, 156f),
                        Offset(250f, 169f),
                        Offset(248f, 181f),
                        Offset(243f, 190f),
                        Offset(235f, 195f),
                        Offset(225f, 198f),
                        Offset(216f, 197f),
                        Offset(208f, 192f),
                        Offset(202f, 185f),
                        Offset(198f, 177f),
                    ),
                ),
            )
        PuffPose.Focus ->
            listOf(
                Eye(
                    listOf(
                        Offset(88f, 164f),
                        Offset(90f, 152f),
                        Offset(95f, 143f),
                        Offset(101f, 140f),
                        Offset(109f, 143f),
                        Offset(121f, 148f),
                        Offset(135f, 151f),
                        Offset(136f, 161f),
                        Offset(134f, 173f),
                        Offset(130f, 185f),
                        Offset(124f, 191f),
                        Offset(116f, 195f),
                        Offset(106f, 193f),
                        Offset(97f, 188f),
                        Offset(91f, 180f),
                        Offset(88f, 173f),
                    ),
                ),
                Eye(
                    listOf(
                        Offset(181f, 168f),
                        Offset(183f, 157f),
                        Offset(189f, 151f),
                        Offset(204f, 148f),
                        Offset(219f, 144f),
                        Offset(229f, 143f),
                        Offset(235f, 149f),
                        Offset(238f, 160f),
                        Offset(238f, 173f),
                        Offset(235f, 185f),
                        Offset(229f, 193f),
                        Offset(220f, 199f),
                        Offset(211f, 200f),
                        Offset(201f, 197f),
                        Offset(192f, 191f),
                        Offset(186f, 182f),
                        Offset(183f, 175f),
                    ),
                ),
            )
        PuffPose.Concern ->
            listOf(
                Eye(
                    listOf(
                        Offset(88f, 163f),
                        Offset(90f, 151f),
                        Offset(96f, 142f),
                        Offset(103f, 138f),
                        Offset(110f, 135f),
                        Offset(119f, 136f),
                        Offset(128f, 141f),
                        Offset(135f, 149f),
                        Offset(137f, 159f),
                        Offset(136f, 173f),
                        Offset(132f, 184f),
                        Offset(125f, 191f),
                        Offset(118f, 195f),
                        Offset(109f, 192f),
                        Offset(100f, 187f),
                        Offset(94f, 181f),
                        Offset(89f, 173f),
                    ),
                ),
                Eye(
                    listOf(
                        Offset(190f, 167f),
                        Offset(192f, 154f),
                        Offset(198f, 144f),
                        Offset(206f, 141f),
                        Offset(215f, 141f),
                        Offset(225f, 145f),
                        Offset(232f, 151f),
                        Offset(240f, 162f),
                        Offset(244f, 172f),
                        Offset(242f, 184f),
                        Offset(237f, 191f),
                        Offset(229f, 197f),
                        Offset(218f, 199f),
                        Offset(208f, 198f),
                        Offset(201f, 194f),
                        Offset(195f, 187f),
                        Offset(191f, 178f),
                    ),
                ),
            )
        PuffPose.Cheer -> emptyList()
    }
