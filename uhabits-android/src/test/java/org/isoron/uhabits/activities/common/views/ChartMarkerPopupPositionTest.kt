/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMarkerPopupPositionTest {
    private val screen = IntRect(0, 24, 320, 616)
    private val radius = 28

    @Test
    fun placesPopupAboveActualTouchAndCentersItOnMarker() {
        val anchor = IntOffset(175, 315)
        val touch = IntOffset(160, 300)
        val size = IntSize(130, 54)
        assertEquals(IntOffset(110, 218), chartMarkerPopupPosition(screen, size, anchor, touch, radius))
    }

    @Test
    fun usesSideNearTopAndSwitchesSidesAtOppositeEdge() {
        val size = IntSize(90, 48)
        val left = IntOffset(8, 36)
        val right = IntOffset(312, 36)
        assertEquals(IntOffset(36, 24), chartMarkerPopupPosition(screen, size, left, left, radius))
        assertEquals(IntOffset(194, 24), chartMarkerPopupPosition(screen, size, right, right, radius))
    }

    @Test
    fun usesBottomForWidePopupNearTop() {
        val touch = IntOffset(160, 39)
        val size = IntSize(280, 112)
        assertEquals(IntOffset(20, 67), chartMarkerPopupPosition(screen, size, touch, touch, radius))
    }

    @Test
    fun clampsUpperPlacementAtBottomAndHorizontalEdges() {
        val size = IntSize(180, 80)
        val bottomRight = IntOffset(317, 606)
        val bottomLeft = IntOffset(3, 606)
        assertEquals(IntOffset(140, 498), chartMarkerPopupPosition(screen, size, bottomRight, bottomRight, radius))
        assertEquals(IntOffset(0, 498), chartMarkerPopupPosition(screen, size, bottomLeft, bottomLeft, radius))
    }

    @Test
    fun avoidsFingerWheneverAClippedWindowCanFitThePopupOutsideTheZone() {
        val available = IntRect(13, 26, 113, 110)
        for (width in listOf(24, 50, 90, 100)) {
            for (height in listOf(16, 28, 68, 84)) {
                val size = IntSize(width, height)
                for (x in 15..111 step 12) {
                    for (y in 27..107 step 10) {
                        val touch = IntOffset(x, y)
                        val position = chartMarkerPopupPosition(available, size, touch, touch, radius)
                        val popup = IntRect(position, size)
                        assertTrue(popup.left >= available.left && popup.right <= available.right)
                        assertTrue(popup.top >= available.top && popup.bottom <= available.bottom)
                        val canAvoid = y - radius - available.top >= height ||
                            available.bottom - y - radius >= height ||
                            x - radius - available.left >= width ||
                            available.right - x - radius >= width
                        val overlaps = popup.left < x + radius && popup.right > x - radius &&
                            popup.top < y + radius && popup.bottom > y - radius
                        assertTrue("Touch $touch, popup $popup", !canAvoid || !overlaps)
                    }
                }
            }
        }
    }

    @Test
    fun choosesLeastOccludedCornerWhenEveryPositionIntersectsTheFinger() {
        val available = IntRect(0, 0, 90, 90)
        val touch = IntOffset(40, 40)
        assertEquals(
            IntOffset(20, 20),
            chartMarkerPopupPosition(available, IntSize(70, 70), touch, touch, radius)
        )
    }
}
