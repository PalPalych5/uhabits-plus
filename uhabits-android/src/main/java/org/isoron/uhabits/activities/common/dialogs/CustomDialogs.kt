/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.isoron.uhabits.activities.common.dialogs

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.DatePicker
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.doOnAttach
import androidx.core.widget.CompoundButtonCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.settings.AccentColorManager
import org.isoron.uhabits.activities.settings.SettingsThemePalette
import org.isoron.uhabits.activities.settings.SettingsThemePaletteResolver
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme

/**
 * Helper class for creating and displaying beautifully styled, theme-consistent dialogs.
 * Uses custom transparent dialog hosts so that all backgrounds, borders, and margins are
 * explicitly owned by our custom layouts, avoiding platform differences.
 */
object CustomDialogs {

    fun resolvePalette(context: Context): SettingsThemePalette {
        val app = context.applicationContext as? HabitsApplication
        val prefs = app?.component?.preferences
        return if (prefs != null) {
            SettingsThemePaletteResolver.resolve(context, prefs)
        } else {
            val isDark = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            SettingsThemePalette(
                background = if (isDark) 0xFF111318.toInt() else 0xFFF6F7F9.toInt(),
                surface = if (isDark) 0xFF1A1D23.toInt() else Color.WHITE,
                border = if (isDark) 0x1FFFFFFF else 0xFFD9DEE5.toInt(),
                divider = if (isDark) 0x1FFFFFFF else 0xFFE7EBF0.toInt(),
                onSurface = if (isDark) 0xFFF1F2F5.toInt() else 0xFF191C20.toInt(),
                onSurfaceVariant = if (isDark) 0xFFAEB3BD.toInt() else 0xFF626872.toInt(),
                isDark = isDark,
                isPureBlack = false,
                dialogSurface = if (isDark) 0xFF1A1D23.toInt() else Color.WHITE,
                dialogBorder = if (isDark) 0x1FFFFFFF else 0xFFD9DEE5.toInt()
            )
        }
    }

    fun resolveAccentColor(context: Context): Int {
        val app = context.applicationContext as? HabitsApplication
        val prefs = app?.component?.preferences
        return if (prefs != null) {
            AccentColorManager.getAccentColor(context, prefs)
        } else {
            resolveColor(context, com.google.android.material.R.attr.colorPrimary, Color.BLACK)
        }
    }

    private fun resolveErrorColor(context: Context): Int {
        return resolveColor(context, com.google.android.material.R.attr.colorError, 0xFFD32F2F.toInt())
    }

    private fun resolveColor(view: View, attr: Int, fallback: Int): Int {
        return MaterialColors.getColor(view, attr, fallback)
    }

