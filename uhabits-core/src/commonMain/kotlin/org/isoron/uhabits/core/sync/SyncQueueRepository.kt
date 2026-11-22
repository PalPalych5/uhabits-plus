package org.isoron.uhabits.core.sync

import org.isoron.platform.io.Database
import org.isoron.platform.io.query
import org.isoron.platform.io.queryLong
import org.isoron.platform.io.run

data class SyncQueueRecord(
    val queueId: Long? = null,
    val opUuid: String,
    val entityType: String,
    val entityUuid: String,
    val operationType: String,
    val payloadJson: String,
    val createdAt: Long,
    val deviceId: String,
    val pushedAt: Long? = null,
    val failedAt: Long? = null,
    val failureReason: String? = null
)

class SyncQueueRepository(private val db: Database) {
    fun insert(record: SyncQueueRecord): Long {
        val stmt = db.prepareStatement(
            """INSERT INTO SyncQueue(
               op_uuid, entity_type, entity_uuid, operation_type, payload_json,
               created_at, device_id, pushed_at, failed_at, failure_reason
               ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"""
        )
        try {
            stmt.bindText(1, record.opUuid)
            stmt.bindText(2, record.entityType)
            stmt.bindText(3, record.entityUuid)
            stmt.bindText(4, record.operationType)
            stmt.bindText(5, record.payloadJson)
            stmt.bindLong(6, record.createdAt)
            stmt.bindText(7, record.deviceId)
            if (record.pushedAt != null) stmt.bindLong(8, record.pushedAt) else stmt.bindNull(8)
            if (record.failedAt != null) stmt.bindLong(9, record.failedAt) else stmt.bindNull(9)
            if (record.failureReason != null) stmt.bindText(10, record.failureReason) else stmt.bindNull(10)
            stmt.step()
        } finally {
            stmt.finalize()
        }
        return db.queryLong("SELECT last_insert_rowid()")
    }

    fun hasPending(): Boolean =
        db.queryLong("SELECT EXISTS(SELECT 1 FROM SyncQueue WHERE pushed_at IS NULL)") != 0L

    fun countPending(): Int =
        db.queryLong("SELECT COUNT(*) FROM SyncQueue WHERE pushed_at IS NULL").toInt()

    fun findPending(): List<SyncQueueRecord> = buildList {
        db.query(
            """SELECT queue_id, op_uuid, entity_type, entity_uuid, operation_type, payload_json,
               created_at, device_id, pushed_at, failed_at, failure_reason
               FROM SyncQueue WHERE pushed_at IS NULL ORDER BY queue_id ASC"""
        ) { row ->
            add(
                SyncQueueRecord(
                    queueId = row.getLong(0),
                    opUuid = row.getText(1),
                    entityType = row.getText(2),
                    entityUuid = row.getText(3),
                    operationType = row.getText(4),
                    payloadJson = row.getTextOrNull(5) ?: "{}",
                    createdAt = row.getLong(6),
                    deviceId = row.getText(7),
                    pushedAt = row.getLongOrNull(8),
                    failedAt = row.getLongOrNull(9),
                    failureReason = row.getTextOrNull(10)
                )
            )
        }
    }

    fun markPushed(queueId: Long, pushedAt: Long) {
        db.run("UPDATE SyncQueue SET pushed_at = ?, failed_at = NULL, failure_reason = NULL WHERE queue_id = ?") {
            bindLong(1, pushedAt)
            bindLong(2, queueId)
        }
    }

    fun markFailed(queueId: Long, failedAt: Long, reason: String) {
        db.run("UPDATE SyncQueue SET failed_at = ?, failure_reason = ? WHERE queue_id = ?") {
            bindLong(1, failedAt)
            bindText(2, reason)
            bindLong(3, queueId)
        }
    }
}
