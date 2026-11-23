/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.activities.common.dialogs

import org.isoron.uhabits.R
import org.isoron.uhabits.core.models.PaletteColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomDialogsComposeTest {

    @Test
    fun normalizeSelectedChoiceIndexHandlesBounds() {
        assertEquals(-1, normalizeSelectedChoiceIndex(-1, 3))
        assertEquals(0, normalizeSelectedChoiceIndex(0, 3))
        assertEquals(2, normalizeSelectedChoiceIndex(2, 3))
        assertEquals(-1, normalizeSelectedChoiceIndex(3, 3))
        assertEquals(-1, normalizeSelectedChoiceIndex(0, 0))
    }

    @Test
    fun resolveSimpleListRowsPairsOptionalSummaries() {
        val withoutSummaries = resolveSimpleListRows(listOf("One", "Two"), null)
        assertEquals(2, withoutSummaries.size)
        assertEquals("One", withoutSummaries[0].title)
        assertNull(withoutSummaries[0].summary)

        val withSummaries = resolveSimpleListRows(
            items = listOf("Backup A", "Backup B", "Backup C"),
            summaries = listOf("Local · 12 KB", "")
        )
        assertEquals("Local · 12 KB", withSummaries[0].summary)
        assertNull(withSummaries[1].summary)
        assertNull(withSummaries[2].summary)
    }

    @Test
    fun resolveSimpleListRowsPreservesOriginalCharSequences() {
        val title = StringBuilder("Backup")
        val summary = StringBuilder("Local")
        val row = resolveSimpleListRows(listOf(title), listOf(summary)).single()
        assertSame(title, row.title)
        assertSame(summary, row.summary)
    }

    @Test
    fun isGreyColorIdentifiesNeutralTones() {
        assertTrue(CustomDialogs.isGreyColor(PaletteColor.LIGHT_PALETTE_RGB[17]))
        assertTrue(CustomDialogs.isGreyColor(PaletteColor.LIGHT_PALETTE_RGB[18]))
        assertTrue(CustomDialogs.isGreyColor(PaletteColor.LIGHT_PALETTE_RGB[19]))
        assertTrue(CustomDialogs.isGreyColor(0xFF808080.toInt()))
        assertTrue(CustomDialogs.isGreyColor(0xFF444444.toInt()))

        assertFalse(CustomDialogs.isGreyColor(PaletteColor.LIGHT_PALETTE_RGB[1])) // Coral
        assertFalse(CustomDialogs.isGreyColor(PaletteColor.LIGHT_PALETTE_RGB[8])) // Teal
        assertFalse(CustomDialogs.isGreyColor(0xFF00FF00.toInt())) // Pure green
    }

    @Test
    fun findClosestPresetIndexMatchesPresets() {
        assertEquals(8, CustomDialogs.findClosestPresetIndex(PaletteColor.LIGHT_PALETTE_RGB[8], false))
        assertEquals(1, CustomDialogs.findClosestPresetIndex(PaletteColor.LIGHT_PALETTE_RGB[1], false))
        assertEquals(18, CustomDialogs.findClosestPresetIndex(PaletteColor.LIGHT_PALETTE_RGB[18], false))

        assertEquals(8, CustomDialogs.findClosestPresetIndex(PaletteColor.DARK_PALETTE_RGB[8], true))
        assertEquals(1, CustomDialogs.findClosestPresetIndex(PaletteColor.DARK_PALETTE_RGB[1], true))
    }

    @Test
    fun resolveTimePickerOverlayResolvesThemes() {
        assertEquals(R.style.UHabitPlatformTimePickerOverlay, CustomDialogs.resolveTimePickerOverlay(null, false))
        assertEquals(R.style.UHabitPlatformTimePickerOverlay, CustomDialogs.resolveTimePickerOverlay(null, true))

        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Preset8,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.LIGHT_PALETTE_RGB[8], false)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Dark_Preset8,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[8], true)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Preset1,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.LIGHT_PALETTE_RGB[1], false)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Dark_Preset1,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[1], true)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Preset18,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.LIGHT_PALETTE_RGB[18], false)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Dark_Preset18,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[18], true)
        )
    }

    @Test
    fun ensureContrastGuaranteesReadability() {
        val lightSurface = 0xFFFFFFFF.toInt()
        val darkSurface = 0xFF1E1E1E.toInt()

        val adjustedOnLight = CustomDialogs.ensureContrast(PaletteColor.LIGHT_PALETTE_RGB[8], lightSurface, 4.5)
        assertTrue(
            CustomDialogs.calculateContrast(adjustedOnLight, lightSurface) >= 4.5
        )

        val adjustedOnDark = CustomDialogs.ensureContrast(PaletteColor.DARK_PALETTE_RGB[8], darkSurface, 4.5)
        assertTrue(
            CustomDialogs.calculateContrast(adjustedOnDark, darkSurface) >= 4.5
        )
    }
}
