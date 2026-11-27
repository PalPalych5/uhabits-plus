/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMarkerPopupStateTest {
    private val bounds = IntRect(0, 0, 100, 100)

    private fun request(owner: Any, label: String) =
        TooltipRequest(owner, ChartMarkerTooltip(Offset.Zero, Offset.Zero, label), bounds) {}

    @Test
    fun presentShowsTheLatestRequestImmediately() {
        val host = TooltipHost()
        val owner = Any()
        host.present(request(owner, "Oct 14\nA"))
        host.present(request(owner, "Oct 15\nB"))
        assertTrue(host.visible)
        assertEquals("Oct 15\nB", host.displayed?.marker?.label)
    }

    @Test
    fun hideKeepsContentForTheFadeOutButMarksItInvisible() {
        val host = TooltipHost()
        val owner = Any()
        host.present(request(owner, "A"))
        host.hide(owner)
        assertFalse(host.visible)
        assertEquals("A", host.displayed?.marker?.label)
    }

    @Test
    fun reopeningDuringFadeOutReplacesStaleContent() {
        val host = TooltipHost()
        val owner = Any()
        host.present(request(owner, "old"))
        host.hide(owner)
        host.present(request(owner, "new"))
        assertTrue(host.visible)
        assertEquals("new", host.displayed?.marker?.label)
    }

    @Test
    fun staleOwnerCannotHideAnotherChartsTooltip() {
        val host = TooltipHost()
        val calendar = Any()
        val frequency = Any()
        host.present(request(calendar, "calendar"))
        host.present(request(frequency, "frequency"))
        host.hide(calendar)
        assertTrue(host.visible)
        assertEquals("frequency", host.displayed?.marker?.label)
        host.hide(frequency)
        assertFalse(host.visible)
    }
}

