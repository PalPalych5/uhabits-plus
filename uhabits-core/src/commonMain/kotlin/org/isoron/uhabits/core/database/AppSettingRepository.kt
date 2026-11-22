package org.isoron.uhabits.core.database

import org.isoron.platform.io.Database
import org.isoron.platform.io.querySingle
import org.isoron.platform.io.run

class AppSettingRepository(private val db: Database) {
    // Only DB-backed, cross-device-worthy settings should live here. Device-local Android
    // preferences stay in SharedPreferences and are intentionally out of sync scope.
    fun getLong(key: String): Long? =
        db.querySingle("SELECT long_value FROM AppSettings WHERE key = ?", key) { it.getLongOrNull(0) }

    fun putLong(key: String, value: Long?) {
        if (getLong(key) == value) return
        if (value == null) {
            delete(key)
            return
        }
        db.run("INSERT OR REPLACE INTO AppSettings(key, long_value) VALUES (?, ?)") {
            bindText(1, key)
            bindLong(2, value)
        }
    }

    fun delete(key: String) {
        db.run("DELETE FROM AppSettings WHERE key = ?") { bindText(1, key) }
    }
}
