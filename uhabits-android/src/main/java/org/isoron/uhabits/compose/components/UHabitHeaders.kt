/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeColors

/**
 * Minimalist typographic section heading.
 *
 * Design rule: Does NOT force any decorative icon, pill, badge, border, or enclosing card.
 * Optional [trailing] slot allows callers (such as statistics cards) to attach a period selector
 * or edit action when needed.
 */
@Composable
fun UHabitSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    colors: UHabitComposeColors = LocalUHabitComposeColors.current,
    fontSize: TextUnit = 15.sp,
    bottomPadding: Dp = 12.dp,
    trailing: (@Composable () -> Unit)? = null,
    wrapTrailing: Boolean = false
) {
    val titleContent: @Composable () -> Unit = {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(colors.foreground),
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp
            )
        )
    }
    val headerModifier = modifier.fillMaxWidth().padding(bottom = bottomPadding)
    if (trailing != null) {
        Layout(
            modifier = headerModifier,
            content = {
                titleContent()
                Box { trailing() }
            }
        ) { measurables, constraints ->
            val available = constraints.copy(minWidth = 0, minHeight = 0)
            val label = measurables[0].measure(available)
            val actions = measurables[1].measure(available)
            val width = constraints.maxWidth
            val fits = !wrapTrailing || (label.width + 8.dp.roundToPx() + actions.width <= width)
            val gap = 4.dp.roundToPx()
            if (fits) {
                // Keep title at y = 0 (identical to header-only cards like Frequency) and
                // place trailing chips at the approved intermediate offset (~13dp from card top).
                val centeredY = (label.height - actions.height) / 2
                val actionsY = maxOf(centeredY, (-1).dp.roundToPx())
                val contentBottom = maxOf(label.height, actionsY + actions.height)
                layout(width, contentBottom) {
                    label.placeRelative(0, 0)
                    actions.placeRelative(width - actions.width, actionsY)
                }
            } else {
                val height = label.height + gap + actions.height
                layout(width, height) {
                    label.placeRelative(0, 0)
                    actions.placeRelative(width - actions.width, label.height + gap)
                }
            }
        }
    } else {
        Box(modifier = headerModifier) {
            titleContent()
        }
    }
}

/**
 * Explicit variant for uppercase group/section headers in lists (e.g., Life Spheres / Containers
 * in the Habit List), with an optional leading dot indicator and optional item count badge.
 */
@Composable
fun UHabitOverlineGroupHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    showLeadingDot: Boolean = false,
    colors: UHabitComposeColors = LocalUHabitComposeColors.current
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (showLeadingDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(colors.secondary))
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(colors.secondary).copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (count != null && count > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(colors.surfaceVariant))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                BasicText(
                    text = count.toString(),
                    style = TextStyle(
                        color = Color(colors.secondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}
