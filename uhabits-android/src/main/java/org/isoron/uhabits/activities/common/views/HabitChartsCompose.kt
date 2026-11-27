/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.views

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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

    var selected by remember(frequency, firstWeekday) { mutableStateOf<ChartMarkerSelection<FrequencyChartRenderer.Marker>?>(null) }
    LaunchedEffect(isParentScrolling) {
        if (isParentScrolling) selected = null
    }

    val selection = selected
    val tooltipLabel = selection?.let { markerLabel?.invoke(it.marker) }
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
                            ?.let { ChartMarkerSelection(it, point) }
                    })
                })
                .then(if (markerLabel == null) Modifier else Modifier.pointerInput(frequency, firstWeekday) {
                    fun select(point: androidx.compose.ui.geometry.Offset) {
                        selected = renderer.markerAt(point.x, point.y, frequency, scrollState.dataOffset, firstWeekday)
                            ?.let { ChartMarkerSelection(it, point) }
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
        if (selection != null && tooltipLabel != null) {
            val marker = selection.marker
            ChartMarkerPopup(Offset(marker.x, marker.y), selection.touch, tooltipLabel) { selected = null }
        }
    }
}

@Composable
internal fun ChartMarkerPopup(anchor: Offset, touch: Offset, tooltipLabel: String, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val fingerRadius = with(density) { 28.dp.roundToPx() }
    val safeDrawing = WindowInsets.safeDrawing
    val root = LocalView.current.rootView
    val tooltipColors = LocalUHabitComposeColors.current
    Popup(
        popupPositionProvider = remember(anchor, touch, fingerRadius, density, safeDrawing, root) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ): IntOffset {
                    val left = safeDrawing.getLeft(density, layoutDirection).coerceAtMost(windowSize.width)
                    val top = safeDrawing.getTop(density).coerceAtMost(windowSize.height)
                    val right = minOf(windowSize.width, root.width - safeDrawing.getRight(density, layoutDirection))
                    val bottom = minOf(windowSize.height, root.height - safeDrawing.getBottom(density))
                    val available = IntRect(left, top, maxOf(left, right), maxOf(top, bottom))
                    val origin = anchorBounds.topLeft
                    return chartMarkerPopupPosition(
                        available = available,
                        popupSize = popupContentSize,
                        anchor = origin + IntOffset(anchor.x.roundToInt(), anchor.y.roundToInt()),
                        touch = origin + IntOffset(touch.x.roundToInt(), touch.y.roundToInt()),
                        fingerRadius = fingerRadius
                    )
                }
            }
        },
        onDismissRequest = onDismiss
    ) {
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

        Column(
            modifier = Modifier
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
