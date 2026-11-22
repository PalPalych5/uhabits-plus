/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.statistics.views

import org.isoron.uhabits.activities.statistics.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for DiscreteColumnBarChart exact 1:1 individual bucket touch target geometry,
 * non-overlapping >= 48dp hit bounds, dense vs sparse layout width computation, and accessibility invariants.
 */
class DiscreteColumnBarChartTest {

    private fun createDummyItems(count: Int, todayIndex: Int = -1): List<ChartColumnItem> {
        return (0 until count).map { i ->
            val day = i + 1
            ChartColumnItem(
                key = "day_$day",
                value = (day * 2).toLong(),
                formattedValue = "${day * 2}",
                label = "$day",
                isToday = (i == todayIndex),
                contentDescription = "Day $day: ${day * 2} tasks"
            )
        }
    }

    @Test
    fun exactBucketHitTargets_sparseMode_eachBucketHasSeparateNonOverlappingTargetWithAtLeast48dp() {
        val items = createDummyItems(7)
        val availableW = 420f
        val chartLeft = 30f
        val chartRight = 450f
        val height = 120f

        val bounds = computePureColumnBounds(
            itemCount = items.size,
            width = 480f,
            height = height,
            chartLeft = chartLeft,
            chartRight = chartRight
        )

        assertEquals("7 columns must produce exactly 7 1:1 hit target bounds", 7, bounds.size)
        bounds.forEachIndexed { i, rect ->
            assertTrue(
                "Column $i width (${rect.width}) must be >= 48px",
                rect.width >= 48f - 0.001f
            )
            assertEquals("Column $i height must match chart height", height, rect.height, 0.001f)
        }

        // Verify strictly non-overlapping contiguous bounds
        assertEquals("First column left must equal chartLeft", chartLeft, bounds.first().left, 0.001f)
        assertEquals("Last column right must equal chartRight", chartRight, bounds.last().right, 0.001f)

        for (i in 0 until bounds.size - 1) {
            assertEquals(
                "Adjacent columns must meet seamlessly with zero gap",
                bounds[i].right,
                bounds[i + 1].left,
                0.001f
            )
            assertTrue(
                "Adjacent columns must not overlap",
                bounds[i + 1].left >= bounds[i].right - 0.001f
            )
        }
    }

    @Test
    fun exactBucketHitTargets_denseModeMonth30Days_retainsExact1To1BucketsWithAtLeast48dpTarget() {
        val items = createDummyItems(30, todayIndex = 14)
        val minPitch = 48f
        val availableW = items.size * minPitch // 1440px
        val chartLeft = 40f
        val chartRight = chartLeft + availableW
        val height = 140f

        val bounds = computePureColumnBounds(
            itemCount = items.size,
            width = chartRight + 20f,
            height = height,
            chartLeft = chartLeft,
            chartRight = chartRight
        )

        assertEquals("All 30 buckets must retain their own exact 1:1 hit bounds without artificial grouping", 30, bounds.size)

        bounds.forEachIndexed { i, rect ->
            assertTrue(
                "Bucket $i touch target width (${rect.width}) must be >= 48px",
                rect.width >= 48f - 0.001f
            )
            assertEquals("Bucket $i height must match chart height", height, rect.height, 0.001f)
        }

        // Verify strictly non-overlapping contiguous bounds covering full chart area
        assertEquals("First column left must equal chartLeft", chartLeft, bounds.first().left, 0.001f)
        assertEquals("Last column right must equal chartRight", chartRight, bounds.last().right, 0.001f)

        for (i in 0 until bounds.size - 1) {
            assertEquals(
                "Column $i and ${i + 1} must meet seamlessly",
                bounds[i].right,
                bounds[i + 1].left,
                0.001f
            )
            assertTrue(
                "Column $i and ${i + 1} must have strictly non-overlapping bounds",
                bounds[i + 1].left >= bounds[i].right - 0.001f
            )
        }
    }

    @Test
    fun exactBucketHitTargets_month31Days_preservesIndividualSelectionForEveryDay() {
        val items = createDummyItems(31)
        val minPitch = 48f
        val chartLeft = 24f
        val chartRight = chartLeft + items.size * minPitch // 31 * 48 = 1488px
        val height = 150f

        val bounds = computePureColumnBounds(
            itemCount = items.size,
            width = chartRight + 24f,
            height = height,
            chartLeft = chartLeft,
            chartRight = chartRight
        )

        assertEquals("Every single day of 31-day month must have its own hit target", 31, bounds.size)
        bounds.forEachIndexed { i, rect ->
            assertTrue("Day ${i + 1} width must be >= 48px", rect.width >= 48f - 0.001f)
        }

        for (i in 0 until bounds.size - 1) {
            assertEquals(
                "Day ${i + 1} and ${i + 2} must not gap",
                bounds[i].right,
                bounds[i + 1].left,
                0.001f
            )
        }
    }

    @Test
    fun computeDesiredWidth_denseMode_enforcesMinimum48dpPitchToSupportHorizontalScrolling() {
        val itemCount = 30
        val minPitch = 48f
        val yAxisWidth = 40f
        val paddingLeft = 16
        val paddingRight = 16

        val desiredWidth = computeDesiredWidth(
            itemCount = itemCount,
            minPitch = minPitch,
            yAxisWidth = yAxisWidth,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight
        )

        val expectedMinWidth = (30 * 48) + 40 + 16 + 16 // 1512
        assertEquals(expectedMinWidth, desiredWidth)
        assertTrue(
            "Desired width must be large enough to trigger horizontal scrolling in viewport",
            desiredWidth >= 1440
        )
    }

