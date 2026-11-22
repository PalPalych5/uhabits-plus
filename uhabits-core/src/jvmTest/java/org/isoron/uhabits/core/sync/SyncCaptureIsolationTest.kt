/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.isoron.platform.io.Database
import org.isoron.platform.io.TestDatabaseHelper
import org.isoron.platform.io.queryInt
import org.isoron.platform.io.runInTransaction
import org.isoron.uhabits.core.userTasks.UserTaskServiceImpl
import org.isoron.uhabits.core.userTasks.sqlite.SQLiteUserTaskRepository
import org.isoron.uhabits.core.userTasks.sqlite.UserTaskSchema
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncCaptureIsolationTest {
    @Test
    fun localTaskIsCapturedWhileRemoteApplyScopeIsActiveOnAnotherThread() = withDatabase { db, sync, queue ->
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val remote = launch(Dispatchers.IO) {
            sync.withCapturePaused {
                // Hold the apply scope at a point where no SQLite writer lock is held.
                entered.complete(Unit)
                runBlocking { resume.await() }
                db.runInTransaction { tasks(db, sync, "remote").createTask("Remote") }
            }
        }
        try {
            entered.await()
            db.runInTransaction { tasks(db, sync, "local").createTask("Local") }
        } finally {
            resume.complete(Unit)
            remote.join()
        }
        assertEquals(2, db.queryInt("SELECT COUNT(*) FROM UserTasks"))
        assertEquals("local", queue.findPending().single().entityUuid)
    }

    @Test
    fun suspendingPauseIsIsolatedAcrossCoroutinesAndRestoredOnCancellation() = withDatabase { db, sync, queue ->
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val import = launch {
            sync.withCapturePausedSuspend {
                withContext(Dispatchers.IO) {
                    assertFalse(sync.isCaptureEnabled())
                    db.runInTransaction { tasks(db, sync, "imported").createTask("Imported") }
                }
                sync.withCapturePaused { assertFalse(sync.isCaptureEnabled()) }
                sync.withCapturePausedSuspend { assertFalse(sync.isCaptureEnabled()) }
                entered.complete(Unit)
                finish.await()
            }
        }
        entered.await()
        tasks(db, sync, "during").createTask("During")
        import.cancelAndJoin()
        tasks(db, sync, "after").createTask("After")

        assertEquals(3, db.queryInt("SELECT COUNT(*) FROM UserTasks"))
        assertEquals(listOf("during", "after"), queue.findPending().map { it.entityUuid })
    }

    @Test
    fun nestedPauseRestoresOuterPauseAndExceptionRestoresCapture() = withDatabase { _, sync, _ ->
        assertFailsWith<IllegalStateException> {
            sync.withCapturePaused {
                assertFailsWith<IllegalArgumentException> {
                    sync.withCapturePaused { throw IllegalArgumentException() }
                }
                assertFalse(sync.isCaptureEnabled())
                error("apply failed")
            }
        }
        assertTrue(sync.isCaptureEnabled())
    }

    private fun tasks(db: Database, sync: SyncManager, id: String) =
        UserTaskServiceImpl(SQLiteUserTaskRepository(db), { 10L }, { id }, sync)

    private fun withDatabase(test: suspend kotlinx.coroutines.CoroutineScope.(Database, SyncManager, SyncQueueRepository) -> Unit) {
        runBlocking {
            withTimeout(10_000) {
                val db = TestDatabaseHelper.createEmptyDatabase()
                try {
                    UserTaskSchema.createSchema(db)
                    val queue = SyncQueueRepository(db)
                    val sync = SyncManager(queue, EntryOpRepository(db), { "device" }, { 10L })
                    test(db, sync, queue)
                } finally {
                    db.close()
                }
            }
        }
    }
}
