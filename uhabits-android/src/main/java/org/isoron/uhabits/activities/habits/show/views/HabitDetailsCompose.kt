/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.habits.show.views

import android.content.res.Resources

import android.content.Context
import android.text.format.DateFormat
import android.view.View
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalView
import org.isoron.uhabits.activities.common.views.CompactPopupMenu
import org.isoron.uhabits.activities.common.views.ScrollableDataChart
import org.isoron.uhabits.activities.habits.show.timer.PomodoroAlertIssue
import org.isoron.uhabits.core.timer.TimerMode
import org.isoron.platform.gui.toInt
import org.isoron.platform.time.JavaLocalDateFormatter
import org.isoron.platform.time.getToday
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.views.FrequencyChartCanvas
import org.isoron.uhabits.activities.common.views.ScoreChartCanvas
import org.isoron.uhabits.activities.common.views.StreakChartCanvas
import org.isoron.uhabits.activities.common.views.TargetChart
import org.isoron.uhabits.activities.common.views.TargetProgressChart
import org.isoron.uhabits.activities.habits.edit.formatFrequency
import org.isoron.uhabits.activities.habits.list.views.toShortString
import org.isoron.uhabits.activities.habits.show.FocusProgressPresentation
import org.isoron.uhabits.compose.HarmonizedChartTheme
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.components.UHabitActionChip
import org.isoron.uhabits.compose.components.UHabitCardDivider
import org.isoron.uhabits.compose.components.UHabitSectionCard
import org.isoron.uhabits.compose.components.UHabitSectionHeader
import org.isoron.uhabits.compose.rememberHarmonizedChartTheme
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.isMinuteUnit
import org.isoron.uhabits.core.models.projection.GoalPeriodAchievement
import org.isoron.uhabits.core.ui.screens.habits.show.ShowHabitState
import org.isoron.uhabits.core.ui.screens.habits.show.views.BarCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.FrequencyCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.HistoryCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.HistoryDayDetails
import org.isoron.uhabits.core.ui.screens.habits.show.views.NotesCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.OverviewCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.ScoreCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.StreakCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.StreakPeriod
import org.isoron.uhabits.core.ui.screens.habits.show.views.SubtitleCardState
import org.isoron.uhabits.core.ui.screens.habits.show.views.TargetCardState
import org.isoron.uhabits.core.ui.views.BarChart
import org.isoron.uhabits.core.ui.views.HistoryChart
import org.isoron.uhabits.core.ui.views.Theme
import org.isoron.uhabits.utils.HabitQuantityFormatter
import org.isoron.uhabits.utils.formatTime
import java.util.Locale
import kotlin.math.abs

/** Resolves the surface background color for Habit Details card containers. */
fun resolveSectionSurfaceColor(colors: UHabitComposeColors): Color =
    colors.resolveSectionSurfaceColor()

/** Delegating theme that harmonizes cardBackgroundColor with the surrounding container surface. */
typealias HarmonizedTheme = HarmonizedChartTheme

/**
 * Cohesive card container matching UHabit Next - Minimal & Refined design standards.
 * Delegates to the shared [UHabitSectionCard] primitive.
 */
@Composable
fun HabitSectionCard(
    modifier: Modifier = Modifier,
    colors: UHabitComposeColors = LocalUHabitComposeColors.current,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (contentPadding != null) {
        UHabitSectionCard(
            modifier = modifier,
            colors = colors,
            contentPadding = contentPadding,
            content = content
        )
    } else {
        UHabitSectionCard(
            modifier = modifier,
            colors = colors,
            content = content
        )
    }
}

/** Section header with consistent typography and optional action chip. */
@Composable
fun HabitSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    UHabitSectionHeader(
        title = title,
        modifier = modifier,
        trailing = action
    )
}

/** Action chip for period selection or dialog triggers. */
@Composable
fun HabitActionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasDropdown: Boolean = false,
    isSelected: Boolean = false,
    accentColor: Color? = null,
    onAnchorClick: ((android.graphics.Rect?) -> Unit)? = null
) {
    UHabitActionChip(
        text = text,
        onClick = onClick,
        modifier = modifier,
        hasDropdown = hasDropdown,
        isSelected = isSelected,
        accentColor = accentColor,
        onAnchorClick = onAnchorClick
    )
}

/** Concise empty state placeholder without excessive height. */
@Composable
fun HabitEmptyState(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalUHabitComposeColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(84.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = message,
            style = TextStyle(
                color = Color(colors.secondary).copy(alpha = 0.7f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        )
    }
}

/** Formats a numeric target quantity using localized number formatting without premature truncation. */
fun formatTargetQuantity(value: Double, unit: String): String {
    val formatter = NumberFormat.getNumberInstance().apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }
    val formatted = formatter.format(value)
    return if (unit.isNotEmpty()) "$formatted $unit" else formatted
}

