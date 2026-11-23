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
        assertEquals(R.style.UHabitPlatformTimePickerOverlay_Dark, CustomDialogs.resolveTimePickerOverlay(null, true))
        assertEquals(R.style.UHabitPlatformTimePickerOverlay_Amoled, CustomDialogs.resolveTimePickerOverlay(null, isDark = true, isPureBlack = true))

        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Preset8,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.LIGHT_PALETTE_RGB[8], false)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Dark_Preset8,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[8], true)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset8,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[8], isDark = true, isPureBlack = true)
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
            R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset1,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[1], isDark = true, isPureBlack = true)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Preset18,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.LIGHT_PALETTE_RGB[18], false)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Dark_Preset18,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[18], true)
        )
        assertEquals(
            R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset18,
            CustomDialogs.resolveTimePickerOverlay(PaletteColor.DARK_PALETTE_RGB[18], isDark = true, isPureBlack = true)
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

    @Test
    fun getOnAccentColorSelectsHighContrastTextColor() {
        val darkText = 0xFF121418.toInt()
        val whiteText = 0xFFFFFFFF.toInt()

        // In Dark/AMOLED themes: pastel teal, pastel coral, light grey must select dark text
        val pastelTeal = PaletteColor.DARK_PALETTE_RGB[8] // #80CBC4
        val pastelCoral = PaletteColor.DARK_PALETTE_RGB[1] // #FFAB91
        val lightGrey = PaletteColor.DARK_PALETTE_RGB[18] // #E0E0E0
        val pastelYellow = PaletteColor.DARK_PALETTE_RGB[4] // #FFF59D

        assertEquals(darkText, CustomDialogs.getOnAccentColor(pastelTeal))
        assertTrue(CustomDialogs.calculateContrast(darkText, pastelTeal) >= 4.5)

        assertEquals(darkText, CustomDialogs.getOnAccentColor(pastelCoral))
        assertTrue(CustomDialogs.calculateContrast(darkText, pastelCoral) >= 4.5)

        assertEquals(darkText, CustomDialogs.getOnAccentColor(lightGrey))
        assertTrue(CustomDialogs.calculateContrast(darkText, lightGrey) >= 7.0)

        assertEquals(darkText, CustomDialogs.getOnAccentColor(pastelYellow))
        assertTrue(CustomDialogs.calculateContrast(darkText, pastelYellow) >= 7.0)

        // In Light theme: deep dark accents must select white text
        val deepIndigo = PaletteColor.LIGHT_PALETTE_RGB[12] // #303F9F
        val deepRed = PaletteColor.LIGHT_PALETTE_RGB[0] // #D32F2F
        val darkGrey = PaletteColor.LIGHT_PALETTE_RGB[17] // #424242

        assertEquals(whiteText, CustomDialogs.getOnAccentColor(deepIndigo))
        assertTrue(CustomDialogs.calculateContrast(whiteText, deepIndigo) >= 4.5)

        assertEquals(whiteText, CustomDialogs.getOnAccentColor(deepRed))
        assertTrue(CustomDialogs.calculateContrast(whiteText, deepRed) >= 4.5)

        assertEquals(whiteText, CustomDialogs.getOnAccentColor(darkGrey))
        assertTrue(CustomDialogs.calculateContrast(whiteText, darkGrey) >= 7.0)
    }

    @Test
    fun timeInputHelperConvertsDisplayHourCorrectly() {
        // 24-hour mode
        assertEquals(0, TimeInputHelper.toDisplayHour(0, is24Hour = true))
        assertEquals(13, TimeInputHelper.toDisplayHour(13, is24Hour = true))
        assertEquals(23, TimeInputHelper.toDisplayHour(23, is24Hour = true))

        // 12-hour mode
        assertEquals(12, TimeInputHelper.toDisplayHour(0, is24Hour = false)) // 00:00 is 12 AM
        assertEquals(1, TimeInputHelper.toDisplayHour(1, is24Hour = false))
        assertEquals(11, TimeInputHelper.toDisplayHour(11, is24Hour = false))
        assertEquals(12, TimeInputHelper.toDisplayHour(12, is24Hour = false)) // 12:00 is 12 PM
        assertEquals(1, TimeInputHelper.toDisplayHour(13, is24Hour = false)) // 13:00 is 1 PM
        assertEquals(11, TimeInputHelper.toDisplayHour(23, is24Hour = false)) // 23:00 is 11 PM

        // 12-hour fromDisplayHour
        assertEquals(0, TimeInputHelper.fromDisplayHour(12, isPm = false, is24Hour = false)) // 12 AM -> 0
        assertEquals(1, TimeInputHelper.fromDisplayHour(1, isPm = false, is24Hour = false)) // 1 AM -> 1
        assertEquals(11, TimeInputHelper.fromDisplayHour(11, isPm = false, is24Hour = false)) // 11 AM -> 11
        assertEquals(12, TimeInputHelper.fromDisplayHour(12, isPm = true, is24Hour = false)) // 12 PM -> 12
        assertEquals(13, TimeInputHelper.fromDisplayHour(1, isPm = true, is24Hour = false)) // 1 PM -> 13
        assertEquals(23, TimeInputHelper.fromDisplayHour(11, isPm = true, is24Hour = false)) // 11 PM -> 23

        // 24-hour fromDisplayHour ignores isPm
        assertEquals(14, TimeInputHelper.fromDisplayHour(14, isPm = false, is24Hour = true))
        assertEquals(14, TimeInputHelper.fromDisplayHour(14, isPm = true, is24Hour = true))
    }

    @Test
    fun timeInputHelperParsesHourAndMinuteInputs() {
        // Hour in 24h mode
        assertEquals(Pair(0, false), TimeInputHelper.parseHourInput("0", is24Hour = true))
        assertEquals(Pair(1, false), TimeInputHelper.parseHourInput("1", is24Hour = true))
        assertEquals(Pair(2, false), TimeInputHelper.parseHourInput("2", is24Hour = true))
        assertEquals(Pair(3, true), TimeInputHelper.parseHourInput("3", is24Hour = true)) // >= 3 auto-advances
        assertEquals(Pair(9, true), TimeInputHelper.parseHourInput("9", is24Hour = true))
        assertEquals(Pair(14, true), TimeInputHelper.parseHourInput("14", is24Hour = true))
        assertEquals(Pair(23, true), TimeInputHelper.parseHourInput("28", is24Hour = true)) // clamped to 23
        assertNull(TimeInputHelper.parseHourInput("", is24Hour = true))

        // Hour in 12h mode
        assertEquals(Pair(1, false), TimeInputHelper.parseHourInput("1", is24Hour = false))
        assertEquals(Pair(2, true), TimeInputHelper.parseHourInput("2", is24Hour = false)) // >= 2 auto-advances
        assertEquals(Pair(8, true), TimeInputHelper.parseHourInput("8", is24Hour = false))
        assertEquals(Pair(12, true), TimeInputHelper.parseHourInput("12", is24Hour = false))
        assertEquals(Pair(12, true), TimeInputHelper.parseHourInput("15", is24Hour = false)) // clamped to 12

        // Minutes
        assertEquals(Pair(0, false), TimeInputHelper.parseMinuteInput("0"))
        assertEquals(Pair(5, false), TimeInputHelper.parseMinuteInput("5"))
        assertEquals(Pair(5, true), TimeInputHelper.parseMinuteInput("05"))
        assertEquals(Pair(45, true), TimeInputHelper.parseMinuteInput("45"))
        assertEquals(Pair(59, true), TimeInputHelper.parseMinuteInput("75")) // clamped to 59
        assertNull(TimeInputHelper.parseMinuteInput(""))
    }
}
