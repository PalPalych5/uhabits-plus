/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import android.app.Dialog
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.theme.MainTabsThemeBridge
import org.isoron.uhabits.compose.LocalUHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.isoron.uhabits.compose.UHabitElevationAndBorders
import org.isoron.uhabits.core.containers.IconRef

private const val CATEGORY_RECENTS = "RECENTS"

/**
 * Reusable BottomSheetDialogFragment hosting the canonical Compose icon picker [UHabitIconPickerContent].
 *
 * Fully lifecycle-safe: restores selection, preview color, and request key across configuration
 * changes and process restoration.
 */
open class UHabitIconPickerBottomSheet : BottomSheetDialogFragment() {

    var onIconSelected: ((IconRef) -> Unit)? = null
    var previewColor: Int = AndroidColor.parseColor("#4A90E2")
    var initialIconRef: IconRef = IconRef.None
    var requestKey: String? = null
    var initialSearchQuery: String = ""
    var initialTab: Int = 0

    companion object {
        const val TAG = "UHabitIconPickerBottomSheet"
        const val ARG_PREVIEW_COLOR = "arg_preview_color"
        const val ARG_INITIAL_ICON = "arg_initial_icon"
        const val ARG_REQUEST_KEY = "arg_request_key"
        const val ARG_INITIAL_SEARCH_QUERY = "arg_initial_search_query"
        const val ARG_INITIAL_TAB = "arg_initial_tab"
        const val RESULT_ICON = "result_icon"

        fun newInstance(
            initialIconRef: IconRef = IconRef.None,
            previewColor: Int = AndroidColor.parseColor("#4A90E2"),
            requestKey: String? = null,
            initialSearchQuery: String = "",
            initialTab: Int = 0
        ): UHabitIconPickerBottomSheet {
            return UHabitIconPickerBottomSheet().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PREVIEW_COLOR, previewColor)
                    putString(ARG_INITIAL_ICON, IconRef.toStorageString(initialIconRef))
                    if (requestKey != null) putString(ARG_REQUEST_KEY, requestKey)
                    if (initialSearchQuery.isNotEmpty()) putString(ARG_INITIAL_SEARCH_QUERY, initialSearchQuery)
                    if (initialTab != 0) putInt(ARG_INITIAL_TAB, initialTab)
                }
                this.initialIconRef = initialIconRef
                this.previewColor = previewColor
                this.requestKey = requestKey
                this.initialSearchQuery = initialSearchQuery
                this.initialTab = initialTab
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bundle = savedInstanceState ?: arguments
        if (bundle != null) {
            previewColor = bundle.getInt(ARG_PREVIEW_COLOR, previewColor)
            bundle.getString(ARG_INITIAL_ICON)?.let {
                initialIconRef = IconRef.fromString(it)
            }
            requestKey = bundle.getString(ARG_REQUEST_KEY, requestKey)
            initialSearchQuery = bundle.getString(ARG_INITIAL_SEARCH_QUERY, initialSearchQuery)
            initialTab = bundle.getInt(ARG_INITIAL_TAB, initialTab)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(ARG_PREVIEW_COLOR, previewColor)
        outState.putString(ARG_INITIAL_ICON, IconRef.toStorageString(initialIconRef))
        requestKey?.let { outState.putString(ARG_REQUEST_KEY, it) }
        if (initialSearchQuery.isNotEmpty()) outState.putString(ARG_INITIAL_SEARCH_QUERY, initialSearchQuery)
        if (initialTab != 0) outState.putInt(ARG_INITIAL_TAB, initialTab)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(AndroidColor.TRANSPARENT)
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val context = requireContext()
        val palette = MainTabsThemeBridge.resolve(context)
        val colors = UHabitComposeColors.fromPalette(palette)

        return ComposeView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                UHabitComposeTheme(colors = colors) {
                    UHabitIconPickerContent(
                        selectedIcon = initialIconRef,
                        tintColor = previewColor,
                        showHeader = true,
                        isBottomSheetPresentation = true,
                        showDefaultFolderBar = true,
                        initialSearchQuery = initialSearchQuery,
                        initialTab = initialTab,
                        onIconSelected = { picked ->
                            initialIconRef = picked
                            onIconSelected?.invoke(picked)
                            requestKey?.let { key ->
                                parentFragmentManager.setFragmentResult(key, Bundle().apply {
                                    putString(RESULT_ICON, IconRef.toStorageString(picked))
                                })
                            }
                            dismiss()
                        },
                        onDismiss = { dismiss() }
                    )
                }
            }
        }
    }
}

