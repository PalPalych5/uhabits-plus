/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.habits.show

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.activities.habits.show.views.HabitStreakSummary
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Streak
import org.isoron.uhabits.core.ui.screens.habits.show.views.StreakCardState
import org.isoron.uhabits.core.ui.views.LightTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w400dp-h640dp-port-notnight-mdpi")
class HabitStreakHeaderScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun trailingControlsStayAtTheRightEdge() {
        capture(wrapped = false, width = 400, image = "habit_streak_header_400.png")
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h640dp-port-notnight-mdpi", fontScale = 2f)
    fun trailingControlsWrapAsAGroupAndStayAtTheRightEdge() {
        capture(wrapped = true, width = 320, image = "habit_streak_header_320_large.png")
    }

    @Test
    fun trailingControlsWithAllLimitDisplayAllAndStayAtTheRightEdge() {
        val date = LocalDate(2026, 11, 3)
        val state = StreakCardState(
            color = PaletteColor(8),
            latestStreak = Streak(date.plus(19), date.plus(21)),
            bestStreaks = listOf(Streak(date, date.plus(10)), Streak(date.plus(13), date.plus(17))),
            theme = LightTheme(),
            today = date.plus(21)
        )
        val colors = UHabitComposeColors(
            background = 0xFFF2F4F7.toInt(),
            foreground = 0xFF191C20.toInt(),
            secondary = 0xFF5E6470.toInt(),
            accent = 0xFF1565C0.toInt(),
            surface = 0xFFFFFFFF.toInt(),
            border = 0xFFE1E4E8.toInt()
        )
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                UHabitComposeTheme(colors) {
                    HabitStreakSummary(state, periodLabel = "All Time", onSelectPeriod = {}, onSelectLimit = {}, bestLimit = Int.MAX_VALUE)
                }
            }
        }
        val title = compose.onNodeWithText("Streaks").getUnclippedBoundsInRoot()
        val all = compose.onNodeWithText("All").getUnclippedBoundsInRoot()
        val period = compose.onNodeWithText("All Time").getUnclippedBoundsInRoot()
        assertTrue(title.left < all.left)
        assertEquals(title.left.value, 400 - period.right.value, 1f)
        assertTrue(all.top < title.bottom)
        assertTrue(all.right <= period.left)
    }

    private fun capture(wrapped: Boolean, width: Int, image: String) {
        val date = LocalDate(2026, 11, 3)
        val state = StreakCardState(
            color = PaletteColor(8),
            latestStreak = Streak(date.plus(19), date.plus(21)),
            bestStreaks = listOf(Streak(date, date.plus(10)), Streak(date.plus(13), date.plus(17))),
            theme = LightTheme(),
            today = date.plus(21)
        )
        val colors = UHabitComposeColors(
            background = 0xFFF2F4F7.toInt(),
            foreground = 0xFF191C20.toInt(),
            secondary = 0xFF5E6470.toInt(),
            accent = 0xFF1565C0.toInt(),
            surface = 0xFFFFFFFF.toInt(),
            border = 0xFFE1E4E8.toInt()
        )
        compose.setContent {
            Box(Modifier.width(width.dp)) {
                UHabitComposeTheme(colors) {
                    HabitStreakSummary(state, periodLabel = "All Time", onSelectPeriod = {}, onSelectLimit = {}, bestLimit = 20)
                }
            }
        }
        val title = compose.onNodeWithText("Streaks").getUnclippedBoundsInRoot()
        val top = compose.onNodeWithText("Top 20").getUnclippedBoundsInRoot()
        val period = compose.onNodeWithText("All Time").getUnclippedBoundsInRoot()
        assertTrue(title.left < top.left)
        assertEquals(title.left.value, width - period.right.value, 1f)
        if (wrapped) assertTrue(top.top >= title.bottom)
        else assertTrue(title.top < top.bottom && top.top < title.bottom)
        assertTrue(top.right <= period.left)
        compose.onRoot().captureRoboImage(image)
    }
}
