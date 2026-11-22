/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.isoron.platform.io.Database
import org.isoron.platform.io.runInTransaction
import org.isoron.uhabits.core.userTasks.UserTask
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class TaskUndoEntry(
    val before: UserTask,
    val after: UserTask,
)

enum class BulkMutationLaunchResult {
    LAUNCHED,
    REJECTED,
}

sealed interface TaskBulkOutcome {
    val id: Long
    val datasetId: String

    data class Committed(
        override val id: Long,
        override val datasetId: String,
        val clearSelection: Boolean,
        val dismissSnackbar: Boolean,
        val clearLastUndo: Boolean,
        val undoMessage: String? = null,
        val undoEntries: List<TaskUndoEntry> = emptyList(),
    ) : TaskBulkOutcome

    data class CancelledBeforeCommit(
        override val id: Long,
        override val datasetId: String,
    ) : TaskBulkOutcome

    data class Failed(
        override val id: Long,
        override val datasetId: String,
        val errorMessageRes: Int,
        val cause: Throwable,
    ) : TaskBulkOutcome
}

class TaskBulkMutationCoordinator(
    val datasetId: String,
    private val db: Database,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val disposed = AtomicBoolean(false)
    private val nextOutcomeId = AtomicLong(1L)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val outcomeLock = Any()

    private var activeJob: Job? = null

    private var pendingOutcome: TaskBulkOutcome? = null
    private var pendingUndo: TaskBulkOutcome.Committed? = null

    @Volatile
    private var lastOutcome: TaskBulkOutcome? = null

    private var uiListener: ((TaskBulkOutcome) -> Unit)? = null

    fun launchMutation(
        logMessage: String,
        errorMessageRes: Int,
        block: () -> TaskBulkOutcome.Committed,
    ): BulkMutationLaunchResult {
        val job = synchronized(outcomeLock) {
            if (disposed.get() || activeJob?.isCompleted == false) {
                return BulkMutationLaunchResult.REJECTED
            }
            scope.launch(start = CoroutineStart.LAZY) {
                val outcome = try {
                    db.runInTransaction(block).copy(
                        id = nextOutcomeId.getAndIncrement(),
                        datasetId = datasetId,
                    )
                } catch (e: CancellationException) {
                    lastOutcome = TaskBulkOutcome.CancelledBeforeCommit(nextOutcomeId.getAndIncrement(), datasetId)
                    throw e
                } catch (e: Exception) {
                    Log.e("TaskBulkMutation", logMessage, e)
                    TaskBulkOutcome.Failed(nextOutcomeId.getAndIncrement(), datasetId, errorMessageRes, e)
                }
                lastOutcome = outcome
                synchronized(outcomeLock) {
                    if (disposed.get()) return@launch
                    pendingOutcome = outcome
                    if (outcome is TaskBulkOutcome.Committed) {
                        if (outcome.undoMessage != null && outcome.undoEntries.isNotEmpty()) {
                            pendingUndo = outcome
                        } else if (outcome.clearLastUndo || outcome.dismissSnackbar) {
                            pendingUndo = null
                        }
                    }
                }
                withContext(NonCancellable + mainDispatcher) {
                    val targetListener = synchronized(outcomeLock) {
                        if (!disposed.get() && pendingOutcome?.id == outcome.id) uiListener else null
                    }
                    targetListener?.invoke(outcome)
                }
            }.also { activeJob = it }
        }
        job.start()
        return BulkMutationLaunchResult.LAUNCHED
    }

    fun pendingUndo(): TaskBulkOutcome.Committed? = synchronized(outcomeLock) {
        pendingUndo
    }

    fun discardUndo(outcomeId: Long) {
        synchronized(outcomeLock) {
            if (pendingUndo?.id == outcomeId) pendingUndo = null
        }
    }

    fun attachUiListener(listener: (TaskBulkOutcome) -> Unit) {
        val pending = synchronized(outcomeLock) {
            if (disposed.get()) return
            uiListener = listener
            pendingOutcome
        }
        if (pending != null && !disposed.get()) {
            listener(pending)
        }
    }

    fun detachUiListener(listener: (TaskBulkOutcome) -> Unit) {
        synchronized(outcomeLock) {
            if (uiListener === listener) {
                uiListener = null
            }
        }
    }

    fun peekPendingOutcome(): TaskBulkOutcome? = synchronized(outcomeLock) {
        if (disposed.get()) null else pendingOutcome
    }

    fun lastOutcome(): TaskBulkOutcome? = lastOutcome

    fun acknowledgeOutcome(outcomeId: Long) {
        synchronized(outcomeLock) {
            val current = pendingOutcome
            if (current != null && current.id == outcomeId) {
                pendingOutcome = null
            }
        }
    }

    fun dispose(onIdle: () -> Unit = {}) {
        val job = synchronized(outcomeLock) {
            if (!disposed.compareAndSet(false, true)) return
            pendingOutcome = null
            pendingUndo = null
            uiListener = null
            activeJob
        }
        scope.cancel()
        if (job == null) onIdle() else job.invokeOnCompletion { onIdle() }
    }

    suspend fun awaitIdle() {
        synchronized(outcomeLock) { activeJob }?.join()
    }
}
