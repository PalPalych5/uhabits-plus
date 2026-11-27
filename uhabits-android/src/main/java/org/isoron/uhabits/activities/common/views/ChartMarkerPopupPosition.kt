/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

internal data class ChartMarkerSelection<T>(val marker: T, val touch: Offset)

/** Prefer the space above the finger, then either side, then below it. */
internal fun chartMarkerPopupPosition(
    available: IntRect,
    popupSize: IntSize,
    anchor: IntOffset,
    touch: IntOffset,
    fingerRadius: Int
): IntOffset {
    val finger = IntRect(
        touch.x - fingerRadius, touch.y - fingerRadius,
        touch.x + fingerRadius, touch.y + fingerRadius
    )
    val width = popupSize.width
    val height = popupSize.height
    val maxX = (available.right - width).coerceAtLeast(available.left)
    val maxY = (available.bottom - height).coerceAtLeast(available.top)
    val centeredX = anchor.x - width / 2
    val centeredY = anchor.y - height / 2
    val left = IntOffset(finger.left - width, centeredY)
    val right = IntOffset(finger.right, centeredY)
    val leftSpace = finger.left - available.left
    val rightSpace = available.right - finger.right
    val candidates = listOf(
        IntOffset(centeredX, finger.top - height),
        if (leftSpace >= rightSpace) left else right,
        if (leftSpace >= rightSpace) right else left,
        IntOffset(centeredX, finger.bottom),
        // If the finger cannot be avoided, a corner can expose more of the popup.
        IntOffset(available.left, available.top),
        IntOffset(maxX, available.top),
        IntOffset(available.left, maxY),
        IntOffset(maxX, maxY)
    )
    return candidates.map { position ->
        IntOffset(position.x.coerceIn(available.left, maxX), position.y.coerceIn(available.top, maxY))
    }.minBy { position ->
        val overlapWidth = (minOf(position.x + width, finger.right) - maxOf(position.x, finger.left)).coerceAtLeast(0)
        val overlapHeight = (minOf(position.y + height, finger.bottom) - maxOf(position.y, finger.top)).coerceAtLeast(0)
        overlapWidth.toLong() * overlapHeight
    }
}
