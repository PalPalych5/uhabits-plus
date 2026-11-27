/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.isoron.uhabits.core.containers.IconRef
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-rRU-w400dp-h720dp-port-notnight-mdpi")
class IconPickerScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun lightColors() = UHabitComposeColors(
        background = 0xFFF2F4F7.toInt(),
        foreground = 0xFF191C20.toInt(),
        secondary = 0xFF5E6470.toInt(),
        accent = 0xFF1565C0.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFE9EDF2.toInt(),
        border = 0xFFE1E4E8.toInt(),
        divider = 0xFFE1E4E8.toInt(),
        isDark = false,
        isPureBlack = false
    )

    private fun darkColors() = UHabitComposeColors(
        background = 0xFF121417.toInt(),
        foreground = 0xFFF1F3F5.toInt(),
        secondary = 0xFF9BA3AF.toInt(),
        accent = 0xFFD98E73.toInt(),
        surface = 0xFF1A1D21.toInt(),
        surfaceVariant = 0xFF23272E.toInt(),
        border = 0xFF2C313A.toInt(),
        divider = 0xFF2C313A.toInt(),
        isDark = true,
        isPureBlack = false
    )

    private fun amoledColors() = UHabitComposeColors(
        background = 0xFF000000.toInt(),
        foreground = 0xFFF1F3F5.toInt(),
        secondary = 0xFF9BA3AF.toInt(),
        accent = 0xFFD98E73.toInt(),
        surface = 0xFF0C0E12.toInt(),
        surfaceVariant = 0xFF14171D.toInt(),
        border = 0xFF1C2028.toInt(),
        divider = 0xFF1C1C1C.toInt(),
        isDark = true,
        isPureBlack = true
    )

    @Test
    fun iconPicker_light_default() {
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                UHabitComposeTheme(lightColors()) {
                    UHabitIconPickerContent(
                        selectedIcon = IconRef.Vector("lucide:music"),
                        tintColor = 0xFF1565C0.toInt(),
                        isBottomSheetPresentation = true,
                        onIconSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        compose.onNodeWithText("Выбор значка").assertIsDisplayed()
        compose.onNodeWithTag("icon_picker_reset").assertIsDisplayed()
        compose.onRoot().captureRoboImage("icon_picker_light_default.png")
    }

    @Test
    fun iconPicker_dark_searchMuzyka() {
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                UHabitComposeTheme(darkColors()) {
                    UHabitIconPickerContent(
                        selectedIcon = IconRef.Vector("lucide:music"),
                        tintColor = 0xFFD98E73.toInt(),
                        isBottomSheetPresentation = true,
                        initialSearchQuery = "музыка",
                        onIconSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        compose.onNodeWithTag("icon_picker_clear_search").assertIsDisplayed()
        compose.onRoot().captureRoboImage("icon_picker_dark_muzyka.png")
    }

    @Test
    fun iconPicker_amoled_searchLyubov() {
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                UHabitComposeTheme(amoledColors()) {
                    UHabitIconPickerContent(
                        selectedIcon = IconRef.None,
                        tintColor = 0xFFD98E73.toInt(),
                        isBottomSheetPresentation = true,
                        initialSearchQuery = "любовь",
                        onIconSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("icon_picker_amoled_lyubov.png")
    }

    @Test
    fun iconPicker_dark_emptyState() {
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                UHabitComposeTheme(darkColors()) {
                    UHabitIconPickerContent(
                        selectedIcon = IconRef.None,
                        tintColor = 0xFFD98E73.toInt(),
                        isBottomSheetPresentation = true,
                        initialSearchQuery = "xyz123",
                        onIconSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        compose.onNodeWithTag("icon_picker_empty_state").assertIsDisplayed()
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        compose.onRoot().captureRoboImage("icon_picker_dark_empty.png")
    }

    @Test
    @Config(qualifiers = "ru-rRU-w320dp-h720dp-port-night-mdpi", fontScale = 2f)
    fun iconPicker_amoled_320dp_200pct() {
        compose.setContent {
            Box(Modifier.width(320.dp)) {
                UHabitComposeTheme(amoledColors()) {
                    UHabitIconPickerContent(
                        selectedIcon = IconRef.Vector("lucide:heart"),
                        tintColor = 0xFFD98E73.toInt(),
                        isBottomSheetPresentation = true,
                        onIconSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        compose.onNodeWithText("Выбор значка").assertIsDisplayed()
        compose.onRoot().captureRoboImage("icon_picker_amoled_320dp_200pct.png")
    }
}
