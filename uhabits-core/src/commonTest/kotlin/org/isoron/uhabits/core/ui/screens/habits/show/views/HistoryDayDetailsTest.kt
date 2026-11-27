/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.ui.screens.habits.show.views

import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.HabitGoal
import org.isoron.uhabits.core.models.NumericalHabitType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HistoryDayDetailsTest {
    @Test
    fun binaryEntriesDistinguishNoEntryFromEachRecordedState() {
        assertNull(HistoryDayDetails.fromEntry(Entry.UNKNOWN, null))
        assertEquals(HistoryDayDetails.Status.NOT_DONE, HistoryDayDetails.fromEntry(Entry.NO, null))
        assertEquals(HistoryDayDetails.Status.DONE, HistoryDayDetails.fromEntry(Entry.YES_MANUAL, null))
        assertEquals(HistoryDayDetails.Status.EXCUSED, HistoryDayDetails.fromEntry(Entry.YES_AUTO, null))
        assertEquals(HistoryDayDetails.Status.SKIPPED, HistoryDayDetails.fromEntry(Entry.SKIP, null))
    }

    @Test
    fun numericEntriesPreserveZeroPrecisionAndHistoricalUnit() {
        val goal = HabitGoal(LocalDate(2026, 11, 25), Frequency.DAILY, NumericalHabitType.AT_LEAST, 30.0, "min")
        assertNull(HistoryDayDetails.fromEntry(Entry.UNKNOWN, goal))
        assertEquals(HistoryDayDetails.Status.SKIPPED, HistoryDayDetails.fromEntry(Entry.SKIP, goal))
        assertEquals(HistoryDayDetails.Quantity(0, goal), HistoryDayDetails.fromEntry(0, goal))
        assertEquals(HistoryDayDetails.Quantity(27_500, goal), HistoryDayDetails.fromEntry(27_500, goal))
    }
}