/**
 * Canonical Jetpack Compose Icon & Emoji Picker Content (Minimal & Refined).
 *
 * Supports both modal bottom-sheet presentation and embedded dialog presentation without
 * creating duplicate backgrounds, nested scroll boundaries, or conflicting window insets.
 */
@Composable
fun UHabitIconPickerContent(
    selectedIcon: IconRef,
    tintColor: Int,
    onIconSelected: (IconRef) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    showHeader: Boolean = true,
    isBottomSheetPresentation: Boolean = false,
    showDefaultFolderBar: Boolean = true,
    initialSearchQuery: String = "",
    initialTab: Int = 0
) {
    val colors = LocalUHabitComposeColors.current
    val context = LocalContext.current
    val isRuLocale = remember(context) {
        val locales = context.resources.configuration.locales
        !locales.isEmpty && locales[0].language.equals("ru", ignoreCase = true)
    }
    val prefs = remember(context) { context.getSharedPreferences("icon_picker_prefs", Context.MODE_PRIVATE) }

    val defaultTab = when {
        selectedIcon is IconRef.Emoji -> 1
        initialTab != 0 -> initialTab
        else -> 0
    }
    var currentTab by rememberSaveable { mutableIntStateOf(defaultTab) } // 0 = Icons, 1 = Emoji
    var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
    var selectedCategoryKey by rememberSaveable { mutableStateOf(IconCategory.ALL.name) }

    var recentKeys by remember {
        mutableStateOf(
            prefs.getString("recent_icons", "").orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        )
    }

    val legacySelectedEntry = remember(selectedIcon) {
        if (selectedIcon is IconRef.Vector && !IconPack.isInPrimaryCatalog(selectedIcon.key)) {
            IconPack.getIcon(selectedIcon.key)
        } else {
            null
        }
    }

    val isSearching = searchQuery.trim().isNotEmpty()

    val filteredIcons = remember(searchQuery, selectedCategoryKey, recentKeys, legacySelectedEntry) {
        val query = searchQuery.trim()
        when {
            query.isNotEmpty() -> IconPack.search(query)
            selectedCategoryKey == CATEGORY_RECENTS -> recentKeys.mapNotNull { IconPack.getIcon(it) }
            selectedCategoryKey == IconCategory.ALL.name -> {
                val base = IconPack.CATALOG_ICONS
                if (legacySelectedEntry != null) listOf(legacySelectedEntry) + base else base
            }
            else -> {
                val cat = try {
                    IconCategory.valueOf(selectedCategoryKey)
                } catch (_: Throwable) {
                    IconCategory.ALL
                }
                IconPack.getCuratedIconsForCategory(cat)
            }
        }
    }

    val filteredEmojis = remember(searchQuery) {
        EmojiCatalogData.search(searchQuery.trim())
    }

    val cellCornerRadius = colors.cardCornerRadiusDp.coerceIn(6, 14).dp
    val cellShape = RoundedCornerShape(cellCornerRadius)
    val accentColor = Color(tintColor)

    val rootModifier = if (isBottomSheetPresentation) {
        val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.dialogSurfaceColor)
            .let { mod ->
                if (colors.isPureBlack) {
                    mod.border(
                        width = UHabitElevationAndBorders.hairlineBorderWidth,
                        color = colors.dialogBorderColor,
                        shape = shape
                    )
                } else {
                    mod
                }
            }
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(16.dp)
    }

    Column(modifier = rootModifier) {
        // Drag Handle (only when presented as modal bottom sheet)
        if (isBottomSheetPresentation) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(colors.secondary).copy(alpha = 0.35f))
                    .align(Alignment.CenterHorizontally)
            )
        }

        // Header Row: Adaptive layout so title is never truncated on 320dp / 200% font scale
        if (showHeader) {
            val isCompactHeader = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360 ||
                androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
            val showReset = showDefaultFolderBar && selectedIcon !is IconRef.None

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = stringResource(R.string.icon_picker_title),
                        style = TextStyle(
                            color = Color(colors.foreground),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (showReset && !isCompactHeader) {
                            ResetIconButton(colors = colors, onReset = { onIconSelected(IconRef.None) })
                        }

                        if (onDismiss != null) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { onDismiss() },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_tabler_x),
                                    contentDescription = stringResource(R.string.icon_picker_close_desc),
                                    colorFilter = ColorFilter.tint(Color(colors.secondary)),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (showReset && isCompactHeader) {
                    Spacer(Modifier.height(6.dp))
                    ResetIconButton(colors = colors, onReset = { onIconSelected(IconRef.None) })
                }
            }
        }

        // Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(colors.foreground).copy(alpha = 0.05f))
                .border(1.dp, Color(colors.divider), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ic_tabler_search),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color(colors.secondary)),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            val searchDesc = stringResource(R.string.icon_picker_search_desc)
            val searchHint = stringResource(
                if (currentTab == 0) R.string.icon_picker_search_hint else R.string.icon_picker_search_emoji_hint
            )
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        testTag = "icon_picker_search"
                        contentDescription = searchDesc
                    },
                textStyle = TextStyle(color = Color(colors.foreground), fontSize = 14.sp),
                singleLine = true,
                cursorBrush = SolidColor(Color(colors.accent)),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            BasicText(
                                text = searchHint,
                                style = TextStyle(color = Color(colors.secondary).copy(alpha = 0.7f), fontSize = 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                }
            )
            if (searchQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { searchQuery = "" }
                        .semantics { testTag = "icon_picker_clear_search" },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_tabler_x),
                        contentDescription = stringResource(R.string.icon_picker_clear_search_desc),
                        colorFilter = ColorFilter.tint(Color(colors.secondary)),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Segmented Switcher: [ Иконки | Emoji ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(colors.foreground).copy(alpha = 0.06f))
                .padding(2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val activeTabShape = RoundedCornerShape(16.dp)
            val activeTabBorder = if (colors.isPureBlack) {
                Modifier.border(1.dp, colors.dialogBorderColor, activeTabShape)
            } else {
                Modifier.border(1.dp, Color(colors.foreground).copy(alpha = 0.08f), activeTabShape)
            }

            PickerModeTab(
                label = stringResource(R.string.icon_picker_tab_icons),
                isSelected = currentTab == 0,
                activeTabShape = activeTabShape,
                activeTabBorder = activeTabBorder,
                colors = colors,
                testTagName = "icon_picker_tab_icons",
                modifier = Modifier.weight(1f),
                onClick = { currentTab = 0 }
            )
            PickerModeTab(
                label = stringResource(R.string.icon_picker_tab_emoji),
                isSelected = currentTab == 1,
                activeTabShape = activeTabShape,
                activeTabBorder = activeTabBorder,
                colors = colors,
                testTagName = "icon_picker_tab_emoji",
                modifier = Modifier.weight(1f),
                onClick = { currentTab = 1 }
            )
        }

        // Compact Category Filter Chips (Icons tab only, hidden during active search)
        if (currentTab == 0 && !isSearching) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CategoryChip(
                    label = if (isRuLocale) IconCategory.ALL.titleRu else IconCategory.ALL.titleEn,
                    isSelected = selectedCategoryKey == IconCategory.ALL.name,
                    accentColor = accentColor,
                    colors = colors,
                    testTagName = "icon_cat_ALL",
                    onClick = { selectedCategoryKey = IconCategory.ALL.name }
                )
                if (recentKeys.isNotEmpty()) {
                    CategoryChip(
                        label = stringResource(R.string.icon_picker_recents),
                        isSelected = selectedCategoryKey == CATEGORY_RECENTS,
                        accentColor = accentColor,
                        colors = colors,
                        testTagName = "icon_cat_RECENTS",
                        onClick = { selectedCategoryKey = CATEGORY_RECENTS }
                    )
                }
                for (cat in IconCategory.PICKER_CATEGORIES) {
                    if (cat == IconCategory.ALL) continue
                    CategoryChip(
                        label = if (isRuLocale) cat.titleRu else cat.titleEn,
                        isSelected = selectedCategoryKey == cat.name,
                        accentColor = accentColor,
                        colors = colors,
                        testTagName = "icon_cat_${cat.name}",
                        onClick = { selectedCategoryKey = cat.name }
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Content Area: Grid of Icons or Emojis
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
        ) {
            if (currentTab == 0) {
                if (filteredIcons.isEmpty()) {
                    PickerEmptyState(
                        message = stringResource(
                            if (isSearching) R.string.icon_picker_empty_search else R.string.icon_picker_empty_recents
                        ),
                        showClearAction = isSearching,
                        colors = colors,
                        onClear = { searchQuery = "" }
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 52.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredIcons, key = { it.key }) { entry ->
                            val isSelected = selectedIcon is IconRef.Vector &&
                                (selectedIcon.key == entry.key || (entry.legacyKey != null && selectedIcon.key == entry.legacyKey))
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(cellShape)
                                    .background(
                                        if (isSelected) accentColor.copy(alpha = 0.16f)
                                        else Color(colors.foreground).copy(alpha = 0.04f)
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accentColor else Color(colors.divider),
                                        shape = cellShape
                                    )
                                    .clickable(role = Role.Button) {
                                        recentKeys = (listOf(entry.key) + recentKeys.filter { it != entry.key }).take(15)
                                        prefs.edit().putString("recent_icons", recentKeys.joinToString(",")).apply()
                                        onIconSelected(IconRef.Vector(entry.key))
                                    }
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = if (isRuLocale) entry.labelRu else entry.labelEn
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(entry.drawableRes),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(
                                        if (isSelected) accentColor else Color(colors.foreground)
                                    ),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // EMOJI Tab: AndroidX EmojiPickerView when not searching, ranked search grid when searching
                if (!isSearching) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            EmojiPickerView(ctx).apply {
                                emojiGridColumns = 9
                                setOnEmojiPickedListener { item ->
                                    recordRecentEmoji(ctx, item.emoji)
                                    onIconSelected(IconRef.Emoji(item.emoji))
                                }
                                post {
                                    val headerRv = findViewById<androidx.recyclerview.widget.RecyclerView>(androidx.emoji2.emojipicker.R.id.emoji_picker_header)
                                    val bodyRv = findViewById<androidx.recyclerview.widget.RecyclerView>(androidx.emoji2.emojipicker.R.id.emoji_picker_body)
                                    headerRv?.isNestedScrollingEnabled = false
                                    bodyRv?.isNestedScrollingEnabled = true
                                    bodyRv?.addOnItemTouchListener(object : androidx.recyclerview.widget.RecyclerView.SimpleOnItemTouchListener() {
                                        override fun onInterceptTouchEvent(rv: androidx.recyclerview.widget.RecyclerView, e: android.view.MotionEvent): Boolean {
                                            if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                                                rv.parent?.requestDisallowInterceptTouchEvent(true)
                                            }
                                            return false
                                        }
                                    })
                                    val emojiPrefs = ctx.getSharedPreferences("androidx.emoji2.emojipicker.preferences", Context.MODE_PRIVATE)
                                    val hasRecentEmoji = !emojiPrefs.getString("pref_key_recent_emoji", null).isNullOrEmpty()
                                    if (!hasRecentEmoji) {
                                        headerRv?.findViewHolderForAdapterPosition(1)?.itemView?.performClick()
                                            ?: bodyRv?.scrollToPosition(1)
                                    }
                                }
                            }
                        }
                    )
                } else if (filteredEmojis.isEmpty()) {
                    PickerEmptyState(
                        message = stringResource(R.string.icon_picker_empty_search),
                        showClearAction = true,
                        colors = colors,
                        onClear = { searchQuery = "" }
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(48.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredEmojis) { emoji ->
                            val isSelected = selectedIcon is IconRef.Emoji && selectedIcon.value == emoji
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(cellShape)
                                    .background(
                                        if (isSelected) accentColor.copy(alpha = 0.16f)
                                        else Color(colors.foreground).copy(alpha = 0.04f)
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accentColor else Color(colors.divider),
                                        shape = cellShape
                                    )
                                    .clickable(role = Role.Button) {
                                        recordRecentEmoji(context, emoji)
                                        onIconSelected(IconRef.Emoji(emoji))
                                    }
                                    .semantics { selected = isSelected },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = emoji,
                                    style = TextStyle(fontSize = 22.sp, textAlign = TextAlign.Center)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResetIconButton(
    colors: UHabitComposeColors,
    onReset: () -> Unit
) {
    val resetDesc = stringResource(R.string.icon_picker_reset_desc)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(colors.foreground).copy(alpha = 0.06f))
            .clickable(role = Role.Button, onClick = onReset)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics {
                testTag = "icon_picker_reset"
                contentDescription = resetDesc
            }
    ) {
        BasicText(
            text = stringResource(R.string.icon_picker_reset),
            style = TextStyle(
                color = Color(colors.secondary),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun PickerModeTab(
    label: String,
    isSelected: Boolean,
    activeTabShape: RoundedCornerShape,
    activeTabBorder: Modifier,
    colors: UHabitComposeColors,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(activeTabShape)
            .then(if (isSelected) Modifier.background(Color(colors.surface)).then(activeTabBorder) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                testTag = testTagName
                selected = isSelected
            },
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (isSelected) Color(colors.foreground) else Color(colors.secondary),
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryChip(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    colors: UHabitComposeColors,
    testTagName: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) accentColor.copy(alpha = 0.16f)
                else Color(colors.foreground).copy(alpha = 0.05f)
            )
            .border(
                width = 1.dp,
                color = if (isSelected) accentColor else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics {
                testTag = testTagName
                selected = isSelected
            }
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (isSelected) accentColor else Color(colors.foreground).copy(alpha = 0.82f),
                fontSize = 12.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PickerEmptyState(
    message: String,
    showClearAction: Boolean,
    colors: UHabitComposeColors,
    onClear: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .semantics { testTag = "icon_picker_empty_state" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BasicText(
            text = message,
            style = TextStyle(
                color = Color(colors.secondary),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        )
        if (showClearAction) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(colors.foreground).copy(alpha = 0.06f))
                    .clickable(role = Role.Button, onClick = onClear)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                BasicText(
                    text = stringResource(R.string.icon_picker_clear_search),
                    style = TextStyle(
                        color = Color(colors.accent),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

private fun recordRecentEmoji(context: Context, emoji: String) {
    val emojiPrefs = context.getSharedPreferences("androidx.emoji2.emojipicker.preferences", Context.MODE_PRIVATE)
    val current = emojiPrefs.getString("pref_key_recent_emoji", "")
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?: emptyList()
    val updated = (listOf(emoji) + current.filter { it != emoji }).take(30)
    emojiPrefs.edit().putString("pref_key_recent_emoji", updated.joinToString(",")).apply()
}
