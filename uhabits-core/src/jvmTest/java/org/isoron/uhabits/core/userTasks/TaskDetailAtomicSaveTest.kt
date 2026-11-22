/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.userTasks

import kotlinx.coroutines.runBlocking
import org.isoron.platform.io.Database
import org.isoron.platform.io.TestDatabaseHelper
import org.isoron.platform.io.queryInt
import org.isoron.platform.io.run
import org.isoron.uhabits.core.sync.EntryOpRepository
import org.isoron.uhabits.core.sync.SyncManager
import org.isoron.uhabits.core.sync.SyncQueueRepository
import org.isoron.uhabits.core.userTasks.due.TaskDue
import org.isoron.uhabits.core.userTasks.sqlite.SQLiteUserTaskRepository
import org.isoron.uhabits.core.userTasks.sqlite.UserTaskSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.SQLException

class TaskDetailAtomicSaveTest {
    @Test
    fun propertiesAndCompletionCommitBeforeSyncNotification() = withFixture { fixture ->
        val saved = fixture.save()

        assertEquals(saved, fixture.repository.getById(fixture.initial.id))
        assertEquals("Updated title", saved.title)
        assertEquals(fixture.due, saved.due)
        assertTrue(saved.isCompleted)
        assertEquals(12L, saved.completedAt)
        assertEquals(12L, saved.updatedAt)
        assertEquals(3, fixture.queue.findPending().size)
        assertEquals(listOf(saved), fixture.observedTasks)
    }

    @Test
    fun completionFailureRollsBackPropertiesAndTheirQueueEvent() = withFixture { fixture ->
        fixture.db.run(
            """CREATE TRIGGER fail_completion BEFORE UPDATE ON UserTasks
               WHEN NEW.status = 'COMPLETED'
               BEGIN SELECT RAISE(ABORT, 'injected completion failure'); END"""
        )

        assertThrows(SQLException::class.java) { fixture.save() }

        fixture.assertUnchanged()
    }

    @Test
    fun secondQueueWriteFailureRollsBackBothTaskUpdatesAndOutbox() = withFixture { fixture ->
        fixture.db.run(
            """CREATE TRIGGER fail_queue BEFORE INSERT ON SyncQueue
               WHEN NEW.entity_type = 'user_task' AND NEW.created_at = 12
               BEGIN SELECT RAISE(ABORT, 'injected queue failure'); END"""
        )

        assertThrows(SQLException::class.java) { fixture.save() }

        fixture.assertUnchanged()
    }

    @Test
    fun pausedCaptureStillCommitsLocalEditWithoutAnOutboxEvent() = withFixture { fixture ->
        val saved = fixture.sync.withCapturePaused { fixture.save() }

        assertEquals(saved, fixture.repository.getById(fixture.initial.id))
        assertTrue(saved.isCompleted)
        assertEquals(1, fixture.queue.findPending().size)
        assertTrue(fixture.observedTasks.isEmpty())
    }

    private fun withFixture(test: (Fixture) -> Unit) = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        try {
            UserTaskSchema.createSchema(db)
            test(Fixture(db))
        } finally {
            db.close()
        }
    }

    private class Fixture(val db: Database) {
        val repository = SQLiteUserTaskRepository(db)
        val queue = SyncQueueRepository(db)
        val sync = SyncManager(queue, EntryOpRepository(db), { "test-device" }, { 10L })
        private val tasks = UserTaskServiceImpl(repository, { 10L }, { "task-id" }, sync)
        val initial = tasks.createTask("Original title")
        val due = TaskDue.Timed.local(1792753200000L, "Asia/Novosibirsk")
        val observedTasks = mutableListOf<UserTask>()

        init {
            sync.onQueueAppended = {
                assertFalse(db.inTransaction())
                assertEquals(3, db.queryInt("SELECT COUNT(*) FROM SyncQueue"))
                observedTasks.add(requireNotNull(repository.getById(initial.id)))
            }
        }

        fun save(): UserTask = tasks.runAtomic(db) { edits ->
            edits.updateTask(initial.id, title = "Updated title", due = due)
            edits.setCompleted(initial.id, true)
        }

        fun assertUnchanged() {
            assertEquals(initial, repository.getById(initial.id))
            assertEquals(1, queue.findPending().size)
            assertTrue(observedTasks.isEmpty())
        }
    }
}