/**
 * Habit Details Header with Narrative Region (Question & Description) and
 * an Adaptive Centered Metadata Row (Numerical Target, Frequency, and Reminder).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitDetailsEditorialHeader(
    state: ShowHabitState,
    focusProgress: FocusProgressPresentation? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalUHabitComposeColors.current
    val hasQuestion = state.subtitle.question.isNotEmpty()
    val hasDescription = state.notes.description.isNotEmpty()
    val hasNarrative = hasQuestion || hasDescription

    val padVertical = if (hasNarrative) 12.dp else 8.dp
    val padHorizontal = 16.dp

    HabitSectionCard(
        modifier = modifier.fillMaxWidth(),
        colors = colors,
        contentPadding = PaddingValues(horizontal = padHorizontal, vertical = padVertical)
    ) {
        // 1. Dedicated Centered Metadata Row (Directly below Toolbar, content-driven compact height)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            // Target (when numerical)
            if (state.subtitle.isNumerical) {
                val isAtLeast = state.subtitle.targetType == NumericalHabitType.AT_LEAST
                val targetIconRes = if (isAtLeast) R.drawable.ic_l_circle_arrow_up else R.drawable.ic_l_circle_arrow_down
                val targetDesc = stringResource(if (isAtLeast) R.string.target_type_at_least else R.string.target_type_at_most)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Image(
                        painter = painterResource(targetIconRes),
                        contentDescription = targetDesc,
                        colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                        modifier = Modifier.size(15.dp)
                    )
                    BasicText(
                        text = formatTargetQuantity(state.subtitle.targetValue, state.subtitle.unit),
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.5.sp
                        )
                    )
                }
            }

            // Frequency
            val freqText = formatFrequency(
                state.subtitle.frequency.numerator,
                state.subtitle.frequency.denominator,
                context.resources
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_l_calendar),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                    modifier = Modifier.size(14.dp)
                )
                BasicText(
                    text = freqText,
                    style = TextStyle(
                        color = Color(colors.secondary),
                        fontSize = 13.5.sp
                    )
                )
            }

            // Reminder
            val reminder = state.subtitle.reminder
            val reminderText = if (reminder != null) {
                formatTime(context, reminder.hour, reminder.minute).orEmpty()
            } else {
                stringResource(R.string.reminder_off)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(if (reminder != null) R.drawable.ic_l_bell else R.drawable.ic_l_bell_off),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                    modifier = Modifier.size(14.dp)
                )
                BasicText(
                    text = reminderText,
                    style = TextStyle(
                        color = Color(colors.secondary),
                        fontSize = 13.5.sp
                    )
                )
            }
        }

        // 2. Narrative Text Region: Question & Description (Below metadata, with clear 10dp separation)
        if (hasNarrative) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasQuestion) {
                    BasicText(
                        text = state.subtitle.question,
                        style = TextStyle(
                            color = Color(colors.foreground).copy(alpha = 0.88f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 21.sp
                        ),
                        modifier = Modifier.padding(bottom = if (hasDescription) 3.dp else 0.dp)
                    )
                }

                if (hasDescription) {
                    BasicText(
                        text = state.notes.description,
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        modifier = Modifier.padding(bottom = 0.dp)
                    )
                }
            }
        }
    }
}

/** Fallback Habit identity header matching the adaptive centered metadata row layout. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitDetailsHeader(
    state: SubtitleCardState,
    notes: NotesCardState?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalUHabitComposeColors.current
    val hasQuestion = state.question.isNotEmpty()
    val hasDescription = notes?.description?.isNotEmpty() == true
    val hasNarrative = hasQuestion || hasDescription

    val padVertical = if (hasNarrative) 12.dp else 8.dp
    val padHorizontal = 16.dp

    HabitSectionCard(
        modifier = modifier.fillMaxWidth(),
        colors = colors,
        contentPadding = PaddingValues(horizontal = padHorizontal, vertical = padVertical)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            if (state.isNumerical) {
                val isAtLeast = state.targetType == NumericalHabitType.AT_LEAST
                val targetIconRes = if (isAtLeast) R.drawable.ic_l_circle_arrow_up else R.drawable.ic_l_circle_arrow_down
                val targetDesc = stringResource(if (isAtLeast) R.string.target_type_at_least else R.string.target_type_at_most)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Image(
                        painter = painterResource(targetIconRes),
                        contentDescription = targetDesc,
                        colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                        modifier = Modifier.size(15.dp)
                    )
                    BasicText(
                        text = formatTargetQuantity(state.targetValue, state.unit),
                        style = TextStyle(color = Color(colors.secondary), fontSize = 13.5.sp)
                    )
                }
            }

            val freqText = formatFrequency(
                state.frequency.numerator,
                state.frequency.denominator,
                context.resources
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_l_calendar),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                    modifier = Modifier.size(14.dp)
                )
                BasicText(
                    text = freqText,
                    style = TextStyle(color = Color(colors.secondary), fontSize = 13.5.sp)
                )
            }

            val reminder = state.reminder
            val reminderText = if (reminder != null) {
                formatTime(context, reminder.hour, reminder.minute).orEmpty()
            } else {
                stringResource(R.string.reminder_off)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(if (reminder != null) R.drawable.ic_l_bell else R.drawable.ic_l_bell_off),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color(colors.secondary).copy(alpha = 0.85f)),
                    modifier = Modifier.size(14.dp)
                )
                BasicText(
                    text = reminderText,
                    style = TextStyle(color = Color(colors.secondary), fontSize = 13.5.sp)
                )
            }
        }

        if (hasNarrative) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasQuestion) {
                    BasicText(
                        text = state.question,
                        style = TextStyle(
                            color = Color(colors.foreground).copy(alpha = 0.88f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 21.sp
                        ),
                        modifier = Modifier.padding(bottom = if (hasDescription) 3.dp else 0.dp)
                    )
                }

                if (hasDescription) {
                    BasicText(
                        text = notes.description.orEmpty(),
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        modifier = Modifier.padding(bottom = 0.dp)
                    )
                }
            }
        }
    }
}

/**
 * Statistics overview for binary habits using the approved grouped primary result layout
 * (Ring indicator and Score percentage grouped into a single primary unit with 3 balanced secondary metrics).
 */
