/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.focus.FocusSession
import org.isoron.uhabits.core.focus.FocusSessionId
import org.isoron.uhabits.core.focus.FocusSessionSource
import org.isoron.uhabits.core.models.projection.EffectiveReadRevision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class TaskCalendarFocusSnapshotTest {
    private val datasetRevision = EffectiveReadRevision("production")

    private fun request(scale: CalendarScale, day: LocalDate): TaskCalendarFocusRequest {
        val month = Calendar.getInstance().apply { set(day.year, day.month - 1, 1) }
        return TaskCalendarFocusRequest(
            datasetRevision = datasetRevision,
            range = FocusHistoryProjector.calculateQueryRange(scale, day, month),
        )
    }

    @Test
    fun navigatingPeriodsAndScalesRequiresMatchingCoverageWithoutWrites() {
        val requests = listOf(
            request(CalendarScale.DAY, LocalDate(2026, 10, 24)),
            request(CalendarScale.DAY, LocalDate(2026, 10, 25)),
            request(CalendarScale.WEEK, LocalDate(2026, 10, 25)),
            request(CalendarScale.WEEK, LocalDate(2026, 10, 26)),
            request(CalendarScale.MONTH, LocalDate(2026, 10, 26)),
            request(CalendarScale.MONTH, LocalDate(2026, 11, 26)),
        )
        requests.zipWithNext().forEach { (loaded, requested) ->
            val snapshot = TaskCalendarFocusSnapshot(loaded, emptyList())
            assertEquals(emptyList<FocusSession>(), snapshot.sessionsFor(loaded))
            assertNull(snapshot.sessionsFor(requested))
        }
    }

    @Test
    fun narrowingThenWideningContainerScopeUsesTheSameRawSessions() {
        val request = request(CalendarScale.DAY, LocalDate(2026, 10, 24))
        val a = ContainerId("a")
        val b = ContainerId("b")
        val raw = listOf(session("first", a, request.range.first), session("second", b, request.range.first))
        val snapshot = TaskCalendarFocusSnapshot(request, raw)

        assertEquals(listOf(raw[0]), FocusHistoryProjector.filterByContainer(
            snapshot.sessionsFor(request).orEmpty(), a, setOf(a)
        ))
        assertEquals(raw, FocusHistoryProjector.filterByContainer(
            snapshot.sessionsFor(request).orEmpty(), null, emptySet()
        ))
    }

    @Test
    fun datasetReplacementRejectsPreviousResultsEvenWithMatchingRevisionAndRange() {
        val request = request(CalendarScale.DAY, LocalDate(2026, 10, 24))
        val snapshot = TaskCalendarFocusSnapshot(request, emptyList())

        assertNull(snapshot.sessionsFor(request.copy(datasetRevision = EffectiveReadRevision("production"))))
        assertNull(snapshot.sessionsFor(request.copy(datasetRevision = EffectiveReadRevision("experimental"))))
    }

    @Test
    fun resultFinishingAfterRevisionChangeCannotBePublished() {
        val day = LocalDate(2026, 10, 24)
        val started = request(CalendarScale.DAY, day)
        datasetRevision.changed()
        val finished = TaskCalendarFocusSnapshot(started, emptyList())
        val updated = request(CalendarScale.DAY, day)

        assertNull(finished.sessionsFor(updated))
        assertEquals(emptyList<FocusSession>(), TaskCalendarFocusSnapshot(updated, emptyList()).sessionsFor(updated))
    }

    private fun session(id: String, container: ContainerId, start: Long) = FocusSession(
        id = FocusSessionId(id),
        startedAt = start,
        endedAt = start + 60_000,
        durationMs = 60_000,
        containerId = container,
        source = FocusSessionSource.TIMER,
        createdAt = start,
        updatedAt = start + 60_000,
    )
}