    @Test
    fun computeDesiredWidth_sparseMode_allowsViewportExpansion() {
        val itemCount = 7
        val minPitch = 48f
        val yAxisWidth = 32f
        val paddingLeft = 12
        val paddingRight = 12

        val desiredWidth = computeDesiredWidth(
            itemCount = itemCount,
            minPitch = minPitch,
            yAxisWidth = yAxisWidth,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight
        )

        val expectedMinWidth = (7 * 48) + 32 + 12 + 12 // 336 + 56 = 392
        assertEquals(expectedMinWidth, desiredWidth)
    }

    @Test
    fun emptyItems_returnsEmptyBounds() {
        val bounds = computePureColumnBounds(
            itemCount = 0,
            width = 300f,
            height = 100f,
            chartLeft = 20f,
            chartRight = 280f
        )
        assertTrue("Empty items must produce empty bounds", bounds.isEmpty())
    }

    @Test
    fun singleItem_spansAvailableWidthWithAtLeast48dp() {
        val bounds = computePureColumnBounds(
            itemCount = 1,
            width = 200f,
            height = 100f,
            chartLeft = 20f,
            chartRight = 180f
        )
        assertEquals(1, bounds.size)
        val single = bounds.single()
        assertEquals(20f, single.left, 0.001f)
        assertEquals(180f, single.right, 0.001f)
        assertEquals(160f, single.width, 0.001f)
        assertTrue("Single item width must be >= 48px", single.width >= 48f)
    }

    // -------------------------------------------------------------------------
    // MeasureSpec EXACTLY / AT_MOST / UNSPECIFIED tests
    // -------------------------------------------------------------------------

    fun computePureColumnBounds_columnZeroAlwaysStartsAtChartLeft() {
        val bounds = computePureColumnBounds(
            itemCount = 30,
            width = 1600f,
            height = 200f,
            chartLeft = 60f,
            chartRight = 1540f
        )
        assertEquals(30, bounds.size)
        assertEquals(60f, bounds[0].left, 0.001f)
        assertEquals(200f, bounds[0].bottom, 0.001f)
    }

    @Test
    fun computePureDesiredHeight_includesPaddingsAndReflectsFontScale() {
        // Standard font scale: valueFontSpacing=20, labelFontSpacing=16, minPlot=68
        val standardHeightNoPadding = computePureDesiredHeight(
            valueFontSpacing = 20f,
            valueTextMarginDp = 6f,
            labelFontSpacing = 16f,
            bottomAxisMarginDp = 14f,
            minPlotHeightDp = 68f,
            paddingTop = 0,
            paddingBottom = 0,
        )
        // 26 + 68 + 30 = 124
        assertEquals(124, standardHeightNoPadding)

        // With top and bottom padding (e.g. 10dp bottom padding to prevent scrollbar occlusion)
        val standardHeightWithPadding = computePureDesiredHeight(
            valueFontSpacing = 20f,
            valueTextMarginDp = 6f,
            labelFontSpacing = 16f,
            bottomAxisMarginDp = 14f,
            minPlotHeightDp = 68f,
            paddingTop = 4,
            paddingBottom = 10,
        )
        assertEquals(138, standardHeightWithPadding)

        // 200% font scale: font spacings doubled
        val largeFontHeight = computePureDesiredHeight(
            valueFontSpacing = 40f,
            valueTextMarginDp = 6f,
            labelFontSpacing = 32f,
            bottomAxisMarginDp = 14f,
            minPlotHeightDp = 68f,
            paddingTop = 4,
            paddingBottom = 10,
        )
        // 46 + 68 + 46 + 14 = 174
        assertEquals(174, largeFontHeight)
        assertTrue("200% font scale expands desired height without clipping", largeFontHeight > standardHeightWithPadding)
    }

    @Test
    fun computeYTickValues_deduplicatesIdenticalFormattedTicks() {
        val zeroOnly = computeYTickValues(0L) { "$it" }
        assertEquals(listOf(0L to "0"), zeroOnly)

        val oneMax = computeYTickValues(1L) { "$it" }
        assertEquals(listOf(0L to "0", 1L to "1"), oneMax)

        val twoMax = computeYTickValues(2L) { "$it" }
        assertEquals(listOf(0L to "0", 1L to "1", 2L to "2"), twoMax)

        // Constant formatter must collapse rather than repeating "1 / 1 / 1"
        val constantCollisions = computeYTickValues(2L) { "1" }
        assertEquals(listOf(0L to "1"), constantCollisions)

        // Rounded minute collisions at 90s (mid = 45s -> 1m, max = 90s -> 2m) keep distinct ticks
        val durationTicks = computeYTickValues(90_000L) {
            org.isoron.uhabits.activities.statistics.UnifiedStatisticsStateUtils.formatCompactDurationMs(it, isRussian = true)
        }
        assertEquals(listOf("0", "45с", "2м"), durationTicks.map { it.second })
    }
}