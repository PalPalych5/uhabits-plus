/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.isoron.platform.time.DayOfWeek
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.models.Score
import org.isoron.uhabits.core.models.Streak

/**
 * Horizontal bucket-aligned scroll & fling state matching [ScrollableChart] gesture semantics:
 * dragging right increases [dataOffset] into older history; dragging left returns toward 0.
 */
@Stable
class ChartHorizontalScrollState(
    private val maxDataOffset: Int = DEFAULT_MAX_DATA_OFFSET
) {
    internal val animatable = Animatable(0f)
    internal var bucketSizePx: Int = 1
        private set

    val dataOffset: Int
        get() {
            val bucket = bucketSizePx
            if (bucket <= 0) return 0
            return (animatable.value / bucket).toInt().coerceIn(0, maxDataOffset)
        }

    private val maxScrollPx: Float
        get() = (maxDataOffset * bucketSizePx).toFloat()

    internal fun updateBucketSize(newBucketSize: Int) {
        val resolved = newBucketSize.coerceAtLeast(1)
        if (bucketSizePx != resolved) {
            bucketSizePx = resolved
            animatable.updateBounds(lowerBound = 0f, upperBound = maxScrollPx)
        }
    }

    internal suspend fun reset() {
        animatable.snapTo(0f)
    }

    internal suspend fun stop() = animatable.stop()

    internal suspend fun snapBy(deltaPx: Float) {
        val target = (animatable.value + deltaPx).coerceIn(0f, maxScrollPx)
        animatable.snapTo(target)
    }

    internal suspend fun fling(
        velocityPx: Float,
        decay: DecayAnimationSpec<Float>,
    ) {
        animatable.animateDecay(initialVelocity = velocityPx / 2f, animationSpec = decay)
    }

    companion object {
        const val DEFAULT_MAX_DATA_OFFSET = 12 * 200
    }
}

@Composable
fun rememberChartHorizontalScrollState(
    resetKey: Any? = Unit,
    maxDataOffset: Int = ChartHorizontalScrollState.DEFAULT_MAX_DATA_OFFSET
): ChartHorizontalScrollState {
    val state = remember { ChartHorizontalScrollState(maxDataOffset) }
    LaunchedEffect(resetKey) {
        state.reset()
    }
    return state
}

@Composable
fun ScoreChartCanvas(
    scores: List<Score>,
    bucketSize: Int,
    primaryColor: Int,
    textColor: Int,
    gridColor: Int,
    backgroundColor: Int,
    modifier: Modifier = Modifier,
    isTransparencyEnabled: Boolean = true
) {
    val context = LocalContext.current
    val renderer = remember { ScoreChartRenderer() }
    val scrollState = rememberChartHorizontalScrollState(resetKey = bucketSize)
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    val draggableState = rememberDraggableState { delta ->
        scope.launch(start = CoroutineStart.UNDISPATCHED) { scrollState.snapBy(delta) }
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    val bucketPx = renderer.updateSize(context, size.width, size.height)
                    scrollState.updateBucketSize(bucketPx)
                }
            }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                reverseDirection = false,
                onDragStarted = { scrollState.stop() },
                onDragStopped = { velocity -> scrollState.fling(velocity, decay) }
            )
    ) {
        drawIntoCanvas { canvas ->
            renderer.draw(
                context = context,
                canvas = canvas.nativeCanvas,
                width = size.width.toInt(),
                height = size.height.toInt(),
                scores = scores,
                dataOffset = scrollState.dataOffset,
                bucketSize = bucketSize,
                primaryColor = primaryColor,
                textColor = textColor,
                gridColor = gridColor,
                backgroundColor = backgroundColor,
                isTransparencyEnabled = isTransparencyEnabled
            )
        }
    }
}

