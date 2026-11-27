/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedIconsTest {

    @Test
    fun testPrimaryCatalogIntegrity() {
        val catalog = IconPack.CATALOG_ICONS
        assertTrue("Primary catalog should have at least 200 curated icons, got ${catalog.size}", catalog.size >= 200)

        val uniqueKeys = catalog.map { it.key }.toSet()
        assertEquals("All primary catalog keys must be unique", catalog.size, uniqueKeys.size)

        for (entry in catalog) {
            assertTrue("labelRu must not be blank for ${entry.key}", entry.labelRu.isNotBlank())
            assertTrue("labelEn must not be blank for ${entry.key}", entry.labelEn.isNotBlank())
            assertTrue("tags must not be empty for ${entry.key}", entry.tags.isNotEmpty())
            assertTrue("drawableRes must be valid for ${entry.key}", entry.drawableRes != 0)
            assertTrue(
                "Category ${entry.category} of ${entry.key} must be in PICKER_CATEGORIES",
                entry.category in IconCategory.PICKER_CATEGORIES
            )
        }
    }

    @Test
    fun testEveryPickerCategoryHasIcons() {
        for (cat in IconCategory.PICKER_CATEGORIES) {
            if (cat == IconCategory.ALL) continue
            val icons = IconPack.getCuratedIconsForCategory(cat)
            assertTrue("Category ${cat.name} must have at least 10 icons, got ${icons.size}", icons.size >= 10)
        }
    }
}
