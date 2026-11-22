package org.isoron.uhabits.sync

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeout
import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.querySingle
import org.isoron.platform.io.run
import org.isoron.platform.io.runInTransaction
import org.isoron.uhabits.core.containers.session.DatasetSessionFactory
import org.isoron.uhabits.core.sync.SyncQueueRecord
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SyncInboxContextTest {
    private val harness = SyncCoordinatorNextTest()

    @Test
    fun transportEnrichesCanonicalLegacyTaskPayloadWithoutChangingStoredJson() = runBlocking {
        val db = harness.createTestDatabase()
        val backend = SyncCoordinatorNextTest.InMemorySyncBackend()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        val stored = """{"title":"Legacy","planned_date":"2026-11-22"}"""
        try {
            db.run(
                """INSERT INTO UserTasks (id, title, description, status, due_kind, due_date,
                       sort_order, created_at, updated_at)
                   VALUES ('legacy-task', 'Legacy', '', 'PENDING', 'DAY', '2026-11-22', 0, 100, 100)"""
            )
            env.modelFactory.syncQueueRepository.insert(
                SyncQueueRecord(opUuid = "legacy-op", entityType = "user_task", entityUuid = "legacy-task",
                    operationType = "upsert", payloadJson = stored, createdAt = 100, deviceId = "device")
            )
            assertTrue(env.coordinator.runSync(manual = true) is SyncRunResult.Success)
            val pushed = JSONObject(backend.remoteLogs.single { it.opUuid == "legacy-op" }.payloadJson)
            assertEquals("DAY", pushed.getString("due_kind"))
            assertEquals("2026-11-22", pushed.getString("due_date"))
            assertEquals(stored, db.querySingle("SELECT payload_json FROM SyncQueue WHERE op_uuid = 'legacy-op'") {
                it.getText(0)
            })
        } finally { env.coordinator.dispose(); db.close() }
    }

    @Test
    fun pendingChangesRemainWithPreviousAccountAfterSignOut() = runBlocking {
        val base = SyncCoordinatorNextTest.InMemorySyncBackend()
        val backend = object : SyncBackend by base {
            override suspend fun signIn(config: SupabaseSyncConfig, email: String, password: String) =
                SyncSession("token", "refresh", if (email == "other@example.com") "user-2" else "user-1",
                    email, 9999999999L)
        }
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        try {
            env.modelFactory.syncManager.enqueueAppSettingChange("local", 1L)
            assertTrue(env.coordinator.signOut() is SyncRunResult.Success)
            val result = env.coordinator.signIn("other@example.com", "password")
            assertTrue(result is SyncRunResult.Failure)
            assertEquals("previous_account_pending", (result as SyncRunResult.Failure).technicalMessage)
            assertEquals("user-1", env.modelFactory.syncStateRepository.getAccountUserId())
            assertTrue(env.modelFactory.syncQueueRepository.hasPending())
            assertTrue(env.coordinator.signIn("user@example.com", "password") is SyncRunResult.Success)
        } finally { env.coordinator.dispose(); db.close() }
    }

    @Test
    fun containerParentIsResolvedAcrossBatchesWithoutReplayingAnOlderMove() = runBlocking {
        val db = harness.createTestDatabase()
        val backend = SyncCoordinatorNextTest.InMemorySyncBackend()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        fun container(id: String, logId: Long, parent: String? = null, updatedAt: Long = logId) =
            RemoteSyncEvent(logId, "op-$logId", "container", id, "update",
                """{"name":"$id","parent_uuid":${parent?.let { "\"$it\"" } ?: "null"}}""",
                updatedAt, "remote")
        fun parentOf(child: String) = db.querySingle(
            "SELECT p.uuid FROM Containers c JOIN Containers p ON p.id = c.parent_id WHERE c.uuid = ?", child
        ) { it.getText(0) }
        try {
            db.runInTransaction {
                env.coordinator.applyRemoteEvents(listOf(container("child", 10, "parent")))
                env.modelFactory.syncStateRepository.setCursor(10)
            }
            assertEquals(1, env.modelFactory.syncInboxRepository.count())
            db.runInTransaction {
                env.coordinator.applyRemoteEvents(listOf(container("parent", 11)))
            }
            assertEquals(1, env.coordinator.replayInbox(ignoreBackoff = true))
            assertEquals("parent", parentOf("child"))
            db.runInTransaction {
                env.coordinator.applyRemoteEvents(listOf(
                    container("child", 12, "other"),
                    container("child", 13, updatedAt = 12),
                    container("other", 14),
                ))
            }
            env.coordinator.replayInbox(ignoreBackoff = true)
            assertNull(parentOf("child"))
            assertEquals(0, env.modelFactory.syncInboxRepository.count())
        } finally { env.coordinator.dispose(); db.close() }
    }

    @Test
    fun queueAppendDoesNotWaitForCoordinatorMonitorInsideWriteTransaction() = runBlocking {
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, SyncCoordinatorNextTest.InMemorySyncBackend(), "device")
        val writer = Executors.newSingleThreadExecutor()
        val writerEntered = CountDownLatch(1)
        try {
            synchronized(env.coordinator) {
                // Simulate sync owning the monitor while it needs the SQLite writer.
                val write = writer.submit {
                    db.runInTransaction {
                        writerEntered.countDown()
                        env.modelFactory.syncManager.enqueueAppSettingChange("local", 1L)
                    }
                }
                assertTrue(writerEntered.await(5, TimeUnit.SECONDS))
                write.get(5, TimeUnit.SECONDS)
            }
            assertEquals("local", env.modelFactory.syncQueueRepository.findPending().single().entityUuid)
        } finally {
            writer.shutdown()
            assertTrue(writer.awaitTermination(10, TimeUnit.SECONDS))
            env.coordinator.dispose()
            db.close()
        }
    }

    @Test
    fun suspendedSignInCannotTouchClosedDatasetAfterDisposal() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val backend = object : SyncBackend by SyncCoordinatorNextTest.InMemorySyncBackend() {
            override suspend fun signIn(config: SupabaseSyncConfig, email: String, password: String): SyncSession {
                started.complete(Unit)
                release.await()
                return SyncSession("new-token", "refresh", "user-2", email, 9999999999L)
            }
        }
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        val originalStatus = env.preferences.syncStatus
        val running = async { env.coordinator.signIn("second@example.com", "password") }
        try {
            withTimeout(10000) { started.await() }
            env.coordinator.dispose()
            db.close()
            release.complete(Unit)
            assertEquals(SyncRunResult.Skipped("sync_context_changed"), withTimeout(10000) { running.await() })
            assertEquals("user@example.com", env.coordinator.currentAccountEmail())
            assertEquals(originalStatus, env.preferences.syncStatus)
        } finally {
            running.cancel()
            env.coordinator.dispose()
            db.close()
        }
    }

    @Test
    fun preferencesCallbackCannotQueryDisposedDataset() = runBlocking {
        val db = harness.createTestDatabase()
        var disposedQueueReads = 0
        var disposed = false
        val trackedDb = object : Database by db {
            override fun prepareStatement(sql: String): PreparedStatement {
                if (disposed && sql.contains("FROM SyncQueue", ignoreCase = true)) disposedQueueReads++
                return db.prepareStatement(sql)
            }
        }
        val env = harness.setupDeviceEnvironment(trackedDb, SyncCoordinatorNextTest.InMemorySyncBackend(), "device")
        try {
            env.coordinator.dispose()
            db.close()
            disposed = true
            env.preferences.notifySyncPreferencesChanged()
            assertEquals(0, disposedQueueReads)
        } finally {
            env.coordinator.dispose()
            db.close()
        }
    }

    @Test
    fun disposedSignOutPreservesAccountAndDeliveryState() = runBlocking {
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, SyncCoordinatorNextTest.InMemorySyncBackend(), "device")
        try {
            seed(env)
            env.coordinator.dispose()
            assertEquals(SyncRunResult.Skipped("sync_context_changed"), env.coordinator.signOut())
            assertEquals("user@example.com", env.coordinator.currentAccountEmail())
            assertEquals(42L, env.modelFactory.syncStateRepository.getCursor())
            assertEquals(1, env.modelFactory.syncInboxRepository.count())
        } finally {
            env.coordinator.dispose()
            db.close()
        }
    }

    @Test
    fun accountSwitchDuringSuspendedPullCannotApplyPreviousAccountEvents() = runBlocking {
        val pullStarted = CompletableDeferred<Unit>()
        val releasePull = CompletableDeferred<Unit>()
        val base = SyncCoordinatorNextTest.InMemorySyncBackend()
        val backend = object : SyncBackend by base {
            override suspend fun signIn(config: SupabaseSyncConfig, email: String, password: String) =
                SyncSession("token-2", "refresh-2", "user-2", email, 9999999999L)

            override suspend fun pullChanges(config: SupabaseSyncConfig, session: SyncSession, lastLogId: Long): SyncPullResult {
                assertEquals("user-1", session.userId)
                pullStarted.complete(Unit)
                releasePull.await()
                return SyncPullResult(listOf(
                    RemoteSyncEvent(1, "old-valid", "user_task", "previous-account-task", "upsert",
                        """{"title":"Previous account","updated_at":100}""", 100, "remote"),
                    RemoteSyncEvent(2, "old-invalid", "user_task", "previous-account-invalid", "upsert",
                        """{"title":"Previous account invalid","planned_date":"broken"}""", 101, "remote")
                ), 2)
            }
        }
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        val running = async { env.coordinator.runSync(manual = true) }
        try {
            withTimeout(10000) { pullStarted.await() }
            assertTrue(env.coordinator.signIn("second@example.com", "password") is SyncRunResult.Success)
            releasePull.complete(Unit)
            withTimeout(10000) { running.await() }
            assertEquals("user-2", env.modelFactory.syncStateRepository.getAccountUserId())
            assertNull(env.taskRepo.getById(org.isoron.uhabits.core.userTasks.TaskId("previous-account-task")))
            assertEquals(0, env.modelFactory.syncInboxRepository.count())
            assertEquals(0L, env.modelFactory.syncStateRepository.getCursor())
        } finally {
            releasePull.complete(Unit)
            running.cancel()
            env.coordinator.dispose()
            db.close()
        }
    }

    private fun seed(env: SyncCoordinatorNextTest.DeviceEnvironment) {
        env.modelFactory.syncStateRepository.setAccountUserId("user-1")
        env.modelFactory.syncStateRepository.setCursor(42)
        env.db.run("INSERT INTO SyncTombstones VALUES ('user_task', 'deleted-task', 100)")
        env.db.run("""
            INSERT INTO SyncInbox (log_id, device_id, op_uuid, entity_type, entity_uuid,
                operation_type, payload_json, created_at, received_at, deferred_reason)
            VALUES (43, 'remote', 'op-old', 'user_task', 'old-task', 'UPSERT',
                '{"id":"old-task","title":"Old account","updated_at":100}', 100, 101, 'UNSUPPORTED_TASK_PLAN')
        """.trimIndent())
    }

    @Test
    fun signInToDifferentAccountClearsOldDeliveryContext() = runBlocking {
        val base = SyncCoordinatorNextTest.InMemorySyncBackend()
        val backend = object : SyncBackend by base {
            override suspend fun signIn(config: SupabaseSyncConfig, email: String, password: String) =
                SyncSession("token", "refresh", "user-2", email, 9999999999L)
        }
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, backend, "device")
        try {
            seed(env)
            assertTrue(env.coordinator.signIn("second@example.com", "password") is SyncRunResult.Success)
            assertEquals("user-2", env.modelFactory.syncStateRepository.getAccountUserId())
            assertEquals(0L, env.modelFactory.syncStateRepository.getCursor())
            assertEquals(0L, env.preferences.syncLastLogId)
            assertEquals(0, env.modelFactory.syncInboxRepository.count())
            assertNull(env.modelFactory.syncTombstoneRepository.getDeletedAt("user_task", "deleted-task"))
            assertEquals(0, env.coordinator.replayInbox(ignoreBackoff = true))
        } finally { env.coordinator.dispose(); db.close() }
    }

    @Test
    fun distinctDatasetDatabaseDoesNotReplayPreviousInbox() = runBlocking {
        val backend = SyncCoordinatorNextTest.InMemorySyncBackend()
        val oldDb = harness.createTestDatabase()
        val newDb = harness.createTestDatabase()
        val old = harness.setupDeviceEnvironment(oldDb, backend, "device", DatasetSessionFactory.productionNext("old"))
        val fresh = harness.setupDeviceEnvironment(newDb, backend, "device", DatasetSessionFactory.productionNext("new"))
        try {
            seed(old)
            old.coordinator.dispose()
            assertEquals(0, fresh.coordinator.replayInbox(ignoreBackoff = true))
            assertEquals(0, fresh.modelFactory.syncInboxRepository.count())
            assertEquals(1, old.modelFactory.syncInboxRepository.count())
            assertNull(fresh.taskRepo.getById(org.isoron.uhabits.core.userTasks.TaskId("old-task")))
            assertNull(fresh.modelFactory.syncStateRepository.getCursor())
        } finally { old.coordinator.dispose(); fresh.coordinator.dispose(); oldDb.close(); newDb.close() }
    }

    @Test
    fun restoreReviewClearsDeliveryStateBeforeSyncResumes() = runBlocking {
        val db = harness.createTestDatabase()
        val env = harness.setupDeviceEnvironment(db, SyncCoordinatorNextTest.InMemorySyncBackend(), "device")
        try {
            seed(env)
            env.coordinator.markRestoreNeedsReview("Restored")
            assertTrue(env.preferences.isSyncReviewRequired)
            assertEquals(0L, env.modelFactory.syncStateRepository.getCursor())
            assertEquals(0, env.modelFactory.syncInboxRepository.count())
            assertNull(env.modelFactory.syncTombstoneRepository.getDeletedAt("user_task", "deleted-task"))
            env.coordinator.confirmSyncReview()
            assertEquals(0, env.coordinator.replayInbox(ignoreBackoff = true))
        } finally { env.coordinator.dispose(); db.close() }
    }

    @Test
    fun coordinatorDisposeUnregistersListenersAndProtectsReplacement() = runBlocking {
        val db = harness.createTestDatabase()
        val modelFactory = org.isoron.uhabits.core.models.sqlite.SQLModelFactory(db)
        val habitList = org.isoron.uhabits.core.models.sqlite.SQLiteHabitList(modelFactory)
        val preferences = org.isoron.uhabits.core.preferences.Preferences(
            object : org.isoron.uhabits.core.preferences.Preferences.Storage {
                private val map = mutableMapOf<String, Any>()
                override fun clear() { map.clear() }
                override fun getBoolean(key: String, defValue: Boolean) = (map[key] as? Boolean) ?: defValue
                override fun getInt(key: String, defValue: Int) = (map[key] as? Int) ?: defValue
                override fun getLong(key: String, defValue: Long) = (map[key] as? Long) ?: defValue
                override fun getString(key: String, defValue: String) = (map[key] as? String) ?: defValue
                override fun putBoolean(key: String, value: Boolean) { map[key] = value }
                override fun putInt(key: String, value: Int) { map[key] = value }
                override fun putLong(key: String, value: Long) { map[key] = value }
                override fun putString(key: String, value: String) { map[key] = value }
                override fun remove(key: String) { map.remove(key) }
            }
        )
        val commandRunner = org.isoron.uhabits.core.commands.CommandRunner(
            org.isoron.uhabits.core.tasks.CoroutineTaskRunner(
                mainDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
                ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
            )
        )
        val context = SyncCoordinatorTest.FakeContext()
        val authStore = SyncCoordinatorTest.FakeSyncAuthStore(context)
        val backend = SyncCoordinatorNextTest.InMemorySyncBackend()
        val widgetUpdater = SyncCoordinatorTest.FakeWidgetUpdater(context)

        val coordinator = SyncCoordinator(
            context = context,
            modelFactory = modelFactory,
            habitList = habitList,
            preferences = preferences,
            authStore = authStore,
            backend = backend,
            deviceIdProvider = DeviceIdProvider { "device" },
            widgetUpdater = widgetUpdater,
            commandRunner = commandRunner,
            session = DatasetSessionFactory.productionNext("primary"),
        )
        try {
            assertEquals(1, commandRunner.listenerCount)
            assertEquals(1, preferences.listenerCount)
            assertNotNull(modelFactory.syncManager.onQueueAppended)

            val replacement = SyncCoordinator(
                context = context,
                modelFactory = modelFactory,
                habitList = habitList,
                preferences = preferences,
                authStore = authStore,
                backend = backend,
                deviceIdProvider = DeviceIdProvider { "device" },
                widgetUpdater = widgetUpdater,
                commandRunner = commandRunner,
                session = DatasetSessionFactory.productionNext("replacement"),
            )
            assertEquals(2, commandRunner.listenerCount)
            assertEquals(2, preferences.listenerCount)

            var listenerCalls = 0
            coordinator.addListener(object : SyncCoordinator.Listener {
                override fun onSyncStateChanged(isSyncing: Boolean, lastResult: SyncRunResult?) {
                    listenerCalls++
                }
            })

            coordinator.dispose()
            coordinator.dispose() // idempotent

            assertEquals(1, commandRunner.listenerCount)
            assertEquals(1, preferences.listenerCount)
            assertNotNull("Replacement onQueueAppended must remain intact", modelFactory.syncManager.onQueueAppended)

            preferences.notifySyncPreferencesChanged()
            assertEquals(0, listenerCalls)

            replacement.dispose()
            assertEquals(0, commandRunner.listenerCount)
            assertEquals(0, preferences.listenerCount)
            assertNull(modelFactory.syncManager.onQueueAppended)
        } finally {
            coordinator.dispose()
            db.close()
        }
    }
}
