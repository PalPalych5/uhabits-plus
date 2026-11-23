/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.qa

import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.isoron.platform.time.getToday
import org.isoron.uhabits.BuildConfig
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.views.FrequencyChartRenderer
import org.isoron.uhabits.activities.habits.show.ShowHabitActivity
import org.isoron.uhabits.activities.main.MainActivity
import org.isoron.uhabits.core.containers.session.DatasetCapabilities
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.preferences.Preferences
import org.isoron.uhabits.intents.IntentFactory
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class HabitDetailsVisualAcceptanceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as HabitsApplication
    private val device = UiDevice.getInstance(instrumentation)

    @Test
    fun captureHabitListDetailsAndFrequencyTouches() {
        val avd = InstrumentationRegistry.getArguments().getString("authorizedAvd").orEmpty()
        check(BuildConfig.DEBUG && avd.matches(Regex("UHabit_Temp_[a-f0-9]{32}")))
        check(device.executeShellCommand("getprop ro.boot.qemu.avd_name").trim() == avd)
        check(Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
        val wifiStatus = device.executeShellCommand("cmd wifi status")
        check(wifiStatus.contains("Wifi is disabled", ignoreCase = true)) { wifiStatus }
        val original = HabitsApplication.component
        check(original.habitList.size() == 0)
        val session = original.session.copy(
            capabilities = DatasetCapabilities.PRODUCTION_NEXT.copy(
                syncEnabled = false, remoteCallsAllowed = false, backgroundJobsEnabled = false
            )
        )
        instrumentation.runOnMainSync { app.rebuildComponent(session) }
        val component = HabitsApplication.component
        val prefs = component.preferences
        val output = File(checkNotNull(app.getExternalFilesDir(null)), "habit-details-acceptance").apply { mkdirs() }
        fun capture(name: String) {
            instrumentation.waitForIdleSync()
            device.waitForIdle()
            SystemClock.sleep(300)
            check(device.takeScreenshot(File(output, "$name.png")))
        }
        fun text(label: String) = checkNotNull(device.wait(Until.findObject(By.text(label)), 5000)) { label }
        fun id(label: String) = By.res(Pattern.compile("(?:.*:id/)?$label"))
        fun swipeUp() {
            device.swipe(device.displayWidth / 2, device.displayHeight * 8 / 10,
                device.displayWidth / 2, device.displayHeight * 4 / 10, 28)
            instrumentation.waitForIdleSync()
            device.waitForIdle()
        }

        val today = getToday()
        val model = component.modelFactory
        val habit = model.buildHabit().apply {
            name = "QA Read a chapter"
            color = PaletteColor(8)
            frequency = Frequency.DAILY
        }
        instrumentation.runOnMainSync {
            prefs.isFirstRun = false
            prefs.theme = 2
            prefs.defaultPrimaryOrder = HabitList.Order.BY_POSITION
            component.habitList.add(habit)
            for (i in 0 until 25) {
                val start = 1 + i * 10
                val length = 2 + (i % 7)
                repeat(length) { habit.originalEntries.add(Entry(today.plus(-(start + it)), Entry.YES_MANUAL)) }
            }
            habit.recompute()
            repeat(33) { index ->
                component.habitList.add(model.buildHabit().apply {
                    name = "QA " + (index + 2) + " Practice with a longer name"
                    color = PaletteColor(index % 16)
                    frequency = Frequency.DAILY
                })
            }
        }

        for (mode in listOf(Preferences.SECTION_LAYOUT_CLASSIC, Preferences.SECTION_LAYOUT_CARDS)) {
            instrumentation.runOnMainSync { prefs.sectionLayoutMode = mode; prefs.showHabitCardBorders = true }
            ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
                check(device.wait(Until.hasObject(By.text(habit.name)), 15000))
                capture("list-$mode")
                if (mode == Preferences.SECTION_LAYOUT_CARDS) {
                    instrumentation.runOnMainSync { prefs.showHabitCardBorders = false }
                    capture("list-cards-without-borders")
                }
            }
        }

        ActivityScenario.launch<ShowHabitActivity>(IntentFactory().startShowHabitActivity(app, habit)).use { scenario ->
            lateinit var title: String
            lateinit var best: String
            lateinit var top5: String
            lateinit var top20: String
            lateinit var allPeriod: String
            lateinit var allCount: String
            scenario.onActivity {
                title = it.getString(R.string.streak_card_title)
                best = it.getString(R.string.best_streaks)
                top5 = it.getString(R.string.streak_top_count, 5)
                top20 = it.getString(R.string.streak_top_count, 20)
                allPeriod = it.getString(R.string.reports_tab_all)
                allCount = it.getString(R.string.streak_count_all)
            }
            repeat(7) { if (!device.hasObject(By.text(title))) swipeUp() }
            if (!device.hasObject(By.text(best))) swipeUp()
            text(best)
            capture("details-streaks-cards")
            text(top5).click()
            text(top20)
            text(allCount)
            capture("streak-count-menu")
            text(allCount).click()
            capture("details-streaks-all-count")
            text(allPeriod).click()
            capture("streak-period-menu")
            device.pressBack()

            repeat(5) { if (!device.hasObject(id("habit_frequency_chart"))) swipeUp() }
            swipeUp()
            val chart = checkNotNull(device.wait(Until.findObject(id("habit_frequency_chart")), 5000))
            val bounds = chart.visibleBounds
            val renderer = FrequencyChartRenderer()
            val rowHeight = renderer.updateSize(bounds.width(), bounds.height())
            val frequency = habit.originalEntries.computeWeekdayFrequency(false)
            val points = (0 until bounds.width() step 4).flatMap { x ->
                (0..6).mapNotNull { row ->
                    renderer.markerAt(x.toFloat(), (row + 0.5f) * rowHeight, frequency, 0, prefs.firstWeekday)
                }
            }.distinct()
            check(points.size >= 2)
            capture("frequency-before-touch")
            val tooltipFailures = mutableListOf<String>()
            for ((name, marker) in listOf("older" to points.first(), "recent" to points.last())) {
                device.click(bounds.left + marker.x.toInt(), bounds.top + marker.y.toInt())
                val tooltip = By.desc(Pattern.compile("(?s).+\n" + marker.value))
                val found = device.wait(Until.hasObject(tooltip), 4000)
                capture("frequency-after-touch-$name")
                if (!found) tooltipFailures += "$name at $bounds, marker=$marker"
                device.click(bounds.centerX(), bounds.bottom - 2)
                if (!device.wait(Until.gone(tooltip), 4000)) tooltipFailures += "$name did not dismiss"
            }

            checkNotNull(device.wait(Until.findObject(id("action_edit_habit")), 5000)).click()
            val reminder = app.getString(R.string.reminder)
            repeat(5) { if (!device.hasObject(By.text(reminder))) swipeUp() }
            text(reminder).click()
            text(app.getString(android.R.string.ok))
            capture("editor-reminder")
            check(tooltipFailures.isEmpty()) { tooltipFailures.joinToString() }
            device.pressBack()
        }
    }
}
