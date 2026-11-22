package org.isoron.uhabits.core.database

import org.isoron.platform.io.Database
import org.isoron.platform.io.StepResult
import org.isoron.platform.io.querySingle
import org.isoron.platform.io.run
import org.isoron.uhabits.core.containers.facade.OrganizationAuthorityMode

data class HabitExtensionData(
    val habitId: Long,
    val dayTier: String = "NORMAL",
    val timerEnabled: Boolean = false,
    val blockId: Long? = null,
    val statsStartTimestamp: Long? = null,
    val missingDataPolicy: Int? = null
)

class HabitExtensionRepository(private val db: Database) {
    var authorityMode: OrganizationAuthorityMode = OrganizationAuthorityMode.LEGACY

    private val hasMissingDataPolicyColumn: Boolean by lazy {
        val stmt = db.prepareStatement("PRAGMA table_info(HabitExtensions)")
        try {
            var found = false
            while (stmt.step() == StepResult.ROW) {
                if (stmt.getText(1) == "missing_data_policy") {
                    found = true
                    break
                }
            }
            found
        } finally {
            stmt.finalize()
        }
    }

    private val findByHabitIdSql by lazy {
        val selectCols = if (hasMissingDataPolicyColumn) {
            "habit_id, day_tier, timer_enabled, block_id, stats_start_timestamp, missing_data_policy"
        } else {
            "habit_id, day_tier, timer_enabled, block_id, stats_start_timestamp"
        }
        "SELECT $selectCols FROM HabitExtensions WHERE habit_id = ?"
    }

    private val upsertSql by lazy {
        if (hasMissingDataPolicyColumn) {
            """INSERT OR REPLACE INTO HabitExtensions(habit_id, day_tier, timer_enabled, block_id, stats_start_timestamp, missing_data_policy)
               VALUES (?, ?, ?, ?, ?, ?)"""
        } else {
            """INSERT OR REPLACE INTO HabitExtensions(habit_id, day_tier, timer_enabled, block_id, stats_start_timestamp)
               VALUES (?, ?, ?, ?, ?)"""
        }
    }

    fun findByHabitId(habitId: Long): HabitExtensionData? {
        val stmt = db.prepareStatement(findByHabitIdSql)
        return try {
            stmt.bindLong(1, habitId)
            if (stmt.step() != StepResult.ROW) return null
            HabitExtensionData(
                habitId = stmt.getLong(0),
                dayTier = stmt.getText(1),
                timerEnabled = stmt.getInt(2) != 0,
                blockId = stmt.getLongOrNull(3),
                statsStartTimestamp = stmt.getLongOrNull(4),
                missingDataPolicy = if (hasMissingDataPolicyColumn) stmt.getIntOrNull(5) else null
            )
        } finally {
            stmt.finalize()
        }
    }

    fun upsert(data: HabitExtensionData) {
        val existing = findByHabitId(data.habitId)
        val blockIdToWrite = if (authorityMode == OrganizationAuthorityMode.CONTAINER_LOCAL) {
            existing?.blockId
        } else {
            data.blockId
        }
        val effectiveMissingPolicy = if (hasMissingDataPolicyColumn) data.missingDataPolicy else null
        if (existing == data.copy(blockId = blockIdToWrite, missingDataPolicy = effectiveMissingPolicy)) return

        db.run(upsertSql) {
            bindLong(1, data.habitId)
            bindText(2, data.dayTier)
            bindInt(3, if (data.timerEnabled) 1 else 0)
            if (blockIdToWrite != null) bindLong(4, blockIdToWrite) else bindNull(4)
            if (data.statsStartTimestamp != null) bindLong(5, data.statsStartTimestamp) else bindNull(5)
            if (hasMissingDataPolicyColumn) {
                if (effectiveMissingPolicy != null) bindInt(6, effectiveMissingPolicy) else bindNull(6)
            }
        }
    }

    fun delete(habitId: Long) = db.run("DELETE FROM HabitExtensions WHERE habit_id = ?") {
        bindLong(1, habitId)
    }

    fun deleteAll() = db.run("DELETE FROM HabitExtensions")
}
