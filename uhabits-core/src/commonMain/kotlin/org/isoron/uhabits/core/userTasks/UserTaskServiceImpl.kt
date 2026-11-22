/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.userTasks

import org.isoron.platform.io.Database
import org.isoron.platform.io.runInTransaction
import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.sync.SyncManager
import org.isoron.uhabits.core.userTasks.due.TaskDue

class InvalidLegacyPlanException(cause: IllegalArgumentException) :
    IllegalArgumentException("Legacy plan cannot be converted to a valid Due date", cause)

class UserTaskServiceImpl(
    private val repository: UserTaskRepository,
    private val clock: () -> Long = { 0L },
    private val idGenerator: () -> String = { "" },
    private val syncManager: SyncManager? = null,
    private val notifyQueueAppended: () -> Unit = { syncManager?.onQueueAppended?.invoke() },
) : UserTaskService {

    override fun <T> runAtomic(database: Database, mutate: (UserTaskService) -> T): T {
        // This operation owns the outer transaction so its observer can see committed rows.
        check(!database.inTransaction())
        var queued = false
        val scopedService = UserTaskServiceImpl(repository, clock, idGenerator, syncManager) {
            queued = true
        }
        val result = database.runInTransaction { mutate(scopedService) }
        if (queued) notifyQueueAppended()
        return result
    }

    override fun createTask(
        title: String,
        description: String,
        containerId: ContainerId?,
        due: TaskDue,
        parentTaskId: TaskId?,
        explicitId: TaskId?,
        sortOrder: Int?,
        important: Boolean?,
        urgent: Boolean?,
        linkedHabitUuid: String?,
        habitTimeAccrualEnabled: Boolean,
        habitLinkEffectiveFrom: Long?,
    ): UserTask {
        require(title.isNotBlank()) { "Task title cannot be blank" }

        if (parentTaskId != null) {
            repository.getById(parentTaskId)
                ?: throw IllegalArgumentException("Parent task $parentTaskId does not exist")
        }

        val now = clock()
        val taskId = explicitId ?: TaskId(idGenerator())

        val effectiveSortOrder = sortOrder ?: ((repository.getMaxSortOrder(parentTaskId) ?: -1) + 1)

        val normalizedLinkedHabit = linkedHabitUuid?.trim()?.takeIf { it.isNotBlank() }
        val normalizedAccrual = normalizedLinkedHabit != null && habitTimeAccrualEnabled
        val normalizedEffectiveFrom = if (normalizedAccrual) {
            habitLinkEffectiveFrom?.let { maxOf(now, it) } ?: now
        } else {
            if (normalizedLinkedHabit != null) habitLinkEffectiveFrom else null
        }

        val task = UserTask(
            id = taskId,
            title = title.trim(),
            description = description.trim(),
            containerId = containerId,
            status = TaskStatus.PENDING,
            important = important,
            urgent = urgent,
            due = due,
            completedAt = null,
            parentTaskId = parentTaskId,
            sortOrder = effectiveSortOrder,
            createdAt = now,
            updatedAt = now,
            linkedHabitUuid = normalizedLinkedHabit,
            habitTimeAccrualEnabled = normalizedAccrual,
            habitLinkEffectiveFrom = normalizedEffectiveFrom,
        )

        repository.save(task)
        syncManager?.enqueueUserTask(task, "upsert", notifyQueueAppended)
        return task
    }

    override fun updateTask(
        id: TaskId,
        title: String?,
        description: String?,
        containerId: ContainerId?,
        clearContainer: Boolean,
        due: TaskDue?,
        parentTaskId: TaskId?,
        clearParentTask: Boolean,
        sortOrder: Int?,
        important: Boolean?,
        urgent: Boolean?,
        clearImportant: Boolean,
        clearUrgent: Boolean,
        linkedHabitUuid: String?,
        clearLinkedHabit: Boolean,
        habitTimeAccrualEnabled: Boolean?,
        habitLinkEffectiveFrom: Long?,
        clearHabitLinkEffectiveFrom: Boolean,
    ): UserTask {
        val existing = repository.getById(id)
            ?: throw IllegalArgumentException("Task $id not found")

        val now = maxOf(clock(), existing.updatedAt + 1L)

        val newParentId = when {
            clearParentTask -> null
            parentTaskId != null -> {
                validateNoCycle(id, parentTaskId)
                parentTaskId
            }
            else -> existing.parentTaskId
        }

        val newContainerId = when {
            clearContainer -> null
            containerId != null -> containerId
            else -> existing.containerId
        }

        val newDue = due ?: existing.due

        val newTitle = title?.let {
            require(it.isNotBlank()) { "Task title cannot be blank" }
            it.trim()
        } ?: existing.title

        val newDescription = description?.trim() ?: existing.description
        val newSortOrder = sortOrder ?: existing.sortOrder

        val targetChanged = when {
            clearLinkedHabit -> existing.linkedHabitUuid != null
            linkedHabitUuid != null -> linkedHabitUuid.trim() != (existing.linkedHabitUuid ?: "")
            else -> false
        }

        val newLinkedHabit = when {
            clearLinkedHabit -> null
            linkedHabitUuid != null -> linkedHabitUuid.trim().takeIf { it.isNotBlank() }
            else -> existing.linkedHabitUuid
        }

        val accrualReEnabled = existing.linkedHabitUuid != null &&
            !existing.habitTimeAccrualEnabled &&
            (habitTimeAccrualEnabled == true)

        val newAccrual = if (newLinkedHabit == null) {
            false
        } else {
            habitTimeAccrualEnabled ?: existing.habitTimeAccrualEnabled
        }

        val newEffectiveFrom = when {
            clearHabitLinkEffectiveFrom || newLinkedHabit == null -> null
            habitLinkEffectiveFrom != null -> {
                if (targetChanged || accrualReEnabled) {
                    maxOf(now, habitLinkEffectiveFrom)
                } else {
                    habitLinkEffectiveFrom
                }
            }
            targetChanged || accrualReEnabled -> now
            else -> existing.habitLinkEffectiveFrom
        }

        val updated = existing.copy(
            title = newTitle,
            important = if (clearImportant) null else important ?: existing.important,
            urgent = if (clearUrgent) null else urgent ?: existing.urgent,
            description = newDescription,
            containerId = newContainerId,
            due = newDue,
            legacyPlanReviewPending = if (due != null) false else existing.legacyPlanReviewPending,
            parentTaskId = newParentId,
            sortOrder = newSortOrder,
            updatedAt = now,
            linkedHabitUuid = newLinkedHabit,
            habitTimeAccrualEnabled = newAccrual,
            habitLinkEffectiveFrom = newEffectiveFrom,
        )

        repository.save(updated)
        syncManager?.enqueueUserTask(updated, "upsert", notifyQueueAppended)
        return updated
    }

    override fun toggleComplete(id: TaskId): UserTask {
        val existing = repository.getById(id)
            ?: throw IllegalArgumentException("Task $id not found")

        val now = maxOf(clock(), existing.updatedAt + 1L)
        val (newStatus, newCompletedAt) = if (existing.status == TaskStatus.PENDING) {
            TaskStatus.COMPLETED to now
        } else {
            TaskStatus.PENDING to null
        }

        val updated = existing.copy(
            status = newStatus,
            completedAt = newCompletedAt,
            updatedAt = now,
        )
        repository.save(updated)
        syncManager?.enqueueUserTask(updated, "upsert", notifyQueueAppended)
        return updated
    }

    override fun setCompleted(id: TaskId, completed: Boolean): UserTask {
        val existing = repository.getById(id)
            ?: throw IllegalArgumentException("Task $id not found")

        val targetStatus = if (completed) TaskStatus.COMPLETED else TaskStatus.PENDING
        if (existing.status == targetStatus) return existing
        val now = maxOf(clock(), existing.updatedAt + 1L)

        val updated = existing.copy(
            status = targetStatus,
            completedAt = if (completed) now else null,
            updatedAt = now,
        )
        repository.save(updated)
        syncManager?.enqueueUserTask(updated, "upsert", notifyQueueAppended)
        return updated
    }

    override fun resolveLegacyPlan(id: TaskId, accept: Boolean): UserTask {
        val existing = repository.getById(id)
            ?: throw IllegalArgumentException("Task $id not found")
        if (!existing.hasPendingLegacyPlan) return existing
        val now = maxOf(clock(), existing.updatedAt + 1L)
        val updated = if (accept) {
            val raw = requireNotNull(existing.legacyPlanDate)
            // Only the documented UTC epoch-day numeric encoding may be converted.
            // ISO input must pass strict validation; never normalize an invalid calendar date.
            val date = try {
                if (raw.toLongOrNull() != null) {
                    org.isoron.uhabits.core.userTasks.due.TaskDueDate.from(
                        requireNotNull(parseTaskPlannedDate(raw))
                    )
                } else {
                    org.isoron.uhabits.core.userTasks.due.TaskDueDate.parse(raw)
                }
            } catch (e: IllegalArgumentException) {
                throw InvalidLegacyPlanException(e)
            }
            existing.copy(due = TaskDue.Day(date), legacyPlanReviewPending = false, updatedAt = now)
        } else {
            existing.copy(legacyPlanReviewPending = false, updatedAt = now)
        }
        repository.save(updated)
        syncManager?.enqueueUserTask(updated, "upsert", notifyQueueAppended)
        return updated
    }

    override fun restoreTaskSnapshot(expectedCurrent: UserTask, previousState: UserTask): UserTask? {
        require(expectedCurrent.id == previousState.id) {
            "Snapshot ids must match: ${expectedCurrent.id} != ${previousState.id}"
        }
        val current = repository.getById(previousState.id) ?: return null
        if (current != expectedCurrent) return null

        val now = maxOf(clock(), current.updatedAt + 1L)
        val restored = previousState.copy(updatedAt = now)
        repository.save(restored)
        syncManager?.enqueueUserTask(restored, "upsert", notifyQueueAppended)
        return restored
    }

    override fun deleteTask(id: TaskId, cascadeSubtasks: Boolean) {
        if (cascadeSubtasks) {
            val subtasks = repository.getSubtasks(id)
            for (sub in subtasks) {
                deleteTask(sub.id, cascadeSubtasks = true)
            }
        }
        val now = maxOf(clock(), (repository.getById(id)?.updatedAt ?: Long.MIN_VALUE) + 1L)
        repository.delete(id)
        syncManager?.enqueueUserTaskDelete(id.value, now, notifyQueueAppended)
    }

    override fun reorderTasks(orderedIds: List<TaskId>) {
        val now = clock()
        val toUpdate = mutableListOf<UserTask>()
        val pendingById = mutableMapOf<TaskId, UserTask>()
        orderedIds.forEachIndexed { index, taskId ->
            val task = pendingById[taskId] ?: repository.getById(taskId)
                ?: return@forEachIndexed
            if (task.sortOrder != index) {
                val updated = task.copy(sortOrder = index, updatedAt = maxOf(now, task.updatedAt + 1L))
                toUpdate.add(updated)
                pendingById[taskId] = updated
            }
        }
        if (toUpdate.isNotEmpty()) {
            repository.saveAll(toUpdate)
            if (syncManager != null) {
                for (updated in toUpdate) {
                    syncManager.enqueueUserTask(updated, "upsert", notifyQueueAppended)
                }
            }
        }
    }

    private fun validateNoCycle(taskId: TaskId, targetParentId: TaskId) {
        if (taskId == targetParentId) {
            throw IllegalArgumentException("Cannot make task $taskId a subtask of itself")
        }

        var currentParent: TaskId? = targetParentId
        val visited = mutableSetOf(taskId)

        while (currentParent != null) {
            if (currentParent == taskId || !visited.add(currentParent)) {
                throw IllegalArgumentException("Cycle detected: setting parent of $taskId to $targetParentId would form a loop")
            }
            val parentTask = repository.getById(currentParent)
                ?: throw IllegalArgumentException("Parent task $currentParent does not exist")
            currentParent = parentTask.parentTaskId
        }
    }
}
