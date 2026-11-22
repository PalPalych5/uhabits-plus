/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import android.content.Context
import org.isoron.platform.gui.toInt
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.ui.views.DarkTheme
import org.isoron.uhabits.core.ui.views.LightTheme
import org.isoron.uhabits.core.ui.views.PureBlackTheme

object TaskThemeUtils {
    fun resolvePaletteColor(
        color: PaletteColor?,
        isDark: Boolean,
        isPureBlack: Boolean,
        defaultColor: Int,
    ): Int {
        if (color == null) return defaultColor
        val theme = when {
            isPureBlack -> PureBlackTheme()
            isDark -> DarkTheme()
            else -> LightTheme()
        }
        return theme.color(color).toInt()
    }

    fun resolvePaletteColor(context: Context, color: PaletteColor?, defaultColor: Int): Int {
        if (color == null) return defaultColor
        val app = context.applicationContext as HabitsApplication
        val prefs = app.component.preferences
        val isDark = AndroidThemeSwitcher(context, prefs).isNightMode
        return resolvePaletteColor(color, isDark, isDark && prefs.isPureBlackEnabled, defaultColor)
    }

    fun dp(context: Context, value: Float): Float = value * context.resources.displayMetrics.density

    fun dpInt(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
