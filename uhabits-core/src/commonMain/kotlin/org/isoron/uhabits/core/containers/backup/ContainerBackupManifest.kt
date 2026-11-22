/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.containers.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.isoron.uhabits.core.containers.migration.Sha256

data class ContainerBackupManifest(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val sourceSchemaVersion: Int = 29,
    val foundationVersion: Int = CURRENT_FOUNDATION_VERSION,
    val datasetMode: String = "CONTAINER_LOCAL",
    val datasetUuid: String,
    val createdAt: Long,
    val sourceSnapshotSha256: String,
    val canonicalChecksum: String,
    val appSettings: Map<String, Long> = emptyMap(),
    val nonSecretPreferences: Map<String, String> = emptyMap(),
    val focusSessionsSha256: String = "",
    val contributionsSha256: String = "",
    val sourceRulesSha256: String = "",
) {
    fun toJson(): String = buildJsonObject {
        put("format_version", formatVersion)
        put("source_schema_version", sourceSchemaVersion)
        put("foundation_version", foundationVersion)
        put("dataset_mode", datasetMode)
        put("dataset_uuid", datasetUuid)
        put("created_at", createdAt)
        put("source_snapshot_sha256", sourceSnapshotSha256)
        put("canonical_checksum", canonicalChecksum)
        put("focus_sessions_sha256", focusSessionsSha256)
        put("contributions_sha256", contributionsSha256)
        put("source_rules_sha256", sourceRulesSha256)
        put("app_settings", JsonObject(appSettings.mapValues { JsonPrimitive(it.value) }))
        put("non_secret_preferences", JsonObject(nonSecretPreferences.mapValues { JsonPrimitive(it.value) }))
    }.toString()

    companion object {
        const val CURRENT_FORMAT_VERSION = 4
        const val CURRENT_FOUNDATION_VERSION = 1

        private val SENSITIVE_KEY_PATTERNS = listOf(
            "token", "secret", "password", "auth", "credential", "private_key", "supabase"
        )

        fun sanitizePreferences(prefs: Map<String, String>): Map<String, String> {
            return prefs.filterKeys { key ->
                val lower = key.lowercase()
                SENSITIVE_KEY_PATTERNS.none { lower.contains(it) } && !lower.startsWith("pref_timer_")
            }
        }

        fun computeCanonicalChecksum(
            datasetUuid: String,
            sourceSnapshotSha256: String,
            createdAt: Long,
            formatVersion: Int = CURRENT_FORMAT_VERSION,
            foundationVersion: Int = CURRENT_FOUNDATION_VERSION,
            focusSessionsSha256: String = FocusBackupInventory.emptyChecksum,
            contributionsSha256: String = ContributionBackupInventory.emptyChecksum,
            sourceRulesSha256: String = SourceRuleBackupInventory.emptyChecksum,
        ): String {
            val base = "MANIFEST:v$formatVersion:$foundationVersion:$datasetUuid:$sourceSnapshotSha256:$createdAt"
            val payload = when {
                formatVersion >= 4 -> "$base:$focusSessionsSha256:$contributionsSha256:$sourceRulesSha256"
                formatVersion >= 3 -> "$base:$focusSessionsSha256:$contributionsSha256"
                formatVersion >= 2 -> "$base:$focusSessionsSha256"
                else -> base
            }
            return Sha256.hexDigest(Sha256.digest(payload.encodeToByteArray()))
        }

        fun fromJson(json: String): ContainerBackupManifest {
            val fields = Json.parseToJsonElement(json).jsonObject
            return ContainerBackupManifest(
                formatVersion = fields.value("format_version")?.asNumber()?.int ?: 1,
                sourceSchemaVersion = fields.value("source_schema_version")?.asNumber()?.int ?: 29,
                foundationVersion = fields.value("foundation_version")?.asNumber()?.int ?: CURRENT_FOUNDATION_VERSION,
                datasetMode = fields.value("dataset_mode")?.asString() ?: "CONTAINER_LOCAL",
                datasetUuid = fields.value("dataset_uuid")?.asString().orEmpty(),
                createdAt = fields.value("created_at")?.asNumber()?.long ?: 0L,
                sourceSnapshotSha256 = fields.value("source_snapshot_sha256")?.asString().orEmpty(),
                canonicalChecksum = fields.value("canonical_checksum")?.asString().orEmpty(),
                appSettings = fields.value("app_settings")?.jsonObject
                    ?.mapValues { it.value.asNumber().long }.orEmpty(),
                nonSecretPreferences = fields.value("non_secret_preferences")?.jsonObject
                    ?.mapValues { it.value.asString() }.orEmpty(),
                focusSessionsSha256 = fields.value("focus_sessions_sha256")?.asString().orEmpty(),
                contributionsSha256 = fields.value("contributions_sha256")?.asString().orEmpty(),
                sourceRulesSha256 = fields.value("source_rules_sha256")?.asString().orEmpty(),
            )
        }

        private fun JsonObject.value(key: String): JsonElement? = get(key)?.takeUnless { it is JsonNull }

        private fun JsonElement.asString(): String = jsonPrimitive.let {
            require(it.isString) { "Expected a JSON string in the backup manifest" }
            it.content
        }

        private fun JsonElement.asNumber(): JsonPrimitive = jsonPrimitive.also {
            require(!it.isString) { "Expected a JSON integer in the backup manifest" }
        }
    }
}
