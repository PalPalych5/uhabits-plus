/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.activities.tasks

import android.content.Intent
import android.os.SystemClock
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.isoron.uhabits.R
import org.isoron.uhabits.core.ui.ThemeSwitcher
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.isoron.platform.time.getToday
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.activities.habits.edit.EditHabitActivity
import org.isoron.uhabits.activities.main.MainDestination
import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.focus.FocusSession
import org.isoron.uhabits.core.focus.FocusSessionId
import org.isoron.uhabits.core.focus.FocusSessionSource
import org.isoron.uhabits.core.preferences.Preferences
import org.isoron.uhabits.intents.IntentFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
class ArchitectureFollowupAndroidTest {
    private val test = TaskDraftLifecycleTest()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(inst)
    private val app get() = HabitsApplication.component

    @Test
    fun quickAddTagSurvivesRecreation() {
        test.guard()
        val tag = app.taskTagRepository.create("Runtime Quick Add tag")
        val title = "Runtime tagged task"
        test.QaActivityController().use { controller ->
            controller.onActivity { it.navigate(MainDestination.TASKS) }
            device.taskControl("layoutQuickAddCollapsed").click()
            device.taskControl("etQuickAddTitle").text = title
            device.taskControl("quickTags").click()
            val row = requireNotNull(device.wait(Until.findObject(By.text(tag.name)), 5000))
            row.click()
            val apply = inst.targetContext.getString(R.string.task_due_apply)
            requireNotNull(device.wait(Until.findObject(By.text(apply)), 5000)).click()
            device.taskControl("btnQuickAddSubmit").click()
            await { app.userTaskRepository.getAll().any { it.title == title } }
            controller.recreate()
            val saved = app.userTaskRepository.getAll().single { it.title == title }
            assertEquals(setOf(tag.id), app.taskTagRepository.getTagIds(saved.id))
        }
    }

    @Test
    fun habitEditorInsetsInCardsAndClassic() {
        test.guard()
        val context = inst.targetContext
        val container = app.organizationFacade.createContainer("Runtime Insets").getOrThrow().id
        for ((label, theme, black) in listOf(
            Triple("light", ThemeSwitcher.THEME_LIGHT, false),
            Triple("dark", ThemeSwitcher.THEME_DARK, false),
            Triple("amoled", ThemeSwitcher.THEME_DARK, true),
        )) {
            for (layout in listOf(Preferences.SECTION_LAYOUT_CARDS, Preferences.SECTION_LAYOUT_CLASSIC)) {
                app.preferences.theme = theme
                app.preferences.isPureBlackEnabled = black
                app.preferences.sectionLayoutMode = layout
                val edit = inst.startActivitySync(
                    IntentFactory().startEditActivity(context, 0, initialContainer = container, datasetId = app.session.datasetId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ) as EditHabitActivity
                try {
                    val title = edit.getString(R.string.create_habit)
                    val control = requireNotNull(device.wait(Until.findObject(By.text(title)), 5000))
                    await {
                        var settled = false
                        inst.runOnMainSync { settled = edit.hasWindowFocus() &&
                            (ViewCompat.getRootWindowInsets(edit.window.decorView)
                                ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0) > 0 }
                        settled
                    }
                    device.waitForIdle()
                    SystemClock.sleep(700)
                    val statusTop = ViewCompat.getRootWindowInsets(edit.window.decorView)!!
                        .getInsets(WindowInsetsCompat.Type.statusBars()).top
                    assertTrue("Editor title overlaps the status bar in $label $layout", control.visibleBounds.top >= statusTop)
                    val destination = File(context.getExternalFilesDir(null), "architecture-followup/$label-$layout.png")
                    destination.parentFile!!.mkdirs()
                    assertTrue(device.takeScreenshot(destination))
                } finally {
                    inst.runOnMainSync { edit.finish() }
                    inst.waitForIdleSync()
                }
            }
        }
    }

    @Test
    fun focusRangesAndWideningOnDevice() {
        test.guard()
        val a = app.organizationFacade.createContainer("Runtime A").getOrThrow().id
        val b = app.organizationFacade.createContainer("Runtime B").getOrThrow().id
        val now = getToday()
        val today = org.isoron.platform.time.LocalDate(now.year, now.month, 10)
        fun record(id: String, day: org.isoron.platform.time.LocalDate, container: ContainerId) {
            val cal = Calendar.getInstance().apply {
                clear()
                set(day.year, day.month - 1, day.day, 12, 0)
            }
            val start = cal.timeInMillis
            requireNotNull(app.focusSessionRepository).record(FocusSession(
                id = FocusSessionId(id), startedAt = start, endedAt = start + 60000, durationMs = 60000,
                containerId = container, source = FocusSessionSource.TIMER, createdAt = start, updatedAt = start + 60000
            ))
        }
        record("runtime-a", today, a)
        record("runtime-b", today, b)
        record("runtime-next", today.plus(2), b)
        record("runtime-week", today.plus(14), b)
        val revision = app.workspaceReadRevision.value
        test.QaActivityController().use { controller ->
            lateinit var fragment: TasksFragment
            controller.onActivity { host ->
                host.navigate(MainDestination.TASKS)
                host.supportFragmentManager.executePendingTransactions()
                fragment = host.supportFragmentManager.findFragmentByTag("main.tasks") as TasksFragment
                set(fragment, "calendarMode", true)
                set(fragment, "calendarViewMode", CalendarMode.HISTORY)
            }
            fun request(scale: CalendarScale, day: org.isoron.platform.time.LocalDate, filter: ContainerId?, expected: Set<String>) {
                controller.onActivity {
                    set(fragment, "calendarScale", scale)
                    set(fragment, "selectedDay", day)
                    set(fragment, "calendarMonth", Calendar.getInstance().apply { set(day.year, day.month - 1, 1) })
                    set(fragment, "selectedContainerFilter", filter)
                    fragment.loadTasks()
                }
                var actual = emptySet<String>()
                var settled = false
                await {
                    controller.onActivity {
                        val calendar = get(fragment, "calendarViewController") as? TaskCalendarViewController
                        val sessions = calendar?.let { get(it, "focusSessions") as? List<*> }.orEmpty()
                        actual = sessions.filterIsInstance<FocusSession>().map { it.id.value }.toSet()
                        settled = (get(fragment, "loadJob") as? kotlinx.coroutines.Job)?.isActive != true
                    }
                    settled && actual == expected
                }
                assertEquals(expected, actual)
            }
            request(CalendarScale.DAY, today, null, setOf("runtime-a", "runtime-b"))
            request(CalendarScale.DAY, today, a, setOf("runtime-a"))
            request(CalendarScale.DAY, today, null, setOf("runtime-a", "runtime-b"))
            request(CalendarScale.DAY, today.plus(2), null, setOf("runtime-next"))
            request(CalendarScale.WEEK, today.plus(14), null, setOf("runtime-week"))
            request(CalendarScale.MONTH, today, null, setOf("runtime-a", "runtime-b", "runtime-next", "runtime-week"))
            assertEquals(revision, app.workspaceReadRevision.value)
        }
    }

    private fun set(o: Any, name: String, value: Any?) {
        val field = o.javaClass.getDeclaredField(name).apply { isAccessible = true }
        field.set(o, if (field.type == String::class.java && value is ContainerId) value.value else value)
    }

    private fun get(o: Any, name: String): Any? =
        o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o)

    private fun await(condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 15000
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return
            SystemClock.sleep(75)
        }
        fail("Timed out awaiting the expected persisted or rendered state")
    }
}
