/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.dialogs

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.settings.SettingsThemePalette

internal object TimeInputHelper {
    fun toDisplayHour(hour24: Int, is24Hour: Boolean): Int {
        if (is24Hour) return hour24.coerceIn(0, 23)
        val rem = hour24 % 12
        return if (rem == 0) 12 else rem
    }

    fun fromDisplayHour(displayHour: Int, isPm: Boolean, is24Hour: Boolean): Int {
        if (is24Hour) return displayHour.coerceIn(0, 23)
        val clamped = displayHour.coerceIn(1, 12)
        return if (isPm) {
            if (clamped == 12) 12 else clamped + 12
        } else {
            if (clamped == 12) 0 else clamped
        }
    }

    fun parseHourInput(text: String, is24Hour: Boolean): Pair<Int, Boolean>? {
        val digits = text.filter { it.isDigit() }.take(2)
        if (digits.isEmpty()) return null
        val parsed = digits.toIntOrNull() ?: return null
        return if (is24Hour) {
            val clamped = parsed.coerceIn(0, 23)
            val advance = digits.length == 2 || (digits.length == 1 && parsed >= 3)
            Pair(clamped, advance)
        } else {
            val clamped = parsed.coerceIn(1, 12)
            val advance = digits.length == 2 || (digits.length == 1 && parsed >= 2)
            Pair(clamped, advance)
        }
    }

    fun parseMinuteInput(text: String): Pair<Int, Boolean>? {
        val digits = text.filter { it.isDigit() }.take(2)
        if (digits.isEmpty()) return null
        val parsed = digits.toIntOrNull() ?: return null
        val clamped = parsed.coerceIn(0, 59)
        val complete = digits.length == 2
        return Pair(clamped, complete)
    }
}

