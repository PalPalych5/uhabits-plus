/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.StepResult
import org.isoron.platform.io.TestDatabaseHelper
import org.isoron.uhabits.core.database.AppSettingRepository
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedStatementIsolationTest {
    @Test
    fun diagnosticsCannotConsumeThePushReadersCursor() {
        runBlocking {
            val db = TestDatabaseHelper.createEmptyDatabase()
            try {
                val gate = Gate()
                val queue = SyncQueueRepository(db.wrapStatement("FROM SyncQueue WHERE pushed_at IS NULL") {
                    val original = this
                    object : PreparedStatement by this {
                        override fun step(): StepResult = original.step().also {
                            if (it == StepResult.ROW) gate.pauseWorker()
                        }
                    }
                })
                listOf("first", "second").forEach {
                    queue.insert(record(it))
                }
                val expected = listOf("first", "second")
                val push = async(Dispatchers.IO) { queue.findPending().map { it.opUuid } }
                try {
                    gate.awaitWorker()
                    assertEquals(expected, queue.findPending().map { it.opUuid })
                } finally {
                    gate.releaseWorker()
                    push.join()
                }
                assertEquals(expected, push.await())
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun concurrentFailureMarkingKeepsEachReasonWithItsQueueRow() {
        runBlocking {
            val db = TestDatabaseHelper.createEmptyDatabase()
            try {
                val gate = Gate()
                val queue = SyncQueueRepository(db.wrapStatement("UPDATE SyncQueue SET failed_at") {
                    val original = this
                    object : PreparedStatement by this {
                        override fun bindText(index: Int, value: String) {
                            original.bindText(index, value)
                            if (index == 2 && value == "first failure") gate.pauseWorker()
                        }
                    }
                })
                val first = queue.insert(record("first"))
                val second = queue.insert(record("second"))
                val marking = async(Dispatchers.IO) { queue.markFailed(first, 11, "first failure") }
                try {
                    gate.awaitWorker()
                    queue.markFailed(second, 22, "second failure")
                } finally {
                    gate.releaseWorker()
                    marking.join()
                }
                assertEquals(
                    listOf(11L to "first failure", 22L to "second failure"),
                    queue.findPending().map { it.failedAt to it.failureReason },
                )
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun overlappingSettingWritesKeepTheValueWithItsOwnKey() {
        runBlocking {
            val db = TestDatabaseHelper.createEmptyDatabase()
            try {
                val gate = Gate()
                val settings = AppSettingRepository(db.wrapStatement("INSERT OR REPLACE INTO AppSettings") {
                    val original = this
                    object : PreparedStatement by this {
                        override fun bindText(index: Int, value: String) {
                            original.bindText(index, value)
                            if (index == 1 && value == "local") gate.pauseWorker()
                        }
                    }
                })
                val local = async(Dispatchers.IO) { settings.putLong("local", 11) }
                try {
                    gate.awaitWorker()
                    settings.putLong("remote", 22)
                } finally {
                    gate.releaseWorker()
                    local.join()
                }
                local.await()
                assertEquals(11L, settings.getLong("local"))
                assertEquals(22L, settings.getLong("remote"))
            } finally {
                db.close()
            }
        }
    }

    private fun Database.wrapStatement(
        match: String,
        wrap: PreparedStatement.() -> PreparedStatement,
    ): Database = object : Database by this {
        override fun prepareStatement(sql: String): PreparedStatement {
            val stmt = this@wrapStatement.prepareStatement(sql)
            return if (match in sql) stmt.wrap() else stmt
        }
    }

    private fun record(id: String) = SyncQueueRecord(
        opUuid = id, entityType = "entry", entityUuid = id,
        operationType = "update", payloadJson = "{}", createdAt = 1, deviceId = "device",
    )

    private class Gate {
        val caller = Thread.currentThread()
        val paused = CountDownLatch(1)
        val resumed = CountDownLatch(1)

        fun pauseWorker() {
            if (Thread.currentThread() == caller) return
            paused.countDown()
            assertTrue(resumed.await(5, TimeUnit.SECONDS))
        }

        fun awaitWorker() = assertTrue(paused.await(5, TimeUnit.SECONDS))
        fun releaseWorker() = resumed.countDown()
    }
}
