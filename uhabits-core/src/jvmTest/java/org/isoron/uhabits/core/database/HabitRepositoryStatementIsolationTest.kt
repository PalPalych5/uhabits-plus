/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.core.database

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.TestDatabaseHelper
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HabitRepositoryStatementIsolationTest {
    @Test
    fun overlappingExtensionWritesKeepMetadataWithItsOwnHabit() = withInterleaving(
        "INSERT OR REPLACE INTO HabitExtensions", pauseAfterBinding = true
    ) { db, overlap ->
        val habits = HabitRepository(db)
        val a = HabitExtensionData(habits.insert(HabitData(name = "Read")), "IDEAL", true)
        val b = HabitExtensionData(habits.insert(HabitData(name = "Walk")), "MINIMUM", false)
        val repository = HabitExtensionRepository(db)
        overlap({ repository.upsert(a) }, { repository.upsert(b) })
        assertEquals(a, repository.findByHabitId(a.habitId))
        assertEquals(b, repository.findByHabitId(b.habitId))
    }

    @Test
    fun overlappingBlockLookupsReadTheirOwnRows() = withInterleaving(
        "FROM HabitBlocks WHERE id", pauseAfterBinding = false
    ) { db, overlap ->
        val repository = HabitBlockRepository(db)
        val a = repository.insert(HabitBlockData(name = "Read", color = 1))
        val b = repository.insert(HabitBlockData(name = "Walk", color = 2))
        overlap(
            { assertEquals("Read", repository.findById(a)?.name) },
            { assertEquals("Walk", repository.findById(b)?.name) }
        )
    }

    private fun withInterleaving(
        query: String,
        pauseAfterBinding: Boolean,
        test: suspend (Database, suspend (() -> Unit, () -> Unit) -> Unit) -> Unit
    ) = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        val paused = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val first = AtomicBoolean(true)
        fun pause() {
            if (!first.getAndSet(false)) return
            paused.countDown()
            assertTrue(resume.await(5, TimeUnit.SECONDS))
        }
        val interleaved = object : Database by db {
            override fun prepareStatement(sql: String): PreparedStatement {
                val statement = db.prepareStatement(sql)
                if (query !in sql) return statement
                return object : PreparedStatement by statement {
                    override fun bindLong(index: Int, value: Long) {
                        statement.bindLong(index, value)
                        if (pauseAfterBinding && index == 1) pause()
                    }

                    override fun step() = statement.step().also {
                        if (!pauseAfterBinding) pause()
                    }
                }
            }
        }
        try {
            test(interleaved) { one, two ->
                val operation = async(Dispatchers.IO) { one() }
                try {
                    assertTrue(paused.await(5, TimeUnit.SECONDS))
                    two()
                } finally {
                    resume.countDown()
                    operation.join()
                }
                operation.await()
            }
        } finally {
            db.close()
        }
    }
}
