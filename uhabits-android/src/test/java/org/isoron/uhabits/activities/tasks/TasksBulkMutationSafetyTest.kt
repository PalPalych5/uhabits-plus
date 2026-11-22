/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.CoroutineContext
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.uhabits.core.userTasks.TaskId
import org.isoron.uhabits.core.userTasks.TaskStatus
import org.isoron.uhabits.core.userTasks.UserTask
import org.isoron.uhabits.core.userTasks.due.TaskDue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class TasksBulkMutationSafetyTest {

    private class FakeDatabase : Database {
        val beginCount = AtomicInteger(0)
        val successCount = AtomicInteger(0)
        val endCount = AtomicInteger(0)
        override fun prepareStatement(sql: String): PreparedStatement = error("unused")
        override fun beginTransaction() {
            beginCount.incrementAndGet()
        }
        override fun setTransactionSuccessful() {
            successCount.incrementAndGet()
        }
        override fun endTransaction() {
            endCount.incrementAndGet()
        }
        override fun close() = Unit
    }

    private fun sampleTask(id: String, completed: Boolean): UserTask = UserTask(
        id = TaskId(id),
        title = "Task $id",
        status = if (completed) TaskStatus.COMPLETED else TaskStatus.PENDING,
        due = TaskDue.None,
        createdAt = 1000L,
        updatedAt = 1000L,
    )

    @Test
    fun `dispose before transaction starts yields CancelledBeforeCommit and never begins transaction`() = runBlocking {
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = Dispatchers.Unconfined,
        )
        coordinator.dispose()

        val result = coordinator.launchMutation("test", 0) {
            TaskBulkOutcome.Committed(0L, "", true, false, false)
        }
        assertEquals(BulkMutationLaunchResult.REJECTED, result)
        assertEquals(0, db.beginCount.get())
        assertNull(coordinator.peekPendingOutcome())
    }

    @Test
    fun `disposing an IO job queued before first execution releases database owner`() = runBlocking {
        val dispatched = ArrayDeque<Runnable>()
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = object : CoroutineDispatcher() {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    dispatched.addLast(block)
                }
            },
            mainDispatcher = Dispatchers.Unconfined,
        )
        assertEquals(BulkMutationLaunchResult.LAUNCHED, coordinator.launchMutation("queued", 0) {
            error("Cancelled work must not enter a database transaction")
        })
        var idle = false
        coordinator.dispose { idle = true }
        assertFalse(idle)
        while (dispatched.isNotEmpty()) dispatched.removeFirst().run()
        assertTrue(idle)
        assertEquals(0, db.beginCount.get())
    }

    @Test
    fun `commit survives UI detach and delivers Undo to recreated UI until acknowledged`() = runBlocking {
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = Dispatchers.Unconfined,
        )
        val enteredTx = CountDownLatch(1)
        val releaseTx = CountDownLatch(1)

        val firstUiOutcomes = mutableListOf<TaskBulkOutcome>()
        val firstListener: (TaskBulkOutcome) -> Unit = { firstUiOutcomes.add(it) }
        coordinator.attachUiListener(firstListener)

        val undoEntries = listOf(TaskUndoEntry(sampleTask("1", false), sampleTask("1", true)))
        val launchResult = coordinator.launchMutation("complete", 0) {
            enteredTx.countDown()
            assertTrue(releaseTx.await(5, TimeUnit.SECONDS))
            TaskBulkOutcome.Committed(
                id = 0L,
                datasetId = "",
                clearSelection = true,
                dismissSnackbar = false,
                clearLastUndo = false,
                undoMessage = "Completed 1",
                undoEntries = undoEntries,
            )
        }
        assertEquals(BulkMutationLaunchResult.LAUNCHED, launchResult)
        assertTrue(enteredTx.await(5, TimeUnit.SECONDS))

        // Simulate UI detaching before commit completes
        coordinator.detachUiListener(firstListener)
        releaseTx.countDown()
        coordinator.awaitIdle()

        assertEquals(1, db.successCount.get())
        assertTrue(firstUiOutcomes.isEmpty())
        val pending = coordinator.peekPendingOutcome() as? TaskBulkOutcome.Committed
        assertNotNull(pending)
        assertEquals(undoEntries, pending!!.undoEntries)

        // Simulate recreated UI attaching: receives Undo without losing it until acknowledged
        val secondUiOutcomes = mutableListOf<TaskBulkOutcome>()
        coordinator.attachUiListener { secondUiOutcomes.add(it) }
        assertEquals(1, secondUiOutcomes.size)
        assertNotNull(coordinator.peekPendingOutcome())

        coordinator.acknowledgeOutcome(pending.id)
        assertNull(coordinator.peekPendingOutcome())
        assertEquals(pending, coordinator.pendingUndo())
        coordinator.discardUndo(pending.id)
        assertNull(coordinator.pendingUndo())
    }

    @Test
    fun `overlapping mutation is rejected while in-flight and accepted after completion`() = runBlocking {
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = Dispatchers.Unconfined,
        )
        val enteredTx = CountDownLatch(1)
        val releaseTx = CountDownLatch(1)

        val first = coordinator.launchMutation("first", 0) {
            enteredTx.countDown()
            assertTrue(releaseTx.await(5, TimeUnit.SECONDS))
            TaskBulkOutcome.Committed(0L, "", true, false, false)
        }
        assertEquals(BulkMutationLaunchResult.LAUNCHED, first)
        assertTrue(enteredTx.await(5, TimeUnit.SECONDS))

        val overlapping = coordinator.launchMutation("second", 0) {
            TaskBulkOutcome.Committed(0L, "", true, false, false)
        }
        assertEquals(BulkMutationLaunchResult.REJECTED, overlapping)

        releaseTx.countDown()
        coordinator.awaitIdle()

        val afterIdle = coordinator.launchMutation("third", 0) {
            TaskBulkOutcome.Committed(0L, "", true, false, false)
        }
        assertEquals(BulkMutationLaunchResult.LAUNCHED, afterIdle)
        coordinator.awaitIdle()
        assertEquals(2, db.successCount.get())
    }

    @Test
    fun `dispose defers onIdle callback until in-flight transaction finishes and clears pending Undo`() = runBlocking {
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = Dispatchers.Unconfined,
        )
        val enteredTx = CountDownLatch(1)
        val releaseTx = CountDownLatch(1)
        val idleCalled = AtomicBoolean(false)
        val idleLatch = CountDownLatch(1)

        coordinator.launchMutation("in-flight", 0) {
            enteredTx.countDown()
            assertTrue(releaseTx.await(5, TimeUnit.SECONDS))
            TaskBulkOutcome.Committed(
                id = 0L,
                datasetId = "",
                clearSelection = true,
                dismissSnackbar = false,
                clearLastUndo = false,
                undoMessage = "Old dataset undo",
                undoEntries = listOf(TaskUndoEntry(sampleTask("1", false), sampleTask("1", true))),
            )
        }
        assertTrue(enteredTx.await(5, TimeUnit.SECONDS))

        coordinator.dispose {
            idleCalled.set(true)
            idleLatch.countDown()
        }

        // Must not fire onIdle while transaction is still running
        assertFalse(idleCalled.get())
        assertNull(coordinator.peekPendingOutcome())

        releaseTx.countDown()
        assertTrue(idleLatch.await(5, TimeUnit.SECONDS))
        assertTrue(idleCalled.get())
        assertNull(coordinator.peekPendingOutcome())
    }

    @Test
    fun `acknowledged outcome is not delivered twice when main dispatch lags`() = runBlocking {
        val db = FakeDatabase()
        val queuedMainTasks = mutableListOf<Runnable>()
        val mainDispatched = CountDownLatch(1)
        val queuingMainDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                synchronized(queuedMainTasks) {
                    queuedMainTasks.add(block)
                }
                mainDispatched.countDown()
            }
        }
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = queuingMainDispatcher,
        )

        coordinator.launchMutation("complete", 0) {
            TaskBulkOutcome.Committed(0L, "", true, false, false, "Completed", emptyList())
        }
        assertTrue(mainDispatched.await(5, TimeUnit.SECONDS))

        // Simulate onResume() attaching and acknowledging before queued main dispatch runs
        val delivered = AtomicInteger(0)
        coordinator.attachUiListener { outcome ->
            delivered.incrementAndGet()
            coordinator.acknowledgeOutcome(outcome.id)
        }
        assertEquals(1, delivered.get())

        // Now flush the queued main-thread notification: must NOT deliver a second time
        val toRun = synchronized(queuedMainTasks) { queuedMainTasks.toList() }
        toRun.forEach { it.run() }
        coordinator.awaitIdle()

        assertEquals(1, delivered.get())
    }

    @Test
    fun `dispose invokes onIdle strictly once even when called repeatedly`() = runBlocking {
        val db = FakeDatabase()
        val coordinator = TaskBulkMutationCoordinator(
            datasetId = "ds-1",
            db = db,
            ioDispatcher = Dispatchers.IO,
            mainDispatcher = Dispatchers.Unconfined,
        )
        val idleCount = AtomicInteger(0)
        coordinator.dispose { idleCount.incrementAndGet() }
        coordinator.dispose { idleCount.incrementAndGet() }
        assertEquals(1, idleCount.get())
    }
}