    private fun resolveColor(context: Context, attr: Int, fallback: Int): Int {
        return MaterialColors.getColor(context, attr, fallback)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    /**
     * Styles the outer frame of the dialog to match the Settings cards.
     * Sets 16dp rounded corners, background surface color, and outline border stroke.
     * Sets window background to transparent to fully isolate our custom layout shapes.
     */
    fun styleDialogShell(dialog: AlertDialog, root: View) {
        val palette = resolvePalette(root.context)
        val density = root.resources.displayMetrics.density
        root.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = density * 16f
            setColor(palette.dialogSurface)
            setStroke((density * 1f).toInt().coerceAtLeast(1), palette.dialogBorder)
        }
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // Clear default window padding so custom dialog dimensions are fully in control
            window.decorView.setPadding(0, 0, 0, 0)
        }
    }

    fun styleBottomSheet(
        dialog: Dialog?,
        context: Context,
        palette: SettingsThemePalette = resolvePalette(context),
        cornerRadiusDp: Float = 16f
    ) {
        if (dialog == null) return
        val density = context.resources.displayMetrics.density
        val r = cornerRadiusDp * density
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
            sheet.elevation = 0f
            sheet.clipToOutline = true
            sheet.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    if (view.width > 0 && view.height > 0) {
                        outline.setRoundRect(0, 0, view.width, view.height + r.toInt(), r)
                    } else {
                        outline.setEmpty()
                    }
                }
            }
            sheet.background = GradientDrawable().apply {
                setColor(palette.dialogSurface)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                if (palette.isPureBlack) {
                    setStroke((density * 1f).toInt().coerceAtLeast(1), palette.dialogBorder)
                }
            }
        }
    }

    private fun styleDialogActionButton(button: Button?, textColor: Int) {
        if (button == null) return
        val density = button.resources.displayMetrics.density
        button.setTextColor(textColor)
        button.textSize = 14f
        button.isAllCaps = false
        button.backgroundTintList = null
        button.stateListAnimator = null
        button.elevation = 0f
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(Color.WHITE)
        }
        val rippleColor = ColorStateList.valueOf(adjustAlpha(textColor, 0.14f))
        button.background = RippleDrawable(rippleColor, null, mask)
    }

    private fun styleChoiceRowBackground(
        rowView: View,
        palette: SettingsThemePalette,
        selectedAccentColor: Int? = null
    ) {
        val density = rowView.resources.displayMetrics.density
        val baseDrawable = if (selectedAccentColor != null) {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * density
                setColor(adjustAlpha(selectedAccentColor, 0.12f))
                setStroke((1f * density).toInt().coerceAtLeast(1), adjustAlpha(selectedAccentColor, 0.35f))
            }
        } else {
            null
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(Color.WHITE)
        }
        val rippleColor = ColorStateList.valueOf(adjustAlpha(palette.onSurface, 0.10f))
        rowView.background = RippleDrawable(rippleColor, baseDrawable, mask)
    }

    fun resolveStatisticsStartSelection(
        current: LocalDate?,
        today: LocalDate,
        thisMonday: LocalDate
    ): Int {
        if (current == null) return -1
        return when (current) {
            today -> 0
            thisMonday -> 1
            else -> 2
        }
    }

    private fun styleDatePickerHeader(datePicker: DatePicker, palette: SettingsThemePalette) {
        val density = datePicker.resources.displayMetrics.density
        val sysRes = android.content.res.Resources.getSystem()
        val headerId = sysRes.getIdentifier("date_picker_header", "id", "android")
        val yearId = sysRes.getIdentifier("date_picker_header_year", "id", "android")
        val dateId = sysRes.getIdentifier("date_picker_header_date", "id", "android")
        val lunarId = sysRes.getIdentifier("date_picker_header_lunar", "id", "android")
        val header = if (headerId != 0) datePicker.findViewById<View>(headerId) else null
        if (header != null) {
            header.minimumHeight = 0
            header.setPadding(
                (14f * density).toInt(),
                (10f * density).toInt(),
                (14f * density).toInt(),
                (10f * density).toInt()
            )
            header.layoutParams?.let { lp ->
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                if (lp is ViewGroup.MarginLayoutParams) {
                    lp.leftMargin = 0
                    lp.rightMargin = 0
                    lp.topMargin = 0
                    lp.bottomMargin = (4f * density).toInt()
                }
                header.layoutParams = lp
            }
            header.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * density
                setColor(palette.surfaceVariant)
                setStroke((1f * density).toInt().coerceAtLeast(1), palette.border)
            }
        }
        val yearView = if (yearId != 0) datePicker.findViewById<TextView>(yearId) else null
        yearView?.apply {
            setTextColor(palette.onSurfaceVariant)
            textSize = 13f
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = 0
                lp.bottomMargin = 0
                lp.marginStart = 0
                lp.leftMargin = 0
                layoutParams = lp
            }
        }
        val dateView = if (dateId != 0) datePicker.findViewById<TextView>(dateId) else null
        dateView?.apply {
            setTextColor(palette.onSurface)
            textSize = 21f
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = (3f * density).toInt()
                lp.bottomMargin = 0
                lp.marginStart = 0
                lp.leftMargin = 0
                if (lp is android.widget.RelativeLayout.LayoutParams && yearId != 0) {
                    lp.addRule(android.widget.RelativeLayout.BELOW, yearId)
                    lp.addRule(android.widget.RelativeLayout.ALIGN_START, yearId)
                }
                layoutParams = lp
            }
        }
        if (lunarId != 0) {
            datePicker.findViewById<TextView>(lunarId)?.setTextColor(palette.onSurfaceVariant)
        }
    }

    fun styleText(
        title: TextView,
        message: TextView?,
        negativeButton: Button?,
        positiveButton: Button?,
        neutralButton: Button?,
        isDestructive: Boolean
    ) {
        val context = title.context
        val palette = resolvePalette(context)
        val accentColor = resolveAccentColor(context)

        title.setTextColor(palette.onSurface)
        message?.setTextColor(palette.onSurfaceVariant)

        styleDialogActionButton(negativeButton, palette.onSurfaceVariant)
        styleDialogActionButton(neutralButton, palette.onSurfaceVariant)

        if (positiveButton != null) {
            val color = if (isDestructive) resolveErrorColor(context) else accentColor
            styleDialogActionButton(positiveButton, color)
        }
    }

    fun styleTextInput(inputLayout: TextInputLayout, editText: TextInputEditText) {
        val accentColor = resolveAccentColor(inputLayout.context)
        val palette = resolvePalette(inputLayout.context)

        inputLayout.boxBackgroundColor = Color.TRANSPARENT
        inputLayout.boxStrokeColor = accentColor
        inputLayout.setHintTextColor(ColorStateList.valueOf(palette.onSurfaceVariant))
        editText.setTextColor(palette.onSurface)
        editText.setHintTextColor(palette.onSurfaceVariant)
        editText.highlightColor = adjustAlpha(accentColor, 0.30f)
    }

    fun stylePlainEditText(editText: EditText) {
        val context = editText.context
        val palette = resolvePalette(context)
        val accentColor = resolveAccentColor(context)
        val density = context.resources.displayMetrics.density

        editText.setTextColor(palette.onSurface)
        editText.setHintTextColor(palette.onSurfaceVariant)
        editText.textSize = 15f
        editText.highlightColor = adjustAlpha(accentColor, 0.30f)
        editText.backgroundTintList = null

        val focusedDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(palette.surfaceVariant)
            setStroke((1.5f * density).toInt().coerceAtLeast(2), accentColor)
        }
        val defaultDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(palette.surfaceVariant)
            setStroke((1f * density).toInt().coerceAtLeast(1), palette.border)
        }
        editText.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedDrawable)
            addState(intArrayOf(), defaultDrawable)
        }
        val padH = (12f * density).toInt()
        val padV = (10f * density).toInt()
        editText.setPadding(padH, padV, padH, padV)
        editText.textCursorDrawable?.mutate()?.setColorFilter(accentColor, PorterDuff.Mode.SRC_IN)
    }

    fun styleCompactNumberInput(editText: EditText) {
        val context = editText.context
        val palette = resolvePalette(context)
        val accentColor = resolveAccentColor(context)
        val density = context.resources.displayMetrics.density

        editText.setTextColor(palette.onSurface)
        editText.setHintTextColor(palette.onSurfaceVariant)
        editText.textSize = 16f
        editText.gravity = android.view.Gravity.CENTER
        editText.backgroundTintList = null

        val focusedDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 6f * density
            setColor(palette.background)
            setStroke((1.5f * density).toInt().coerceAtLeast(2), accentColor)
        }
        val defaultDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 6f * density
            setColor(palette.background)
            setStroke((1f * density).toInt().coerceAtLeast(1), palette.border)
        }

        val selector = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedDrawable)
            addState(intArrayOf(), defaultDrawable)
        }
        editText.background = selector

        editText.highlightColor = adjustAlpha(accentColor, 0.30f)
        editText.textCursorDrawable?.mutate()?.setColorFilter(accentColor, PorterDuff.Mode.SRC_IN)
    }

    fun styleCheckBox(checkBox: android.widget.CompoundButton) {
        val accentColor = resolveAccentColor(checkBox.context)
        CompoundButtonCompat.setButtonTintList(checkBox, ColorStateList.valueOf(accentColor))
        val palette = resolvePalette(checkBox.context)
        checkBox.setTextColor(palette.onSurface)
        checkBox.textSize = 16f
        checkBox.minHeight = (44f * checkBox.resources.displayMetrics.density).toInt()
        if (checkBox is RadioButton) {
            checkBox.scaleX = 0.82f
            checkBox.scaleY = 0.82f
        }
    }

    fun styleChoiceRow(radio: RadioButton, label: TextView) {
        val palette = resolvePalette(label.context)
        val accentColor = resolveAccentColor(label.context)
        label.setTextColor(palette.onSurface)
        label.textSize = 15f
        radio.minHeight = (38f * radio.resources.displayMetrics.density).toInt()
        radio.minimumHeight = radio.minHeight
        radio.scaleX = 0.80f
        radio.scaleY = 0.80f
        CompoundButtonCompat.setButtonTintList(radio, ColorStateList.valueOf(accentColor))
        (radio.parent as? View)?.let { styleChoiceRowBackground(it, palette) }
    }

    fun styleCustomViewElements(view: View) {
        val palette = resolvePalette(view.context)

        fun walk(v: View) {
            if (v is EditText) {
                val idStr = try { v.resources.getResourceEntryName(v.id) } catch (e: Exception) { "" }
                if (idStr.endsWith("TextView") || idStr.contains("xTimes") || idStr.contains("everyX")) {
                    styleCompactNumberInput(v)
                } else {
                    stylePlainEditText(v)
                }
            } else if (v is android.widget.CompoundButton) {
                styleCheckBox(v)
            } else if (v is TextView && v !is Button) {
                val idStr = try { v.resources.getResourceEntryName(v.id) } catch (e: Exception) { "" }
                if (idStr == "choice_label") {
                    v.setTextColor(palette.onSurface)
                } else if (v.textColors == ColorStateList.valueOf(0xFFD32F2F.toInt())) {
                    // Keep destructive styling
                } else {
                    v.setTextColor(palette.onSurface)
                }
            } else if (v is TextInputLayout) {
                val et = v.editText as? TextInputEditText
                if (et != null) {
                    styleTextInput(v, et)
                }
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    walk(v.getChildAt(i))
                }
            }
        }
        walk(view)
    }

    private fun createTransparentDialog(context: Context): AlertDialog =
        MaterialAlertDialogBuilder(context, R.style.CustomTransparentDialogTheme).create()

    private fun showComposeAlertDialog(
        dialog: AlertDialog,
        supportsIme: Boolean = false,
        content: @Composable () -> Unit
    ): AlertDialog {
        val dialogContext = dialog.context
        val palette = resolvePalette(dialogContext)
        val accentColor = resolveAccentColor(dialogContext)
        val errorColor = resolveErrorColor(dialogContext)
        val colors = UHabitComposeColors.fromPalette(
            palette = palette.copy(accent = accentColor),
            danger = errorColor
        )
        val composeView = ComposeView(dialogContext).apply {
            setContent { UHabitComposeTheme(colors = colors, content = content) }
        }
        dialog.setView(composeView, 0, 0, 0, 0)
        dialog.show()
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.decorView.setPadding(0, 0, 0, 0)
            if (supportsIme) {
                // AlertController checks for text editors before Compose attaches its children.
                window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        return dialog
    }

    fun showConfirmDialog(
        context: Context,
        title: CharSequence,
        message: CharSequence,
        isDestructive: Boolean,
        positiveText: CharSequence = context.getString(android.R.string.ok),
        negativeText: CharSequence = context.getString(android.R.string.cancel),
        @androidx.annotation.DrawableRes iconRes: Int? = null,
        @androidx.annotation.ColorInt iconTint: Int? = null,
        onConfirm: () -> Unit
    ): AlertDialog {
        val dialog = createTransparentDialog(context)
        return showComposeAlertDialog(dialog) {
            CustomConfirmDialogContent(
                title = title,
                message = message,
                isDestructive = isDestructive,
                positiveText = positiveText,
                negativeText = negativeText,
                iconRes = iconRes,
                iconTint = iconTint,
                onConfirm = {
                    onConfirm()
                    dialog.dismiss()
                },
                onDismiss = dialog::dismiss
            )
        }
    }

    fun showInfoDialog(
        context: Context,
        title: CharSequence,
        message: CharSequence,
        positiveText: CharSequence = context.getString(R.string.done_label)
    ): AlertDialog {
        val dialog = createTransparentDialog(context)
        return showComposeAlertDialog(dialog) {
            CustomConfirmDialogContent(
                title = title,
                message = message,
                isDestructive = false,
                positiveText = positiveText,
                negativeText = null,
                onConfirm = dialog::dismiss,
                onDismiss = dialog::dismiss
            )
        }
    }

    /**
     * Kept View-backed on [R.layout.dialog_custom_input] because external callers
     * (e.g. TaskTagPickerBottomSheet) look up [R.id.input_layout], [R.id.input_edit_text],
     * and [R.id.button_positive] on the returned [AlertDialog] for inline validation.
     */
    fun showInputDialog(
        context: Context,
        title: CharSequence,
        initialValue: String,
        message: CharSequence? = null,
        hint: CharSequence? = null,
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        positiveText: CharSequence = context.getString(android.R.string.ok),
        onConfirm: (String) -> Unit
    ): AlertDialog {
        val builder = MaterialAlertDialogBuilder(context, R.style.CustomTransparentDialogTheme)
        val dialog = builder.create()
        val dialogContext = dialog.context

        val view = LayoutInflater.from(dialogContext)
            .inflate(R.layout.dialog_custom_input, null)
        val dialogTitle   = view.findViewById<TextView>(R.id.dialog_title)
        val dialogMessage = view.findViewById<TextView>(R.id.dialog_message)
        val inputLayout = view.findViewById<TextInputLayout>(R.id.input_layout)
        val inputEditText = view.findViewById<TextInputEditText>(R.id.input_edit_text)
        val btnNegative   = view.findViewById<Button>(R.id.button_negative)
        val btnPositive   = view.findViewById<Button>(R.id.button_positive)

        dialogTitle.text = title
        if (message.isNullOrBlank()) {
            dialogMessage.visibility = View.GONE
        } else {
            dialogMessage.visibility = View.VISIBLE
            dialogMessage.text = message
        }
        inputLayout.hint = hint
        inputEditText.setText(initialValue)
        inputEditText.setSelection(initialValue.length)
        inputEditText.inputType = inputType
        inputEditText.imeOptions = EditorInfo.IME_ACTION_DONE

        btnNegative.text = context.getString(android.R.string.cancel)
        btnPositive.text = positiveText

        dialog.setView(view, 0, 0, 0, 0)

        btnNegative.setOnClickListener { dialog.dismiss() }
        btnPositive.setOnClickListener {
            onConfirm(inputEditText.text?.toString() ?: "")
            dialog.dismiss()
        }

        inputEditText.requestFocus()
        inputEditText.postDelayed({
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(inputEditText, InputMethodManager.SHOW_IMPLICIT)
        }, 150)

        dialog.show()
        styleDialogShell(dialog, view)
        styleText(dialogTitle, dialogMessage, btnNegative, btnPositive, null, isDestructive = false)
        styleTextInput(inputLayout, inputEditText)
        return dialog
    }

    fun showCredentialsDialog(
        context: Context,
        title: CharSequence,
        primaryHint: CharSequence,
        secondaryHint: CharSequence,
        initialPrimaryValue: String = "",
        positiveText: CharSequence = context.getString(android.R.string.ok),
        onConfirm: (String, String) -> Unit
    ): AlertDialog {
        val dialog = createTransparentDialog(context)
        val fields = LayoutInflater.from(dialog.context)
            .inflate(R.layout.dialog_custom_credentials, null)
        val primaryLayout = fields.findViewById<TextInputLayout>(R.id.primary_input_layout)
        val secondaryLayout = fields.findViewById<TextInputLayout>(R.id.secondary_input_layout)
        val primary = fields.findViewById<TextInputEditText>(R.id.primary_input_edit_text)
        val secondary = fields.findViewById<TextInputEditText>(R.id.secondary_input_edit_text)

        primaryLayout.hint = primaryHint
        secondaryLayout.hint = secondaryHint
        primary.setText(initialPrimaryValue)
        primary.setSelection(initialPrimaryValue.length)
        secondary.imeOptions = EditorInfo.IME_ACTION_DONE
        styleTextInput(primaryLayout, primary)
        styleTextInput(secondaryLayout, secondary)
        primary.doOnAttach {
            primary.requestFocus()
            primary.postDelayed({
                if (dialog.isShowing && primary.isFocused) {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(primary, InputMethodManager.SHOW_IMPLICIT)
                }
            }, 150)
        }

        return showComposeAlertDialog(dialog, supportsIme = true) {
            CustomCredentialsDialogContent(
                title = title,
                fields = fields,
                positiveText = positiveText,
                negativeText = context.getString(android.R.string.cancel),
                onConfirm = {
                    onConfirm(primary.text?.toString().orEmpty(), secondary.text?.toString().orEmpty())
                    dialog.dismiss()
                },
                onDismiss = dialog::dismiss
            )
        }
    }

    fun showSingleChoiceDialog(
        context: Context,
        title: CharSequence,
        options: List<String>,
        selectedIndex: Int,
        message: CharSequence? = null,
        neutralText: CharSequence? = null,
        onNeutral: (() -> Unit)? = null,
        selectionAccent: Int? = null,
        onSelect: (Int) -> Unit
    ): AlertDialog {
        val dialog = createTransparentDialog(context)
        val handleNeutral: (() -> Unit)? = if (!neutralText.isNullOrBlank() && onNeutral != null) {
            {
                onNeutral()
                dialog.dismiss()
            }
        } else {
            null
        }
        val choices = options.toList()
        return showComposeAlertDialog(dialog) {
            CustomSingleChoiceDialogContent(
                title = title,
                options = choices,
                selectedIndex = selectedIndex,
                message = message,
                neutralText = neutralText,
                negativeText = context.getString(android.R.string.cancel),
                onSelect = { index ->
                    onSelect(index)
                    dialog.dismiss()
                },
                onNeutral = handleNeutral,
                onDismiss = dialog::dismiss,
                selectionAccent = selectionAccent?.let { androidx.compose.ui.graphics.Color(it) }
            )
        }
    }

    fun showDatePickerDialog(
        context: Context,
        title: CharSequence,
        initialDate: LocalDate,
        positiveText: CharSequence = context.getString(android.R.string.ok),
        onDateChanged: ((LocalDate) -> Unit)? = null,
        onConfirm: (LocalDate) -> Unit
    ): AlertDialog {
        val dialog = MaterialAlertDialogBuilder(context, R.style.CustomTransparentDialogTheme).create()
        val picker = LayoutInflater.from(dialog.context).inflate(R.layout.dialog_custom_date_picker, null) as DatePicker
        picker.init(initialDate.year, initialDate.month - 1, initialDate.day) { _, year, month, day ->
            onDateChanged?.invoke(LocalDate(year, month + 1, day))
        }
        styleDatePickerHeader(picker, resolvePalette(dialog.context))
        dialog.showPlatformPicker(title, picker, positiveText) {
            onConfirm(LocalDate(picker.year, picker.month + 1, picker.dayOfMonth))
        }
        return dialog
    }

    @Suppress("DEPRECATION")
    fun showTimePickerDialog(
        context: Context,
        title: CharSequence,
        initialHour: Int,
        initialMinute: Int,
        is24Hour: Boolean,
        neutralText: CharSequence? = null,
        onNeutral: (() -> Unit)? = null,
        confirmationAccent: Int? = null,
        onConfirm: (hour: Int, minute: Int) -> Unit
    ): AlertDialog {
        val palette = resolvePalette(context)
        val styleRes = resolveTimePickerOverlay(confirmationAccent, palette.isDark, palette.isPureBlack)
        val dialog = MaterialAlertDialogBuilder(context, R.style.CustomTransparentDialogTheme).create()
        val themedContext = androidx.appcompat.view.ContextThemeWrapper(dialog.context, styleRes)
        val picker = LayoutInflater.from(themedContext)
            .inflate(R.layout.dialog_custom_time_picker, null) as android.widget.TimePicker
        picker.setIs24HourView(is24Hour)
        val startHour = if (initialHour >= 0) initialHour else 12
        val startMinute = if (initialMinute >= 0) initialMinute else 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            picker.hour = startHour
            picker.minute = startMinute
        } else {
            picker.currentHour = startHour
            picker.currentMinute = startMinute
        }
        setupTimePickerHeader(picker, confirmationAccent, palette)
        dialog.showPlatformTimePicker(
            title = title,
            picker = picker,
            initialHour = startHour,
            initialMinute = startMinute,
            is24Hour = is24Hour,
            positiveText = context.getString(android.R.string.ok),
            neutralText = neutralText,
            onNeutral = onNeutral,
            confirmationAccent = confirmationAccent
        ) { hour, minute ->
            onConfirm(hour, minute)
        }
        return dialog
    }

    private fun setupTimePickerHeader(
        picker: android.widget.TimePicker,
        confirmationAccent: Int?,
        palette: SettingsThemePalette
    ) {
        val headerId = picker.resources.getIdentifier("time_header", "id", "android")
        val headerView = if (headerId != 0) picker.findViewById<View>(headerId) else null
        val surfaceColor = when {
            palette.isPureBlack -> 0xFF1E2026.toInt()
            palette.isDark -> 0xFF2A2D35.toInt()
            else -> 0xFFF1F3F5.toInt()
        }
        if (headerView != null) {
            val radius = 12f * picker.resources.displayMetrics.density
            val bg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = radius
                setColor(surfaceColor)
            }
            headerView.background = bg
        }

        val accent = if (confirmationAccent != null && !isGreyColor(confirmationAccent)) {
            confirmationAccent
        } else {
            if (palette.isDark) 0xFFE0E0E0.toInt() else 0xFF424242.toInt()
        }
        val activeColor = ensureContrast(accent, surfaceColor, 3.5)

        applyRadialPickerColors(picker, surfaceColor, accent, palette)

        val hoursId = picker.resources.getIdentifier("hours", "id", "android")
        val minutesId = picker.resources.getIdentifier("minutes", "id", "android")
        val separatorId = picker.resources.getIdentifier("separator", "id", "android")
        val hoursView = if (hoursId != 0) picker.findViewById<TextView>(hoursId) else null
        val minutesView = if (minutesId != 0) picker.findViewById<TextView>(minutesId) else null
        val separatorView = if (separatorId != 0) picker.findViewById<TextView>(separatorId) else null

        val unselectedColor = when {
            palette.isPureBlack -> 0xFF80858E.toInt()
            palette.isDark -> 0xFF8E939B.toInt()
            else -> 0xFF70757A.toInt()
        }

        val states = arrayOf(
            intArrayOf(android.R.attr.state_activated),
            intArrayOf(android.R.attr.state_selected),
            intArrayOf()
        )
        val csl = ColorStateList(states, intArrayOf(activeColor, activeColor, unselectedColor))

        hoursView?.setTextColor(csl)
        minutesView?.setTextColor(csl)
        separatorView?.setTextColor(unselectedColor)

        if (hoursView != null && !hoursView.isActivated && (minutesView == null || !minutesView.isActivated)) {
            hoursView.isActivated = true
        }
    }

    internal fun getOnAccentColor(accentColor: Int): Int {
        val darkContrast = calculateContrast(0xFF121418.toInt(), accentColor)
        val whiteContrast = calculateContrast(0xFFFFFFFF.toInt(), accentColor)
        return if (darkContrast >= whiteContrast) 0xFF121418.toInt() else 0xFFFFFFFF.toInt()
    }

    private fun applyRadialPickerColors(
        picker: android.widget.TimePicker,
        backgroundColor: Int,
        selectorColor: Int,
        palette: SettingsThemePalette
    ) {
        val radialId = picker.resources.getIdentifier("radial_picker", "id", "android")
        val radialView = (if (radialId != 0) picker.findViewById<View>(radialId) else null) ?: return
        val onAccentColor = getOnAccentColor(selectorColor)
        val normalTextColor = if (palette.isDark) 0xFFE0E2E6.toInt() else 0xFF212529.toInt()
        val secondaryTextColor = if (palette.isDark) 0xFF9EADB5.toInt() else 0xFF5F6368.toInt()

        val activatedStates = arrayOf(
            intArrayOf(android.R.attr.state_enabled, android.R.attr.state_activated),
            intArrayOf(android.R.attr.state_activated),
            intArrayOf()
        )
        val outerCsl = ColorStateList(activatedStates, intArrayOf(onAccentColor, onAccentColor, normalTextColor))
        val innerCsl = ColorStateList(activatedStates, intArrayOf(onAccentColor, onAccentColor, secondaryTextColor))

        try {
            for (field in radialView.javaClass.declaredFields) {
                if (field.name == "mPaintBackground" && android.graphics.Paint::class.java.isAssignableFrom(field.type)) {
                    field.isAccessible = true
                    (field.get(radialView) as? android.graphics.Paint)?.color = backgroundColor
                } else if (field.name == "mPaint" && field.type.isArray &&
                    field.type.componentType?.let { android.graphics.Paint::class.java.isAssignableFrom(it) } == true
                ) {
                    field.isAccessible = true
                    val array = field.get(radialView) as? Array<*>
                    (array?.getOrNull(0) as? android.graphics.Paint)?.color = backgroundColor
                } else if (field.name == "mTextColor" && field.type.isArray &&
                    field.type.componentType?.let { ColorStateList::class.java.isAssignableFrom(it) } == true
                ) {
                    field.isAccessible = true
                    @Suppress("UNCHECKED_CAST")
                    val array = field.get(radialView) as? Array<ColorStateList>
                    if (array != null && array.size >= 3) {
                        array[0] = outerCsl
                        array[1] = outerCsl
                        array[2] = innerCsl
                    }
                } else if (field.name == "mSelectorDotColor" && field.type == Int::class.javaPrimitiveType) {
                    field.isAccessible = true
                    field.setInt(radialView, onAccentColor)
                }
            }
            radialView.invalidate()
        } catch (_: Throwable) {
            // Platform restricted reflection safely ignored; theme attribute numbersBackgroundColor handles it
        }
    }

    internal fun isGreyColor(color: Int): Boolean {
        val rgb = color and 0x00FFFFFF
        for (idx in 17..19) {
            if (rgb == org.isoron.uhabits.core.models.PaletteColor.LIGHT_PALETTE_RGB[idx] ||
                rgb == org.isoron.uhabits.core.models.PaletteColor.DARK_PALETTE_RGB[idx]) {
                return true
            }
        }
        val r = ((color shr 16) and 0xFF) / 255.0f
        val g = ((color shr 8) and 0xFF) / 255.0f
        val b = (color and 0xFF) / 255.0f
        val max = maxOf(r, maxOf(g, b))
        val min = minOf(r, minOf(g, b))
        val delta = max - min
        if (delta == 0f) return true
        val l = (max + min) / 2f
        val s = if (l <= 0.5f) delta / (max + min) else delta / (2f - max - min)
        return s < 0.12f
    }

    internal fun findClosestPresetIndex(color: Int, isDark: Boolean): Int {
        val rgb = color and 0x00FFFFFF
        for (i in 0..19) {
            if (rgb == org.isoron.uhabits.core.models.PaletteColor.LIGHT_PALETTE_RGB[i] ||
                rgb == org.isoron.uhabits.core.models.PaletteColor.DARK_PALETTE_RGB[i]) {
                return i
            }
        }
        val targetPalette = if (isDark) {
            org.isoron.uhabits.core.models.PaletteColor.DARK_PALETTE_RGB
        } else {
            org.isoron.uhabits.core.models.PaletteColor.LIGHT_PALETTE_RGB
        }
        val tr = (rgb shr 16) and 0xFF
        val tg = (rgb shr 8) and 0xFF
        val tb = rgb and 0xFF
        var bestIndex = 8
        var bestDist = Long.MAX_VALUE
        for (i in targetPalette.indices) {
            val pr = (targetPalette[i] shr 16) and 0xFF
            val pg = (targetPalette[i] shr 8) and 0xFF
            val pb = targetPalette[i] and 0xFF
            val dr = tr - pr
            val dg = tg - pg
            val db = tb - pb
            val dist = (dr * dr * 2 + dg * dg * 4 + db * db * 3).toLong()
            if (dist < bestDist) {
                bestDist = dist
                bestIndex = i
            }
        }
        return bestIndex
    }

    internal fun resolveTimePickerOverlay(
        color: Int?,
        isDark: Boolean,
        isPureBlack: Boolean = false
    ): Int {
        if (color == null) {
            return when {
                isPureBlack -> R.style.UHabitPlatformTimePickerOverlay_Amoled
                isDark -> R.style.UHabitPlatformTimePickerOverlay_Dark
                else -> R.style.UHabitPlatformTimePickerOverlay
            }
        }
        val preset = findClosestPresetIndex(color, isDark)
        return when {
            isPureBlack -> when (preset) {
                0 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset0
                1 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset1
                2 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset2
                3 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset3
                4 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset4
                5 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset5
                6 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset6
                7 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset7
                8 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset8
                9 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset9
                10 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset10
                11 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset11
                12 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset12
                13 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset13
                14 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset14
                15 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset15
                16 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset16
                17 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset17
                18 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset18
                19 -> R.style.UHabitPlatformTimePickerOverlay_Amoled_Preset19
                else -> R.style.UHabitPlatformTimePickerOverlay_Amoled
            }
            isDark -> when (preset) {
                0 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset0
                1 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset1
                2 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset2
                3 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset3
                4 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset4
                5 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset5
                6 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset6
                7 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset7
                8 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset8
                9 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset9
                10 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset10
                11 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset11
                12 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset12
                13 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset13
                14 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset14
                15 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset15
                16 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset16
                17 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset17
                18 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset18
                19 -> R.style.UHabitPlatformTimePickerOverlay_Dark_Preset19
                else -> R.style.UHabitPlatformTimePickerOverlay_Dark
            }
            else -> when (preset) {
                0 -> R.style.UHabitPlatformTimePickerOverlay_Preset0
                1 -> R.style.UHabitPlatformTimePickerOverlay_Preset1
                2 -> R.style.UHabitPlatformTimePickerOverlay_Preset2
                3 -> R.style.UHabitPlatformTimePickerOverlay_Preset3
                4 -> R.style.UHabitPlatformTimePickerOverlay_Preset4
                5 -> R.style.UHabitPlatformTimePickerOverlay_Preset5
                6 -> R.style.UHabitPlatformTimePickerOverlay_Preset6
                7 -> R.style.UHabitPlatformTimePickerOverlay_Preset7
                8 -> R.style.UHabitPlatformTimePickerOverlay_Preset8
                9 -> R.style.UHabitPlatformTimePickerOverlay_Preset9
                10 -> R.style.UHabitPlatformTimePickerOverlay_Preset10
                11 -> R.style.UHabitPlatformTimePickerOverlay_Preset11
                12 -> R.style.UHabitPlatformTimePickerOverlay_Preset12
                13 -> R.style.UHabitPlatformTimePickerOverlay_Preset13
                14 -> R.style.UHabitPlatformTimePickerOverlay_Preset14
                15 -> R.style.UHabitPlatformTimePickerOverlay_Preset15
                16 -> R.style.UHabitPlatformTimePickerOverlay_Preset16
                17 -> R.style.UHabitPlatformTimePickerOverlay_Preset17
                18 -> R.style.UHabitPlatformTimePickerOverlay_Preset18
                19 -> R.style.UHabitPlatformTimePickerOverlay_Preset19
                else -> R.style.UHabitPlatformTimePickerOverlay
            }
        }
    }

    internal fun calculateLuminance(color: Int): Double {
        fun channel(c: Int): Double {
            val sc = (c and 0xFF) / 255.0
            return if (sc <= 0.03928) sc / 12.92 else Math.pow((sc + 0.055) / 1.055, 2.4)
        }
        val r = channel(color shr 16)
        val g = channel(color shr 8)
        val b = channel(color)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    internal fun calculateContrast(foreground: Int, background: Int): Double {
        val l1 = calculateLuminance(foreground)
        val l2 = calculateLuminance(background)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    internal fun hslToRgb(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val m = l - c / 2f
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val (r1, g1, b1) = when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val ir = kotlin.math.round((r1 + m) * 255f).toInt().coerceIn(0, 255)
        val ig = kotlin.math.round((g1 + m) * 255f).toInt().coerceIn(0, 255)
        val ib = kotlin.math.round((b1 + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
    }

    internal fun ensureContrast(color: Int, surface: Int, minContrast: Double = 4.5): Int {
        val opaque = (color and 0x00FFFFFF) or (0xFF shl 24)
        val opaqueSurface = (surface and 0x00FFFFFF) or (0xFF shl 24)
        if (calculateContrast(opaque, opaqueSurface) >= minContrast) {
            return opaque
        }
        val r = ((opaque shr 16) and 0xFF) / 255.0f
        val g = ((opaque shr 8) and 0xFF) / 255.0f
        val b = (opaque and 0xFF) / 255.0f
        val max = maxOf(r, maxOf(g, b))
        val min = minOf(r, minOf(g, b))
        val delta = max - min
        var l = (max + min) / 2f
        val s = if (delta == 0f) 0f else if (l <= 0.5f) delta / (max + min) else delta / (2f - max - min)
        val h = when {
            delta == 0f -> 0f
            max == r -> (((g - b) / delta) % 6f) * 60f
            max == g -> (((b - r) / delta) + 2f) * 60f
            else -> (((r - g) / delta) + 4f) * 60f
        }.let { if (it < 0f) it + 360f else it }

        val isLightSurface = calculateLuminance(opaqueSurface) > 0.5

        for (i in 0..25) {
            if (isLightSurface) {
                l = (l - 0.03f).coerceAtLeast(0f)
            } else {
                l = (l + 0.03f).coerceAtMost(1f)
            }
            val adjusted = hslToRgb(h, s, l)
            if (calculateContrast(adjusted, opaqueSurface) >= minContrast) {
                return adjusted
            }
        }
        return if (isLightSurface) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }

    fun showSimpleListDialog(
        context: Context,
        title: CharSequence,
        items: List<CharSequence>,
        summaries: List<CharSequence>? = null,
        emptyStateMessage: CharSequence? = null,
        onSelect: (Int) -> Unit
    ): AlertDialog {
        val dialog = createTransparentDialog(context)
        val rows = resolveSimpleListRows(items, summaries)
        return showComposeAlertDialog(dialog) {
            CustomSimpleListDialogContent(
                title = title,
                rows = rows,
                emptyStateMessage = emptyStateMessage ?: context.getString(R.string.backup_restore_no_backups),
                negativeText = context.getString(android.R.string.cancel),
                onSelect = { index ->
                    onSelect(index)
                    dialog.dismiss()
                },
                onDismiss = dialog::dismiss
            )
        }
    }

    fun showCustomViewDialog(
        context: Context,
        title: CharSequence,
        contentView: View,
        isDestructive: Boolean = false,
        positiveText: CharSequence? = context.getString(android.R.string.ok),
        negativeText: CharSequence = context.getString(android.R.string.cancel),
        neutralText: CharSequence? = null,
        onNeutral: (() -> Unit)? = null,
        onConfirm: (() -> Unit)? = null
    ): AlertDialog {
        val builder = MaterialAlertDialogBuilder(context, R.style.CustomTransparentDialogTheme)
        val dialog = builder.create()
        val dialogContext = dialog.context

        val view = LayoutInflater.from(dialogContext)
            .inflate(R.layout.dialog_custom_view, null)
        val dialogTitle = view.findViewById<TextView>(R.id.dialog_title)
        val customContainer = view.findViewById<FrameLayout>(R.id.custom_container)
        val btnNeutral = view.findViewById<Button>(R.id.button_neutral)
        val btnNegative = view.findViewById<Button>(R.id.button_negative)
        val btnPositive = view.findViewById<Button>(R.id.button_positive)

        dialogTitle.text = title

        (contentView.parent as? ViewGroup)?.removeView(contentView)
        customContainer.addView(contentView)

        if (!neutralText.isNullOrBlank() && onNeutral != null) {
            btnNeutral.visibility = View.VISIBLE
            btnNeutral.text = neutralText
            btnNeutral.setOnClickListener {
                onNeutral()
                dialog.dismiss()
            }
        } else {
            btnNeutral.visibility = View.GONE
        }

        btnNegative.text = negativeText
        btnNegative.setOnClickListener { dialog.dismiss() }

        if (!positiveText.isNullOrBlank() && onConfirm != null) {
            btnPositive.visibility = View.VISIBLE
            btnPositive.text = positiveText
            btnPositive.setOnClickListener {
                onConfirm()
                dialog.dismiss()
            }
        } else {
            btnPositive.visibility = View.GONE
        }

        dialog.setView(view, 0, 0, 0, 0)
        dialog.show()

        styleDialogShell(dialog, view)
        styleText(dialogTitle, null, btnNegative, btnPositive, btnNeutral, isDestructive)
        styleCustomViewElements(contentView)

        return dialog
    }
}
