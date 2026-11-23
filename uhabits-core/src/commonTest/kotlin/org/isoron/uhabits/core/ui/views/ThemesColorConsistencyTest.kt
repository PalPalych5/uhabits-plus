/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.ui.views

import org.isoron.platform.gui.Color
import org.isoron.uhabits.core.models.PaletteColor
import kotlin.test.Test
import kotlin.test.assertEquals

class ThemesColorConsistencyTest {

    @Test
    fun testGreenPresetAndRawEquivalentRenderIdenticallyInDarkTheme() {
        val darkTheme = DarkTheme()
        val pureBlackTheme = PureBlackTheme()

        val expectedPastelGreen = Color(0xC5E1A5)

        // Existing habit created with preset 6 ("Подготовка к марафону")
        val presetHabitColor = PaletteColor(6)
        // Habit created with raw RGB ("Вис на турнике")
        val rawRgbHabitColor = PaletteColor(0x7CB342)
        val argbHabitColor = PaletteColor(-8604862) // 0xFF7CB342.toInt()

        assertEquals(expectedPastelGreen, darkTheme.color(presetHabitColor))
        assertEquals(expectedPastelGreen, darkTheme.color(rawRgbHabitColor))
        assertEquals(expectedPastelGreen, darkTheme.color(argbHabitColor))

        // Same for AMOLED PureBlackTheme
        assertEquals(expectedPastelGreen, pureBlackTheme.color(presetHabitColor))
        assertEquals(expectedPastelGreen, pureBlackTheme.color(rawRgbHabitColor))
        assertEquals(expectedPastelGreen, pureBlackTheme.color(argbHabitColor))
    }

    @Test
    fun testOrangePresetAndRawEquivalentRenderIdenticallyInDarkTheme() {
        val darkTheme = DarkTheme()

        val expectedPastelOrange = Color(0xFFAB91)

        // Existing habit ("Короткие видео")
        val presetOrange = PaletteColor(1)
        // Newly created habit with raw RGB ("Утренняя мотивация")
        val rawRgbOrange = PaletteColor(0xE64A19)
        val argbOrange = PaletteColor(-1684967) // 0xFFE64A19.toInt()

        assertEquals(expectedPastelOrange, darkTheme.color(presetOrange))
        assertEquals(expectedPastelOrange, darkTheme.color(rawRgbOrange))
        assertEquals(expectedPastelOrange, darkTheme.color(argbOrange))
    }

    @Test
    fun testGreenAndOrangeRenderIdenticallyInLightTheme() {
        val lightTheme = LightTheme()

        val expectedLightGreen = Color(0x7CB342)
        assertEquals(expectedLightGreen, lightTheme.color(PaletteColor(6)))
        assertEquals(expectedLightGreen, lightTheme.color(PaletteColor(0x7CB342)))
        assertEquals(expectedLightGreen, lightTheme.color(PaletteColor(-8604862)))

        val expectedLightOrange = Color(0xE64A19)
        assertEquals(expectedLightOrange, lightTheme.color(PaletteColor(1)))
        assertEquals(expectedLightOrange, lightTheme.color(PaletteColor(0xE64A19)))
        assertEquals(expectedLightOrange, lightTheme.color(PaletteColor(-1684967)))
    }

    @Test
    fun testCustomColorPreservedWithoutAlteration() {
        val lightTheme = LightTheme()
        val darkTheme = DarkTheme()
        val pureBlackTheme = PureBlackTheme()
        val widgetTheme = WidgetTheme()

        val customBlue = PaletteColor(0x3498DB)
        assertEquals(Color(0x3498DB), lightTheme.color(customBlue))
        assertEquals(Color(0x3498DB), darkTheme.color(customBlue))
        assertEquals(Color(0x3498DB), pureBlackTheme.color(customBlue))
        assertEquals(Color(0x3498DB), widgetTheme.color(customBlue))

        // Deliberately chosen light grey #F5F5F5 must NOT become dark grey in light theme
        val customNearWhite = PaletteColor(0xF5F5F5)
        assertEquals(Color(0xF5F5F5), lightTheme.color(customNearWhite))
        assertEquals(Color(0xF5F5F5), darkTheme.color(customNearWhite))
        assertEquals(Color(0xF5F5F5), pureBlackTheme.color(customNearWhite))

        // Deliberately chosen pastel green #C5E1A5 must NOT become saturated dark green in light theme
        val customPastelGreen = PaletteColor(0xC5E1A5)
        assertEquals(Color(0xC5E1A5), lightTheme.color(customPastelGreen))
        assertEquals(Color(0xC5E1A5), darkTheme.color(customPastelGreen))
    }

    @Test
    fun testWidgetThemeConsistency() {
        val widgetTheme = WidgetTheme()

        assertEquals(Color(0x7CB342), widgetTheme.color(PaletteColor(6)))
        assertEquals(Color(0x7CB342), widgetTheme.color(PaletteColor(0x7CB342)))
        assertEquals(Color(0xE64A19), widgetTheme.color(PaletteColor(1)))
        assertEquals(Color(0xE64A19), widgetTheme.color(PaletteColor(0xE64A19)))
    }
}
