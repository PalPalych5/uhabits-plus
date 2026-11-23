/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaletteColorTest {

    @Test
    fun testFindPresetIndexStandardPresets() {
        for (i in 0..19) {
            assertEquals(i, PaletteColor.findPresetIndex(i))
        }
    }

    @Test
    fun testFindPresetIndexByLightPaletteRgb() {
        // Green preset 6 (light green 600: #7CB342 = 8172354)
        assertEquals(6, PaletteColor.findPresetIndex(0x7CB342))
        assertEquals(6, PaletteColor.findPresetIndex(-8604862)) // 0xFF7CB342.toInt()

        // Orange preset 1 (deep orange 700: #E64A19 = 15092249)
        assertEquals(1, PaletteColor.findPresetIndex(0xE64A19))
        assertEquals(1, PaletteColor.findPresetIndex(-1684967)) // 0xFFE64A19.toInt()

        // Red preset 0 (#D32F2F)
        assertEquals(0, PaletteColor.findPresetIndex(0xD32F2F))

        // Blue preset 11 (#1976D2)
        assertEquals(11, PaletteColor.findPresetIndex(0x1976D2))

        // Grey 18 (#757575)
        assertEquals(18, PaletteColor.findPresetIndex(0x757575))
    }

    @Test
    fun testDeliberatelyChosenCustomColorsRetainSemantics() {
        // Light grey / off-white #F5F5F5 must NOT be hijacked to dark grey preset 17
        assertNull(PaletteColor.findPresetIndex(0xF5F5F5))
        val customNearWhite = PaletteColor(0xF5F5F5)
        assertEquals(0xF5F5F5, customNearWhite.canonicalIndex)
        assertFalse(customNearWhite == PaletteColor(17))
        assertEquals("#F5F5F5", customNearWhite.toCsvColor())

        // Material grey 300 #E0E0E0 must NOT be hijacked to preset 18
        assertNull(PaletteColor.findPresetIndex(0xE0E0E0))
        val customLightGrey = PaletteColor(0xE0E0E0)
        assertEquals(0xE0E0E0, customLightGrey.canonicalIndex)
        assertFalse(customLightGrey == PaletteColor(18))
        assertEquals("#E0E0E0", customLightGrey.toCsvColor())

        // Custom pastel green #C5E1A5 must retain its custom identity and not collapse into preset 6
        assertNull(PaletteColor.findPresetIndex(0xC5E1A5))
        val customPastelGreen = PaletteColor(0xC5E1A5)
        assertEquals(0xC5E1A5, customPastelGreen.canonicalIndex)
        assertFalse(customPastelGreen == PaletteColor(6))
        assertEquals("#C5E1A5", customPastelGreen.toCsvColor())

        // Custom blue #3498DB
        assertNull(PaletteColor.findPresetIndex(0x3498DB))
        assertNull(PaletteColor.findPresetIndex(0xFF3498DB.toInt()))
        val customBlue = PaletteColor(0x3498DB)
        assertEquals(0x3498DB, customBlue.canonicalIndex)
        assertEquals("#3498DB", customBlue.toCsvColor())
    }

    @Test
    fun testPaletteColorEqualityBetweenPresetAndRawEquivalent() {
        val presetGreen = PaletteColor(6)
        val rawRgbGreen = PaletteColor(0x7CB342)
        val argbGreen = PaletteColor(-8604862) // 0xFF7CB342.toInt()

        assertEquals(presetGreen, rawRgbGreen)
        assertEquals(presetGreen, argbGreen)
        assertEquals(presetGreen.hashCode(), rawRgbGreen.hashCode())
        assertEquals(presetGreen.hashCode(), argbGreen.hashCode())

        val presetOrange = PaletteColor(1)
        val rawRgbOrange = PaletteColor(0xE64A19)
        val argbOrange = PaletteColor(-1684967) // 0xFFE64A19.toInt()

        assertEquals(presetOrange, rawRgbOrange)
        assertEquals(presetOrange, argbOrange)
        assertEquals(presetOrange.hashCode(), rawRgbOrange.hashCode())
    }

    @Test
    fun testCustomColorEquality() {
        val custom1 = PaletteColor(0x3498DB)
        val custom2 = PaletteColor(0xFF3498DB.toInt())
        val differentCustom = PaletteColor(0x3498DC)

        assertEquals(custom1, custom2)
        assertFalse(custom1 == differentCustom)
        assertFalse(custom1 == PaletteColor(6))
    }

    @Test
    fun testToCsvColor() {
        assertEquals("#7CB342", PaletteColor(6).toCsvColor())
        assertEquals("#7CB342", PaletteColor(0x7CB342).toCsvColor())
        assertEquals("#7CB342", PaletteColor(-8604862).toCsvColor())

        assertEquals("#E64A19", PaletteColor(1).toCsvColor())
        assertEquals("#E64A19", PaletteColor(0xE64A19).toCsvColor())

        assertEquals("#3498DB", PaletteColor(0x3498DB).toCsvColor())
    }

    @Test
    fun testColorSortingConsistency() {
        val presetGreen = PaletteColor(6)
        val rawGreen = PaletteColor(0x7CB342)
        val presetOrange = PaletteColor(1)
        val customNearWhite = PaletteColor(0xF5F5F5)
        val customBlue = PaletteColor(0x3498DB)

        // Preset equivalent representations sort identically (compareTo == 0)
        assertEquals(0, presetGreen.compareTo(rawGreen))
        assertEquals(0, rawGreen.compareTo(presetGreen))

        // Preset order
        assertTrue(presetOrange.compareTo(presetGreen) < 0)
        assertTrue(presetGreen.compareTo(presetOrange) > 0)

        // Presets sort before custom RGB colors
        assertTrue(presetGreen.compareTo(customBlue) < 0)
        assertTrue(customBlue.compareTo(customNearWhite) < 0)
    }
}
