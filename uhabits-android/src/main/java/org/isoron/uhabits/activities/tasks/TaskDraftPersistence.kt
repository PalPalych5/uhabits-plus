/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import org.isoron.platform.io.Database
import org.isoron.uhabits.core.userTasks.UserTask
import org.isoron.uhabits.core.userTasks.UserTaskService
import org.isoron.uhabits.core.userTasks.tags.TaskTagRepository

internal fun UserTaskService.createFromDraft(
    database: Database,
    tags: TaskTagRepository,
    draft: TaskDraft,
): UserTask = runAtomic(database) { tasks ->
    val linkedDraft = if (draft.linkedHabitUuid == null) draft.clearHabitLink() else draft
    val task = tasks.createTask(
        title = linkedDraft.title.trim(),
        description = linkedDraft.description,
        containerId = linkedDraft.containerId,
        due = linkedDraft.due,
        important = linkedDraft.important,
        urgent = linkedDraft.urgent,
        linkedHabitUuid = linkedDraft.linkedHabitUuid,
        habitTimeAccrualEnabled = linkedDraft.habitTimeAccrualEnabled,
        habitLinkEffectiveFrom = linkedDraft.habitLinkEffectiveFrom,
    )
    if (draft.tagIds.isNotEmpty()) tags.setTags(task.id, draft.tagIds)
    for (subtask in draft.subtasks) {
        if (subtask.title.isBlank()) continue
        val child = tasks.createTask(
            title = subtask.title,
            parentTaskId = task.id,
            containerId = task.containerId,
        )
        if (subtask.isCompleted) tasks.setCompleted(child.id, true)
    }
    task
}