@Composable
internal fun FrequencyChartCanvas(
    frequency: Map<LocalDate, Array<Int>>,
    isNumerical: Boolean,
    firstWeekday: DayOfWeek,
    primaryColor: Int,
    textColor: Int,
    gridColor: Int,
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false,
    markerLabel: ((FrequencyChartRenderer.Marker) -> String)? = null
) {
    val renderer = remember { FrequencyChartRenderer() }
    val maxFreq = remember(frequency) { FrequencyChartRenderer.computeMaxFreq(frequency) }
    val scrollState = rememberChartHorizontalScrollState()
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    val draggableState = rememberDraggableState { delta ->
        scope.launch(start = CoroutineStart.UNDISPATCHED) { scrollState.snapBy(delta) }
    }

    var selected by remember(frequency, firstWeekday) { mutableStateOf<FrequencyChartRenderer.Marker?>(null) }
    LaunchedEffect(isParentScrolling) {
        if (isParentScrolling) selected = null
    }
    val tooltipGap = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
    val tooltipColors = if (markerLabel != null) LocalUHabitComposeColors.current else null

    val tooltipLabel = selected?.let { markerLabel?.invoke(it) }
    Box(if (tooltipLabel == null) modifier else modifier.semantics { contentDescription = tooltipLabel }) {
        Canvas(
            modifier = Modifier.matchParentSize()
                .clipToBounds()
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        val bucketPx = renderer.updateSize(size.width, size.height)
                        scrollState.updateBucketSize(bucketPx)
                    }
                }
                .then(if (markerLabel == null) Modifier else Modifier.pointerInput(frequency, firstWeekday) {
                    detectTapGestures(onTap = { point ->
                        selected = renderer.markerAt(point.x, point.y, frequency, scrollState.dataOffset, firstWeekday)
                    })
                })
                .then(if (markerLabel == null) Modifier else Modifier.pointerInput(frequency, firstWeekday) {
                    fun select(point: androidx.compose.ui.geometry.Offset) {
                        selected = renderer.markerAt(point.x, point.y, frequency, scrollState.dataOffset, firstWeekday)
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = ::select,
                        onDragEnd = { selected = null },
                        onDragCancel = { selected = null },
                        onDrag = { change, _ -> select(change.position) }
                    )
                })
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    reverseDirection = false,
                    onDragStarted = { selected = null; scrollState.stop() },
                    onDragStopped = { velocity -> scrollState.fling(velocity, decay) }
                )
        ) {
            drawIntoCanvas { canvas ->
                renderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width.toInt(),
                    height = size.height.toInt(),
                    frequency = frequency,
                    maxFreq = maxFreq,
                    dataOffset = scrollState.dataOffset,
                    firstWeekday = firstWeekday,
                    isNumerical = isNumerical,
                    primaryColor = primaryColor,
                    textColor = textColor,
                    gridColor = gridColor
                )
            }
        }
        val marker = selected
        if (marker != null && tooltipLabel != null && tooltipColors != null) {
            Popup(
                popupPositionProvider = remember(marker, tooltipGap) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize
                        ): IntOffset {
                            val x = anchorBounds.left + marker.x.roundToInt()
                            val y = anchorBounds.top + marker.y.roundToInt()
                            val right = x + tooltipGap
                            val left = x - tooltipGap - popupContentSize.width
                            val above = y - tooltipGap - popupContentSize.height
                            return IntOffset(
                                (if (right + popupContentSize.width <= windowSize.width) right else left)
                                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                                (if (above >= 0) above else y + tooltipGap)
                                    .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                            )
                        }
                    }
                },
                onDismissRequest = { selected = null }
            ) {
                Text(
                    text = tooltipLabel,
                    color = tooltipColors.foregroundColor,
                    modifier = Modifier.background(tooltipColors.dialogSurfaceColor, RoundedCornerShape(8.dp))
                        .border(1.dp, tooltipColors.dialogBorderColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun StreakChartCanvas(
    streaks: List<Streak>,
    maxLengthOverride: Long?,
    primaryColor: Int,
    trackColor: Int,
    labelColor: Int,
    filledTextColor: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember { StreakChartRenderer() }

    Canvas(modifier = modifier.clipToBounds()) {
        drawIntoCanvas { canvas ->
            renderer.draw(
                context = context,
                canvas = canvas.nativeCanvas,
                width = size.width.toInt(),
                streaks = streaks,
                maxLengthOverride = maxLengthOverride,
                primaryColor = primaryColor,
                trackColor = trackColor,
                labelColor = labelColor,
                filledTextColor = filledTextColor
            )
        }
}
}
