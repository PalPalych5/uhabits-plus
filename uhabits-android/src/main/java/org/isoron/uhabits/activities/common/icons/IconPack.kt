/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import androidx.annotation.DrawableRes
import org.isoron.uhabits.R

enum class IconNamespace(val prefix: String, val displayName: String, val licenseName: String) {
    LUCIDE("lucide", "Lucide", "ISC License"),
    TABLER("tabler", "Tabler", "MIT License");

    companion object {
        fun fromKey(key: String): IconNamespace? = when {
            key.startsWith("lucide:") -> LUCIDE
            key.startsWith("tabler:") -> TABLER
            else -> null
        }
    }
}

enum class IconCategory(val titleRu: String, val titleEn: String) {
    ALL("Все", "All"),
    HEALTH("Здоровье", "Health"),
    SPORT("Спорт", "Sport"),
    FOOD("Питание", "Food"),
    SLEEP("Сон и отдых", "Sleep & Rest"),
    STUDY("Учёба", "Study"),
    WORK("Работа", "Work"),
    TECH("Технологии", "Tech"),
    FINANCE("Финансы", "Finance"),
    PEOPLE("Отношения и общение", "Relationships"),
    ART("Музыка и творчество", "Music & Art"),
    HOME("Дом и быт", "Home"),
    TRAVEL("Путешествия", "Travel"),
    NATURE("Природа", "Nature"),
    SYMBOLS("Символы", "Symbols"),
    // Legacy categories preserved for IconCatalogData backward compatibility
    ROUTINE("Режим", "Routine"),
    CODE("Код", "Code"),
    MIND("Развитие", "Mind"),
    HOBBIES("Хобби", "Hobbies");

    companion object {
        val PICKER_CATEGORIES: List<IconCategory> = listOf(
            ALL,
            HEALTH,
            SPORT,
            FOOD,
            SLEEP,
            STUDY,
            WORK,
            TECH,
            FINANCE,
            PEOPLE,
            ART,
            HOME,
            TRAVEL,
            NATURE,
            SYMBOLS
        )
    }
}

data class IconEntry(
    val key: String,
    val legacyKey: String? = null,
    @DrawableRes val drawableRes: Int,
    val namespace: IconNamespace = IconNamespace.LUCIDE,
    val category: IconCategory,
    val labelRu: String,
    val labelEn: String,
    val tags: List<String>,
    val associations: List<String> = emptyList()
)

object IconPack {

    val DEFAULT_CONTAINER_ICON_RES: Int = R.drawable.ic_tabler_folder
    val DEFAULT_HABIT_ICON_RES: Int = R.drawable.ic_cat_bookmark

    val CURATED_EMOJIS: List<String> = listOf(
        "🎓", "📚", "💻", "🧠", "💪", "🏃", "🏋️", "🧘",
        "🥗", "🍎", "☕", "🌙", "☀️", "⏰", "🏠", "💼",
        "💰", "🎨", "🎵", "✈️", "🌱", "🎯", "⭐", "🔥",
        "💧", "❤️", "🛡️", "💬", "🚗", "🚲", "⚽", "🏀",
        "🎮", "🎸", "🎹", "📷", "🎁", "💡", "🔑", "🚀"
    )

    private val FEATURED_ALL_KEYS: List<String> = listOf(
        "lucide:flame", "lucide:target", "lucide:heart", "lucide:dumbbell", "lucide:book-open", "lucide:briefcase",
        "lucide:droplet", "lucide:moon", "lucide:code-2", "lucide:wallet", "lucide:music", "lucide:home",
        "lucide:footprints", "lucide:apple", "lucide:alarm-clock", "lucide:graduation-cap", "lucide:laptop", "lucide:piggy-bank",
        "lucide:users", "lucide:palette", "lucide:broom-sparkles", "lucide:plane", "lucide:sprout", "lucide:star",
        "lucide:flower-2", "lucide:languages", "lucide:calendar", "lucide:headphones", "lucide:bath", "lucide:sparkles"
    )

    /**
     * Primary curated catalog shown in the Icon Picker and searched by default.
     * Ordered with a balanced cross-section of everyday life spheres at the top.
     */
    val CATALOG_ICONS: List<IconEntry> by lazy {
        val byKey = CuratedIconCatalog.PRIMARY_ICONS.associateBy { it.key }
        val featured = FEATURED_ALL_KEYS.mapNotNull { byKey[it] }
        val featuredSet = featured.map { it.key }.toSet()
        featured + CuratedIconCatalog.PRIMARY_ICONS.filter { it.key !in featuredSet }
    }

