/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.TestDatabaseHelper
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncConcurrentInsertTest {
    @Test
    fun concurrentQueueInsertsKeepBothOperationIdsAndPayloads() {
        interleave { db, insertBetweenBindings ->
            val queue = SyncQueueRepository(db)
            val local = SyncQueueRecord(
                opUuid = "local", entityType = "user_task", entityUuid = "task",
                operationType = "upsert", payloadJson = """{"title":"changed"}""", createdAt = 2, deviceId = "device"
            )
            val bootstrap = local.copy(opUuid = "bootstrap", entityUuid = "other", payloadJson = "{}", createdAt = 1)
            insertBetweenBindings({ queue.insert(local) }, { queue.insert(bootstrap) })
            assertEquals(listOf(bootstrap, local), queue.findPending().map { it.copy(queueId = null) })
        }
    }

    @Test
    fun localEntryOperationAndRemoteApplyKeepBothRecords() {
        interleave { db, insertBetweenBindings ->
            val operations = EntryOpRepository(db)
            val local = EntryOpRecord("local", "habit", 0, 12, "ADD", "local note", "device", 2)
            val remote = local.copy(opUuid = "remote", deltaValue = 5, notes = null, deviceId = "remote", createdAt = 1)
            insertBetweenBindings({ operations.insert(local) }, { operations.insert(remote) })
            assertEquals(listOf(remote, local), operations.findActive("habit", 0))
        }
    }

    private fun interleave(
        test: suspend (Database, suspend (first: () -> Unit, second: () -> Unit) -> Unit) -> Unit,
    ) = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        val firstBound = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val interleaved = object : Database by db {
            override fun prepareStatement(sql: String): PreparedStatement {
                val statement = db.prepareStatement(sql)
                return object : PreparedStatement by statement {
                    override fun bindText(index: Int, value: String) {
                        statement.bindText(index, value)
                        if (index == 1 && value == "local") {
                            firstBound.countDown()
                            assertTrue(resume.await(5, TimeUnit.SECONDS))
                        }
                    }
                }
            }
        }
        try {
            test(interleaved) { first, second ->
                val inserting = async(Dispatchers.IO) { first() }
                try {
                    assertTrue(firstBound.await(5, TimeUnit.SECONDS))
                    second()
                } finally {
                    resume.countDown()
                    // Only binding overlaps. Finish the first write before leaving the fixture.
                    inserting.join()
                }
                inserting.await()
            }
        } finally {
            db.close()
        }
    }
}
