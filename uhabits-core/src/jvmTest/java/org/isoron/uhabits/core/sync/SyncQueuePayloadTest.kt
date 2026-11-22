/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.sync

import kotlinx.coroutines.runBlocking
import org.isoron.platform.io.TestDatabaseHelper
import org.isoron.platform.io.queryInt
import org.isoron.platform.io.querySingle
import org.isoron.platform.io.run
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.setToday
import org.isoron.uhabits.core.commands.AddNumericalEntryOpCommand
import org.isoron.uhabits.core.commands.EditHabitGoalCommand
import org.isoron.uhabits.core.commands.GoalApplyScope
import org.isoron.uhabits.core.models.sqlite.SQLModelFactory
import org.isoron.uhabits.core.userTasks.UserTaskServiceImpl
import org.isoron.uhabits.core.userTasks.sqlite.SQLiteUserTaskRepository
import org.isoron.uhabits.core.userTasks.sqlite.UserTaskSchema
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals

class SyncQueuePayloadTest {
    @Before
    fun setUp() {
        setToday(LocalDate(2026, 11, 22))
    }
    @Test
    fun persistedTaskPayloadIsValidJsonAndPreservesWireTypes() = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        try {
            UserTaskSchema.createSchema(db)
            val queue = SyncQueueRepository(db)
            val sync = SyncManager(queue, EntryOpRepository(db), { "device" }, { Long.MAX_VALUE })
            val tasks = UserTaskServiceImpl(SQLiteUserTaskRepository(db), { Long.MAX_VALUE }, { "task" }, sync)
            val details = "Quotes \" backslash \\ LF\n CR\r TAB\t FF\u000c BS\b CTRL\u0001 \uD83D\uDE42 \u0416 {\"nested\":true}"
            tasks.createTask("Task", description = details, sortOrder = -1)
            sync.enqueueAppSettingChange("", null)

            assertEquals(2, db.queryInt("SELECT count(*) FROM SyncQueue WHERE json_valid(payload_json)"))
            val payload = db.querySingle(
                """SELECT json_extract(payload_json, '$.description'), json_extract(payload_json, '$.updated_at'),
                   json_type(payload_json, '$.updated_at'), json_extract(payload_json, '$.sort_order'),
                   json_type(payload_json, '$.container_id')
                   FROM SyncQueue WHERE entity_uuid = 'task'"""
            ) { row -> (0..4).map(row::getText) }
            assertEquals(listOf(details, Long.MAX_VALUE.toString(), "text", "-1", "null"), payload)
            val setting = db.querySingle(
                """SELECT json_extract(payload_json, '$.key'), json_type(payload_json, '$.long_value')
                   FROM SyncQueue WHERE entity_type = 'app_setting'"""
            ) { row -> row.getText(0) to row.getText(1) }
            assertEquals("" to "null", setting)
        } finally {
            db.close()
        }
    }

    @Test
    fun failedNumericalOutboxWriteRollsBackEntryAndOperation() = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        try {
            val model = SQLModelFactory(db)
            val habits = model.buildHabitList()
            val habit = model.buildHabit().apply { name = "Timer" }
            habits.add(habit)
            val date = LocalDate(2026, 11, 22)
            val command = AddNumericalEntryOpCommand(habits, habit, date, 1000, "", creditId = 42L)
            db.run(
                "CREATE TRIGGER reject_timer_outbox BEFORE INSERT ON SyncQueue WHEN NEW.entity_type = 'entry_op' " +
                    "BEGIN SELECT RAISE(ABORT, 'outbox failure'); END"
            )

            kotlin.test.assertFails { command.run() }
            assertEquals(0, db.queryInt("SELECT count(*) FROM Repetitions"))
            assertEquals(0, db.queryInt("SELECT count(*) FROM EntryOps"))
            assertEquals(0, db.queryInt("SELECT count(*) FROM SyncQueue WHERE entity_type = 'entry_op'"))

            db.run("DROP TRIGGER reject_timer_outbox")
            command.run()
            command.run()
            assertEquals(1000, habit.originalEntries.get(date).value)
            assertEquals(1, db.queryInt("SELECT count(*) FROM EntryOps"))
            assertEquals(1, db.queryInt("SELECT count(*) FROM SyncQueue WHERE entity_type = 'entry_op'"))
        } finally {
            db.close()
        }
    }

    @Test
    fun changingGoalHistoryQueuesDeletedRowsWithTheirOriginalIdentity() = runBlocking {
        val db = TestDatabaseHelper.createEmptyDatabase()
        try {
            val model = SQLModelFactory(db)
            val habits = model.buildHabitList()
            val habit = model.buildHabit().apply { name = "Goal history" }
            habits.add(habit)
            val first = LocalDate(2026, 11, 21)
            val second = LocalDate(2026, 11, 22)
            val id = requireNotNull(habit.id)
            EditHabitGoalCommand(habits, id, habit.copy(unit = "min"), GoalApplyScope.FROM_DATE, first).run()
            EditHabitGoalCommand(habits, id, habit.copy(unit = "h"), GoalApplyScope.FROM_DATE, second).run()
            val removed = requireNotNull(model.habitGoalRepository.findByHabitAndTimestamp(id, second.unixTime))

            EditHabitGoalCommand(habits, id, habit.copy(unit = "min"), GoalApplyScope.ENTIRE_HISTORY, first).run()

            assertEquals(listOf(first.unixTime), model.habitGoalRepository.findAllByHabitId(id).map { it.effectiveTimestamp })
            val deletion = model.syncQueueRepository.findPending().single {
                it.entityUuid == removed.uuid && it.operationType == "delete"
            }
            assertEquals("habit_goal", deletion.entityType)
        } finally {
            db.close()
        }
    }
}
