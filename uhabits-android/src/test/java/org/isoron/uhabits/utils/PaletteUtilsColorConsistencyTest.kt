/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.utils

import org.isoron.uhabits.core.models.PaletteColor
import org.junit.Assert.assertEquals
import org.junit.Test

class PaletteUtilsColorConsistencyTest {

    @Test
    fun testToPaletteColorResolvesGreenPresetWithoutContext() {
        // Light green canonical ARGB (#7CB342 = -8604862) -> should map to preset 6
        assertEquals(PaletteColor(6), (0xFF7CB342.toInt()).toPaletteColor())
        // Light green 24-bit RGB (8172354)
        assertEquals(PaletteColor(6), (0x7CB342).toPaletteColor())
    }

    @Test
    fun testToPaletteColorResolvesOrangePresetWithoutContext() {
        // Deep orange canonical ARGB (#E64A19 = -1684967) -> should map to preset 1
        assertEquals(PaletteColor(1), (0xFFE64A19.toInt()).toPaletteColor())
        assertEquals(PaletteColor(1), (0xE64A19).toPaletteColor())
    }

    @Test
    fun testToPaletteColorPreservesCustomColors() {
        val customArgb = 0xFF3498DB.toInt()
        assertEquals(PaletteColor(customArgb), customArgb.toPaletteColor())

        // Deliberate custom near-white #F5F5F5
        val nearWhite = 0xFFF5F5F5.toInt()
        assertEquals(PaletteColor(nearWhite), nearWhite.toPaletteColor())

        // Deliberate custom grey #E0E0E0
        val lightGrey = 0xFFE0E0E0.toInt()
        assertEquals(PaletteColor(lightGrey), lightGrey.toPaletteColor())

        // Deliberate custom pastel green #C5E1A5
        val pastelGreen = 0xFFC5E1A5.toInt()
        assertEquals(PaletteColor(pastelGreen), pastelGreen.toPaletteColor())
    }

    @Test
    fun testToFixedAndroidColorPreservesPresetAndRawEquivalent() {
        val expectedGreen = 0xFF7CB342.toInt()
        assertEquals(expectedGreen, PaletteColor(6).toFixedAndroidColor())
        assertEquals(expectedGreen, PaletteColor(0x7CB342).toFixedAndroidColor())
        assertEquals(expectedGreen, PaletteColor(0xFF7CB342.toInt()).toFixedAndroidColor())

        val expectedOrange = 0xFFE64A19.toInt()
        assertEquals(expectedOrange, PaletteColor(1).toFixedAndroidColor())
        assertEquals(expectedOrange, PaletteColor(0xE64A19).toFixedAndroidColor())
        assertEquals(expectedOrange, PaletteColor(0xFFE64A19.toInt()).toFixedAndroidColor())
    }
}
