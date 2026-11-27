/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.qa

import android.content.Intent
import android.app.LocaleManager
import android.os.LocaleList
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.test.uiautomator.BySelector
import kotlin.math.roundToInt
import org.isoron.platform.gui.AndroidCanvas
import org.isoron.platform.time.JavaLocalDateFormatter
import org.isoron.uhabits.core.ui.views.HistoryChart
import org.isoron.uhabits.core.ui.views.LightTheme
import java.util.Locale
import android.os.SystemClock
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.isoron.platform.time.getToday
import org.isoron.platform.time.startOfLocalDay
import org.isoron.uhabits.core.containers.HabitRef
import org.isoron.uhabits.core.contribution.Contribution
import org.isoron.uhabits.core.contribution.ContributionId
import org.isoron.uhabits.core.contribution.ContributionSourceType
import org.isoron.uhabits.BuildConfig
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.dialogs.CustomDialogs
import org.isoron.uhabits.activities.common.views.FrequencyChartRenderer
import org.isoron.uhabits.activities.habits.edit.EditHabitActivity
import org.isoron.uhabits.activities.habits.show.ShowHabitActivity
import org.isoron.uhabits.activities.main.MainActivity
import org.isoron.uhabits.core.containers.session.DatasetMode
import org.isoron.uhabits.core.containers.session.DatasetCapabilities
import org.isoron.uhabits.core.containers.session.DatasetSessionFactory
import org.isoron.uhabits.core.containers.session.ExperimentalDatasetMetadata
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.preferences.Preferences
import org.isoron.uhabits.core.ui.ThemeSwitcher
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
        var wifiStatus = device.executeShellCommand("cmd wifi status")
        if (!wifiStatus.contains("Wifi is disabled", ignoreCase = true)) {
            device.executeShellCommand("svc wifi disable")
            device.executeShellCommand("cmd wifi set-wifi-enabled disabled")
            SystemClock.sleep(1500)
            wifiStatus = device.executeShellCommand("cmd wifi status")
        }
        check(wifiStatus.contains("Wifi is disabled", ignoreCase = true)) { wifiStatus }
        val original = HabitsApplication.component
        check(original.habitList.size() == 0)
        val pickerHotfix = InstrumentationRegistry.getArguments().getString("pickerHotfix") == "true"
        val session = if (pickerHotfix) {
            val metadata = ExperimentalDatasetMetadata(
                datasetId = "qa-picker-header",
                databaseFilename = DatasetSessionFactory.EXPERIMENTAL_DB_FILENAME,
                foundationVersion = 1,
                sourceSnapshotSha256 = "",
                createdAtMillis = System.currentTimeMillis()
            )
            DatasetSessionFactory.experimental(metadata).also {
                File(app.filesDir, "${org.isoron.uhabits.utils.DemoDataGenerator.DISPOSABLE_MARKER}-${it.datasetId}")
                    .writeText(it.databaseFilename)
            }
        } else original.session.copy(
            mode = if (InstrumentationRegistry.getArguments().getString("calendarTooltip") == "true") {
                DatasetMode.PRODUCTION_NEXT
            } else original.session.mode,
            capabilities = DatasetCapabilities.PRODUCTION_NEXT.copy(
                syncEnabled = false, remoteCallsAllowed = false, backgroundJobsEnabled = false
            )
        )
        instrumentation.runOnMainSync { app.rebuildComponent(session) }
        val component = HabitsApplication.component
        if (pickerHotfix) {
            component.db.prepareStatement("UPDATE OrganizationState SET dataset_uuid = ?, mode = 'CONTAINER_LOCAL' WHERE id = 1").let {
                try {
                    it.bindText(1, session.datasetId)
                    it.step()
                } finally {
                    it.finalize()
                }
            }
        }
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

        var pendingHoldStart: Long? = null
        fun holdAt(
            x: Float,
            y: Float,
            cancel: Boolean = false,
            action: (move: (Float, Float) -> Unit) -> Unit
        ) {
            val down = SystemClock.uptimeMillis()
            var lastX = x
            var lastY = y
            fun touch(code: Int) {
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), code, lastX, lastY, 0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try { check(instrumentation.uiAutomation.injectInputEvent(event, true)) }
                finally { event.recycle() }
            }
            pendingHoldStart = down
            touch(MotionEvent.ACTION_DOWN)
            try {
                action { nextX, nextY ->
                    lastX = nextX
                    lastY = nextY
                    touch(MotionEvent.ACTION_MOVE)
                }
            } finally {
                touch(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP)
                pendingHoldStart = null
            }
        }

        fun checkPopupClearOfTouch(selector: BySelector, x: Float, y: Float, density: Double) {
            val popup = device.findObjects(selector).map { it.visibleBounds }
                .minBy { it.width().toLong() * it.height() }
            pendingHoldStart?.let { down ->
                android.util.Log.i("ChartTooltipQA", "hold-to-accessible=${SystemClock.uptimeMillis() - down}ms " +
                    "platform-timeout=${android.view.ViewConfiguration.getLongPressTimeout()}ms")
                pendingHoldStart = null
            }
            // Leave one physical pixel for rounding of the injected Float coordinate.
            val radius = (28 * density).roundToInt() - 1
            val finger = Rect(x.roundToInt() - radius, y.roundToInt() - radius,
                x.roundToInt() + radius, y.roundToInt() + radius)
            check(!Rect.intersects(popup, finger)) { "Popup $popup intersects finger zone $finger" }
            check(popup.left >= 0 && popup.top >= 0 &&
                popup.right <= device.displayWidth && popup.bottom <= device.displayHeight)
        }

        val today = getToday()
        val model = component.modelFactory
        val habit = model.buildHabit().apply {
            name = "QA Read a chapter"
            color = PaletteColor(8)
            frequency = Frequency.DAILY
        }
        val coralHabit = model.buildHabit().apply {
            name = "QA Coral Habit"
            color = PaletteColor(1)
            frequency = Frequency.DAILY
        }
        val greyHabit = model.buildHabit().apply {
            name = "QA Grey Habit"
            color = PaletteColor(18)
            frequency = Frequency.DAILY
        }
        val yellowHabit = model.buildHabit().apply {
            name = "QA Yellow Habit"
            color = PaletteColor(4)
            frequency = Frequency.DAILY
        }
        val indigoHabit = model.buildHabit().apply {
            name = "QA Indigo Habit"
            color = PaletteColor(12)
            frequency = Frequency.DAILY
        }
        val minuteHabit = model.buildHabit().apply {
            name = "QA Minute Focus Habit"
            type = HabitType.NUMERICAL
            unit = "мин"
            targetValue = 25.0
            color = PaletteColor(8)
            frequency = Frequency.DAILY
        }
        instrumentation.runOnMainSync {
            prefs.isFirstRun = false
            prefs.theme = 2
            InstrumentationRegistry.getArguments().getString("tooltipLayout")?.let {
                prefs.sectionLayoutMode = if (it == "classic") Preferences.SECTION_LAYOUT_CLASSIC else Preferences.SECTION_LAYOUT_CARDS
            }
            prefs.defaultPrimaryOrder = HabitList.Order.BY_POSITION
            component.habitList.add(habit)
            component.habitList.add(coralHabit)
            component.habitList.add(greyHabit)
            component.habitList.add(yellowHabit)
            component.habitList.add(indigoHabit)
            component.habitList.add(minuteHabit)
            for (i in 0 until 25) {
                val start = 1 + i * 10
                val length = 2 + (i % 7)
                repeat(length) { habit.originalEntries.add(Entry(today.plus(-(start + it)), Entry.YES_MANUAL)) }
            }
            habit.recompute()
            repeat(31) { index ->
                component.habitList.add(model.buildHabit().apply {
                    name = "QA " + (index + 4) + " Practice with a longer name"
                    color = PaletteColor(index % 16)
                    frequency = Frequency.DAILY
                })
            }
        }

        if (InstrumentationRegistry.getArguments().getString("frequencyTooltip") == "true") {
            val args = InstrumentationRegistry.getArguments()
            val theme = args.getString("tooltipTheme", "light")
            instrumentation.runOnMainSync {
                prefs.theme = if (theme == "light") ThemeSwitcher.THEME_LIGHT else ThemeSwitcher.THEME_DARK
                prefs.isPureBlackEnabled = theme == "amoled"
                args.getString("tooltipLocale")?.let {
                    app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(it)
                }
            }
            ActivityScenario.launch<ShowHabitActivity>(IntentFactory().startShowHabitActivity(app, habit)).use { scenario ->
                var density = 1.0
                scenario.onActivity { density = it.resources.displayMetrics.density.toDouble() }
                val chartHeight = (180 * density).toInt()
                val selector = id("habit_frequency_chart")
                repeat(12) {
                    if ((device.findObject(selector)?.visibleBounds?.height() ?: 0) < chartHeight - 1) swipeUp()
                }
                val bounds = checkNotNull(device.wait(Until.findObject(selector), 5000)).visibleBounds
                check(bounds.height() >= chartHeight - 1)
                val renderer = FrequencyChartRenderer()
                val rowHeight = renderer.updateSize(bounds.width(), bounds.height())
                val frequency = habit.originalEntries.computeWeekdayFrequency(false)
                val markers = (bounds.width() - 1 downTo 0 step 4).asSequence().flatMap { x ->
                    (0..6).asSequence().mapNotNull { row ->
                        renderer.markerAt(x.toFloat(), (row + 0.5f) * rowHeight, frequency, 0, prefs.firstWeekday)
                    }
                }.distinct().toList()
                val marker = markers.first()
                val x = bounds.left + marker.x
                val y = bounds.top + marker.y
                val monthPattern = if (marker.month.year == today.year) "[^0-9]+" else ".*${marker.month.year}.*"
                val tooltip = By.desc(Pattern.compile("(?s)$monthPattern · [^\\s]+\n" + marker.value))
                check(device.click(x.toInt(), y.toInt()))
                check(device.wait(Until.hasObject(tooltip), 4000))
                checkPopupClearOfTouch(tooltip, x, y, density)
                device.click(bounds.centerX(), bounds.bottom - 2)
                check(device.wait(Until.gone(tooltip), 4000))
                // A scroll that starts while a tapped tooltip is open must dismiss it.
                check(device.click(x.toInt(), y.toInt()))
                check(device.wait(Until.hasObject(tooltip), 4000))
                device.swipe(bounds.centerX(), bounds.centerY(), bounds.centerX() - 160, bounds.centerY(), 8)
                check(device.wait(Until.gone(tooltip), 4000))
                val upper = markers.minBy { it.y }

                val lower = markers.maxBy { it.y }
                check(lower.y > upper.y)
                for ((name, point) in listOf("upper" to upper, "lower" to lower)) {
                    val touchX = bounds.left + point.x
                    val touchY = bounds.top + point.y
                    val popup = By.desc(Pattern.compile("(?s).+\n" + point.value))
                    holdAt(touchX, touchY) {
                        check(device.wait(Until.hasObject(popup), 4000))
                        checkPopupClearOfTouch(popup, touchX, touchY, density)
                        check(device.takeScreenshot(File(output, "frequency-$name.png")))
                    }
                    check(device.wait(Until.gone(popup), 4000))
                }
                val anyTooltip = By.desc(Pattern.compile("(?s).+ · .+\n[0-9]+"))
                fun labelAtPopup(): String = requireNotNull(device.findObjects(anyTooltip)
                    .minBy { it.visibleBounds.width() * it.visibleBounds.height() }.contentDescription)
                val upperX = bounds.left + upper.x
                val upperY = bounds.top + upper.y
                holdAt(upperX, upperY, cancel = true) { move ->
                    check(device.wait(Until.hasObject(anyTooltip), 4000))
                    val previous = labelAtPopup()
                    move(bounds.left + lower.x, bounds.top + lower.y)
                    val newLabel = By.desc(Pattern.compile("(?s)(?!${Pattern.quote(previous)}$).+ · .+\n[0-9]+"))
                    val deadline = SystemClock.uptimeMillis() + 4000; while (SystemClock.uptimeMillis() < deadline && device.findObjects(newLabel).none { it.visibleBounds.width() < bounds.width() }) { SystemClock.sleep(16) }; check(device.findObjects(newLabel).any { it.visibleBounds.width() < bounds.width() })
                    checkPopupClearOfTouch(newLabel, bounds.left + lower.x, bounds.top + lower.y, density)
                }
                check(device.wait(Until.gone(anyTooltip), 4000))
                // Rapid repeated holds on different elements: always the touched element's value, never two popups.
                repeat(6) { i ->
                    val point = if (i % 2 == 0) lower else upper
                    val px = bounds.left + point.x
                    val py = bounds.top + point.y
                    holdAt(px, py) {
                        SystemClock.sleep(320)
                        check(device.wait(Until.hasObject(By.desc(Pattern.compile("(?s).+\n" + point.value))), 4000))
                        check(device.findObjects(anyTooltip).count { it.visibleBounds.width() < bounds.width() } <= 1)
                    }
                }
                check(device.wait(Until.gone(anyTooltip), 4000))
            }
            return
        }

        if (InstrumentationRegistry.getArguments().getString("calendarTooltip") == "true") {
            val pages = model.buildHabit().apply {
                name = "QA Calendar Pages"
                type = HabitType.NUMERICAL
                unit = "pages"
                targetValue = 10.0
                frequency = Frequency.DAILY
            }
            instrumentation.runOnMainSync {
                component.habitList.add(pages)
                pages.originalEntries.add(Entry(today, 7_125))
                val recordedAt = startOfLocalDay(today, prefs.midnightDelayHours) + 3_600_000L
                requireNotNull(component.contributionRepository).record(
                    Contribution(
                        ContributionId("qa-calendar-focus"), HabitRef(checkNotNull(minuteHabit.uuid)),
                        ContributionSourceType.FOCUS_SESSION, "qa-calendar-session",
                        27_000L, recordedAt, recordedAt, recordedAt
                    )
                )
                check(minuteHabit.originalEntries.get(today).value == Entry.UNKNOWN)
                val focusDay = requireNotNull(component.effectiveHabitReads).snapshot(minuteHabit).day(today)
                check(focusDay.totalValue == 27_000L && !focusDay.hasCompleteCoverage) { "Unexpected projected day: $focusDay" }
                habit.originalEntries.add(Entry(today, Entry.YES_MANUAL))
                listOf(pages, minuteHabit, habit).forEach { it.recompute() }
            }
            val cases = listOf(
                Triple(habit, "binary", ThemeSwitcher.THEME_LIGHT),
                Triple(pages, "quantity", ThemeSwitcher.THEME_DARK),
                Triple(minuteHabit, "duration", ThemeSwitcher.THEME_DARK)
            )
            for ((item, name, theme) in cases) {
                val before = item.originalEntries.getKnown()
                instrumentation.runOnMainSync {
                    prefs.theme = theme
                    prefs.isPureBlackEnabled = name == "duration"
                    prefs.sectionLayoutMode = if (name == "quantity") {
                        Preferences.SECTION_LAYOUT_CLASSIC
                    } else Preferences.SECTION_LAYOUT_CARDS
                    app.getSystemService(LocaleManager::class.java).applicationLocales =
                        LocaleList.forLanguageTags(if (name == "duration") "ru" else "en")
                }
                ActivityScenario.launch<ShowHabitActivity>(IntentFactory().startShowHabitActivity(app, item)).use { scenario ->
                    lateinit var calendarLabel: String
                    lateinit var expected: String
                    lateinit var editLabel: String
                    var density = 1.0
                    scenario.onActivity {
                        calendarLabel = it.getString(R.string.calendar)
                        editLabel = it.getString(R.string.edit)
                        density = it.resources.displayMetrics.density.toDouble()
                        expected = when (name) {
                            "binary" -> it.getString(R.string.habit_calendar_done)
                            "quantity" -> "7.125 pages"
                            else -> "27 мин"
                        }
                    }
                    val selector = By.desc(calendarLabel)
                    val chartHeight = (160 * density).toInt()
                    repeat(18) {
                        val visible = device.findObject(selector)?.visibleBounds
                        if (visible == null) {
                            val midX = device.displayWidth / 2
                            val midY = device.displayHeight * 3 / 5
                            // Slow, short swipes keep a 160 dp chart from jumping past the visible area.
                            device.swipe(midX, midY, midX, midY - (140 * density).toInt(), 55)
                            instrumentation.waitForIdleSync()
                        } else {
                            val missing = chartHeight - visible.height()
                            val showHeader = name == "duration" && !device.hasObject(By.text(calendarLabel))
                            if (missing > 2 || showHeader) {
                                val shift = if (showHeader) (90 * density).toInt() else missing + (16 * density).toInt()
                                val direction = if (showHeader || visible.centerY() < device.displayHeight / 2) 1 else -1
                                device.swipe(
                                    device.displayWidth / 2, device.displayHeight / 2,
                                    device.displayWidth / 2, device.displayHeight / 2 + direction * shift, 40
                                )
                                instrumentation.waitForIdleSync()
                            }
                        }
                    }
                    val bounds = checkNotNull(device.wait(Until.findObject(selector), 5000)) {
                        "Cannot find calendar for $name"
                    }.visibleBounds
                    check(bounds.height() >= chartHeight - 2) { "Calendar chart clipped: $bounds" }
                    val bitmap = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
                    val renderer = HistoryChart(
                        JavaLocalDateFormatter(Locale.getDefault()), prefs.firstWeekday, item.color,
                        emptyList(), HistoryChart.Square.OFF, emptyList(), LightTheme(), today
                    )
                    renderer.draw(AndroidCanvas().apply {
                        context = app
                        innerCanvas = android.graphics.Canvas(bitmap)
                        innerWidth = bounds.width()
                        innerHeight = bounds.height()
                        innerDensity = density
                    })
                    bitmap.recycle()
                    val markers = (0 until bounds.width()).asSequence().flatMap { x ->
                        (0 until bounds.height() step 5).asSequence().mapNotNull { y ->
                            renderer.dayMarkerAt(x / density, y / density)
                        }
                    }.distinct().toList()
                    val marker = markers.first { it.date == today }
                    val x = bounds.left + ((marker.x + 3) * density).toFloat()
                    val y = bounds.top + ((marker.y - 3) * density).toFloat()
                    holdAt(x, y) {
                        check(device.wait(Until.hasObject(By.text(expected)), 4000)) { "$name at $bounds: $expected" }
                        val popup = By.desc(Pattern.compile("(?s)(?![^\\n]*${today.year})[^\\n]+ · [^\\s]+\n" + Pattern.quote(expected)))
                        checkPopupClearOfTouch(popup, x, y, density)
                        if (name == "duration") {
                            val title = text(calendarLabel).visibleBounds
                            val edit = text(editLabel).visibleBounds
                            check(title.right <= edit.left || title.bottom <= edit.top) { "Calendar header overlaps Edit" }
                        }
                        check(device.takeScreenshot(File(output, "calendar-$name.png")))
                    }
                    check(device.wait(Until.gone(By.text(expected)), 3000))
                    if (name == "binary") {
                        val popup = By.desc(Pattern.compile("(?s)[^\\n]+ · [^\\n]+\n[^\\n]+"))
                        val left = markers.first()
                        val center = markers.minBy {
                            kotlin.math.abs(it.x * density - bounds.width() / 2.0) +
                                kotlin.math.abs(it.y * density - bounds.height() / 2.0)
                        }
                        for ((position, day) in listOf("left-edge" to left, "center" to center)) {
                            val touchX = bounds.left + (day.x * density).toFloat()
                            val touchY = bounds.top + (day.y * density).toFloat()
                            holdAt(touchX, touchY) {
                                check(device.wait(Until.hasObject(popup), 4000))
                                checkPopupClearOfTouch(popup, touchX, touchY, density)
                                check(device.takeScreenshot(File(output, "calendar-$position.png")))
                            }
                            check(device.wait(Until.gone(popup), 4000))
                        }
                        text(editLabel).click()
                        check(device.wait(Until.hasObject(By.desc("$calendarLabel: ${item.name}")), 3000))
                        device.pressBack()
                        device.swipe(bounds.left + 25, bounds.centerY(), bounds.right - 25, bounds.centerY(), 22)
                        val scrolled = checkNotNull(device.findObject(selector)).visibleBounds
                        val touchX = scrolled.centerX().toFloat()
                        val touchY = scrolled.centerY().toFloat()
                        holdAt(touchX, touchY) {
                            check(device.wait(Until.hasObject(popup), 4000))
                            checkPopupClearOfTouch(popup, touchX, touchY, density)
                        }
                        check(device.wait(Until.gone(popup), 4000))
                        swipeUp()
                        check(!device.hasObject(By.text(expected)))
                    }
                    check(before == item.originalEntries.getKnown())
                }
            }
            return
        }

        if (pickerHotfix) {
            val names = listOf("Прочее", "Саморазвитие", "Тело")
            instrumentation.runOnMainSync {
                prefs.isHabitSpheresEnabled = true
                prefs.isShowSphereNamesEnabled = true
                prefs.defaultPrimaryOrder = HabitList.Order.BY_SPHERE
                val facade = component.organizationFacade
                val groups = names.map { facade.createContainer(it).getOrThrow().id }
                component.habitList.toList().forEachIndexed { index, item ->
                    facade.placeHabit(checkNotNull(item.uuid), groups[index % groups.size]).getOrThrow()
                }
                prefs.showHabitCardBorders = true
            }
            val configuration = InstrumentationRegistry.getArguments().getString("hotfixConfiguration")
            val themes = when (configuration) {
                "picker" -> emptyList()
                "compact" -> listOf("amoled" to true)
                else -> listOf("light" to false, "dark" to false, "amoled" to true)
            }
            for ((theme, pureBlack) in themes) {
                for (mode in listOf(Preferences.SECTION_LAYOUT_CLASSIC, Preferences.SECTION_LAYOUT_CARDS)) {
                    instrumentation.runOnMainSync {
                        prefs.theme = if (theme == "light") ThemeSwitcher.THEME_LIGHT else ThemeSwitcher.THEME_DARK
                        prefs.isPureBlackEnabled = pureBlack
                        prefs.sectionLayoutMode = mode
                    }
                    ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
                        val missing = names.toMutableSet()
                        repeat(30) {
                            val visible = missing.filter { device.hasObject(By.text(it)) }
                            visible.forEach { name -> capture("hotfix-heading-$theme-$mode-$name") }
                            missing.removeAll(visible.toSet())
                            if (missing.isNotEmpty()) {
                                device.swipe(device.displayWidth / 2, device.displayHeight * 7 / 10,
                                    device.displayWidth / 2, device.displayHeight / 2, 48)
                                device.waitForIdle()
                            }
                        }
                        check(missing.isEmpty()) { "Missing groups in $theme/$mode: $missing" }
                    }
                }
            }
            instrumentation.runOnMainSync {
                prefs.theme = ThemeSwitcher.THEME_LIGHT
                prefs.isPureBlackEnabled = false
            }
            if (configuration != "compact") {
                checkReminderInteraction(coralHabit.name, IntentFactory().startEditActivity(app, coralHabit), ::capture)
            }
            return
        }

        for (mode in listOf(Preferences.SECTION_LAYOUT_CLASSIC, Preferences.SECTION_LAYOUT_CARDS)) {
            for (borders in listOf(true, false)) {
                instrumentation.runOnMainSync {
                    prefs.sectionLayoutMode = mode
                    prefs.showHabitCardBorders = borders
                }
                ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
                    check(device.wait(Until.hasObject(By.text(habit.name)), 15000))
                    val suffix = if (borders) "with-borders" else "without-borders"
                    capture("list-$mode-$suffix")
                    if (borders && mode == Preferences.SECTION_LAYOUT_CLASSIC) {
                        capture("list-$mode")
                    } else if (borders && mode == Preferences.SECTION_LAYOUT_CARDS) {
                        capture("list-$mode")
                    } else if (!borders && mode == Preferences.SECTION_LAYOUT_CARDS) {
                        capture("list-cards-without-borders")
                    } else if (!borders && mode == Preferences.SECTION_LAYOUT_CLASSIC) {
                        capture("list-classic-without-dividers")
                    }
                }
            }
        }

        instrumentation.runOnMainSync {
            prefs.sectionLayoutMode = Preferences.SECTION_LAYOUT_CLASSIC
            prefs.showHabitCardBorders = false
        }
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
            check(device.wait(Until.hasObject(By.text(habit.name)), 15000))
            val moreDesc = app.getString(R.string.containers_more)
            val searchBtn = device.findObject(By.desc(moreDesc))
            if (searchBtn != null) {
                searchBtn.click()
                val searchItem = device.wait(Until.findObject(By.text(Pattern.compile("(?i)поиск|search"))), 4000)
                if (searchItem != null) {
                    searchItem.click()
                    device.wait(Until.hasObject(By.text(app.getString(R.string.search_habits))), 5000)
                    capture("search-active-ime")
                    val cancelBtn = device.findObject(By.desc(app.getString(android.R.string.cancel)))
                    if (cancelBtn != null) {
                        cancelBtn.click()
                    } else {
                        device.pressBack()
                    }
                    device.wait(Until.hasObject(By.text(habit.name)), 5000)
                    capture("search-dismissed-restored")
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
            device.pressBack()
        }

        ActivityScenario.launch<EditHabitActivity>(
            IntentFactory().startEditActivity(app, minuteHabit)
        ).use {
            val orgSection = Pattern.compile("(?i)организация.*время|organization.*time")
            repeat(6) { if (!device.hasObject(By.text(orgSection))) swipeUp() }
            capture("editor-organization-focus")
            val advFocus = Pattern.compile("(?i)расширенный учёт фокуса|advanced focus")
            val advBtn = device.findObject(By.text(advFocus))
            if (advBtn != null) {
                advBtn.click()
                capture("editor-organization-focus-expanded")
            }
        }

        val testHabits = listOf(
            "teal" to habit,
            "coral" to coralHabit,
            "grey" to greyHabit,
            "yellow" to yellowHabit,
            "indigo" to indigoHabit
        )
        val testThemes = listOf(
            "light" to Pair(ThemeSwitcher.THEME_LIGHT, false),
            "dark" to Pair(ThemeSwitcher.THEME_DARK, false),
            "amoled" to Pair(ThemeSwitcher.THEME_DARK, true)
        )
        for ((colorName, targetHabit) in testHabits) {
            for ((themeName, themeConfig) in testThemes) {
                instrumentation.runOnMainSync {
                    prefs.theme = themeConfig.first
                    prefs.isPureBlackEnabled = themeConfig.second
                }
                ActivityScenario.launch<EditHabitActivity>(
                    IntentFactory().startEditActivity(app, targetHabit)
                ).use { scenario ->
                    val reminder = app.getString(R.string.reminder)
                    repeat(5) { if (!device.hasObject(By.text(reminder))) swipeUp() }
                    text(reminder).click()
                    text(app.getString(android.R.string.ok))
                    capture("timepicker-$colorName-$themeName")
                    if ((colorName == "teal" && themeName == "amoled") || (colorName == "grey" && themeName == "dark") || (colorName == "coral" && themeName == "light")) {
                        val minutesView = device.findObject(By.res("android", "minutes"))
                        if (minutesView != null) {
                            minutesView.click()
                            capture("timepicker-$colorName-$themeName-minutes")
                        }
                        val toggleModeBtn = device.findObject(By.res("android", "toggle_mode"))
                        if (toggleModeBtn != null) {
                            toggleModeBtn.click()
                            SystemClock.sleep(600)
                            capture("timepicker-$colorName-$themeName-keyboard")

                            val hourText = device.findObject(By.text(Pattern.compile("^\\d{1,2}$")))
                            hourText?.click()
                            SystemClock.sleep(600)
                            capture("timepicker-$colorName-$themeName-keyboard-ime")

                            val toggleToDial = device.findObject(By.desc(Pattern.compile("(?i)switch_to_clock_dial|циферблат|clock")))
                            if (toggleToDial != null) {
                                toggleToDial.click()
                                SystemClock.sleep(400)
                            }
                        }
                    }
                    val cancelBtn = device.findObject(By.text(app.getString(android.R.string.cancel)))
                    if (cancelBtn != null) {
                        cancelBtn.click()
                    } else {
                        device.pressBack()
                    }
                    SystemClock.sleep(400)

                    if ((colorName == "teal" && themeName == "amoled") || (colorName == "grey" && themeName == "dark")) {
                        scenario.onActivity { activity ->
                            CustomDialogs.showTimePickerDialog(
                                context = activity,
                                title = activity.getString(R.string.reminder),
                                initialHour = 20,
                                initialMinute = 0,
                                is24Hour = true,
                                confirmationAccent = activity.androidColor
                            ) { _: Int, _: Int -> }
                        }
                        text(app.getString(android.R.string.ok))
                        capture("timepicker-$colorName-$themeName-24h-inner")
                        val innerCancel = device.findObject(By.text(app.getString(android.R.string.cancel)))
                        if (innerCancel != null) {
                            innerCancel.click()
                        } else {
                            device.pressBack()
                        }
                        SystemClock.sleep(300)
                    }
                }
            }
        }
    }

    private fun checkReminderInteraction(habitName: String, editIntent: Intent, capture: (String) -> Unit) {
        lateinit var reminder: String
        lateinit var ok: String
        lateinit var save: String
        lateinit var cancel: String
        lateinit var clear: String
        val failures = mutableListOf<String>()
        var saved = false
        fun find(selector: androidx.test.uiautomator.BySelector) =
            checkNotNull(device.wait(Until.findObject(selector), 5000)) { selector.toString() }
        fun openReminder() {
            repeat(5) {
                if (!device.hasObject(By.text(reminder))) {
                    device.swipe(device.displayWidth / 2, device.displayHeight * 8 / 10,
                        device.displayWidth / 2, device.displayHeight * 4 / 10, 28)
                }
            }
            find(By.text(reminder)).click()
            find(By.text(ok))
        }
        fun dialValue(field: String) = find(By.res("android", field)).text.toInt()
        fun dragDial(field: String, expectedMoves: Pair<Int, Int>, radiusFraction: Float = 0.38f): Pair<Int, Int> {
            find(By.res("android", field)).click()
            SystemClock.sleep(300)
            val dial = find(By.res("android", "radial_picker")).visibleBounds
            val x = dial.exactCenterX()
            val y = dial.exactCenterY()
            val radius = minOf(dial.width(), dial.height()) * radiusFraction
            val downTime = SystemClock.uptimeMillis()
            fun touch(action: Int, touchX: Float, touchY: Float) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, touchX, touchY, 0)
                try {
                    event.source = InputDevice.SOURCE_TOUCHSCREEN
                    check(instrumentation.uiAutomation.injectInputEvent(event, true))
                } finally {
                    event.recycle()
                }
            }
            fun sample(expected: Int): Int {
                val value = By.res("android", field).text(Pattern.compile("0?$expected"))
                return device.wait(Until.findObject(value), 750)?.text?.toInt() ?: dialValue(field)
            }
            touch(MotionEvent.ACTION_DOWN, x, y - radius)
            try {
                touch(MotionEvent.ACTION_MOVE, x + radius, y)
                val first = sample(expectedMoves.first)
                touch(MotionEvent.ACTION_MOVE, x, y + radius)
                return first to sample(expectedMoves.second)
            } finally {
                touch(MotionEvent.ACTION_UP, x, y + radius)
            }
        }
        fun expected(condition: Boolean, description: String) {
            if (!condition) failures += description
        }
        fun imeShown() = device.executeShellCommand("dumpsys input_method").contains("mInputShown=true")
        val focusedEditor = By.clazz("android.widget.EditText").focused(true)
        val toggleMode = By.res("android", "toggle_mode")
        val switchToDial = By.descContains("switch_to_clock_dial")

        ActivityScenario.launch<EditHabitActivity>(editIntent).use { scenario ->
            scenario.onActivity {
                reminder = it.getString(R.string.reminder)
                ok = it.getString(android.R.string.ok)
                save = it.getString(R.string.save)
                cancel = it.getString(android.R.string.cancel)
                clear = it.getString(R.string.clear)
            }
            // A first activity can be recreated when the fixture's application locale is applied.
            // Keep the synthetic name populated so this scenario exercises the normal Save action.
            if (!device.hasObject(By.text(habitName))) {
                find(By.clazz("android.widget.EditText").enabled(true)).text = habitName
            }
            openReminder()
            capture("hotfix-dial-before-gestures")
            val hours = dragDial("hours", 3 to 6)
            val innerHours = dragDial("hours", 15 to 18, radiusFraction = 0.24f)
            val minutes = dragDial("minutes", 15 to 30)
            expected(hours == (3 to 6), "Hour MOVE samples were $hours; expected (3, 6)")
            expected(innerHours == (15 to 18), "Inner hour MOVE samples were $innerHours; expected (15, 18)")
            expected(minutes == (15 to 30), "Minute MOVE samples were $minutes; expected (15, 30)")
            capture("hotfix-dial-after-gestures")

            find(toggleMode).click()
            val imeVisible = (0 until 12).any {
                if (imeShown()) true else { SystemClock.sleep(200); false }
            }
            capture("hotfix-keyboard")
            expected(imeVisible, "Numeric keyboard is not shown after switching modes")
            if (imeVisible) {
                val hour = find(focusedEditor)
                expected(hour.text.toIntOrNull() == innerHours.second, "Clock hour did not reach keyboard field")
                device.pressKeyCode(KeyEvent.KEYCODE_MOVE_END)
                repeat(2) { device.pressKeyCode(KeyEvent.KEYCODE_DEL) }
                expected(find(focusedEditor).text.isNullOrEmpty(), "Hour could not be cleared")
                device.pressKeyCode(KeyEvent.KEYCODE_0)
                device.pressKeyCode(KeyEvent.KEYCODE_8)
                val minute = find(focusedEditor)
                expected(minute.text.toIntOrNull() == minutes.second, "Clock minute did not reach keyboard field")
                device.pressKeyCode(KeyEvent.KEYCODE_MOVE_END)
                repeat(2) { device.pressKeyCode(KeyEvent.KEYCODE_DEL) }
                expected(find(focusedEditor).text.isNullOrEmpty(), "Minute could not be cleared")
                device.pressKeyCode(KeyEvent.KEYCODE_4)
                device.pressKeyCode(KeyEvent.KEYCODE_2)
                expected(find(focusedEditor).text == "42", "Minute edits did not remain in the field")
                capture("hotfix-keyboard-after-edit")
                find(switchToDial).click()
                expected(dialValue("hours") == 8 && dialValue("minutes") == 42, "Keyboard time did not reach dial")
                capture("hotfix-dial-after-keyboard")
                find(By.text(ok)).click()
                scenario.onActivity {
                    check(it.reminderHour == 8 && it.reminderMin == 42) {
                        "Dialog confirmation returned ${it.reminderHour}:${it.reminderMin}"
                    }
                }
                val saveButton = find(By.text(save))
                check(saveButton.isEnabled) { "Habit save is disabled" }
                saveButton.click()
                check(device.wait(Until.gone(By.text(save)), 10_000)) {
                    capture("hotfix-save-still-open")
                    "Habit editor did not close after Save"
                }
                saved = true
            }
        }
        if (saved) {
            val savedHabit = HabitsApplication.component.habitList.first { it.name == habitName }
            check(savedHabit.reminder?.let { it.hour == 8 && it.minute == 42 } == true) { "Reminder was not saved" }
            ActivityScenario.launch<EditHabitActivity>(IntentFactory().startEditActivity(app, savedHabit)).use { scenario ->
                openReminder()
                check(dialValue("hours") == 8 && dialValue("minutes") == 42) { "Reopened time differs from saved time" }
                capture("hotfix-reminder-reopened")
                dragDial("minutes", 15 to 30)
                find(By.text(cancel)).click()
                openReminder()
                check(dialValue("hours") == 8 && dialValue("minutes") == 42) { "Cancel changed the reminder" }
                find(By.text(clear)).click()
                scenario.onActivity { check(it.reminderHour == -1 && it.reminderMin == -1) }

                val twelveHourResult = java.util.concurrent.atomic.AtomicReference<Pair<Int, Int>>()
                scenario.onActivity { activity ->
                    CustomDialogs.showTimePickerDialog(activity, reminder, 8, 42, is24Hour = false) { hour, minute ->
                        twelveHourResult.set(hour to minute)
                    }
                }
                find(toggleMode).click()
                find(By.text("PM")).click()
                find(switchToDial).click()
                check(dialValue("hours") == 8 && dialValue("minutes") == 42)
                find(By.text(ok)).click()
                check(twelveHourResult.get() == (20 to 42)) { "12-hour picker returned ${twelveHourResult.get()}" }

                val scrollTitle = "QA TimePicker scroll"
                scenario.onActivity { activity ->
                    val dialog = CustomDialogs.showTimePickerDialog(activity, scrollTitle, 8, 42, is24Hour = true) { _, _ -> }
                    dialog.window?.let { window ->
                        val height = (300 * activity.resources.displayMetrics.density).toInt()
                        window.setLayout(window.attributes.width, height)
                    }
                }
                val titleBounds = find(By.text(scrollTitle)).visibleBounds
                val dialBounds = find(By.res("android", "radial_picker")).visibleBounds
                check(!device.hasObject(By.text(ok))) { "Short test window did not require scrolling" }
                check(device.swipe(titleBounds.left + 10, dialBounds.bottom - 10,
                    titleBounds.left + 10, titleBounds.centerY(), 30))
                find(By.text(ok))
                capture("hotfix-short-dialog-scrolled")
                find(By.text(cancel)).click()
            }
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
    }
}
