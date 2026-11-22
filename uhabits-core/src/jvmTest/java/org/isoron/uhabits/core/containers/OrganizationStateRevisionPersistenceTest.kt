/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.containers

import org.isoron.uhabits.core.BaseUnitTest
import org.isoron.uhabits.core.containers.sqlite.OrganizationSchema
import org.isoron.uhabits.core.containers.sqlite.SQLiteOrganizationStore
import org.junit.Test
import kotlin.test.assertEquals

class OrganizationStateRevisionPersistenceTest : BaseUnitTest() {

    @Test
    fun updateStateOnEmptyOrganizationStatePersistsRevisionInsteadOfStayingAtOne() =
        kotlinx.coroutines.runBlocking {
            val jdbcDb = buildMemoryDatabase()
        OrganizationSchema.createSchema(jdbcDb)
        val store = SQLiteOrganizationStore(jdbcDb)

        assertEquals(1L, store.readState().currentRevision.value)
        store.updateState(OrganizationRevision(2L))
        assertEquals(2L, store.readState().currentRevision.value)

        store.updateState(OrganizationRevision(3L))
        assertEquals(3L, store.readState().currentRevision.value)
    }
}
