/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import kotlinx.coroutines.withTimeout
import kotlin.math.roundToInt

internal data class ChartMarkerTooltip(val anchor: Offset, val touch: Offset, val label: String)

internal data class TooltipRequest(
    val owner: Any,
    val marker: ChartMarkerTooltip,
    val chartBounds: IntRect,
    val dismiss: () -> Unit,
)

internal class TooltipHost {
    var visible by mutableStateOf(false)
        private set
    var displayed by mutableStateOf<TooltipRequest?>(null)
        private set
    var popupBounds = IntRect.Zero

    fun present(request: TooltipRequest) {
        displayed = request
        visible = true
    }

    fun hide(owner: Any) {
        if (displayed?.owner === owner) visible = false
    }
}

private val LocalTooltipHost = staticCompositionLocalOf<TooltipHost?> { null }

private fun Offset.roundToIntOffset() = IntOffset(x.roundToInt(), y.roundToInt())

/** Render over the entire details screen, outside the scrolling and clipped charts. */
@Composable
internal fun ChartMarkerPopupHost(content: @Composable () -> Unit) {
    val host = remember { TooltipHost() }
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot().roundToIntOffset() }
            .pointerInput(host) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = host.displayed?.takeIf { host.visible } ?: continue
                        if (event.changes.any { change ->
                                val point = change.position.roundToIntOffset()
                                change.changedToDownIgnoreConsumed() &&
                                    !active.chartBounds.contains(point + origin) &&
                                    !host.popupBounds.contains(point)
                            }
                        ) active.dismiss()
                    }
                }
            }
    ) {
        CompositionLocalProvider(LocalTooltipHost provides host, content = content)
        val request = host.displayed
        if (request != null) {
            val visible = host.visible
            val safe = WindowInsets.safeDrawing
            // Place the content from its current measurement in the same layout pass.
            Layout(
                modifier = Modifier.matchParentSize(),
                content = {
                    AnimatedVisibility(
                        visible = visible,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(85))
                    ) {
                        ChartMarkerPopupContent(request.marker.label, visible)
                    }
                }
            ) { measurables, constraints ->
                val left = (safe.getLeft(this, layoutDirection) - origin.x).coerceIn(0, constraints.maxWidth)
                val top = (safe.getTop(this) - origin.y).coerceIn(0, constraints.maxHeight)
                // The host fills the app root, so the trailing insets are relative to its end.
                val right = (constraints.maxWidth - safe.getRight(this, layoutDirection)).coerceAtLeast(left)
                val bottom = (constraints.maxHeight - safe.getBottom(this)).coerceAtLeast(top)
                val available = IntRect(left, top, right, bottom)
                val popup = measurables.firstOrNull()?.measure(constraints.copy(
                    minWidth = 0, minHeight = 0, maxWidth = available.width, maxHeight = available.height
                ))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (popup == null) {
                        host.popupBounds = IntRect.Zero
                    } else {
                        val size = IntSize(popup.width, popup.height)
                        val chartOrigin = request.chartBounds.topLeft - origin
                        val position = chartMarkerPopupPosition(
                            available, size, chartOrigin + request.marker.anchor.roundToIntOffset(),
                            chartOrigin + request.marker.touch.roundToIntOffset(), 28.dp.roundToPx()
                        )
                        host.popupBounds = IntRect(position, size)
                        popup.place(position.x, position.y)
                    }
                }
            }
        }
    }
}

/** Publish a complete selection only after its chart has coordinates in the host's root. */
@Composable
internal fun BoxScope.ChartMarkerPopup(
    marker: ChartMarkerTooltip?,
    onDismiss: () -> Unit
) {
    val host = LocalTooltipHost.current ?: return
    val owner = remember { Any() }
    val callback by rememberUpdatedState(onDismiss)
    val dismiss = remember { { callback() } }
    var bounds by remember { mutableStateOf<IntRect?>(null) }
    Spacer(Modifier.matchParentSize().onGloballyPositioned {
        bounds = IntRect(it.positionInRoot().roundToIntOffset(), it.size)
    })
    val chart = if (marker == null) null else bounds
    SideEffect {
        if (marker == null || chart == null) host.hide(owner)
        else host.present(TooltipRequest(owner, marker, chart, dismiss))
    }
    DisposableEffect(host, owner) { onDispose { host.hide(owner) } }
}

@Composable
private fun ChartMarkerPopupContent(tooltipLabel: String, interactive: Boolean) {
    val tooltipColors = LocalUHabitComposeColors.current
    val lines = tooltipLabel.split("\n")
    val datePart = lines.firstOrNull().orEmpty()
    val valuePart = lines.getOrNull(1)

    val popupBg = if (tooltipColors.isPureBlack) {
        Color(0xFF141414).copy(alpha = 0.95f)
    } else {
        tooltipColors.dialogSurfaceColor.copy(alpha = 0.94f)
    }
    val borderStroke = BorderStroke(
        0.5.dp,
        if (tooltipColors.isPureBlack) Color(0x33FFFFFF) else tooltipColors.dialogBorderColor.copy(alpha = 0.35f)
    )

    val touchBlock = if (interactive) Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent().changes.forEach { it.consume() }
        }
    } else Modifier
    Column(
        modifier = touchBlock
            .shadow(4.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(popupBg)
            .border(borderStroke, RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .semantics {
                contentDescription = tooltipLabel
            }
    ) {
        if (datePart.isNotBlank()) {
            Text(
                text = datePart,
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = tooltipColors.secondaryColor,
                    lineHeight = 14.sp
                )
            )
        }
        if (!valuePart.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = valuePart,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tooltipColors.foregroundColor,
                    lineHeight = 16.sp
                )
            )
        }
    }
}

/** Tooltip inspection starts sooner than the platform default; scrolling still wins via touch slop. */
internal const val CHART_INSPECT_LONG_PRESS_MS = 250L

/**
 * Long-press-then-drag that recognises the hold after [CHART_INSPECT_LONG_PRESS_MS]. Moving past the touch slop or
 * lifting first ends the gesture without selecting, so scrolling and taps keep working. Once held, moves are consumed.
 */
internal suspend fun PointerInputScope.detectFastLongPressDrag(
    onDragStart: (Offset) -> Unit,
    onDrag: (PointerInputChange, Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    var last = down.position
    val held = try {
        withTimeout(CHART_INSPECT_LONG_PRESS_MS) {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeout false
                if (change.isConsumed || change.changedToUp()) return@withTimeout false
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeout false
                last = change.position
            }
            @Suppress("UNREACHABLE_CODE") false
        }
    } catch (_: PointerEventTimeoutCancellationException) {
        true
    }
    if (!held) return@awaitEachGesture
    down.consume()
    onDragStart(last)
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed) {
            onDragCancel()
            return@awaitEachGesture
        }
        if (change.changedToUp()) {
            change.consume()
            onDragEnd()
            return@awaitEachGesture
        }
        if (!change.pressed) {
            onDragCancel()
            return@awaitEachGesture
        }
        onDrag(change, change.positionChange())
        change.consume()
    }
}