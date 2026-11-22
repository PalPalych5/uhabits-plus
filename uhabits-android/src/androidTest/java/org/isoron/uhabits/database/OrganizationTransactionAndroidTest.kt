/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.isoron.uhabits.HabitsDatabaseOpener
import org.isoron.uhabits.core.DATABASE_VERSION
import org.isoron.uhabits.core.containers.CreateContainer
import org.isoron.uhabits.core.containers.EditContainer
import org.isoron.uhabits.core.containers.OrganizationError
import org.isoron.uhabits.core.containers.OrganizationResult
import org.isoron.uhabits.core.containers.OrganizationRevision
import org.isoron.uhabits.core.containers.OrganizationServiceImpl
import org.isoron.uhabits.core.containers.OrganizationTransaction
import org.isoron.uhabits.core.containers.UnitOfWork
import org.isoron.uhabits.core.containers.sqlite.OrganizationSchema
import org.isoron.uhabits.core.containers.sqlite.SQLiteOrganizationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrganizationTransactionAndroidTest {
    @Test
    fun waitingWriterChecksRevisionAfterTheOuterWriterCommits() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        check(instrumentation is TaskDueMigrationRunner)
        val context = instrumentation.targetContext
        val filename = "organization-transaction-${UUID.randomUUID()}.db"
        val worker = Executors.newSingleThreadExecutor()
        try {
            HabitsDatabaseOpener(context, filename, DATABASE_VERSION).use { opener ->
                opener.setWriteAheadLoggingEnabled(true)
                val db = AndroidDatabase(opener.writableDatabase)
                OrganizationSchema.createSchema(db)
                val store = SQLiteOrganizationStore(db)
                val firstService = service(store, store)
                val first = firstService.create(CreateContainer("First")).getOrThrow()
                val second = firstService.create(CreateContainer("Second")).getOrThrow()
                val expected = firstService.currentRevision()
                val attemptingTransaction = CountDownLatch(1)
                val secondService = service(store, object : UnitOfWork {
                    override fun <T> executeInTransaction(block: (OrganizationTransaction) -> T): T {
                        attemptingTransaction.countDown()
                        return store.executeInTransaction(block)
                    }
                })

                val waiting = store.executeInTransaction {
                    val result = worker.submit<OrganizationResult<*>> {
                        secondService.edit(EditContainer(second.id, "Wrong revision", null, null,
                            "second-edit", expected))
                    }
                    assertTrue(attemptingTransaction.await(10, TimeUnit.SECONDS))
                    firstService.edit(EditContainer(first.id, "Committed", null, null,
                        "first-edit", expected)).getOrThrow()
                    result
                }

                assertEquals(
                    OrganizationResult.Failure(
                        OrganizationError.StaleRevision(expected, OrganizationRevision(expected.value + 1)),
                    ),
                    waiting.get(10, TimeUnit.SECONDS),
                )
                assertEquals("Committed", store.getContainer(first.id)?.name)
                assertEquals("Second", store.getContainer(second.id)?.name)
                assertEquals(null, store.getChangeByOpUuid("second-edit"))
            }
        } finally {
            worker.shutdownNow()
            context.deleteDatabase(filename)
        }
    }

    private fun service(store: SQLiteOrganizationStore, work: UnitOfWork) =
        OrganizationServiceImpl(store, work, store, store, { 1000L }, { UUID.randomUUID().toString() }, { true })
}
