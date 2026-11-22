/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.containers

import org.isoron.uhabits.core.containers.ContainerId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainersArchiveNavigationTest {

    @Test
    fun `navigates back when archiving currently viewed container detail`() {
        val targetId = ContainerId("c-1")
        val destination = ContainersNavDestination.ContainerDetail(targetId)
        assertTrue(shouldNavigateBackAfterArchive(destination, targetId))
    }

    @Test
    fun `stays on detail when archiving a different container`() {
        val destination = ContainersNavDestination.ContainerDetail(ContainerId("c-1"))
        assertFalse(shouldNavigateBackAfterArchive(destination, ContainerId("c-2")))
    }

    @Test
    fun `stays on non-detail destinations after archiving`() {
        val targetId = ContainerId("c-1")
        assertFalse(shouldNavigateBackAfterArchive(ContainersNavDestination.BrowseRoot, targetId))
        assertFalse(shouldNavigateBackAfterArchive(ContainersNavDestination.Archive, targetId))
    }
}
