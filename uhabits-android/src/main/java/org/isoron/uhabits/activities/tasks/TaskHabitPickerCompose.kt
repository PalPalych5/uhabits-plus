/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.dialogs.CustomDialogs
import org.isoron.uhabits.activities.habits.list.views.HabitIcon
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import org.isoron.uhabits.compose.LocalUHabitDesignTokens
import org.isoron.uhabits.compose.components.UHabitDialogShell
import org.isoron.uhabits.core.containers.IconRef

internal data class TaskHabitPickerOption(
    val uuid: String,
    val name: String,
    val unit: String,
    val color: Color,
    val iconRef: IconRef,
)

@Composable
internal fun TaskLinkedHabitIcon(iconRef: IconRef, color: Color, modifier: Modifier = Modifier) {
    val badgeDensity = Density(LocalDensity.current.density, fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides badgeDensity) {
        HabitIcon(
            iconRef = if (iconRef == IconRef.None) IconRef.Vector("lucide:bookmark") else iconRef,
            color = color,
            modifier = modifier,
            size = 32.dp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun TaskHabitPickerDialog(
    options: List<TaskHabitPickerOption>,
    selectedHabitUuid: String?,
    onSelect: (String) -> Unit,
    onUnlink: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalUHabitComposeColors.current
    val tokens = LocalUHabitDesignTokens.current

    Dialog(onDismissRequest = onDismiss) {
        UHabitDialogShell(
            modifier = Modifier
                .testTag("taskDetailHabitPicker")
                .semantics { testTagsAsResourceId = true },
        ) {
            Text(
                text = stringResource(R.string.task_detail_select_habit),
                modifier = Modifier.padding(bottom = tokens.spacing.md).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = colors.foregroundColor,
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
            ) {
                if (options.isEmpty()) {
                    Text(
                        text = stringResource(R.string.task_detail_habit_link_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryColor,
                    )
                }
                options.forEach { option ->
                    val selected = option.uuid == selectedHabitUuid
                    val selectedAccent = Color(
                        CustomDialogs.ensureContrast(option.color.toArgb(), colors.dialogSurfaceColor.toArgb(), 3.0),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(tokens.shapes.sm)
                            .background(if (selected) selectedAccent.copy(alpha = 0.10f) else Color.Transparent)
                            .selectable(selected = selected, role = Role.RadioButton) { onSelect(option.uuid) }
                            .testTag("taskDetailHabitPickerOption")
                            .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TaskLinkedHabitIcon(option.iconRef, selectedAccent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.foregroundColor,
                            )
                            Text(
                                text = option.unit,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryColor,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .border(1.5.dp, if (selected) selectedAccent else colors.secondaryColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Box(Modifier.size(8.dp).background(selectedAccent, CircleShape))
                            }
                        }
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = tokens.spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm, Alignment.End),
            ) {
                if (selectedHabitUuid != null) {
                    TextButton(
                        onClick = onUnlink,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("taskDetailHabitUnlink"),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.dangerColor),
                    ) {
                        Text(stringResource(R.string.task_detail_unlink))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("taskDetailHabitPickerCancel"),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accentColor),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    }
}
