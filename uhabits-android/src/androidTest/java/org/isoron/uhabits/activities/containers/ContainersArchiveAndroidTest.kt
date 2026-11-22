/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.containers

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.isoron.uhabits.BaseAndroidTest
import org.isoron.uhabits.R
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContainersArchiveAndroidTest : BaseAndroidTest() {

    @Test
    fun archiveFromDetailScreen_cancelPreservesActive_confirmReturnsWithoutCrashAndArchives() {
        val app = targetContext.applicationContext as org.isoron.uhabits.HabitsApplication
        val previousSession = app.component.session
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.switchDatasetSession(org.isoron.uhabits.core.containers.session.DatasetSessionFactory.productionNext())
        }
        try {
            val facade = app.component.organizationFacade
        val created = facade.createContainer("P0 Archive Test").getOrThrow()
        val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        ActivityScenario.launch(ContainersActivity::class.java).use {
            val item = uiDevice.wait(Until.findObject(By.text("P0 Archive Test")), 5_000L)
            assertNotNull("Container should appear in ContainersActivity", item)
            item.click()

            val archiveBtn = uiDevice.wait(Until.findObject(By.desc("В архив")), 5_000L)
            assertNotNull("Archive action should appear on Container detail screen", archiveBtn)
            archiveBtn.click()

            val cancelText = targetContext.getString(android.R.string.cancel)
            val cancelBtn = uiDevice.wait(Until.findObject(By.text(cancelText)), 5_000L)
            assertNotNull("Cancel button should appear in archive dialog", cancelBtn)
            cancelBtn.click()

            // Container must remain active after cancel
            assertTrue(facade.availableContainers().any { it.key == created.id.value })

            // Trigger archive again and confirm
            val archiveBtn2 = uiDevice.wait(Until.findObject(By.desc("В архив")), 5_000L)
            assertNotNull(archiveBtn2)
            archiveBtn2.click()

            val archiveLabel = targetContext.getString(R.string.archive)
            val confirmBtn = uiDevice.wait(Until.findObject(By.text(archiveLabel)), 5_000L)
                ?: uiDevice.wait(Until.findObject(By.text("В архив")), 2_000L)
            assertNotNull("Confirm archive button should appear", confirmBtn)
            confirmBtn.click()

            // Verify no NPE crash and container is no longer in active availableContainers
            uiDevice.waitForIdle()
            val deadline = System.currentTimeMillis() + 5_000L
            var stillActive = true
            while (System.currentTimeMillis() < deadline) {
                stillActive = facade.availableContainers().any { it.key == created.id.value }
                if (!stillActive) break
                Thread.sleep(100)
            }
            assertFalse("Container should be archived after confirmation", stillActive)
        }
        } finally {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
                app.switchDatasetSession(previousSession)
            }
        }
    }
}
