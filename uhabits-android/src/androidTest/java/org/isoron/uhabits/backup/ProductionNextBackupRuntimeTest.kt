/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.backup

import android.database.sqlite.SQLiteDatabase
import org.isoron.platform.time.getToday
import org.isoron.uhabits.BaseAndroidTest
import org.isoron.uhabits.core.DATABASE_VERSION
import org.isoron.uhabits.core.LEGACY_DATABASE_VERSION
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.utils.DatabaseUtils
import org.junit.Test
import java.io.File

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProductionNextBackupRuntimeTest : BaseAndroidTest() {

    @Test
    fun testV36BackupValidateRestoreAndInterruptedRecovery() {
        val app = targetContext.applicationContext as org.isoron.uhabits.HabitsApplication
        val previousSession = app.component.session
        val previousCutover = org.isoron.uhabits.core.production.cutover.ProductionCutoverGate.isCutoverAuthorized(
            DatabaseUtils.getDatabaseFile(targetContext).name
        )
        org.isoron.uhabits.core.production.cutover.ProductionCutoverGate.setExplicitCutoverAuthorizedForTesting(true)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.switchDatasetSession(org.isoron.uhabits.core.containers.session.DatasetSessionFactory.productionNext())
        }
        try {
        val component = app.component
        val nextFixtures = org.isoron.uhabits.HabitFixtures(component.modelFactory, component.habitList)
        val habit = nextFixtures.createEmptyHabit()
        habit.originalEntries.add(Entry(getToday(), Entry.YES_MANUAL, "next-done"))
        habit.recompute()
        val expectedHabitCount = component.habitList.size()

        val container = component.organizationFacade.createContainer("Next Container").getOrThrow()
        component.userTaskService.createTask(
            title = "Next Task",
            containerId = container.id
        )

        val manager = component.backupManager
        val backup = manager.backupNow()
        val backupFile = File(backup.location)
        assertTrue(backupFile.exists())

        val entry = manager.listBackups().first { it.location == backup.location }
        val validation = manager.validateBackup(entry)
        assertTrue("Expected valid v36 backup: ${validation.errorMessage}", validation.isValid)
        assertEquals(DATABASE_VERSION, validation.databaseVersion)

        val manifest = requireNotNull(validation.manifest)
        assertEquals("NEXT_PRODUCTION", manifest.datasetMode)
        assertEquals("NEXT_PRODUCTION", manifest.runtimeAuthorityMode)
        assertEquals(DATABASE_VERSION, manifest.maxSupportedSchemaVersion)

        // Legacy v29 authority must reject v36 archive
        val legacyReject = BackupArchiveValidator.validate(backupFile, targetVersion = LEGACY_DATABASE_VERSION)
        assertFalse(legacyReject.isValid)
        assertEquals(BackupCompatibilityStatus.REQUIRES_NEXT_AUTHORITY, legacyReject.compatibilityStatus)

        // Mutate active DB and restore
        component.habitList.remove(habit)
        assertNull(component.habitList.getById(habit.id!!))

        val restoreResult = manager.restoreFromBackup(entry)
        assertEquals(DATABASE_VERSION, restoreResult.databaseVersion)

        val dbFile = DatabaseUtils.getDatabaseFile(targetContext)
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(DATABASE_VERSION, db.version)
            db.rawQuery("SELECT COUNT(*) FROM Habits", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(expectedHabitCount, c.getInt(0))
            }
            db.rawQuery("SELECT name FROM Containers WHERE name = 'Next Container'", null).use { c ->
                assertTrue(c.moveToFirst())
            }
            db.rawQuery("SELECT title FROM UserTasks WHERE title = 'Next Task'", null).use { c ->
                assertTrue(c.moveToFirst())
            }
        }

        // Interrupted restore reconciliation on v36 DB
        val parent = requireNotNull(dbFile.parentFile)
        val rollback = File(parent, "${dbFile.name}.rollback")
        dbFile.copyTo(rollback, overwrite = true)
        val journal = RestoreJournal(parent, dbFile.name)
        journal.recordState(
            RestoreJournal.State.APPLIED,
            DATABASE_VERSION,
            backupFile.absolutePath
        )
        try {
            DatabaseUtils.reconcileInterruptedRestore(targetContext, dbFile.name)
            assertFalse(rollback.exists())
            assertTrue(dbFile.exists())
        } finally {
            if (rollback.exists()) rollback.delete()
            journal.clear()
        }
        } finally {
            org.isoron.uhabits.core.production.cutover.ProductionCutoverGate.setExplicitCutoverAuthorizedForTesting(previousCutover)
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
                app.switchDatasetSession(previousSession)
            }
        }
    }
}