    /**
     * Full legacy-compatible icon registry (all 1,296 icons) used for resolving
     * previously saved user icon keys without data loss.
     */
    val ICONS: List<IconEntry> get() = IconCatalogData.ALL_ICONS

    val CURATED_ICON_KEYS: List<String> by lazy {
        CATALOG_ICONS.map { it.key }
    }

    fun getCuratedIcons(): List<IconEntry> = CATALOG_ICONS

    fun getCuratedIconsForCategory(category: IconCategory): List<IconEntry> =
        if (category == IconCategory.ALL) CATALOG_ICONS else CATALOG_ICONS.filter { it.category == category }

    fun getCuratedIconsForCategory(categoryName: String): List<IconEntry> {
        val cat = try {
            IconCategory.valueOf(categoryName)
        } catch (_: Throwable) {
            return emptyList()
        }
        return getCuratedIconsForCategory(cat)
    }

    private val CATALOG_KEY_MAP: Map<String, IconEntry> by lazy {
        CATALOG_ICONS.associateBy { it.key }
    }

    private val KEY_MAP: Map<String, IconEntry> by lazy {
        // Prefer curated metadata when key is in primary catalog, fallback to full legacy registry
        val map = LinkedHashMap<String, IconEntry>(ICONS.size)
        for (entry in ICONS) {
            map[entry.key] = entry
        }
        for (entry in CATALOG_ICONS) {
            map[entry.key] = entry
        }
        map
    }

    private val LEGACY_KEY_MAP: Map<String, IconEntry> by lazy {
        val map = LinkedHashMap<String, IconEntry>()
        for (entry in ICONS) {
            entry.legacyKey?.let { map[it] = entry }
        }
        for (entry in CATALOG_ICONS) {
            entry.legacyKey?.let { map[it] = entry }
        }
        map
    }

    private val LEGACY_SYNONYMS: Map<String, String> = mapOf(
        "record_voice_over" to "lucide:mic",
        "directions_run"    to "lucide:activity",
        "face"              to "lucide:smile",
        "wb_sunny"          to "lucide:sun",
        "star"              to "lucide:star"
    )

    private val SEARCH_DOCS: List<IconSearchEngine.SearchDocument<IconEntry>> by lazy {
        CATALOG_ICONS.map { entry ->
            IconSearchEngine.buildDocument(
                item = entry,
                labelRu = entry.labelRu,
                labelEn = entry.labelEn,
                synonyms = entry.tags,
                keywords = entry.associations
            )
        }
    }

    fun isInPrimaryCatalog(key: String?): Boolean {
        val resolved = getIcon(key) ?: return false
        return CATALOG_KEY_MAP.containsKey(resolved.key)
    }

    fun getIcon(key: String?): IconEntry? {
        if (key.isNullOrBlank()) return null
        val cleanKey = key.removePrefix("vector:").trim()

        // 1. Direct canonical lookup ("lucide:brain", "tabler:barbell")
        KEY_MAP[cleanKey]?.let { return it }

        // 2. Legacy alias check
        LEGACY_SYNONYMS[cleanKey]?.let { canonical ->
            KEY_MAP[canonical]?.let { return it }
        }

        // 3. Hyphen/underscore variants
        val hyphenated = cleanKey.replace('_', '-')
        KEY_MAP[hyphenated]?.let { return it }
        KEY_MAP["lucide:$hyphenated"]?.let { return it }

        // 4. Legacy 196 bare key lookup ("brain" -> IconEntry for lucide:brain)
        LEGACY_KEY_MAP[cleanKey]?.let { return it }
        LEGACY_KEY_MAP[hyphenated]?.let { return it }

        // 5. Implicit Lucide prefix fallback
        KEY_MAP["lucide:$cleanKey"]?.let { return it }

        return null
    }

    @DrawableRes
    fun getDrawableRes(key: String?, defaultRes: Int = DEFAULT_CONTAINER_ICON_RES): Int {
        return getIcon(key)?.drawableRes ?: defaultRes
    }

    /**
     * Searches the primary curated catalog using [IconSearchEngine].
     *
     * When [query] is non-blank, searches across the entire primary catalog (ignoring [category])
     * and ranks results by semantic relevance.
     */
    fun search(
        query: String,
        category: IconCategory = IconCategory.ALL,
        namespace: IconNamespace? = null
    ): List<IconEntry> {
        val trimmed = query.trim()
        val baseResults = if (trimmed.isNotEmpty()) {
            IconSearchEngine.search(trimmed, SEARCH_DOCS)
        } else {
            getCuratedIconsForCategory(category)
        }
        return if (namespace != null) {
            baseResults.filter { it.namespace == namespace }
        } else {
            baseResults
        }
    }
}
