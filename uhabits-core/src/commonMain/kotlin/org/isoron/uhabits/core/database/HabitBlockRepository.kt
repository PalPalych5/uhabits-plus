/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.core.database

import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.query
import org.isoron.platform.io.queryLong
import org.isoron.platform.io.querySingle
import org.isoron.platform.io.run
import org.isoron.uhabits.core.containers.facade.OrganizationAuthorityMode
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class HabitBlockData(
    val id: Long? = null,
    val name: String,
    val color: Int,
    val icon: String? = null,
    val position: Int = 0,
    val isArchived: Boolean = false,
    val uuid: String? = null,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null
)

class HabitBlockRepository(private val db: Database) {
    var authorityMode: OrganizationAuthorityMode = OrganizationAuthorityMode.LEGACY

    fun findAll(): List<HabitBlockData> = buildList {
        db.query(
            """SELECT id, name, color, icon, position, is_archived, uuid, updated_at, deleted_at
               FROM HabitBlocks WHERE deleted_at IS NULL ORDER BY position"""
        ) { add(readRow(it)) }
    }

    fun findById(id: Long): HabitBlockData? = db.querySingle(
        """SELECT id, name, color, icon, position, is_archived, uuid, updated_at, deleted_at
           FROM HabitBlocks WHERE id = ? AND deleted_at IS NULL""",
        id.toString(),
        block = ::readRow
    )

    fun findByUuid(uuid: String): HabitBlockData? = db.querySingle(
        """SELECT id, name, color, icon, position, is_archived, uuid, updated_at, deleted_at
           FROM HabitBlocks WHERE uuid = ? LIMIT 1""",
        uuid,
        block = ::readRow
    )

    fun insert(data: HabitBlockData): Long {
        check(authorityMode == OrganizationAuthorityMode.LEGACY) {
            "Cannot insert HabitBlock in CONTAINER_LOCAL mode. HabitBlocks are frozen legacy snapshots."
        }
        db.run(
            """INSERT INTO HabitBlocks(name, color, icon, position, is_archived, uuid, updated_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?)"""
        ) { bindForInsert(this, normalizeForWrite(data)) }
        return db.queryLong("SELECT last_insert_rowid()")
    }

    fun update(data: HabitBlockData) {
        check(authorityMode == OrganizationAuthorityMode.LEGACY) {
            "Cannot update HabitBlock in CONTAINER_LOCAL mode. HabitBlocks are frozen legacy snapshots."
        }
        val normalized = normalizeForWrite(data)
        db.run(
            """UPDATE HabitBlocks
               SET name = ?, color = ?, icon = ?, position = ?, is_archived = ?, uuid = ?, updated_at = ?, deleted_at = ?
               WHERE id = ?"""
        ) {
            bindForInsert(this, normalized)
            bindLong(9, normalized.id!!)
        }
    }

    fun softDelete(id: Long, deletedAt: Long) {
        check(authorityMode == OrganizationAuthorityMode.LEGACY) {
            "Cannot softDelete HabitBlock in CONTAINER_LOCAL mode. HabitBlocks are frozen legacy snapshots."
        }
        val current = findById(id) ?: return
        update(
            current.copy(
                updatedAt = deletedAt,
                deletedAt = deletedAt
            )
        )
    }

    fun delete(id: Long) {
        check(authorityMode == OrganizationAuthorityMode.LEGACY) {
            "Cannot delete HabitBlock in CONTAINER_LOCAL mode. HabitBlocks are frozen legacy snapshots."
        }
        softDelete(id, deletedAt = 0)
    }

    fun execSQL(sql: String) = db.run(sql)

    private fun bindForInsert(stmt: PreparedStatement, data: HabitBlockData) {
        stmt.bindText(1, data.name)
        stmt.bindInt(2, data.color)
        if (data.icon != null) stmt.bindText(3, data.icon) else stmt.bindNull(3)
        stmt.bindInt(4, data.position)
        stmt.bindInt(5, if (data.isArchived) 1 else 0)
        if (data.uuid != null) stmt.bindText(6, data.uuid) else stmt.bindNull(6)
        stmt.bindLong(7, data.updatedAt)
        if (data.deletedAt != null) stmt.bindLong(8, data.deletedAt) else stmt.bindNull(8)
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun normalizeForWrite(data: HabitBlockData): HabitBlockData {
        if (!data.uuid.isNullOrBlank()) return data
        return data.copy(uuid = Uuid.random().toHexString())
    }

    private fun readRow(stmt: PreparedStatement): HabitBlockData {
        return HabitBlockData(
            id = stmt.getLong(0),
            name = stmt.getText(1),
            color = stmt.getInt(2),
            icon = stmt.getTextOrNull(3),
            position = stmt.getInt(4),
            isArchived = stmt.getInt(5) != 0,
            uuid = stmt.getTextOrNull(6),
            updatedAt = stmt.getLong(7),
            deletedAt = stmt.getLongOrNull(8)
        )
    }
}
