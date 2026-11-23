/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.isoron.uhabits.utils

import android.content.Context
import android.graphics.Color
import org.isoron.uhabits.core.models.PaletteColor

object PaletteUtils {
    @JvmStatic
    fun getAndroidTestColor(index: Int) = PaletteColor(index).toFixedAndroidColor()
}

private val FIXED_ANDROID_COLORS = intArrayOf(
    0xFFD32F2F.toInt(), //  0 red
    0xFFE64A19.toInt(), //  1 deep orange
    0xFFF57C00.toInt(), //  2 orange
    0xFFFF8F00.toInt(), //  3 amber
    0xFFF9A825.toInt(), //  4 yellow
    0xFFAFB42B.toInt(), //  5 lime
    0xFF7CB342.toInt(), //  6 light green
    0xFF388E3C.toInt(), //  7 green
    0xFF00897B.toInt(), //  8 teal
    0xFF00ACC1.toInt(), //  9 cyan
    0xFF039BE5.toInt(), // 10 light blue
    0xFF1976D2.toInt(), // 11 blue
    0xFF303F9F.toInt(), // 12 indigo
    0xFF5E35B1.toInt(), // 13 deep purple
    0xFF8E24AA.toInt(), // 14 purple
    0xFFD81B60.toInt(), // 15 pink
    0xFF5D4037.toInt(), // 16 brown
    0xFF303030.toInt(), // 17 dark grey
    0xFF757575.toInt(), // 18 grey
    0xFFAAAAAA.toInt()  // 19 light grey
)

fun PaletteColor.toFixedAndroidColor(): Int {
    val preset = PaletteColor.findPresetIndex(paletteIndex)
    if (preset != null) {
        return FIXED_ANDROID_COLORS[preset]
    }
    return if ((paletteIndex and -0x1000000) != 0) paletteIndex else (paletteIndex or -0x1000000)
}

fun Int.toPaletteColor(context: Context? = null): PaletteColor {
    val preset = PaletteColor.findPresetIndex(this)
    return if (preset != null) PaletteColor(preset) else PaletteColor(this)
}
