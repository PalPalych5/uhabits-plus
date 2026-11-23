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

package org.isoron.uhabits.core.models

data class PaletteColor(val paletteIndex: Int) {
    val canonicalIndex: Int
        get() = findPresetIndex(paletteIndex) ?: (paletteIndex and 0x00FFFFFF)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PaletteColor) return false
        return this.canonicalIndex == other.canonicalIndex
    }

    override fun hashCode(): Int = canonicalIndex.hashCode()

    fun toCsvColor(): String {
        val preset = findPresetIndex(paletteIndex)
        return if (preset != null) {
            PRESET_CSV_COLORS[preset]
        } else {
            val r = (paletteIndex shr 16) and 0xFF
            val g = (paletteIndex shr 8) and 0xFF
            val b = paletteIndex and 0xFF
            fun toHex(v: Int): String {
                val digits = "0123456789ABCDEF"
                return "${digits[(v shr 4) and 0x0F]}${digits[v and 0x0F]}"
            }
            "#${toHex(r)}${toHex(g)}${toHex(b)}"
        }
    }

    fun compareTo(other: PaletteColor): Int {
        return canonicalIndex.compareTo(other.canonicalIndex)
    }

    companion object {
        val PRESET_CSV_COLORS = arrayOf(
            "#D32F2F", //  0 red
            "#E64A19", //  1 deep orange
            "#F57C00", //  2 orange
            "#FF8F00", //  3 amber
            "#F9A825", //  4 yellow
            "#AFB42B", //  5 lime
            "#7CB342", //  6 light green
            "#388E3C", //  7 green
            "#00897B", //  8 teal
            "#00ACC1", //  9 cyan
            "#039BE5", // 10 light blue
            "#1976D2", // 11 blue
            "#303F9F", // 12 indigo
            "#5E35B1", // 13 deep purple
            "#8E24AA", // 14 purple
            "#D81B60", // 15 pink
            "#5D4037", // 16 brown
            "#303030", // 17 dark grey
            "#757575", // 18 grey
            "#aaaaaa"  // 19 light grey
        )

        val LIGHT_PALETTE_RGB = intArrayOf(
            0xD32F2F, //  0 red
            0xE64A19, //  1 deep orange
            0xF57C00, //  2 orange
            0xFF8F00, //  3 amber
            0xF9A825, //  4 yellow
            0xAFB42B, //  5 lime
            0x7CB342, //  6 light green
            0x388E3C, //  7 green
            0x00897B, //  8 teal
            0x00ACC1, //  9 cyan
            0x039BE5, // 10 light blue
            0x1976D2, // 11 blue
            0x303F9F, // 12 indigo
            0x5E35B1, // 13 deep purple
            0x8E24AA, // 14 purple
            0xD81B60, // 15 pink
            0x5D4037, // 16 brown
            0x424242, // 17 dark grey
            0x757575, // 18 grey
            0x9E9E9E  // 19 light grey
        )

        val DARK_PALETTE_RGB = intArrayOf(
            0xEF9A9A, //  0 red
            0xFFAB91, //  1 deep orange
            0xFFCC80, //  2 orange
            0xFFECB3, //  3 amber
            0xFFF59D, //  4 yellow
            0xE6EE9C, //  5 lime
            0xC5E1A5, //  6 light green
            0x69F0AE, //  7 green
            0x80CBC4, //  8 teal
            0x80DEEA, //  9 cyan
            0x81D4FA, // 10 light blue
            0x64B5F6, // 11 blue
            0x9FA8DA, // 12 indigo
            0xB39DDB, // 13 deep purple
            0xCE93D8, // 14 purple
            0xF48FB1, // 15 pink
            0xBCAAA4, // 16 brown
            0xF5F5F5, // 17 dark grey
            0xE0E0E0, // 18 grey
            0x9E9E9E  // 19 light grey
        )

        fun findPresetIndex(rawIndex: Int): Int? {
            if (rawIndex in 0..19) return rawIndex
            val rgb = rawIndex and 0x00FFFFFF
            for (i in 0..19) {
                if (rgb == LIGHT_PALETTE_RGB[i]) return i
            }
            if (rgb == 0x303030) return 17
            if (rgb == 0xAAAAAA) return 19
            return null
        }

        fun canonical(rawIndex: Int): PaletteColor {
            val preset = findPresetIndex(rawIndex)
            return if (preset != null) PaletteColor(preset) else PaletteColor(rawIndex and 0x00FFFFFF)
        }
    }
}
