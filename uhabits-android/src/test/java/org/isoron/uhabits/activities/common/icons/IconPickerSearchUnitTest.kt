/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPickerSearchUnitTest {

    @Test
    fun testVectorSearch_muzyka_returnsMusicFirstAndNoCameras() {
        val results = IconPack.search("музыка")
        assertTrue("Expected non-empty results for 'музыка'", results.isNotEmpty())
        assertEquals("lucide:music", results.first().key)
        assertTrue(
            "No camera icons should appear for 'музыка', got ${results.map { it.key }}",
            results.none { it.key.contains("camera") }
        )
    }

    @Test
    fun testVectorSearch_lyubov_returnsHeartAndCareIcons() {
        val results = IconPack.search("любовь")
        assertTrue("Expected non-empty results for 'любовь'", results.isNotEmpty())
        assertTrue(
            "Expected lucide:heart in top 3 for 'любовь', got ${results.take(5).map { it.key }}",
            results.take(3).any { it.key == "lucide:heart" }
        )
    }

    @Test
    fun testVectorSearch_allRequiredRussianQueries() {
        val requiredQueries = listOf(
            "музыка", "песня", "наушники", "гитара",
            "любовь", "сердце", "отношения", "забота",
            "спорт", "тренировка", "бег", "гантели",
            "учёба", "учеба", "книга", "чтение",
            "сон", "отдых", "будильник",
            "вода", "питание", "здоровье",
            "деньги", "финансы", "накопления",
            "программирование", "компьютер", "код",
            "уборка", "душ", "зубы",
            "медитация", "концентрация", "дисциплина",
            "английский", "языки"
        )
        for (q in requiredQueries) {
            val results = IconPack.search(q)
            assertTrue("Expected non-empty vector results for '$q'", results.isNotEmpty())
        }
    }

    @Test
    fun testVectorSearch_allRequiredEnglishQueries() {
        val requiredQueries = listOf("music", "love", "heart", "fitness", "sleep", "coding")
        for (q in requiredQueries) {
            val results = IconPack.search(q)
            assertTrue("Expected non-empty vector results for '$q'", results.isNotEmpty())
        }
    }

    @Test
    fun testVectorSearch_yoNormalizationAndCaseInsensitivity() {
        val withYo = IconPack.search("УЧЁБА").map { it.key }
        val withYe = IconPack.search("учеба").map { it.key }
        assertEquals("ё and е queries should return identical ranked results", withYo, withYe)
    }

    @Test
    fun testVectorSearch_typoToleranceWithoutPollution() {
        val typo = IconPack.search("музка")
        assertTrue("Typo 'музка' should still find music icons", typo.any { it.key == "lucide:music" })

        val clean = IconPack.search("музыка")
        assertTrue("Clean query should not be polluted by unrelated icons", clean.none { it.key.contains("camera") })
    }

    @Test
    fun testVectorSearch_negationAwareAndNoFalsePositives() {
        val noAlcohol = IconPack.search("без алкоголя")
        assertTrue("Expected wine-off or beer-off first for 'без алкоголя', got ${noAlcohol.take(3).map { it.key }}",
            noAlcohol.firstOrNull()?.key in setOf("lucide:wine-off", "lucide:beer-off"))

        val noPhone = IconPack.search("не пользоваться телефоном")
        assertEquals("lucide:phone-off", noPhone.firstOrNull()?.key)

        val noSugar = IconPack.search("без сладкого")
        assertEquals("lucide:candy-off", noSugar.firstOrNull()?.key)

        val quitSmoking = IconPack.search("бросить курить")
        assertEquals("lucide:cigarette-off", quitSmoking.firstOrNull()?.key)

        val stopwatch = IconPack.search("stopwatch")
        assertEquals("lucide:timer", stopwatch.firstOrNull()?.key)
    }

    @Test
    fun testVectorSearch_dedicatedIconsReplaceDubiousMappings() {
        assertEquals("lucide:toothbrush", IconPack.search("зубная щётка").firstOrNull()?.key)
        assertEquals("lucide:shower-head", IconPack.search("душ").firstOrNull()?.key)
        assertEquals("tabler:swimming", IconPack.search("плавание").firstOrNull()?.key)
        assertEquals("tabler:yoga", IconPack.search("йога").firstOrNull()?.key)
        assertEquals("lucide:weight", IconPack.search("гиря").firstOrNull()?.key)
    }

    @Test
    fun testVectorSearch_shortStemDoesNotPolluteKuritKuritsaKursy() {
        val kurit = IconPack.search("курить").map { it.key }
        assertTrue("Expected lucide:cigarette-off for 'курить', got $kurit", kurit.contains("lucide:cigarette-off"))
        assertFalse("drumstick must NOT match 'курить', got $kurit", kurit.contains("lucide:drumstick"))
        assertFalse("graduation-cap must NOT match 'курить', got $kurit", kurit.contains("lucide:graduation-cap"))
        assertFalse("school must NOT match 'курить', got $kurit", kurit.contains("lucide:school"))

        val kuritsa = IconPack.search("курица").map { it.key }
        assertTrue("Expected lucide:drumstick for 'курица', got $kuritsa", kuritsa.contains("lucide:drumstick"))
        assertFalse("cigarette-off must NOT match 'курица'", kuritsa.contains("lucide:cigarette-off"))

        val kursy = IconPack.search("курсы").map { it.key }
        assertTrue("Expected graduation-cap/school for 'курсы', got $kursy", kursy.any { it == "lucide:graduation-cap" || it == "lucide:school" })
        assertFalse("cigarette-off must NOT match 'курсы'", kursy.contains("lucide:cigarette-off"))
        assertFalse("drumstick must NOT match 'курсы'", kursy.contains("lucide:drumstick"))
    }

    @Test
    fun testAllCategoryExposesFull520CatalogWithoutLimit() {
        val allIcons = IconPack.search("")
        assertEquals(520, allIcons.size)
        assertEquals(520, IconPack.CATALOG_ICONS.size)
        assertEquals(520, allIcons.map { it.key }.toSet().size)
    }

    @Test
    fun testVectorSearch_nonexistentQuery_returnsEmpty() {
        val results = IconPack.search("xyz123nonsense")
        assertTrue("Expected empty results for nonexistent query", results.isEmpty())
    }

    @Test
    fun testVectorSearch_emptyQuery_returnsPrimaryCatalog() {
        val results = IconPack.search("")
        assertEquals("Empty query should return primary curated catalog", IconPack.CATALOG_ICONS.size, results.size)
    }

    @Test
    fun testBackwardCompatibility_allLegacyIconsStillResolve() {
        assertTrue("Full legacy registry should still hold 1296 icons", IconPack.ICONS.size >= 1200)
        for (legacy in IconPack.ICONS) {
            val resolved = IconPack.getIcon(legacy.key)
            assertNotNull("Legacy key ${legacy.key} must still resolve", resolved)
            assertEquals("Drawable for ${legacy.key} must not change", legacy.drawableRes, resolved!!.drawableRes)
        }
    }

    @Test
    fun testEmojiSearch_requiredBilingualQueries() {
        assertTrue(EmojiCatalogData.search("огонь").contains("🔥"))
        assertTrue(EmojiCatalogData.search("fire").contains("🔥"))
        assertTrue(EmojiCatalogData.search("любовь").contains("❤️"))
        assertTrue(EmojiCatalogData.search("love").contains("❤️"))
        assertTrue(EmojiCatalogData.search("музыка").contains("🎵"))
        assertTrue(EmojiCatalogData.search("music").contains("🎵"))
        assertTrue(EmojiCatalogData.search("учёба").contains("📚"))
        assertTrue(EmojiCatalogData.search("учеба").contains("📚"))
        assertTrue(EmojiCatalogData.search("xyz123nonsense").isEmpty())
    }

    @Test
    fun testSearchPerformance_measuredLatency() {
        // Warm up lazy index once, then measure 1000 representative queries
        val coldStartNs = System.nanoTime()
        IconPack.search("музыка")
        val coldMs = (System.nanoTime() - coldStartNs) / 1_000_000.0

        val queries = listOf(
            "музыка", "любовь", "спорт", "учёба", "сон",
            "вода", "деньги", "программирование", "уборка", "медитация",
            "music", "love", "coding", "музка", "xyz123nonsense"
        )
        val iterations = 1000
        val startNs = System.nanoTime()
        for (i in 0 until iterations) {
            IconPack.search(queries[i % queries.size])
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgMs = elapsedMs / iterations
        println("IconSearchPerf: cold=${"%.2f".format(coldMs)}ms, avg_1000_queries=${"%.3f".format(avgMs)}ms, total=${"%.1f".format(elapsedMs)}ms")
        assertTrue("Average query latency should be under 5ms on JVM, got ${avgMs}ms", avgMs < 5.0)
    }
}
