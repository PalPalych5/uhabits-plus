/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w320dp-h640dp-port-notnight-mdpi")
class ChartMarkerPopupBehaviorScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val colors = UHabitComposeColors(
        background = 0xFFF2F4F7.toInt(),
        foreground = 0xFF191C20.toInt(),
        secondary = 0xFF5E6470.toInt(),
        accent = 0xFF1565C0.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        border = 0xFFE1E4E8.toInt()
    )

    @Test
    fun hostShowsCurrentLabelOnlyAndRemovesItAfterTheFade() {
        var label by mutableStateOf<String?>("Oct 14 В· Wed\nFirst")
        compose.setContent {
            UHabitComposeTheme(colors) {
                ChartMarkerPopupHost {
                    Box(Modifier.size(200.dp).testTag("chart")) {
                        ChartMarkerPopup(
                            marker = label?.let { ChartMarkerTooltip(Offset(100f, 100f), Offset(100f, 120f), it) },
                            onDismiss = { label = null }
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("First").assertIsDisplayed()

        // A different cell while the first is visible must never leave the old text behind.
        label = "Oct 15 В· Thu\nSecond"
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(300)
        println("SECOND " + compose.onNodeWithText("Second").getBoundsInRoot() + " root " + compose.onRoot().getBoundsInRoot())
        compose.onNodeWithText("Second").assertIsDisplayed()
        compose.onNodeWithText("First").assertDoesNotExist()

        label = null
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Second").assertDoesNotExist()

        // Reopen right after a close, in the middle of the fade-out.
        label = "Oct 16 В· Fri\nThird"
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Third").assertIsDisplayed()
        label = null
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(30)
        label = "Oct 17 В· Sat\nFourth"
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Fourth").assertIsDisplayed()
        compose.onNodeWithText("Third").assertDoesNotExist()
    }

    private fun gestureHost(onStart: () -> Unit, onCancel: () -> Unit, fast: Boolean) {
        compose.setContent {
            Box(
                Modifier.size(200.dp).testTag("chart").pointerInput(fast) {
                    if (fast) {
                        detectFastLongPressDrag(
                            onDragStart = { onStart() },
                            onDragEnd = {},
                            onDragCancel = { onCancel() },
                            onDrag = { _, _ -> }
                        )
                    } else {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onStart() },
                            onDragEnd = {},
                            onDragCancel = { onCancel() },
                            onDrag = { _, _ -> }
                        )
                    }
                }
            )
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun holdIsRecognisedAtTheFastTimeoutButNotBefore() {
        var starts = 0
        gestureHost({ starts++ }, {}, fast = true)
        compose.onNodeWithTag("chart").performTouchInput { down(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(CHART_INSPECT_LONG_PRESS_MS - 60)
        assertEquals(0, starts)
        compose.mainClock.advanceTimeBy(120)
        assertEquals(1, starts)
    }

    @Test
    fun platformDefaultStillWaitsLongerSoTheFastTimeoutIsTheOnlyChange() {
        var starts = 0
        gestureHost({ starts++ }, {}, fast = false)
        compose.onNodeWithTag("chart").performTouchInput { down(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(CHART_INSPECT_LONG_PRESS_MS + 60)
        assertEquals(0, starts)
    }

    @Test
    fun movingBeyondTouchSlopBeforeTheTimeoutIsAScrollAndNeverStartsInspection() {
        var starts = 0
        gestureHost({ starts++ }, {}, fast = true)
        compose.onNodeWithTag("chart").performTouchInput {
            down(center)
            moveBy(Offset(60f, 0f))
        }
        compose.mainClock.advanceTimeBy(CHART_INSPECT_LONG_PRESS_MS * 3)
        assertEquals(0, starts)
    }

    @Test
    fun releasingBeforeTheTimeoutNeverStartsInspection() {
        var starts = 0
        gestureHost({ starts++ }, {}, fast = true)
        compose.onNodeWithTag("chart").performTouchInput { down(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(CHART_INSPECT_LONG_PRESS_MS - 100)
        compose.onNodeWithTag("chart").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(CHART_INSPECT_LONG_PRESS_MS * 2)
        assertEquals(0, starts)
    }
}




