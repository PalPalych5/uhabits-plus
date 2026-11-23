/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.isoron.uhabits.activities.habits.list.views

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PointF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
import android.os.Build
import android.os.Build.VERSION.SDK_INT
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.findViewTreeCompositionContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp as composeDp
import androidx.compose.ui.unit.sp
import me.tatarka.inject.annotations.Inject
import org.isoron.platform.gui.toInt
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.getToday
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.icons.IconPack
import org.isoron.uhabits.activities.common.theme.MainTabsThemeBridge
import org.isoron.uhabits.activities.common.views.RingView
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.isoron.uhabits.core.containers.IconRef
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.ModelObservable
import org.isoron.uhabits.core.ui.screens.habits.list.ListHabitsBehavior
import org.isoron.uhabits.inject.ActivityContext
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.dp
import org.isoron.uhabits.utils.sres

@Inject
class HabitCardViewFactory(
    @ActivityContext val context: Context,
    private val checkmarkPanelFactory: CheckmarkPanelViewFactory,
    private val numberPanelFactory: NumberPanelViewFactory,
    private val behavior: ListHabitsBehavior,
    private val preferences: org.isoron.uhabits.core.preferences.Preferences
) {
    fun create() = HabitCardView(context, checkmarkPanelFactory, numberPanelFactory, behavior, preferences)
}

