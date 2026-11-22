/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import org.isoron.uhabits.core.focus.FocusSession
import org.isoron.uhabits.core.models.projection.EffectiveReadRevision

/** Each component owns its revision source, including replacements of the same dataset. */
internal data class TaskCalendarFocusRequest(
    val datasetRevision: EffectiveReadRevision,
    val range: Pair<Long, Long>,
    val revision: Long = datasetRevision.value,
)

/** Raw data for exactly one range. Container filters apply only when rendering. */
internal class TaskCalendarFocusSnapshot(
    private val request: TaskCalendarFocusRequest,
    private val sessions: List<FocusSession>,
) {
    fun sessionsFor(current: TaskCalendarFocusRequest): List<FocusSession>? =
        sessions.takeIf { request == current }
}
