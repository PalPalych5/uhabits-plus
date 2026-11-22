/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.backup

import org.isoron.uhabits.core.DATABASE_VERSION
import org.isoron.uhabits.core.LEGACY_DATABASE_VERSION
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupManifestAuthorityMetadataTest {

    @Test
    fun `legacy production resolves LEGACY_PRODUCTION metadata`() {
        val meta = resolveManifestAuthorityMetadata(
            isExperimental = false,
            isNextArchitecture = false,
            dbVersion = LEGACY_DATABASE_VERSION,
            sessionDatasetId = null
        )
        assertEquals("LEGACY_PRODUCTION", meta.datasetMode)
        assertEquals("production", meta.datasetId)
        assertEquals("LEGACY_PRODUCTION", meta.runtimeAuthorityMode)
        assertEquals(DATABASE_VERSION, meta.maxSupportedSchemaVersion)
    }

    @Test
    fun `production next resolves NEXT_PRODUCTION metadata with current schema`() {
        val meta = resolveManifestAuthorityMetadata(
            isExperimental = false,
            isNextArchitecture = true,
            dbVersion = DATABASE_VERSION,
            sessionDatasetId = "production"
        )
        assertEquals("NEXT_PRODUCTION", meta.datasetMode)
        assertEquals("production", meta.datasetId)
        assertEquals("NEXT_PRODUCTION", meta.runtimeAuthorityMode)
        assertEquals(DATABASE_VERSION, meta.maxSupportedSchemaVersion)
    }

    @Test
    fun `experimental session resolves EXPERIMENTAL metadata with session datasetId`() {
        val meta = resolveManifestAuthorityMetadata(
            isExperimental = true,
            isNextArchitecture = true,
            dbVersion = DATABASE_VERSION,
            sessionDatasetId = "exp-42"
        )
        assertEquals("EXPERIMENTAL", meta.datasetMode)
        assertEquals("exp-42", meta.datasetId)
        assertEquals("EXPERIMENTAL", meta.runtimeAuthorityMode)
        assertEquals(DATABASE_VERSION, meta.maxSupportedSchemaVersion)
    }

    @Test
    fun `historical manifest with max_supported_schema_version 30 still parses cleanly`() {
        val historical = BackupArchiveManifest(
            archiveFormat = BackupArchiveFormat.ARCHIVE_FORMAT,
            formatVersion = BackupArchiveFormat.CURRENT_FORMAT_VERSION,
            appId = "org.isoron.uhabits.plus",
            appVersionCode = 100,
            createdAt = 1700000000000L,
            databaseVersion = LEGACY_DATABASE_VERSION,
            databaseSha256 = "abc123",
            databaseSizeBytes = 4096L,
            datasetMode = "LEGACY_PRODUCTION",
            datasetId = "production",
            tableInventory = listOf(TableInventoryEntry("Habits", 3L)),
            quickCheckResult = "ok",
            foreignKeyCheckResult = "ok",
            canonicalContentSha256 = "def456",
            minSupportedAppVersion = 1,
            maxSupportedSchemaVersion = 30,
            runtimeAuthorityMode = "LEGACY_PRODUCTION",
            restorePolicy = "FAIL_CLOSED_ON_INCOMPATIBLE_AUTHORITY"
        )

        val parsed = BackupArchiveManifest.fromJson(historical.toJson())
        assertEquals(LEGACY_DATABASE_VERSION, parsed.databaseVersion)
        assertEquals(30, parsed.maxSupportedSchemaVersion)
        assertEquals("LEGACY_PRODUCTION", parsed.datasetMode)
        assertEquals("LEGACY_PRODUCTION", parsed.runtimeAuthorityMode)
    }
}