@Composable
fun HabitOverview(
    state: OverviewCardState,
    modifier: Modifier = Modifier
) {
    val colors = LocalUHabitComposeColors.current
    val accentColor = Color(state.theme.color(state.color).toInt())

    fun formatDiff(diff: Float): String {
        return String.format("%s%.0f%%", if (diff >= 0) "+" else "\u2212", abs(diff) * 100)
    }

    HabitSectionCard(modifier = modifier) {
        HabitSectionHeader(title = stringResource(R.string.overview))
        val fontScale = LocalDensity.current.fontScale
        val isLargeFont = fontScale > 1.25f

        if (!isLargeFont) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Primary Unit: Ring + Score Percentage + Label
                Row(
                    modifier = Modifier.weight(1.55f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val percentage = state.scoreToday.let { if (it.isNaN()) 0f else it.toFloat().coerceIn(0f, 1f) }
                    Canvas(modifier = Modifier.size(30.dp)) {
                        val strokeWidth = 5.dp.toPx()
                        val halfStroke = strokeWidth / 2f
                        val arcSize = size.minDimension - strokeWidth
                        drawCircle(
                            color = Color(colors.foreground).copy(alpha = 0.15f),
                            radius = arcSize / 2f,
                            style = Stroke(width = strokeWidth)
                        )
                        if (percentage >= 1f) {
                            drawCircle(
                                color = accentColor,
                                radius = arcSize / 2f,
                                style = Stroke(width = strokeWidth)
                            )
                        } else if (percentage > 0f) {
                            drawArc(
                                color = accentColor,
                                startAngle = -90f,
                                sweepAngle = percentage * 360f,
                                useCenter = false,
                                topLeft = androidx.compose.ui.geometry.Offset(halfStroke, halfStroke),
                                size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        BasicText(
                            text = String.format("%.0f%%", state.scoreToday * 100),
                            style = TextStyle(
                                color = accentColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        )
                        BasicText(
                            text = stringResource(R.string.score),
                            style = TextStyle(
                                color = Color(colors.secondary),
                                fontSize = 13.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Column 2: Month Diff
                Column(
                    modifier = Modifier.weight(0.85f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val isPositive = state.scoreMonthDiff >= 0
                    val color = if (isPositive) accentColor else Color(colors.secondary)
                    BasicText(
                        text = formatDiff(state.scoreMonthDiff),
                        style = TextStyle(
                            color = color,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal
                        )
                    )
                    BasicText(
                        text = stringResource(R.string.month),
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Column 3: Year Diff
                Column(
                    modifier = Modifier.weight(0.8f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val isPositive = state.scoreYearDiff >= 0
                    val color = if (isPositive) accentColor else Color(colors.secondary)
                    BasicText(
                        text = formatDiff(state.scoreYearDiff),
                        style = TextStyle(
                            color = color,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal
                        )
                    )
                    BasicText(
                        text = stringResource(R.string.year),
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Column 4: Total Count (numeric value colored with habit accent)
                Column(
                    modifier = Modifier.weight(0.8f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BasicText(
                        text = "${state.totalCount}",
                        style = TextStyle(
                            color = accentColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal
                        )
                    )
                    BasicText(
                        text = stringResource(R.string.total),
                        style = TextStyle(
                            color = Color(colors.secondary),
                            fontSize = 13.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            // Accessibility enlarged font scale (>= 1.3x up to 2.0x): responsive 2-row layout prevents text truncation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                // Row 1: Primary Score (left) & Total Count (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1.4f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        val percentage = state.scoreToday.let { if (it.isNaN()) 0f else it.toFloat().coerceIn(0f, 1f) }
                        Canvas(modifier = Modifier.size(30.dp)) {
                            val strokeWidth = 5.dp.toPx()
                            val halfStroke = strokeWidth / 2f
                            val arcSize = size.minDimension - strokeWidth
                            drawCircle(
                                color = Color(colors.foreground).copy(alpha = 0.15f),
                                radius = arcSize / 2f,
                                style = Stroke(width = strokeWidth)
                            )
                            if (percentage >= 1f) {
                                drawCircle(
                                    color = accentColor,
                                    radius = arcSize / 2f,
                                    style = Stroke(width = strokeWidth)
                                )
                            } else if (percentage > 0f) {
                                drawArc(
                                    color = accentColor,
                                    startAngle = -90f,
                                    sweepAngle = percentage * 360f,
                                    useCenter = false,
                                    topLeft = androidx.compose.ui.geometry.Offset(halfStroke, halfStroke),
                                    size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.Start) {
                            BasicText(
                                text = String.format("%.0f%%", state.scoreToday * 100),
                                style = TextStyle(
                                    color = accentColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal
                                )
                            )
                            BasicText(
                                text = stringResource(R.string.score),
                                style = TextStyle(
                                    color = Color(colors.secondary),
                                    fontSize = 13.sp
                                )
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BasicText(
                            text = "${state.totalCount}",
                            style = TextStyle(
                                color = accentColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        )
                        BasicText(
                            text = stringResource(R.string.total),
                            style = TextStyle(
                                color = Color(colors.secondary),
                                fontSize = 13.sp
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Row 2: Month Diff (left) & Year Diff (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1.4f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        val isPositive = state.scoreMonthDiff >= 0
                        val color = if (isPositive) accentColor else Color(colors.secondary)
                        BasicText(
                            text = formatDiff(state.scoreMonthDiff),
                            style = TextStyle(
                                color = color,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        )
                        BasicText(
                            text = stringResource(R.string.month),
                            style = TextStyle(
                                color = Color(colors.secondary),
                                fontSize = 13.sp
                            )
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val isPositive = state.scoreYearDiff >= 0
                        val color = if (isPositive) accentColor else Color(colors.secondary)
                        BasicText(
                            text = formatDiff(state.scoreYearDiff),
                            style = TextStyle(
                                color = color,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        )
                        BasicText(
                            text = stringResource(R.string.year),
                            style = TextStyle(
                                color = Color(colors.secondary),
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

/** Numerical habit goal progress summary card. */
fun resolveTargetTrackColor(colors: UHabitComposeColors): Int = when {
    colors.isPureBlack -> 0xFF1F232A.toInt()
    colors.isDark -> 0xFF282D37.toInt()
    else -> 0xFFE4E8EF.toInt()
}

@Composable
fun HabitTargetProgress(
    progress: FocusProgressPresentation?,
    state: TargetCardState,
    unavailable: Boolean,
    goalAchievement: GoalPeriodAchievement? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalUHabitComposeColors.current
    val androidColor = state.theme.color(state.color).toInt()
    val trackColor = resolveTargetTrackColor(colors)
    val isAtMost = state.targetType == NumericalHabitType.AT_MOST

    HabitSectionCard(modifier = modifier) {
        HabitSectionHeader(title = stringResource(R.string.target))

        if (unavailable || state.intervals.isEmpty()) {
            HabitEmptyState(stringResource(R.string.focus_credit_unavailable))
        } else {
            val indices = state.intervals.indices
            val labels = indices.map { intervalToLabel(context.resources, state.intervals[it]) }
            val values = indices.map { state.values[it] }
            val targets = indices.map { state.targets[it] }

            TargetProgressChart(
                labels = labels,
                targets = targets,
                values = values,
                unit = state.unit,
                isAtMost = isAtMost,
                fillColor = androidColor,
                trackColor = trackColor,
                labelColor = colors.secondary
            )
        }
    }
}

/** Interactive calendar section embedding HistoryChart; pressing Edit opens the expanded calendar dialog. */
@Composable
fun HabitHistoryCalendar(
    state: HistoryCardState,
    onEditClicked: () -> Unit = {},
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val shortDate = remember(locale) { markerDateFormat(locale, "MMMd") }
    val historicalDate = remember(locale) { markerDateFormat(locale, "yMMMd") }
    val colors = LocalUHabitComposeColors.current
    val harmonizedTheme = rememberHarmonizedChartTheme(state.theme, colors)

    HabitSectionCard(modifier = modifier) {
        UHabitSectionHeader(
            title = stringResource(R.string.calendar),
            wrapTrailing = true,
            trailing = {
                HabitActionChip(
                    text = stringResource(R.string.edit),
                    onClick = onEditClicked
                )
            }
        )

        val chart = remember(state, harmonizedTheme) {
            HistoryChart(
                today = state.today,
                paletteColor = state.color,
                theme = harmonizedTheme,
                dateFormatter = JavaLocalDateFormatter(Locale.getDefault()),
                series = state.series,
                defaultSquare = state.defaultSquare,
                notesIndicators = state.notesIndicators,
                firstWeekday = state.firstWeekday
            )
        }
        ScrollableDataChart(
            renderer = chart,
            label = stringResource(R.string.calendar),
            isParentScrolling = isParentScrolling,
            dayLabel = { date ->
                val javaDate = java.time.LocalDate.of(date.year, date.month, date.day)
                val value = when (val details = state.dayDetails[date]) {
                    null -> context.getString(R.string.habit_calendar_no_entry)
                    HistoryDayDetails.Status.DONE -> context.getString(R.string.habit_calendar_done)
                    HistoryDayDetails.Status.NOT_DONE -> context.getString(R.string.habit_calendar_not_done)
                    HistoryDayDetails.Status.SKIPPED -> context.getString(R.string.today_status_skipped)
                    HistoryDayDetails.Status.EXCUSED -> context.getString(R.string.habit_calendar_excused)
                    is HistoryDayDetails.Quantity -> {
                        val unit = details.goal.unit
                        val amount = HabitQuantityFormatter.format(
                            details.scaledValue / 1000.0, unit, details.lowerBound, locale
                        )
                        val actual = if (unit.isMinuteUnit()) {
                            context.getString(R.string.habit_calendar_minutes, amount.number)
                        } else amount.toString()
                        if (details.lowerBound) {
                            context.getString(R.string.habit_calendar_quantity_lower_bound, actual)
                        } else actual
                    }
                }
                val formatter = if (date.year == state.today.year) shortDate else historicalDate
                "${formatter.format(javaDate)} · ${javaDate.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale)}\n$value"
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clipToBounds()
        )
    }
}

private fun markerDateFormat(locale: Locale, skeleton: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

/** Score history trend section for binary habits. */
@Composable
fun HabitStatisticsSection(
    state: ScoreCardState,
    periodLabel: String,
    onSelectPeriod: (android.graphics.Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalUHabitComposeColors.current
    val surfaceColor = resolveSectionSurfaceColor(colors)
    val androidColor = state.theme.color(state.color).toInt()

    HabitSectionCard(modifier = modifier) {
        HabitSectionHeader(
            title = stringResource(R.string.score),
            action = {
                HabitActionChip(
                    text = periodLabel,
                    onClick = {},
                    hasDropdown = true,
                    onAnchorClick = onSelectPeriod
                )
            }
        )

        if (state.scores.isEmpty()) {
            HabitEmptyState(stringResource(R.string.reports_no_data))
        } else {
            val chartHeight = 200.dp
            ScoreChartCanvas(
                scores = state.scores,
                bucketSize = state.bucketSize,
                primaryColor = androidColor,
                textColor = colors.secondary,
                gridColor = colors.border,
                backgroundColor = surfaceColor.toArgb(),
                isTransparencyEnabled = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
            )
        }
    }
}

/** History bar chart section for numerical intervals or binary frequency. */
@Composable
fun HabitBarHistorySection(
    state: BarCardState,
    periodLabel: String,
    onSelectPeriod: (android.graphics.Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalUHabitComposeColors.current
    val harmonizedTheme = rememberHarmonizedChartTheme(state.theme, colors)

    HabitSectionCard(modifier = modifier) {
        HabitSectionHeader(
            title = stringResource(R.string.history),
            action = {
                HabitActionChip(
                    text = periodLabel,
                    onClick = {},
                    hasDropdown = true,
                    onAnchorClick = onSelectPeriod
                )
            }
        )

        if (state.entries.isEmpty()) {
            HabitEmptyState(stringResource(R.string.reports_no_data))
        } else {
            val currentPeriodIndex = if (state.isNumerical) state.numericalSpinnerPosition else state.boolSpinnerPosition
            key(currentPeriodIndex) {
                val chart = remember(state, harmonizedTheme) {
                    BarChart(harmonizedTheme, JavaLocalDateFormatter(Locale.getDefault())).apply {
                        series = mutableListOf(state.entries.map { it.value / 1000.0 })
                        this.colors = mutableListOf(harmonizedTheme.color(state.color.paletteIndex))
                        axis = state.entries.map { it.date }
                    }
                }
                ScrollableDataChart(
                    renderer = chart,
                    label = periodLabel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clipToBounds()
                )
            }
        }
    }
}

/** Streak metrics summary section. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitStreakSummary(
    state: StreakCardState,
    selectedPeriod: StreakPeriod = StreakPeriod.ALL,
    periodLabel: String? = null,
    onSelectPeriod: ((android.graphics.Rect?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    bestLimit: Int = 5,
    onSelectLimit: ((android.graphics.Rect?) -> Unit)? = null
) {
    val androidColor = state.theme.color(state.color).toInt()
    val colors = LocalUHabitComposeColors.current
    val trackColor = resolveTargetTrackColor(colors)
    val barTextColor = TargetChart.resolveFilledBarTextColor(androidColor)
    val slice = state.forPeriod(selectedPeriod, bestLimit)
    val validLatest = slice.latestStreak?.takeIf { it.length > 0 }
    val displayBest = slice.bestStreaks
    val hasLatest = validLatest != null
    val hasBest = displayBest.isNotEmpty()
    val sharedMaxLength = (listOfNotNull(validLatest) + displayBest)
        .maxOfOrNull { it.length }
        ?.toLong()

    HabitSectionCard(modifier = modifier) {
        UHabitSectionHeader(
            title = stringResource(R.string.streak_card_title),
            wrapTrailing = true,
            trailing = if (onSelectLimit != null || onSelectPeriod != null) {
                {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (onSelectLimit != null) {
                            HabitActionChip(
                                text = if (bestLimit == Int.MAX_VALUE) {
                                    stringResource(R.string.streak_count_all)
                                } else {
                                    stringResource(R.string.streak_top_count, bestLimit)
                                },
                                onClick = {},
                                hasDropdown = true,
                                onAnchorClick = onSelectLimit
                            )
                        }
                        if (onSelectPeriod != null && !periodLabel.isNullOrBlank()) {
                            HabitActionChip(
                                text = periodLabel,
                                onClick = {},
                                hasDropdown = true,
                                onAnchorClick = onSelectPeriod
                            )
                        }
                    }
                }
            } else null
        )

        if (!hasLatest && !hasBest) {
            HabitEmptyState(stringResource(R.string.reports_no_data))
        } else {
            if (hasLatest) {
                BasicText(
                    text = stringResource(R.string.latest_streak),
                    style = TextStyle(color = Color(colors.secondary), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                StreakChartCanvas(
                    streaks = listOfNotNull(validLatest),
                    maxLengthOverride = sharedMaxLength,
                    primaryColor = androidColor,
                    trackColor = trackColor,
                    labelColor = colors.secondary,
                    filledTextColor = barTextColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                )
                if (hasBest) {
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (hasBest) {
                BasicText(
                    text = stringResource(R.string.best_streaks),
                    style = TextStyle(color = Color(colors.secondary), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                val chartHeight = (displayBest.size * 20).dp
                StreakChartCanvas(
                    streaks = displayBest,
                    maxLengthOverride = sharedMaxLength,
                    primaryColor = androidColor,
                    trackColor = trackColor,
                    labelColor = colors.secondary,
                    filledTextColor = barTextColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                )
            }
        }
    }
}

/** Day-of-week frequency distribution section. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HabitFrequencySection(
    state: FrequencyCardState,
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
    val historicalMonth = remember(locale) { markerDateFormat(locale, "yLLLL") }
    val currentYear = getToday().year
    val colors = LocalUHabitComposeColors.current
    val androidColor = state.theme.color(state.color).toInt()
    val gridColor = resolveTargetTrackColor(colors)

    HabitSectionCard(modifier = modifier) {
        HabitSectionHeader(title = stringResource(R.string.frequency))

        if (state.frequency.isEmpty()) {
            HabitEmptyState(stringResource(R.string.reports_no_data))
        } else {
            FrequencyChartCanvas(
                frequency = state.frequency,
                isNumerical = state.isNumerical,
                firstWeekday = state.firstWeekday,
                primaryColor = androidColor,
                textColor = colors.secondary,
                isParentScrolling = isParentScrolling,
                markerLabel = { marker ->
                    val date = java.time.LocalDate.of(marker.month.year, marker.month.month, 1)
                    val formatter = if (date.year == currentYear) monthFormat else historicalMonth
                    val month = formatter.format(date).replaceFirstChar { it.titlecase(locale) }
                    val weekday = java.time.DayOfWeek.of((marker.weekday.daysSinceSunday + 6) % 7 + 1)
                        .getDisplayName(DateTextStyle.SHORT, locale)
                    val format = java.text.NumberFormat.getNumberInstance(locale)
                    val value = if (state.isNumerical) format.format(marker.value / 1000.0) else format.format(marker.value)
                    val quantity = if (state.isNumerical && state.unit.isNotBlank()) "$value ${state.unit}" else value
                    "$month · $weekday\n$quantity"
                },
                gridColor = gridColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { testTagsAsResourceId = true }
                    .testTag("habit_frequency_chart")
                    .height(180.dp)
            )
        }
    }
}

/** Notice banner displayed when automatic effective read has integrity or coverage issues. */
@Composable
fun HabitEffectiveReadNotice(
    state: ShowHabitState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalUHabitComposeColors.current
    val noticeText = when {
        state.quantityUnavailable -> stringResource(R.string.effective_read_summary_unavailable)
        state.hasIncompleteCoverage -> stringResource(R.string.effective_read_summary_incomplete)
        else -> stringResource(R.string.effective_read_summary)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicText(
            text = noticeText,
            style = TextStyle(
                color = Color(colors.foreground).copy(alpha = 0.7f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        )
    }
}

/**
 * Unified Jetpack Compose screen for Habit Details.
 *
 * Replaces the fragmented XML ScrollView + 10 individual ComposeView wrappers
 * with a single coherent native Compose dashboard.
 */
@Composable
fun HabitDetailsScreen(
    state: ShowHabitState,
    colors: UHabitComposeColors = LocalUHabitComposeColors.current,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    focusProgress: FocusProgressPresentation? = null,
    isEffectiveReadUnavailable: Boolean = false,
    effectiveUnavailableNoticeText: String? = null,
    // Timer state and interactions
    isTimerVisible: Boolean = false,
    timerUiState: TimerUiState? = null,
    timerActiveColor: Int = colors.accent,
    timerAlertIssue: PomodoroAlertIssue? = null,
    onToggleTimer: (() -> Unit)? = null,
    onSwitchTimerMode: ((TimerMode) -> Unit)? = null,
    onResetTimer: (() -> Unit)? = null,
    onFinishTimer: (() -> Unit)? = null,
    onTakeTimerBreak: (() -> Unit)? = null,
    onUpdateTimerDurations: ((Int, Int) -> Unit)? = null,
    onFixTimerAlertIssue: ((PomodoroAlertIssue) -> Unit)? = null,
    // Period selectors & labels
    scoreLabels: Array<String> = emptyArray(),
    onScorePeriodSelected: ((Int) -> Unit)? = null,
    barNumericalLabels: Array<String> = emptyArray(),
    barBoolLabels: Array<String> = emptyArray(),
    onBarNumericalPeriodSelected: ((Int) -> Unit)? = null,
    onBarBoolPeriodSelected: ((Int) -> Unit)? = null,
    // History callbacks
    onEditHistory: (() -> Unit)? = null,
    // Effective read notice
    onEffectiveNoticeClick: (() -> Unit)? = null,
    habitId: Long? = null
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val isClassic = colors.isClassicSectionLayout
    val horizontalMargin = if (isClassic) 0.dp else 16.dp
    val topPadding = if (isClassic) 0.dp else 12.dp
    val interCardSpacing = if (isClassic) 0.dp else 10.dp
    val bottomPadding = if (isClassic) 0.dp else 16.dp

    var selectedStreakPeriod by rememberSaveable(habitId) { mutableStateOf(StreakPeriod.ALL) }
    var streakBestLimit by rememberSaveable(habitId) { mutableStateOf(5) }
    val streakPeriodOptions = remember {
        listOf(
            StreakPeriod.WEEK to R.string.reports_tab_week,
            StreakPeriod.MONTH to R.string.reports_tab_month,
            StreakPeriod.QUARTER to R.string.quarter,
            StreakPeriod.YEAR to R.string.reports_tab_year,
            StreakPeriod.ALL to R.string.reports_tab_all
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = horizontalMargin)
            .padding(top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(interCardSpacing)
    ) {
        // 1. Subtitle & Narrative Header (Always visible)
        HabitDetailsEditorialHeader(
            state = state,
            focusProgress = focusProgress
        )

        if (isEffectiveReadUnavailable) {
            val text = effectiveUnavailableNoticeText ?: stringResource(R.string.effective_read_unavailable)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicText(
                    text = text,
                    style = TextStyle(
                        color = Color(colors.foreground).copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                )
            }
            return@Column
        }

        // 2. Timer (Visible for numerical minute habits with timer enabled)
        if (isTimerVisible && timerUiState != null) {
            FocusTimerContent(
                state = timerUiState,
                colors = colors.copy(accent = timerActiveColor),
                onSwitchMode = { mode -> onSwitchTimerMode?.invoke(mode) },
                onTogglePlayPause = { onToggleTimer?.invoke() },
                onReset = { onResetTimer?.invoke() },
                onFinish = { onFinishTimer?.invoke() },
                onTakeBreak = { onTakeTimerBreak?.invoke() },
                onUpdateDurations = { focus, rest -> onUpdateTimerDurations?.invoke(focus, rest) },
                alertIssue = timerAlertIssue,
                onFixAlertIssue = { issue -> onFixTimerAlertIssue?.invoke(issue) }
            )
        }

        // 3. Overview (Binary habits only)
        if (!state.isNumerical) {
            HabitOverview(
                state = state.overview
            )
        }

        // 4. Target Progress (Numerical habits only)
        if (state.isNumerical) {
            HabitTargetProgress(
                progress = focusProgress,
                state = state.target,
                unavailable = state.quantityUnavailable,
                goalAchievement = state.goalAchievement
            )
        }

        // 5. Effective Read Notice (When automatic quantity read has integrity/coverage issues)
        if (state.quantityUnavailable) {
            HabitEffectiveReadNotice(
                state = state,
                onClick = { onEffectiveNoticeClick?.invoke() }
            )
        }

        // 6. Score Trend Section
        if (!state.scoreUnavailable) {
            HabitStatisticsSection(
                state = state.scores,
                periodLabel = scoreLabels.getOrElse(state.scores.spinnerPosition) { "" },
                onSelectPeriod = { anchorRect ->
                    CompactPopupMenu.show(
                        anchor = hostView,
                        anchorRectOnScreen = anchorRect,
                        selectionAccent = state.theme.color(state.color).toInt(),
                        entries = scoreLabels.mapIndexed { index, label ->
                            CompactPopupMenu.Entry.Item(
                                id = index,
                                title = label,
                                selected = index == state.scores.spinnerPosition
                            )
                        },
                        onItemClick = { pos -> onScorePeriodSelected?.invoke(pos) }
                    )
                }
            )
        }

        // 7. Bar History Section
        if (!state.quantityUnavailable) {
            val barLabels = if (state.bar.isNumerical) barNumericalLabels else barBoolLabels
            val barPos = if (state.bar.isNumerical) state.bar.numericalSpinnerPosition else state.bar.boolSpinnerPosition
            HabitBarHistorySection(
                state = state.bar,
                periodLabel = barLabels.getOrElse(barPos) { "" },
                onSelectPeriod = { anchorRect ->
                    CompactPopupMenu.show(
                        anchor = hostView,
                        anchorRectOnScreen = anchorRect,
                        selectionAccent = state.theme.color(state.color).toInt(),
                        entries = barLabels.mapIndexed { index, label ->
                            CompactPopupMenu.Entry.Item(
                                id = index,
                                title = label,
                                selected = index == barPos
                            )
                        },
                        onItemClick = { pos ->
                            if (state.bar.isNumerical) onBarNumericalPeriodSelected?.invoke(pos)
                            else onBarBoolPeriodSelected?.invoke(pos)
                        }
                    )
                }
            )
        }

        // 8. History Calendar Grid
        HabitHistoryCalendar(
            state = state.history,
            onEditClicked = { onEditHistory?.invoke() },
            isParentScrolling = scrollState.isScrollInProgress
        )

        // 9. Streaks Summary (Ordered: latest streak first, then best streaks)
        if (!state.streakUnavailable) {
            val activeLabelRes = streakPeriodOptions.firstOrNull { it.first == selectedStreakPeriod }?.second
                ?: R.string.reports_tab_all
            HabitStreakSummary(
                state = state.streaks,
                selectedPeriod = selectedStreakPeriod,
                bestLimit = streakBestLimit,
                onSelectLimit = { anchorRect ->
                    val limits = listOf(5, 10, 20, Int.MAX_VALUE)
                    CompactPopupMenu.show(
                        anchor = hostView,
                        anchorRectOnScreen = anchorRect,
                        selectionAccent = state.theme.color(state.color).toInt(),
                        entries = limits.map { limit ->
                            CompactPopupMenu.Entry.Item(
                                id = limit,
                                title = if (limit == Int.MAX_VALUE) {
                                    context.getString(R.string.streak_count_all)
                                } else {
                                    context.getString(R.string.streak_top_count, limit)
                                },
                                selected = limit == streakBestLimit
                            )
                        },
                        onItemClick = { streakBestLimit = it }
                    )
                },
                periodLabel = context.getString(activeLabelRes),
                onSelectPeriod = { anchorRect ->
                    CompactPopupMenu.show(
                        anchor = hostView,
                        anchorRectOnScreen = anchorRect,
                        selectionAccent = state.theme.color(state.color).toInt(),
                        entries = streakPeriodOptions.mapIndexed { index, (period, labelRes) ->
                            CompactPopupMenu.Entry.Item(
                                id = index,
                                title = context.getString(labelRes),
                                selected = period == selectedStreakPeriod
                            )
                        },
                        onItemClick = { index ->
                            streakPeriodOptions.getOrNull(index)?.first?.let { selectedStreakPeriod = it }
                        }
                    )
                }
            )
        }

        // 10. Frequency Breakdown Section
        if (!state.quantityUnavailable) {
            HabitFrequencySection(
                state = state.frequency,
                isParentScrolling = scrollState.isScrollInProgress
            )
        }
    }
}

fun intervalToLabel(resources: Resources, interval: Int): String = when (interval) {
    1 -> resources.getString(R.string.today)
    7 -> resources.getString(R.string.week)
    30 -> resources.getString(R.string.month)
    91 -> resources.getString(R.string.quarter)
    else -> resources.getString(R.string.year)
}