internal fun AlertDialog.showPlatformTimePicker(
    title: CharSequence,
    picker: android.widget.TimePicker,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    positiveText: CharSequence,
    neutralText: CharSequence? = null,
    onNeutral: (() -> Unit)? = null,
    confirmationAccent: Int? = null,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val palette = CustomDialogs.resolvePalette(context)
    val composeView = ComposeView(context).apply {
        setContent {
            PlatformTimePickerContent(
                title = title,
                picker = picker,
                initialHour = initialHour,
                initialMinute = initialMinute,
                is24Hour = is24Hour,
                palette = palette,
                confirmationAccent = confirmationAccent,
                positiveText = positiveText,
                neutralText = neutralText,
                onNeutral = onNeutral?.let { action -> { action(); dismiss() } },
                onCancel = ::dismiss,
                onConfirm = { h, m ->
                    onConfirm(h, m)
                    dismiss()
                }
            )
        }
    }
    setView(composeView, 0, 0, 0, 0)
    show()
    window?.apply {
        setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        decorView.setPadding(0, 0, 0, 0)
        // AlertDialog sees no text editor when the picker first opens on the clock dial.
        clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformTimePickerContent(
    title: CharSequence,
    picker: android.widget.TimePicker,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    palette: SettingsThemePalette,
    confirmationAccent: Int?,
    positiveText: CharSequence,
    neutralText: CharSequence?,
    onNeutral: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    var isKeyboardMode by rememberSaveable { mutableStateOf(false) }
    var selectedHour by rememberSaveable { mutableStateOf(initialHour.coerceIn(0, 23)) }
    var selectedMinute by rememberSaveable { mutableStateOf(initialMinute.coerceIn(0, 59)) }

    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(picker) {
        picker.setOnTimeChangedListener { _, h, m ->
            selectedHour = h
            selectedMinute = m
        }
        val toggleId = picker.resources.getIdentifier("toggle_mode", "id", "android")
        val toggleBtn = if (toggleId != 0) picker.findViewById<View>(toggleId) else null
        val dialId = picker.resources.getIdentifier("radial_picker", "id", "android")
        val dial = if (dialId != 0) picker.findViewById<View>(dialId) else null
        dial?.setOnTouchListener { view, event ->
            // Let the platform dial handle the whole gesture while keeping the rest of the dialog scrollable.
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        toggleBtn?.setOnClickListener {
            val curH = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) picker.hour else picker.currentHour
            val curM = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) picker.minute else picker.currentMinute
            selectedHour = curH
            selectedMinute = curM
            isKeyboardMode = true
        }
        onDispose {
            dial?.setOnTouchListener(null)
            picker.setOnTimeChangedListener(null)
        }
    }

    val shape = RoundedCornerShape(16.dp)
    val padding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
    val surfaceColor = if (palette.isPureBlack) Color(0xFF14161C) else Color(palette.dialogSurface)
    val borderColor = if (palette.isPureBlack) Color(0x2EFFFFFF) else Color(palette.dialogBorder)
    val inputSurface = when {
        palette.isPureBlack -> Color(0xFF1E2026)
        palette.isDark -> Color(0xFF2A2D35)
        else -> Color(0xFFF1F3F5)
    }

    val accentArgb = if (confirmationAccent != null && !CustomDialogs.isGreyColor(confirmationAccent)) {
        confirmationAccent
    } else {
        if (palette.isDark) 0xFFE0E0E0.toInt() else 0xFF424242.toInt()
    }
    val dialSurfaceArgb = if (palette.isPureBlack) 0xFF1E2026.toInt() else if (palette.isDark) 0xFF2A2D35.toInt() else 0xFFF1F3F5.toInt()
    val activeColor = Color(CustomDialogs.ensureContrast(accentArgb, dialSurfaceArgb, 3.5))

    val positiveColor = confirmationAccent?.let { color ->
        if (CustomDialogs.isGreyColor(color)) {
            palette.onSurface
        } else {
            val bgArgb = if (palette.isPureBlack) 0xFF14161C.toInt() else palette.dialogSurface
            CustomDialogs.ensureContrast(color, bgArgb, 4.5)
        }
    } ?: palette.accent

    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape)
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        BasicText(
            title.toString(),
            modifier = Modifier.padding(bottom = 10.dp).semantics { heading() },
            style = TextStyle(color = Color(palette.onSurface), fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )

        if (!isKeyboardMode) {
            AndroidView(factory = { picker }, modifier = Modifier.fillMaxWidth())

            val actionHeight = 42.dp
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                if (!neutralText.isNullOrBlank() && onNeutral != null) {
                    PickerAction(neutralText, Color(palette.onSurfaceVariant), actionHeight, onNeutral)
                }
                PickerAction(stringResource(android.R.string.cancel), Color(palette.onSurfaceVariant), actionHeight, onCancel)
                PickerAction(positiveText, Color(positiveColor), actionHeight) {
                    onConfirm(selectedHour, selectedMinute)
                }
            }
        } else {
            ComposeTimeInputLayout(
                selectedHour = selectedHour,
                selectedMinute = selectedMinute,
                is24Hour = is24Hour,
                palette = palette,
                activeColor = activeColor,
                inputSurface = inputSurface,
                onTimeChange = { h, m ->
                    selectedHour = h
                    selectedMinute = m
                }
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = "switch_to_clock_dial" }
                        .clickable(role = Role.Button) {
                            // Setting the hour fires a listener with the dial's old minute.
                            val hour = selectedHour
                            val minute = selectedMinute
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                picker.hour = hour
                                picker.minute = minute
                            } else {
                                picker.currentHour = hour
                                picker.currentMinute = minute
                            }
                            keyboardController?.hide()
                            isKeyboardMode = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_timepicker_clock),
                        contentDescription = stringResource(R.string.switch_to_clock_dial),
                        tint = Color(palette.onSurfaceVariant),
                        modifier = Modifier.size(24.dp)
                    )
                }

                val actionHeight = 42.dp
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (!neutralText.isNullOrBlank() && onNeutral != null) {
                        PickerAction(neutralText, Color(palette.onSurfaceVariant), actionHeight, onNeutral)
                    }
                    PickerAction(stringResource(android.R.string.cancel), Color(palette.onSurfaceVariant), actionHeight) {
                        keyboardController?.hide()
                        onCancel()
                    }
                    PickerAction(positiveText, Color(positiveColor), actionHeight) {
                        keyboardController?.hide()
                        onConfirm(selectedHour, selectedMinute)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposeTimeInputLayout(
    selectedHour: Int,
    selectedMinute: Int,
    is24Hour: Boolean,
    palette: SettingsThemePalette,
    activeColor: Color,
    inputSurface: Color,
    onTimeChange: (hour: Int, minute: Int) -> Unit
) {
    val displayHour = TimeInputHelper.toDisplayHour(selectedHour, is24Hour)
    val isPm = selectedHour >= 12

    var hourStr by rememberSaveable { mutableStateOf("%02d".format(displayHour)) }
    var minStr by rememberSaveable { mutableStateOf("%02d".format(selectedMinute)) }

    val hourFocus = remember { FocusRequester() }
    val minFocus = remember { FocusRequester() }

    var hourFocused by remember { mutableStateOf(false) }
    var minFocused by remember { mutableStateOf(false) }

    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        hourFocus.requestFocus()
    }
    LaunchedEffect(hourFocused) {
        if (hourFocused) {
            withFrameNanos { }
            keyboardController?.show()
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Hour Box
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.width(88.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(inputSurface)
                    .border(
                        width = if (hourFocused) 2.dp else 1.dp,
                        color = if (hourFocused) activeColor else if (palette.isPureBlack) Color(0x2EFFFFFF) else Color(palette.dialogBorder),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    value = hourStr,
                    onValueChange = { newVal ->
                        val digits = newVal.filter { it.isDigit() }.take(2)
                        hourStr = digits
                        val parsed = TimeInputHelper.parseHourInput(digits, is24Hour)
                        if (parsed != null) {
                            val (parsedH, advance) = parsed
                            val h24 = TimeInputHelper.fromDisplayHour(parsedH, isPm, is24Hour)
                            onTimeChange(h24, selectedMinute)
                            if (advance) {
                                minFocus.requestFocus()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(hourFocus).onFocusChanged { state ->
                        hourFocused = state.isFocused
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = if (hourFocused) activeColor else Color(palette.onSurface),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    ),
                    cursorBrush = SolidColor(activeColor),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { minFocus.requestFocus() }
                    )
                )
            }
            BasicText(
                stringResource(R.string.time_hours),
                modifier = Modifier.padding(top = 6.dp),
                style = TextStyle(color = Color(palette.onSurfaceVariant), fontSize = 12.sp)
            )
        }

        // Colon separator
        BasicText(
            ":",
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 18.dp),
            style = TextStyle(
                color = Color(palette.onSurface),
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )
        )

        // Minute Box
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.width(88.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(inputSurface)
                    .border(
                        width = if (minFocused) 2.dp else 1.dp,
                        color = if (minFocused) activeColor else if (palette.isPureBlack) Color(0x2EFFFFFF) else Color(palette.dialogBorder),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    value = minStr,
                    onValueChange = { newVal ->
                        val digits = newVal.filter { it.isDigit() }.take(2)
                        minStr = digits
                        TimeInputHelper.parseMinuteInput(digits)?.let { (minute, _) ->
                            onTimeChange(selectedHour, minute)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(minFocus).onFocusChanged { state ->
                        minFocused = state.isFocused
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = if (minFocused) activeColor else Color(palette.onSurface),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    ),
                    cursorBrush = SolidColor(activeColor),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { keyboardController?.hide() }
                    )
                )
            }
            BasicText(
                stringResource(R.string.time_minutes),
                modifier = Modifier.padding(top = 6.dp),
                style = TextStyle(color = Color(palette.onSurfaceVariant), fontSize = 12.sp)
            )
        }

        // 12-hour AM/PM pill
        if (!is24Hour) {
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.height(72.dp)
                    .width(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, if (palette.isPureBlack) Color(0x2EFFFFFF) else Color(palette.dialogBorder), RoundedCornerShape(10.dp)),
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .background(if (!isPm) inputSurface else Color.Transparent)
                        .clickable(role = Role.RadioButton) {
                            val h24 = TimeInputHelper.fromDisplayHour(displayHour, false, false)
                            onTimeChange(h24, selectedMinute)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        "AM",
                        style = TextStyle(
                            color = if (!isPm) activeColor else Color(palette.onSurfaceVariant),
                            fontSize = 13.sp,
                            fontWeight = if (!isPm) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }
                Box(
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .background(if (isPm) inputSurface else Color.Transparent)
                        .clickable(role = Role.RadioButton) {
                            val h24 = TimeInputHelper.fromDisplayHour(displayHour, true, false)
                            onTimeChange(h24, selectedMinute)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        "PM",
                        style = TextStyle(
                            color = if (isPm) activeColor else Color(palette.onSurfaceVariant),
                            fontSize = 13.sp,
                            fontWeight = if (isPm) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }
            }
        }
    }
}

internal fun AlertDialog.showPlatformPicker(
    title: CharSequence,
    control: View,
    positiveText: CharSequence,
    neutralText: CharSequence? = null,
    onNeutral: (() -> Unit)? = null,
    confirmationAccent: Int? = null,
    onConfirm: () -> Unit,
) {
    val palette = CustomDialogs.resolvePalette(context)
    val isDatePicker = control is android.widget.DatePicker
    val composeView = ComposeView(context).apply {
        setContent {
            PlatformPickerContent(
                title = title,
                palette = palette,
                confirmationAccent = confirmationAccent,
                isDatePicker = isDatePicker,
                positiveText = positiveText,
                neutralText = neutralText,
                onNeutral = onNeutral?.let { action -> { action(); dismiss() } },
                onCancel = ::dismiss,
                onConfirm = { onConfirm(); dismiss() },
            ) {
                AndroidView(factory = { control }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    setView(composeView, 0, 0, 0, 0)
    show()
    window?.apply {
        setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        decorView.setPadding(0, 0, 0, 0)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformPickerContent(
    title: CharSequence,
    palette: SettingsThemePalette,
    confirmationAccent: Int?,
    isDatePicker: Boolean,
    positiveText: CharSequence,
    neutralText: CharSequence?,
    onNeutral: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    picker: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val padding = if (isDatePicker) {
        PaddingValues(16.dp, 14.dp, 16.dp, 10.dp)
    } else {
        PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
    }
    val surfaceColor = if (palette.isPureBlack) Color(0xFF14161C) else Color(palette.dialogSurface)
    val borderColor = if (palette.isPureBlack) Color(0x2EFFFFFF) else Color(palette.dialogBorder)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape)
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        BasicText(
            title.toString(),
            modifier = Modifier.padding(bottom = if (isDatePicker) 8.dp else 10.dp).semantics { heading() },
            style = TextStyle(color = Color(palette.onSurface), fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        picker()
        val actionHeight = if (isDatePicker) 40.dp else 42.dp
        FlowRow(
            Modifier.fillMaxWidth().padding(top = if (isDatePicker) 4.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isDatePicker) 6.dp else 8.dp, Alignment.End),
        ) {
            if (!neutralText.isNullOrBlank() && onNeutral != null) {
                PickerAction(neutralText, Color(palette.onSurfaceVariant), actionHeight, onNeutral)
            }
            PickerAction(stringResource(android.R.string.cancel), Color(palette.onSurfaceVariant), actionHeight, onCancel)
            val positiveColor = confirmationAccent?.let { color ->
                if (CustomDialogs.isGreyColor(color)) {
                    palette.onSurface
                } else {
                    val bgArgb = if (palette.isPureBlack) 0xFF14161C.toInt() else palette.dialogSurface
                    CustomDialogs.ensureContrast(color, bgArgb, 4.5)
                }
            } ?: palette.accent
            PickerAction(positiveText, Color(positiveColor), actionHeight, onConfirm)
        }
    }
}

@Composable
private fun PickerAction(label: CharSequence, color: Color, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = height)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label.toString(), style = TextStyle(color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium))
    }
}
