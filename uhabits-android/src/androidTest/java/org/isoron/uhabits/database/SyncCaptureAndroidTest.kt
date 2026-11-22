/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.runInTransaction
import org.isoron.uhabits.HabitsDatabaseOpener
import org.isoron.uhabits.core.DATABASE_VERSION
import org.isoron.uhabits.core.sync.EntryOpRepository
import org.isoron.uhabits.core.sync.SyncManager
import org.isoron.uhabits.core.sync.SyncQueueRepository
import org.isoron.uhabits.core.userTasks.TaskId
import org.isoron.uhabits.core.userTasks.UserTaskServiceImpl
import org.isoron.uhabits.core.userTasks.sqlite.SQLiteUserTaskRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SyncCaptureAndroidTest {
    @Test
    fun localCaptureOverlappingRemoteTransactionEnqueuesOnceWithoutEcho() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        check(instrumentation is TaskDueMigrationRunner)
        val context = instrumentation.targetContext
        val filename = "sync-capture-${UUID.randomUUID()}.db"
        val worker = Executors.newSingleThreadExecutor()
        try {
            HabitsDatabaseOpener(context, filename, DATABASE_VERSION).use { opener ->
                opener.setWriteAheadLoggingEnabled(true)
                val db = AndroidDatabase(opener.writableDatabase)
                val applying = CountDownLatch(1)
                val capturing = CountDownLatch(1)
                val queueDb = object : Database by db {
                    override fun prepareStatement(sql: String): PreparedStatement {
                        if (sql.startsWith("INSERT INTO SyncQueue")) capturing.countDown()
                        return db.prepareStatement(sql)
                    }
                }
                val queue = SyncQueueRepository(queueDb)
                val sync = SyncManager(queue, EntryOpRepository(db), { "device" }, { 10L })
                val taskRepo = SQLiteUserTaskRepository(db)
                val local = UserTaskServiceImpl(taskRepo, { 10L }, { "local" }).createTask("Local edit")
                val remote = UserTaskServiceImpl(taskRepo, { 10L }, { "remote" }, sync)
                val capture = worker.submit {
                    assertTrue(applying.await(10, TimeUnit.SECONDS))
                    try {
                        sync.enqueueUserTask(local)
                    } finally {
                        capturing.countDown()
                    }
                }
                db.runInTransaction {
                    sync.withCapturePaused {
                        remote.createTask("Remote edit")
                        applying.countDown()
                        assertTrue(capturing.await(10, TimeUnit.SECONDS))
                    }
                }
                capture.get(10, TimeUnit.SECONDS)
                assertEquals(local, taskRepo.getById(local.id))
                assertEquals("Remote edit", taskRepo.getById(TaskId("remote"))?.title)
                assertEquals("local", queue.findPending().single().entityUuid)
            }
        } finally {
            worker.shutdownNow()
            context.deleteDatabase(filename)
        }
    }

    @Test
    fun androidWireParserCanReadAndReserializeHistoricalUnescapedControls() {
        val notes = "Line 1\r\nLine 2\t\u0001"
        val legacy = "{\"notes\":\"Line 1\r\\nLine 2\t\u0001\"}"
        val payload = JSONObject(legacy)
        assertEquals(notes, payload.getString("notes"))
        assertTrue(payload.toString().none { it < ' ' })
        assertEquals(notes, JSONObject(payload.toString()).getString("notes"))
    }
}