class HabitCardView(
    @ActivityContext context: Context,
    checkmarkPanelFactory: CheckmarkPanelViewFactory,
    numberPanelFactory: NumberPanelViewFactory,
    private val behavior: ListHabitsBehavior,
    private val preferences: org.isoron.uhabits.core.preferences.Preferences
) : FrameLayout(context),
    ModelObservable.Listener {
    private val palette get() = MainTabsThemeBridge.resolve(context)

    var buttonCount
        get() = checkmarkPanel.buttonCount
        set(value) {
            checkmarkPanel.buttonCount = value
            numberPanel.buttonCount = value
        }

    var dataOffset = 0
        set(value) {
            field = value
            checkmarkPanel.dataOffset = value
            numberPanel.dataOffset = value
        }

    var groupHeading: String? = null
        set(value) {
            field = value
            updateLabelContentDescription()
        }

    private var headingText by mutableStateOf("")
    private var headingColors by mutableStateOf<UHabitComposeColors?>(null)
    private var headingView: ComposeView? = null
    private var attachedTreeLifecycleOwner: LifecycleOwner? = null
    private var attachedTreeSavedStateOwner: SavedStateRegistryOwner? = null
    private var attachedCompositionContext: CompositionContext? = null
    private var hasTemporaryTreeLifecycleOwner = false
    private var hasTemporaryTreeSavedStateOwner = false
    private var hasTemporaryParentCompositionContext = false
    private var hasInstalledLocalComposeContext = false

    var composeGroupHeading: String? = null
        set(value) {
            field = value
            val gap = if (value == null) 0 else headingGap()
            (innerFrame.layoutParams as FrameLayout.LayoutParams).let {
                if (it.topMargin != gap) {
                    it.topMargin = gap
                    innerFrame.layoutParams = it
                }
            }
            if (value != null) {
                headingText = value
                headingColors = UHabitComposeColors.fromPalette(palette)
                if (headingView == null) {
                    val createdHeadingView = ComposeView(context).apply {
                        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
                        setOnTouchListener { _, _ -> true }
                        setContent {
                            val colors = headingColors ?: return@setContent
                            UHabitComposeTheme(colors) {
                                HabitSectionHeader(
                                    title = headingText,
                                    modifier = Modifier.fillMaxHeight(),
                                    colors = colors
                                )
                            }
                        }
                    }
                    // When RecyclerView rebinds an attached-scrap ViewHolder (isAttachedToWindow == true,
                    // parent == null), addView() attaches ComposeView + AndroidComposeView synchronously.
                    // Attach to the shared ancestor CompositionContext when available and also supply
                    // temporary ViewTree*Owners on HabitCardView strictly for the duration of addView().
                    var usedSharedParentContext = false
                    var appliedTemporaryOwners = false
                    if (isAttachedToWindow) {
                        val sharedParentContext = attachedCompositionContext ?: findViewTreeCompositionContext()
                        if (sharedParentContext != null) {
                            createdHeadingView.setParentCompositionContext(sharedParentContext)
                            hasTemporaryParentCompositionContext = true
                            usedSharedParentContext = true
                        }
                        appliedTemporaryOwners = applyTemporaryTreeOwners()
                    }
                    headingView = createdHeadingView
                    try {
                        this@HabitCardView.addView(
                            createdHeadingView,
                            FrameLayout.LayoutParams(MATCH_PARENT, gap, Gravity.TOP)
                        )
                        if (!usedSharedParentContext && appliedTemporaryOwners && this@HabitCardView.compositionContext != null) {
                            hasInstalledLocalComposeContext = true
                        }
                    } finally {
                        clearTemporaryTreeOwners()
                    }
                }
                headingView?.let { view ->
                    if (view.layoutParams.height != gap) {
                        view.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, gap, Gravity.TOP)
                    }
                }
            }
            headingView?.visibility = if (value == null) GONE else VISIBLE
        }

    private fun applyTemporaryTreeOwners(): Boolean {
        var applied = false
        if (findViewTreeLifecycleOwner() == null) {
            val owner = attachedTreeLifecycleOwner ?: findContextOwner<LifecycleOwner>()
            if (owner != null) {
                setViewTreeLifecycleOwner(owner)
                hasTemporaryTreeLifecycleOwner = true
                applied = true
            }
        }
        if (findViewTreeSavedStateRegistryOwner() == null) {
            val owner = attachedTreeSavedStateOwner ?: findContextOwner<SavedStateRegistryOwner>()
            if (owner != null) {
                setViewTreeSavedStateRegistryOwner(owner)
                hasTemporaryTreeSavedStateOwner = true
                applied = true
            }
        }
        return applied
    }

    private fun clearTemporaryTreeOwners() {
        if (hasTemporaryTreeLifecycleOwner) {
            setViewTreeLifecycleOwner(null)
            hasTemporaryTreeLifecycleOwner = false
        }
        if (hasTemporaryTreeSavedStateOwner) {
            setViewTreeSavedStateRegistryOwner(null)
            hasTemporaryTreeSavedStateOwner = false
        }
    }

    private inline fun <reified T> findContextOwner(): T? {
        var current: Context? = context
        while (current is android.content.ContextWrapper && current !is T) {
            current = current.baseContext
        }
        return current as? T
    }

    private fun headingGap(): Int {
        val paint = android.text.TextPaint().apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = 13f * resources.displayMetrics.scaledDensity
        }
        val height = paint.fontMetrics.let { it.descent - it.ascent }
        return maxOf(dp(28f), height + dp(12f)).toInt()
    }

    private fun updateLabelContentDescription() {
        val habitName = habit?.name.orEmpty()
        val heading = groupHeading
        label.contentDescription = if (!heading.isNullOrBlank()) {
            "$heading, $habitName"
        } else {
            habitName
        }
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        groupHeading?.let { heading ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                info.stateDescription = heading
            }
        }
    }

    var habit: Habit? = null
        set(newHabit) {
            if (isAttachedToWindow) {
                field?.observable?.removeListener(this)
                newHabit?.observable?.addListener(this)
            }
            field = newHabit
            updateLabelContentDescription()
            if (newHabit != null) copyAttributesFrom(newHabit)
        }

    var score
        get() = scoreRing.getPercentage().toDouble()
        set(value) {
            scoreRing.visibility = if (preferences.showScoreRings) VISIBLE else GONE
            scoreRing.setPercentage(value.toFloat())
            scoreRing.setPrecision(1.0f / 16)
        }

    var unit
        get() = numberPanel.units
        set(value) {
            numberPanel.units = value
        }

    var values
        get() = checkmarkPanel.values
        set(values) {
            checkmarkPanel.values = values
            val goal = habit?.goalAt(org.isoron.platform.time.getToday())
            if (goal != null) {
                numberPanel.units = goal.unit
                numberPanel.targetType = goal.targetType
                numberPanel.threshold = goal.targetValue / goal.frequency.denominator
            }
            numberPanel.values = values.map { it / 1000.0 }.toDoubleArray()
        }

    var threshold: Double
        get() = numberPanel.threshold
        set(value) {
            numberPanel.threshold = value
        }

    var notes
        get() = checkmarkPanel.notes
        set(values) {
            checkmarkPanel.notes = values
            numberPanel.notes = values
        }

    var effectiveSnapshot: org.isoron.uhabits.core.models.projection.EffectiveHabitReadSnapshot?
        get() = numberPanel.effectiveSnapshot
        set(value) { numberPanel.effectiveSnapshot = value }

    /** Entry-only publication leaves card identity, grouping, goals and styling intact. */
    fun bindEntryData(
        score: Double,
        values: IntArray,
        notes: Array<String>,
        snapshot: org.isoron.uhabits.core.models.projection.EffectiveHabitReadSnapshot?
    ) {
        this.score = score
        checkmarkPanel.values = values
        checkmarkPanel.notes = notes
        if (habit?.isNumerical == true) {
            val goal = habit?.goalAt(org.isoron.platform.time.getToday())
            if (goal != null) {
                numberPanel.units = goal.unit
                numberPanel.targetType = goal.targetType
                numberPanel.threshold = goal.targetValue / goal.frequency.denominator
            }
            numberPanel.values = values.map { it / 1000.0 }.toDoubleArray()
            numberPanel.notes = notes
            effectiveSnapshot = snapshot
            if (numberPanel.visibility != VISIBLE) {
                numberPanel.visibility = VISIBLE
                checkmarkPanel.visibility = GONE
            }
        } else {
            if (checkmarkPanel.visibility != VISIBLE) {
                checkmarkPanel.visibility = VISIBLE
                numberPanel.visibility = GONE
            }
        }
    }

    var checkmarkPanel: CheckmarkPanelView
    private var numberPanel: NumberPanelView
    private var innerFrame: LinearLayout
    private var label: TextView
    private var scoreRing: RingView
    private var iconTile: FrameLayout
    private var iconImageView: ImageView
    private var iconEmojiView: TextView
    private var bottomDivider: View

    var iconRef: IconRef? = null
        set(value) {
            field = value
            updateIconTile()
        }

    private var currentToggleTaskId = 0

    init {
        id = R.id.habitCard
        scoreRing = RingView(context).apply {
            val thickness = dp(3f)
            val margin = dp(8f).toInt()
            val ringSize = dp(15f).toInt()
            layoutParams = LinearLayout.LayoutParams(ringSize, ringSize).apply {
                setMargins(margin, 0, margin, 0)
                gravity = Gravity.CENTER
            }
            setThickness(thickness)
            setIsTransparencyEnabled(true)
        }

        val tileSize = dp(24f).toInt()
        val tileMargin = dp(6f).toInt()
        iconTile = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(tileSize, tileSize).apply {
                setMargins(dp(2f).toInt(), 0, tileMargin, 0)
                gravity = Gravity.CENTER_VERTICAL
            }
            visibility = GONE
        }
        iconImageView = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(16f).toInt(), dp(16f).toInt(), Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        iconEmojiView = TextView(context).apply {
            layoutParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER)
            textSize = 14f
        }
        iconTile.addView(iconImageView)
        iconTile.addView(iconEmojiView)

        label = TextView(context).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            setLineSpacing(0f, 0.95f)
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            if (SDK_INT >= Build.VERSION_CODES.Q) {
                breakStrategy = BREAK_STRATEGY_BALANCED
            }
        }

        checkmarkPanel = checkmarkPanelFactory.create().apply {
            onToggleTraced = { date, value, notes, trace ->
                triggerRipple(date)
                val location = getAbsoluteButtonLocation(date)
                habit?.let { behavior.onToggleTraced(it, date, value, notes, location.x, location.y, trace) }
            }
            onToggle = { date, value, notes ->
                triggerRipple(date)
                val location = getAbsoluteButtonLocation(date)
                habit?.let {
                    behavior.onToggle(
                        it,
                        date,
                        value,
                        notes,
                        location.x,
                        location.y
                    )
                }
            }
            onEdit = { date ->
                triggerRipple(date)
                val location = getAbsoluteButtonLocation(date)
                habit?.let { behavior.onEdit(it, date, location.x, location.y) }
            }
        }

        numberPanel = numberPanelFactory.create().apply {
            visibility = GONE
            onEdit = { date ->
                triggerRipple(date)
                val location = getAbsoluteButtonLocation(date)
                habit?.let { behavior.onEdit(it, date, location.x, location.y) }
            }
        }

        innerFrame = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            elevation = dp(1f)

            addView(scoreRing)
            addView(iconTile)
            addView(label)
            addView(checkmarkPanel)
            addView(numberPanel)

            setOnTouchListener { v, event ->
                v.background?.setHotspot(event.x, event.y)
                false
            }
        }

        clipToPadding = false
        layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        bottomDivider = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                MATCH_PARENT,
                dp(1f).toInt().coerceAtLeast(1),
                Gravity.BOTTOM
            )
            visibility = GONE
        }
        addView(bottomDivider)
        addView(innerFrame)
        updateBackground(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        HabitFrameTiming.measure("habit.card.measure", this) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onModelChange() {
        Handler(Looper.getMainLooper()).post {
            habit?.let { copyAttributesFrom(it) }
        }
    }

    override fun setSelected(isSelected: Boolean) {
        super.setSelected(isSelected)
        updateBackground(isSelected)
    }

    fun triggerRipple(date: LocalDate) {
        val location = getRelativeButtonLocation(date)
        triggerRipple(location.x, location.y)
    }

    private fun getRelativeButtonLocation(date: LocalDate): PointF {
        val today = getToday()
        val offset = date.daysUntil(today) - dataOffset
        val panel = when (habit!!.isNumerical) {
            true -> numberPanel
            false -> checkmarkPanel
        }
        val button = panel.buttons[offset]
        val y = button.height / 2.0f
        val x = panel.x + button.x + (button.width / 2).toFloat()
        return PointF(x, y)
    }

    private fun getAbsoluteButtonLocation(date: LocalDate): PointF {
        val containerLocation = IntArray(2)
        this.getLocationInWindow(containerLocation)
        val relButtonLocation = getRelativeButtonLocation(date)
        val windowInsets = rootWindowInsets
        val xInset = windowInsets?.displayCutout?.safeInsetLeft ?: 0
        val yInset = if (SDK_INT <= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            windowInsets?.systemWindowInsetTop ?: 0
        } else {
            0
        }
        return PointF(
            containerLocation[0].toFloat() + relButtonLocation.x - xInset,
            containerLocation[1].toFloat() + innerFrame.top + relButtonLocation.y - yInset
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        habit?.observable?.addListener(this)
        if (parent != null) {
            attachedTreeLifecycleOwner = findViewTreeLifecycleOwner()
            attachedTreeSavedStateOwner = findViewTreeSavedStateRegistryOwner()
            attachedCompositionContext = findViewTreeCompositionContext()
            clearTemporaryTreeOwners()
            if (hasTemporaryParentCompositionContext) {
                headingView?.setParentCompositionContext(null)
                hasTemporaryParentCompositionContext = false
            }
        }
    }

    override fun onDetachedFromWindow() {
        habit?.observable?.removeListener(this)
        attachedTreeLifecycleOwner = null
        attachedTreeSavedStateOwner = null
        attachedCompositionContext = null
        super.onDetachedFromWindow()
        clearTemporaryTreeOwners()
        if (hasTemporaryParentCompositionContext) {
            headingView?.setParentCompositionContext(null)
            hasTemporaryParentCompositionContext = false
        }
        if (hasInstalledLocalComposeContext) {
            headingView?.disposeComposition()
            compositionContext = null
            hasInstalledLocalComposeContext = false
        }
    }

    private fun copyAttributesFrom(h: Habit) {
        if (headingView != null) headingColors = UHabitComposeColors.fromPalette(palette)
        fun getActiveColor(habit: Habit): Int {
            return currentTheme().color(habit.color).toInt()
        }

        val c = getActiveColor(h)
        label.apply {
            text = h.name
            setTextColor(c)
        }
        scoreRing.apply {
            setColor(c)
        }
        checkmarkPanel.apply {
            color = c
            visibility = when (h.isNumerical) {
                true -> View.GONE
                false -> View.VISIBLE
            }
        }
        numberPanel.apply {
            habit = h
            val goal = h.goalAt(org.isoron.platform.time.getToday())
            color = c
            units = goal.unit
            targetType = goal.targetType
            threshold = goal.targetValue
            visibility = when (h.isNumerical) {
                true -> View.VISIBLE
                false -> View.GONE
            }
        }
        updateBackground(isSelected)
        updateIconTile()
        updateLabelContentDescription()
    }

    private fun updateIconTile() {
        val h = habit
        val activeColor = h?.let { currentTheme().color(it.color).toInt() } ?: palette.accent
        val ref = iconRef
        val showRings = preferences.showScoreRings
        scoreRing.visibility = if (showRings) VISIBLE else GONE
        val showIcon = preferences.showHabitIcons && ref != null && ref !is IconRef.None

        if (!showIcon) {
            iconTile.visibility = GONE
            val labelStartMargin = if (showRings) 0 else dp(14f).toInt()
            (label.layoutParams as? LinearLayout.LayoutParams)?.let {
                if (it.leftMargin != labelStartMargin) {
                    it.leftMargin = labelStartMargin
                    label.layoutParams = it
                }
            }
            return
        }

        val tileStartMargin = if (showRings) dp(2f).toInt() else dp(12f).toInt()
        (iconTile.layoutParams as? LinearLayout.LayoutParams)?.let {
            if (it.leftMargin != tileStartMargin) {
                it.leftMargin = tileStartMargin
                iconTile.layoutParams = it
            }
        }
        (label.layoutParams as? LinearLayout.LayoutParams)?.let {
            if (it.leftMargin != 0) {
                it.leftMargin = 0
                label.layoutParams = it
            }
        }

        iconTile.background = GradientDrawable().apply {
            setColor(MainTabsThemeBridge.withAlpha(activeColor, 0.14f))
            cornerRadius = dp(6f)
        }
        when (ref) {
            is IconRef.Vector -> {
                iconTile.visibility = VISIBLE
                iconImageView.visibility = VISIBLE
                iconEmojiView.visibility = GONE
                val res = IconPack.getDrawableRes(ref.key, IconPack.DEFAULT_HABIT_ICON_RES)
                iconImageView.setImageDrawable(AppCompatResources.getDrawable(context, res))
                iconImageView.setColorFilter(activeColor)
            }
            is IconRef.Emoji -> {
                iconTile.visibility = VISIBLE
                iconImageView.visibility = GONE
                iconEmojiView.visibility = VISIBLE
                iconEmojiView.text = ref.value
            }
            IconRef.None, null -> {
                iconTile.visibility = GONE
            }
        }
    }

    private fun triggerRipple(x: Float, y: Float) {
        val background = innerFrame.background
        background.setHotspot(x, y)
        background.state = intArrayOf(
            android.R.attr.state_pressed,
            android.R.attr.state_enabled
        )
        Handler().postDelayed({ background.state = intArrayOf() }, 25)
    }

    private fun updateBackground(isSelected: Boolean) {
        val isClassic = preferences.isClassicSectionLayout
        val showBorders = preferences.showHabitCardBorders
        val isAmoled = palette.isPureBlack

        if (isClassic) {
            bottomDivider.visibility = if (showBorders) VISIBLE else GONE
            val dividerColor = when {
                isAmoled -> 0xFF1C2028.toInt()
                palette.isDark -> ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), (255 * 0.08f).toInt())
                else -> ColorUtils.setAlphaComponent(0xFF000000.toInt(), (255 * 0.08f).toInt())
            }
            bottomDivider.setBackgroundColor(dividerColor)

            val fill = when {
                isSelected -> MainTabsThemeBridge.withAlpha(palette.accent, 0.16f)
                isAmoled -> android.graphics.Color.BLACK
                else -> palette.surface
            }
            val contentDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(fill)
                if (isSelected) {
                    setStroke(dp(1.5f).toInt().coerceAtLeast(1), palette.accent)
                }
            }
            val maskDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFFFFFFFF.toInt())
            }
            innerFrame.background = RippleDrawable(
                ColorStateList.valueOf(MainTabsThemeBridge.withAlpha(palette.onSurfaceVariant, 0.12f)),
                contentDrawable,
                maskDrawable
            )
            innerFrame.elevation = 0f
            setPadding(0, 0, 0, 0)
            return
        }

        bottomDivider.visibility = GONE
        val fill = when {
            isSelected -> MainTabsThemeBridge.withAlpha(palette.accent, 0.16f)
            !showBorders -> android.graphics.Color.TRANSPARENT
            isAmoled -> 0xFF0C0E12.toInt()
            else -> palette.surface
        }
        val stroke = when {
            isSelected -> palette.accent
            isAmoled -> 0xFF1C2028.toInt()
            else -> palette.border
        }
        val radius = dp(preferences.habitsCardCornerRadius.toFloat().coerceAtLeast(0f))
        val strokeWidth = dp(if (isSelected) 1.5f else 1f).toInt().coerceAtLeast(1)
        val contentDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fill)
            if (isSelected || showBorders) {
                setStroke(strokeWidth, stroke)
            }
        }
        val maskDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(0xFFFFFFFF.toInt())
        }
        innerFrame.background = RippleDrawable(
            ColorStateList.valueOf(MainTabsThemeBridge.withAlpha(palette.onSurfaceVariant, 0.12f)),
            contentDrawable,
            maskDrawable
        )
        innerFrame.elevation = if (isSelected || (showBorders && !isAmoled)) dp(1f) else 0f

        val marginH = dp(if (showBorders) 4f else 2f).toInt()
        val marginB = dp(if (showBorders) 3f else 2f).toInt()
        setPadding(marginH, 0, marginH, marginB)
    }

    companion object {
        fun (() -> Unit).delay(delayInMillis: Long) {
            Handler(Looper.getMainLooper()).postDelayed(this, delayInMillis)
        }
    }
}
