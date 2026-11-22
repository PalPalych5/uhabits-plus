/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.habits.edit

import org.isoron.uhabits.core.containers.Container
import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.containers.OrganizationRevision
import org.isoron.uhabits.core.containers.facade.HabitOrganizationFacadeImpl
import org.isoron.uhabits.core.containers.facade.OrganizationAuthorityMode
import org.isoron.uhabits.core.containers.memory.MemoryOrganizationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitCreationContainerTest {
    private val root = Container(
        id = ContainerId("root"),
        parentId = null,
        name = "Root",
        color = null,
        icon = null,
        siblingOrder = 0,
        isArchived = false,
        createdAt = 1,
        updatedAt = 1,
        deletedAt = null,
        revision = OrganizationRevision(1),
    )
    private val child = root.copy(id = ContainerId("child"), name = "Child", parentId = root.id)
    private val store = MemoryOrganizationStore()
    private val facade = HabitOrganizationFacadeImpl(OrganizationAuthorityMode.CONTAINER_LOCAL, store)

    @Test
    fun `creation selection belongs to the active dataset`() {
        store.seedBaseline(containersList = listOf(root, child))
        assertEquals(child.id, validateCreationContainer(facade, child.id.value, "next", "next"))
        assertNull(validateCreationContainer(facade, child.id.value, "other", "next"))
        assertNull(validateCreationContainer(facade, null, "next", "next"))
        assertNull(validateCreationContainer(HabitOrganizationFacadeImpl(), child.id.value, "next", "next"))
    }

    @Test
    fun `selection is rechecked when the container or its branch changes`() {
        store.seedBaseline(containersList = listOf(root, child))
        assertEquals(child.id, validateCreationContainer(facade, child.id.value, "next", "next"))

        store.seedBaseline(containersList = listOf(root.copy(isArchived = true)))
        assertNull(validateCreationContainer(facade, child.id.value, "next", "next"))

        store.seedBaseline(containersList = listOf(root, child.copy(deletedAt = 2)))
        assertNull(validateCreationContainer(facade, child.id.value, "next", "next"))
    }
}
