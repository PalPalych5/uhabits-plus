/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.containers

import java.nio.file.Files
import java.sql.SQLException
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.isoron.platform.io.Database
import org.isoron.platform.io.JavaDatabaseOpener
import org.isoron.platform.io.queryInt
import org.isoron.platform.io.run
import org.isoron.uhabits.core.containers.sqlite.OrganizationSchema
import org.isoron.uhabits.core.containers.sqlite.SQLiteOrganizationStore
import org.junit.Test

class OrganizationTransactionIntegrityTest {
    @Test
    fun editsToDifferentContainersCannotBothCommitWithTheSameRevision() = withDatabase { db, store, secondStore ->
        val setup = service(store)
        val first = setup.create(CreateContainer("First")).getOrThrow()
        val second = setup.create(CreateContainer("Second")).getOrThrow()
        val revision = setup.currentRevision()
        val (winner, stale) = interleave(
            store, secondStore,
            { it.edit(EditContainer(first.id, "Changed first", null, null, "edit-first", revision)) },
            { it.edit(EditContainer(second.id, "Changed second", null, null, "edit-second", revision)) },
        )
        assertEquals("Changed first", winner.getOrThrow().name)
        assertEquals(
            OrganizationResult.Failure(OrganizationError.StaleRevision(revision, OrganizationRevision(4))),
            stale,
        )
        assertEquals("Second", store.getContainer(second.id)?.name)
        assertEquals(3, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
    }

    @Test
    fun concurrentExactRetryReturnsTheCreatedContainerAfterShiftingSiblings() = withDatabase { db, store, secondStore ->
        val setup = service(store)
        val existingId = ContainerId("remote-container")
        store.executeInTransaction { tx ->
            val revision = OrganizationRevision(2)
            tx.recordChange(OrganizationChangeRecord(revision, "remote", 1000, "UPSERT", "REMOTE_SYNC", "{}"))
            tx.saveContainer(
                Container(existingId, null, "Existing", null, null, 0, false, 1000, 1000, null, revision)
            )
            tx.updateState(revision)
        }
        val request = CreateContainer("Inserted", siblingOrder = 0, opUuid = "insert-front")
        val (created, retried) = interleave(store, secondStore, { it.create(request) }, { it.create(request) })
        assertEquals(created.getOrThrow(), retried.getOrThrow())
        assertEquals(1, store.getContainer(existingId)?.siblingOrder)
        assertEquals(2, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
        setup.edit(EditContainer(created.getOrThrow().id, "Renamed", null, null,
            expectedRevision = setup.currentRevision())).getOrThrow()
        assertEquals(created.getOrThrow().id, setup.create(request).getOrThrow().id)
    }

    @Test
    fun conflictingConcurrentPayloadIsRejectedByTheService() = withDatabase { db, store, secondStore ->
        val request = CreateContainer("Winner", opUuid = "shared")
        val (created, conflict) = interleave(
            store, secondStore, { it.create(request) }, { it.create(request.copy(name = "Conflicting")) },
        )
        assertEquals("Winner", created.getOrThrow().name)
        assertEquals(OrganizationResult.Failure(OrganizationError.OperationPayloadMismatch("shared")), conflict)
        assertEquals(listOf("Winner"), store.getAllContainers().map { it.name })
        assertEquals(1, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
    }

    @Test
    fun firstWritersInitializeOneStateRowAndAdvanceRevisionMonotonically() = withDatabase { db, store, secondStore ->
        assertEquals(0, db.queryInt("SELECT COUNT(*) FROM OrganizationState"))
        val (first, second) = interleave(
            store, secondStore,
            { it.create(CreateContainer("First")) }, { it.create(CreateContainer("Second")) },
        )
        assertEquals(OrganizationRevision(2), first.getOrThrow().revision)
        assertEquals(OrganizationRevision(3), second.getOrThrow().revision)
        assertEquals(OrganizationRevision(3), store.readState().currentRevision)
        assertEquals(1, db.queryInt("SELECT COUNT(*) FROM OrganizationState"))
    }

    @Test
    fun failedInitializationRollsBackAndTheSameOperationCanRetry() = withDatabase { db, store, _ ->
        val setup = service(store)
        val request = CreateContainer("Retried", opUuid = "retry", expectedRevision = OrganizationRevision(1))
        db.run("CREATE TRIGGER fail_revision BEFORE UPDATE ON OrganizationState BEGIN SELECT RAISE(ABORT, 'test rollback'); END")
        assertFailsWith<SQLException> { setup.create(request) }
        assertEquals(0, db.queryInt("SELECT COUNT(*) FROM OrganizationState"))
        assertEquals(0, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
        assertEquals(0, db.queryInt("SELECT COUNT(*) FROM ContainerHistory"))
        assertEquals(emptyList(), store.getAllContainers())
        db.run("DROP TRIGGER fail_revision")
        assertEquals(OrganizationRevision(2), setup.create(request).getOrThrow().revision)
        assertEquals(1, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
    }

    @Test
    fun nestedRevisionsObserveTheirOuterTransactionAndRollBackTogether() = withDatabase { db, store, _ ->
        val setup = service(store)
        db.run(
            """INSERT INTO OrganizationState (
                id, dataset_uuid, foundation_version, mode, cutover_revision,
                current_revision, cutover_at, source_schema_version, source_snapshot_sha256
            ) VALUES (1, 'existing', 1, 'CONTAINER_LOCAL', 1, 1, 0, 29, '')""",
        )
        val create = CreateContainer("Before", expectedRevision = OrganizationRevision(1), opUuid = "nested-create")
        val rollback = OrganizationResult.Failure(OrganizationError.StorageError("test rollback"))
        assertEquals(rollback, store.executeInTransaction {
            val container = setup.create(create).getOrThrow()
            val edit = EditContainer(container.id, "After", null, null, "nested-edit", container.revision)
            assertEquals(OrganizationRevision(3), setup.edit(edit).getOrThrow().revision)
            rollback
        })
        assertEquals(1, db.queryInt("SELECT COUNT(*) FROM OrganizationState WHERE dataset_uuid = 'existing'"))
        assertEquals(OrganizationRevision(1), setup.currentRevision())
        assertEquals(emptyList(), store.getAllContainers())
        assertEquals(OrganizationRevision(2), setup.create(create).getOrThrow().revision)
        assertEquals(1, db.queryInt("SELECT COUNT(*) FROM OrganizationState WHERE dataset_uuid = 'existing'"))
    }

    @Test
    fun readOnlyRejectionsDoNotPoisonAnOuterTransaction() = withDatabase { db, store, _ ->
        val setup = service(store)
        val initialRevision = setup.currentRevision()
        val request = CreateContainer("First", opUuid = "first")
        store.executeInTransaction {
            val first = setup.create(request).getOrThrow()
            assertEquals(
                OrganizationResult.Failure(OrganizationError.StaleRevision(initialRevision, first.revision)),
                setup.create(CreateContainer("Stale", expectedRevision = initialRevision)),
            )
            assertEquals(
                OrganizationResult.Failure(OrganizationError.OperationPayloadMismatch("first")),
                setup.create(request.copy(name = "Conflicting")),
            )
            assertEquals(first, setup.create(request).getOrThrow())
            setup.create(CreateContainer("Second", expectedRevision = first.revision)).getOrThrow()
        }
        assertEquals(listOf("First", "Second"), store.getAllContainers().map { it.name })
        assertEquals(OrganizationRevision(initialRevision.value + 2), setup.currentRevision())
        assertEquals(2, db.queryInt("SELECT COUNT(*) FROM OrganizationChanges"))
    }

    private fun <T> interleave(
        firstStore: SQLiteOrganizationStore,
        secondStore: SQLiteOrganizationStore,
        first: (OrganizationService) -> T,
        second: (OrganizationService) -> T,
    ): Pair<T, T> {
        val ready = CyclicBarrier(2)
        val firstCommitted = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        fun gated(store: SQLiteOrganizationStore, firstWriter: Boolean) = object : UnitOfWork {
            override fun <R> executeInTransaction(block: (OrganizationTransaction) -> R): R {
                ready.await(10, TimeUnit.SECONDS)
                if (!firstWriter) check(firstCommitted.await(10, TimeUnit.SECONDS))
                return store.executeInTransaction(block)
            }
        }
        try {
            val firstResult = pool.submit<T> {
                try {
                    first(service(firstStore, gated(firstStore, true)))
                } finally {
                    firstCommitted.countDown()
                }
            }
            val secondResult = pool.submit<T> { second(service(secondStore, gated(secondStore, false))) }
            return firstResult.get(15, TimeUnit.SECONDS) to secondResult.get(15, TimeUnit.SECONDS)
        } finally {
            pool.shutdownNow()
            check(pool.awaitTermination(15, TimeUnit.SECONDS))
        }
    }

    private val nextId = AtomicInteger()

    private fun service(store: SQLiteOrganizationStore, work: UnitOfWork = store): OrganizationService =
        OrganizationServiceImpl(store, work, store, store, { 1000L }, { "id-${nextId.incrementAndGet()}" }, { true })

    private fun withDatabase(test: (Database, SQLiteOrganizationStore, SQLiteOrganizationStore) -> Unit) {
        val file = Files.createTempFile("organization-transaction-", ".db")
        val db = JavaDatabaseOpener().open(file.toString())
        try {
            db.run("CREATE TABLE Habits(id INTEGER PRIMARY KEY, uuid TEXT UNIQUE)")
            OrganizationSchema.createSchema(db)
            OrganizationSchema.enableForeignKeys(db)
            val secondDb = JavaDatabaseOpener().open(file.toString())
            try {
                OrganizationSchema.enableForeignKeys(secondDb)
                test(db, SQLiteOrganizationStore(db), SQLiteOrganizationStore(secondDb))
            } finally {
                secondDb.close()
            }
        } finally {
            db.close()
            Files.delete(file)
        }
    }
}
