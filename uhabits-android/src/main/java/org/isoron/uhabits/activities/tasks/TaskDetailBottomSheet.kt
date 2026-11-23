/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.tasks

import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.common.dialogs.CustomDialogs
import org.isoron.uhabits.activities.common.theme.MainTabsThemeBridge
import org.isoron.uhabits.activities.settings.SettingsThemePalette
import org.isoron.uhabits.compose.UHabitComposeColors
import org.isoron.uhabits.compose.UHabitComposeTheme
import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.containers.IconRef
import org.isoron.uhabits.core.containers.facade.HabitOrganizationFacade
import org.isoron.uhabits.core.userTasks.TaskId
import org.isoron.uhabits.core.userTasks.UserTask
import org.isoron.uhabits.core.userTasks.UserTaskService
import org.isoron.uhabits.core.userTasks.due.TaskDue
import java.time.LocalDate
import java.time.ZoneId

class TaskDetailBottomSheet : BottomSheetDialogFragment() {

    private lateinit var taskService: UserTaskService
    private lateinit var organizationFacade: HabitOrganizationFacade
    private lateinit var palette: SettingsThemePalette

    private var taskId: TaskId? = null
    private var currentTask: UserTask? = null
    private var isCreateMode: Boolean = false

    private var currentTitle: String = ""
    private var currentNotes: String = ""
    private var isCompleted: Boolean = false
    private var selectedContainerId: ContainerId? = null
    private var selectedDue: TaskDue = TaskDue.None
    private var selectedImportant: Boolean? = null
    private var selectedUrgent: Boolean? = null
    private var selectedTagIds: Set<String> = emptySet()
    private val draftSubtasks = mutableListOf<TaskDraft.DraftSubtask>()

    private var selectedLinkedHabitUuid: String? = null
    private var selectedHabitTimeAccrualEnabled: Boolean = false
    private var selectedHabitLinkEffectiveFrom: Long? = null

    private var currentFocusSummary: String? = null
    private var currentSaveStatus: String = ""

    private data class TaskDetailReferenceSnapshot(
        val containerId: ContainerId?,
        val containerItem: Pair<String, org.isoron.uhabits.core.models.PaletteColor?>?,
        val tagIds: Set<String>,
        val tagItems: List<TagItemState>,
        val subtaskItems: List<SubtaskItemState>,
        val orgRevision: Long,
        val workspaceRevision: Long
    )

    private var referenceSnapshot: TaskDetailReferenceSnapshot? = null
    private val referenceRevisionListener: () -> Unit = {
        saveHandler.post {
            if (isAdded && viewReady) {
                referenceSnapshot = null
                updateUiState()
            }
        }
    }

    private var uiState by mutableStateOf<TaskDetailUiState?>(null)
    private var habitPickerOptions by mutableStateOf<List<TaskHabitPickerOption>?>(null)

    private val saveHandler = Handler(Looper.getMainLooper())
    private val pendingSave = Runnable { saveChanges() }
    private var viewReady = false
    private var taskCreated = false
    private var taskDeleted = false
    private lateinit var launchComponent: org.isoron.uhabits.inject.HabitsApplicationComponent

    var onTaskUpdatedListener: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = requireContext().applicationContext as HabitsApplication
        launchComponent = app.component
        taskService = app.component.userTaskService
        organizationFacade = app.component.organizationFacade
        palette = MainTabsThemeBridge.resolve(requireContext())

        val idStr = arguments?.getString(ARG_TASK_ID)?.takeIf {
            arguments?.getString("focusDatasetId") == app.component.session.datasetId
        }

        if (idStr != null) {
            isCreateMode = false
            taskId = TaskId(idStr)
            currentTask = app.component.userTaskRepository.getById(taskId!!)
            currentTask?.let {
                currentTitle = it.title
                currentNotes = it.description
                selectedImportant = it.important
                selectedUrgent = it.urgent
                selectedTagIds = launchComponent.taskTagRepository.getTagIds(it.id)
                selectedContainerId = it.containerId
                selectedDue = it.due
                isCompleted = it.isCompleted
                selectedLinkedHabitUuid = it.linkedHabitUuid
                selectedHabitTimeAccrualEnabled = it.habitTimeAccrualEnabled
                selectedHabitLinkEffectiveFrom = it.habitLinkEffectiveFrom
            }
        } else {
            isCreateMode = true
            val initialDraft = TaskDraft.fromBundle(arguments?.getBundle(ARG_TASK_DRAFT))
            currentTitle = initialDraft.title
            currentNotes = initialDraft.description
            selectedImportant = initialDraft.important
            selectedUrgent = initialDraft.urgent
            selectedTagIds = initialDraft.tagIds
            selectedContainerId = initialDraft.containerId
            selectedDue = initialDraft.due
            isCompleted = false
            draftSubtasks.clear()
            draftSubtasks.addAll(initialDraft.subtasks)
            selectedLinkedHabitUuid = initialDraft.linkedHabitUuid
            selectedHabitTimeAccrualEnabled = if (initialDraft.linkedHabitUuid != null) initialDraft.habitTimeAccrualEnabled else false
            selectedHabitLinkEffectiveFrom = if (initialDraft.linkedHabitUuid != null) initialDraft.habitLinkEffectiveFrom else null
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val composeView = inflater.inflate(R.layout.sheet_task_detail, container, false) as ComposeView

        savedInstanceState?.let { restored ->
            currentTitle = restored.getString("detailTitle", currentTitle)
            currentNotes = restored.getString("detailNotes", currentNotes)
            if (restored.containsKey("detailLinkedHabitUuid")) {
                selectedLinkedHabitUuid = restored.getString("detailLinkedHabitUuid")
            }
            if (selectedLinkedHabitUuid != null) {
                if (restored.containsKey("detailHabitTimeAccrualEnabled")) {
                    selectedHabitTimeAccrualEnabled = restored.getBoolean("detailHabitTimeAccrualEnabled")
                }
                if (restored.containsKey("detailHabitLinkEffectiveFrom")) {
                    selectedHabitLinkEffectiveFrom = restored.getLong("detailHabitLinkEffectiveFrom").takeIf { it > 0L }
                }
            } else {
                selectedHabitTimeAccrualEnabled = false
                selectedHabitLinkEffectiveFrom = null
            }
            if (isCreateMode && restored.containsKey("draftBundle")) {
                val restoredDraft = TaskDraft.fromBundle(restored.getBundle("draftBundle"))
                selectedImportant = restoredDraft.important
                selectedUrgent = restoredDraft.urgent
                selectedTagIds = restoredDraft.tagIds
                selectedContainerId = restoredDraft.containerId
                selectedDue = restoredDraft.due
                draftSubtasks.clear()
                draftSubtasks.addAll(restoredDraft.subtasks)
                selectedLinkedHabitUuid = restoredDraft.linkedHabitUuid
                selectedHabitTimeAccrualEnabled = if (restoredDraft.linkedHabitUuid != null) restoredDraft.habitTimeAccrualEnabled else false
                selectedHabitLinkEffectiveFrom = if (restoredDraft.linkedHabitUuid != null) restoredDraft.habitLinkEffectiveFrom else null
            }
        }

        viewReady = true
        updateUiState()

        childFragmentManager.setFragmentResultListener("detailDue", viewLifecycleOwner) { _, result ->
            if (taskDeleted || HabitsApplication.component !== launchComponent) return@setFragmentResultListener
            selectedDue = TaskDuePickerBottomSheet.readResult(result)
            updateUiState()
            if (!isCreateMode) {
                saveChanges(forceDue = result.getBoolean(TaskDuePickerBottomSheet.RESULT_EDITED))
            }
        }

        childFragmentManager.setFragmentResultListener("detailContainer", viewLifecycleOwner) { _, result ->
            if (taskDeleted || HabitsApplication.component !== launchComponent) return@setFragmentResultListener
            selectedContainerId = result.getString(TaskContainerPickerBottomSheet.RESULT_CONTAINER_ID)?.let(::ContainerId)
            updateUiState()
            if (!isCreateMode) {
                saveChanges()
            }
        }

        childFragmentManager.setFragmentResultListener("detailTags", viewLifecycleOwner) { _, result ->
            if (taskDeleted || HabitsApplication.component !== launchComponent) return@setFragmentResultListener
            if (result.getBoolean(TaskTagPickerBottomSheet.RESULT_APPLIED)) {
                val next = result.getStringArrayList(TaskTagPickerBottomSheet.RESULT_TAG_IDS).orEmpty().toSet()
                if (isCreateMode) {
                    selectedTagIds = next
                } else {
                    try {
                        launchComponent.taskTagRepository.setTags(taskId ?: return@setFragmentResultListener, next)
                        selectedTagIds = next
                        currentSaveStatus = ""
                    } catch (e: Exception) {
                        currentSaveStatus = getString(R.string.task_detail_save_tags_error)
                    }
                }
                updateUiState()
                onTaskUpdatedListener?.invoke()
            }
        }

        if (!isCreateMode) {
            refreshFocusSummary()
        }

        composeView.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val danger = ContextCompat.getColor(
                    context,
                    if (palette.isDark) R.color.color_picker_danger_dark else R.color.color_picker_danger_light
                )
                val warning = if (palette.isDark) Color.parseColor("#FFB74D") else Color.parseColor("#B45309")
                val composeColors = UHabitComposeColors.fromPalette(palette, danger, warning)

                UHabitComposeTheme(composeColors) {
                    uiState?.let { state ->
                        TaskDetailComposeScreen(
                            state = state,
                            colors = composeColors,
                            onTitleChange = { newTitle ->
                                currentTitle = newTitle
                                uiState = uiState?.copy(title = newTitle, canCreate = newTitle.isNotBlank())
                                if (!isCreateMode) {
                                    saveHandler.removeCallbacks(pendingSave)
                                    saveHandler.postDelayed(pendingSave, 400L)
                                }
                            },
                            onNotesChange = { newNotes ->
                                currentNotes = newNotes
                                uiState = uiState?.copy(notes = newNotes)
                                if (!isCreateMode) {
                                    saveHandler.removeCallbacks(pendingSave)
                                    saveHandler.postDelayed(pendingSave, 400L)
                                }
                            },
                            onToggleComplete = {
                                if (!isCreateMode) {
                                    isCompleted = !isCompleted
                                    saveChanges()
                                }
                            },
                            onDueClick = { showDuePicker() },
                            onClearDue = {
                                selectedDue = TaskDue.None
                                updateUiState()
                                if (!isCreateMode) {
                                    saveChanges(forceDue = true)
                                }
                            },
                            onContainerClick = { showContainerPicker() },
                            onImportanceClick = { showImportanceDialog() },
                            onUrgencyClick = { showUrgencyDialog() },
                            onTagsClick = { showTagsPicker() },
                            onAddSubtask = { title -> addNewSubtask(title) },
                            onToggleSubtask = { id -> toggleSubtask(id) },
                            onEditSubtask = { id -> editSubtask(id) },
                            onDeleteSubtask = { id -> deleteSubtask(id) },
                            onFocusClick = { startFocusSession() },
                            onHabitLinkClick = { showHabitPicker() },
                            onHabitAccrualToggle = { enabled -> onAccrualToggleChanged(enabled) },
                            onAcceptLegacyPlan = { acceptLegacyPlan() },
                            onDismissLegacyPlan = { dismissLegacyPlan() },
                            onCreateSubmit = { submitCreateTask() },
                            onClose = { dismiss() },
                            onMoreOptionsClick = { showMoreOptionsMenu() },
                            onRetrySave = { saveChanges() }
                        )
                    }
                    habitPickerOptions?.let { options ->
                        TaskHabitPickerDialog(
                            options = options,
                            selectedHabitUuid = selectedLinkedHabitUuid,
                            onSelect = ::selectHabit,
                            onUnlink = { selectHabit(null) },
                            onDismiss = { habitPickerOptions = null },
                        )
                    }
                }
            }
        }

        return composeView
    }

    private var timerActiveForTask = false
    private val focusCreditObserver = {
        activity?.runOnUiThread {
            if (isAdded && viewReady && !isCreateMode) {
                refreshFocusSummary()
            }
        } ?: Unit
    }
    private val timerListener = org.isoron.uhabits.activities.habits.show.timer.TimerSessionManager.Listener {
        activity?.runOnUiThread {
            if (!isAdded || !viewReady || isCreateMode) return@runOnUiThread
            val id = taskId ?: return@runOnUiThread
            val manager = launchComponent.timerSessionManager
            val active = manager.snapshot()
            val isNowActive = active.hasActiveSession && manager.isCurrentTask(id)
            if (timerActiveForTask && !isNowActive) {
                refreshFocusSummary()
            }
            timerActiveForTask = isNowActive
        }
    }

    private fun refreshFocusSummary() {
        if (!::launchComponent.isInitialized || !launchComponent.session.isNextArchitecture || isCreateMode) return
        val id = taskId ?: return
        launchComponent.taskRunner.execute(object : org.isoron.uhabits.core.tasks.Task {
            private var duration = 0L
            override suspend fun doInBackground() {
                val repo = launchComponent.focusSessionRepository
                    ?: org.isoron.uhabits.core.focus.sqlite.SQLiteFocusSessionRepository(launchComponent.db)
                duration = repo.getTotalDurationByTask(id)
            }
            override fun onPostExecute() {
                if (!isAdded || !viewReady || (requireContext().applicationContext as HabitsApplication).component !== launchComponent)
                    return
                val minutes = duration / 60_000L
                currentFocusSummary = if (minutes >= 60) {
                    val h = minutes / 60
                    val m = minutes % 60
                    getString(R.string.task_detail_focus_spent_hours_minutes, h, m)
                } else if (minutes > 0) {
                    getString(R.string.task_detail_focus_spent_minutes, minutes)
                } else {
                    getString(R.string.task_detail_focus_start_prompt)
                }
                updateUiState()
            }
        })
    }

    private fun dp(value: Float): Float = TaskThemeUtils.dp(requireContext(), value)
    private fun dpInt(value: Float): Int = TaskThemeUtils.dpInt(requireContext(), value)

    override fun onStart() {
        super.onStart()
        if (::launchComponent.isInitialized) {
            launchComponent.organizationReadRevision.addListener(referenceRevisionListener)
            launchComponent.workspaceReadRevision.addListener(referenceRevisionListener)
            val snap = referenceSnapshot
            if (snap != null && (snap.orgRevision != launchComponent.organizationReadRevision.value ||
                    snap.workspaceRevision != launchComponent.workspaceReadRevision.value)
            ) {
                referenceSnapshot = null
                if (viewReady) updateUiState()
            }
        }
        if (!isCreateMode && ::launchComponent.isInitialized && launchComponent.session.isNextArchitecture) {
            val id = taskId
            timerActiveForTask = id != null && launchComponent.timerSessionManager.snapshot().let {
                it.hasActiveSession && launchComponent.timerSessionManager.isCurrentTask(id)
            }
            launchComponent.timerSessionManager.addListener(timerListener)
            launchComponent.focusCreditController?.addObserver(focusCreditObserver)
        }
        (dialog as? BottomSheetDialog)?.let { sheet ->
            sheet.dismissWithAnimation = true
            sheet.behavior.skipCollapsed = true
            sheet.behavior.isFitToContents = true
            sheet.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            sheet.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            sheet.window?.let { window ->
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowCompat.getInsetsController(window, window.decorView)?.apply {
                    isAppearanceLightStatusBars = !palette.isDark
                    isAppearanceLightNavigationBars = !palette.isDark
                }
            }
            sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
                fun resize(insets: WindowInsetsCompat?) {
                    val bars = insets?.getInsets(WindowInsetsCompat.Type.systemBars())
                    val ime = insets?.getInsets(WindowInsetsCompat.Type.ime())
                    val windowHeight = if (android.os.Build.VERSION.SDK_INT >= 30) {
                        requireContext().getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.bounds.height()
                    } else resources.displayMetrics.heightPixels
                    val topOffset = (bars?.top ?: 0) + dpInt(16f)
                    val maxHeight = (windowHeight - topOffset).coerceAtLeast(dpInt(200f))
                    if (layoutParams.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                        layoutParams = layoutParams.apply { this.height = ViewGroup.LayoutParams.WRAP_CONTENT }
                    }
                    sheet.behavior.maxHeight = maxHeight
                    sheet.behavior.isFitToContents = true

                    val bottom = maxOf(bars?.bottom ?: 0, ime?.bottom ?: 0)
                    view?.findViewById<View>(R.id.taskDetailRoot)?.setPadding(0, 0, 0, bottom)
                }
                resize(ViewCompat.getRootWindowInsets(this))
                view?.let { content ->
                    ViewCompat.setOnApplyWindowInsetsListener(content) { _, insets ->
                        resize(insets)
                        insets
                    }
                    ViewCompat.requestApplyInsets(content)
                }
                backgroundTintList = null
                val cornerRadiusPx = dp(24f)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        val w = maxOf(0, view.width)
                        val h = maxOf(0, view.height)
                        if (w > 0 && h > 0) {
                            outline.setRoundRect(0, 0, w, h + cornerRadiusPx.toInt(), cornerRadiusPx)
                        } else {
                            outline.setEmpty()
                        }
                    }
                }
                clipToOutline = true
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(palette.dialogSurface)
                    cornerRadii = floatArrayOf(cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, 0f, 0f, 0f, 0f)
                    if (palette.isPureBlack) {
                        setStroke(dpInt(1f).coerceAtLeast(1), palette.dialogBorder)
                    }
                }
                sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isCreateMode && viewReady && ::launchComponent.isInitialized && launchComponent.session.isNextArchitecture) {
            refreshFocusSummary()
        }
    }

    override fun onStop() {
        super.onStop()
        if (::launchComponent.isInitialized) {
            launchComponent.organizationReadRevision.removeListener(referenceRevisionListener)
            launchComponent.workspaceReadRevision.removeListener(referenceRevisionListener)
            launchComponent.timerSessionManager.removeListener(timerListener)
            launchComponent.focusCreditController?.removeObserver(focusCreditObserver)
        }
    }

    private fun ensureReferenceSnapshot(): TaskDetailReferenceSnapshot {
        val orgRev = launchComponent.organizationReadRevision.value
        val wsRev = launchComponent.workspaceReadRevision.value
        val existing = referenceSnapshot
        if (existing != null &&
            existing.containerId == selectedContainerId &&
            existing.tagIds == selectedTagIds &&
            existing.orgRevision == orgRev &&
            existing.workspaceRevision == wsRev
        ) {
            return existing
        }

        val containerItem = selectedContainerId?.let { cid ->
            if (launchComponent.session.isNextArchitecture) {
                val path = organizationFacade.containerPath(cid)
                path.lastOrNull()?.takeIf {
                    it.id == cid && path.first().parentId == null && path.none { node -> node.isArchived }
                }?.let { it.name to it.color }
            } else {
                organizationFacade.availableContainers().find { it.key == cid.value }?.let { it.name to it.color }
            }
        }

        val tagItems = if (selectedTagIds.isEmpty()) emptyList() else {
            val tags = if (isCreateMode) launchComponent.taskTagRepository.getAll()
            else currentTask?.let { launchComponent.taskTagRepository.getTags(it.id) }.orEmpty()
            val tagsById = tags.associateBy { it.id }
            selectedTagIds.mapNotNull { tagId ->
                tagsById[tagId]?.let { TagItemState(id = it.id, name = it.name, color = null) }
            }
        }

        val subtaskItems = if (isCreateMode) {
            emptyList()
        } else {
            val task = currentTask
            if (task != null) {
                launchComponent.userTaskRepository.getSubtasks(task.id).map {
                    SubtaskItemState(id = it.id.value, title = it.title, isCompleted = it.isCompleted)
                }
            } else emptyList()
        }

        return TaskDetailReferenceSnapshot(
            containerId = selectedContainerId,
            containerItem = containerItem,
            tagIds = selectedTagIds,
            tagItems = tagItems,
            subtaskItems = subtaskItems,
            orgRevision = orgRev,
            workspaceRevision = wsRev
        ).also { referenceSnapshot = it }
    }

    private fun updateUiState() {
        if (!isAdded || context == null) return
        val context = requireContext()

        val snapshot = ensureReferenceSnapshot()
        val containerItem = snapshot.containerItem

        val formattedDue = TaskDueDisplayFormatter.format(context, selectedDue)
        val isOverdue = when (val due = selectedDue) {
            is TaskDue.Day -> runCatching {
                val day = LocalDate.parse(due.date.isoDate)
                val today = LocalDate.now(ZoneId.systemDefault())
                day.isBefore(today)
            }.getOrDefault(false) && !isCompleted
            is TaskDue.Timed -> due.epochMillis < System.currentTimeMillis() && !isCompleted
            TaskDue.None -> false
        }

        val tagItems = snapshot.tagItems

        val subtaskItems = if (isCreateMode) {
            draftSubtasks.mapIndexed { idx, sub ->
                SubtaskItemState(id = idx.toString(), title = sub.title, isCompleted = sub.isCompleted)
            }
        } else {
            snapshot.subtaskItems
        }

        val linkedHabitState = selectedLinkedHabitUuid?.let { uuid ->
            val h = launchComponent.habitList.getByUUID(uuid)
            if (h != null) {
                LinkedHabitState(
                    uuid = h.uuid ?: uuid,
                    name = h.name,
                    unit = h.unit.ifBlank { getString(R.string.task_detail_default_minute_unit) },
                    color = TaskThemeUtils.resolvePaletteColor(context, h.color, palette.accent),
                    isArchived = h.isArchived,
                    isIncompatible = !isCompatibleHabit(h),
                    timeAccrualEnabled = selectedHabitTimeAccrualEnabled,
                    iconRef = launchComponent.organizationFacade.getHabitVisualIdentity(uuid)?.iconRef ?: IconRef.None,
                )
            } else null
        }

        uiState = TaskDetailUiState(
            isCreateMode = isCreateMode,
            title = currentTitle,
            notes = currentNotes,
            isCompleted = isCompleted,
            due = selectedDue,
            dueFormatted = formattedDue,
            isOverdue = isOverdue,
            containerName = containerItem?.first,
            containerColor = containerItem?.second?.let { TaskThemeUtils.resolvePaletteColor(context, it, palette.accent) },
            important = selectedImportant,
            urgent = selectedUrgent,
            tags = tagItems,
            subtasks = subtaskItems,
            focusSummary = currentFocusSummary,
            hasFocusFeature = !isCreateMode && launchComponent.session.isNextArchitecture && currentTask != null,
            linkedHabit = linkedHabitState,
            pendingLegacyPlanDate = currentTask?.takeIf { it.hasPendingLegacyPlan }?.legacyPlanDate,
            saveStatusText = currentSaveStatus,
            canCreate = currentTitle.isNotBlank(),
            isSaveError = currentSaveStatus.isNotEmpty()
        )
    }

    private fun showImportanceDialog() {
        val app = requireContext().applicationContext as? HabitsApplication
        if (app?.component !== launchComponent || taskDeleted) return
        val options = listOf(
            getString(R.string.task_detail_not_set),
            getString(R.string.task_detail_important),
            getString(R.string.task_detail_not_important)
        )
        val choiceIndex = when (selectedImportant) { null -> 0; true -> 1; false -> 2 }

        CustomDialogs.showSingleChoiceDialog(
            context = requireContext(),
            title = getString(R.string.task_detail_importance),
            options = options,
            selectedIndex = choiceIndex
        ) { choice ->
            if (HabitsApplication.component !== launchComponent || taskDeleted) return@showSingleChoiceDialog
            selectedImportant = when (choice) { 1 -> true; 2 -> false; else -> null }
            updateUiState()
            if (!isCreateMode) {
                saveChanges()
            }
        }
    }

    private fun showUrgencyDialog() {
        val app = requireContext().applicationContext as? HabitsApplication
        if (app?.component !== launchComponent || taskDeleted) return
        val options = listOf(
            getString(R.string.task_detail_not_set),
            getString(R.string.task_detail_urgent),
            getString(R.string.task_detail_not_urgent)
        )
        val choiceIndex = when (selectedUrgent) { null -> 0; true -> 1; false -> 2 }

        CustomDialogs.showSingleChoiceDialog(
            context = requireContext(),
            title = getString(R.string.task_detail_urgency),
            options = options,
            selectedIndex = choiceIndex
        ) { choice ->
            if (HabitsApplication.component !== launchComponent || taskDeleted) return@showSingleChoiceDialog
            selectedUrgent = when (choice) { 1 -> true; 2 -> false; else -> null }
            updateUiState()
            if (!isCreateMode) {
                saveChanges()
            }
        }
    }

    private fun showTagsPicker() {
        TaskTagPickerBottomSheet.newInstance(ids = selectedTagIds, resultKey = "detailTags", datasetId = launchComponent.session.datasetId)
            .show(childFragmentManager, "detailTags")
    }

    private fun addNewSubtask(title: String) {
        if (title.isBlank()) return
        if (isCreateMode) {
            draftSubtasks.add(TaskDraft.DraftSubtask(title = title, isCompleted = false))
            updateUiState()
        } else {
            val task = currentTask ?: return
            taskService.createTask(
                title = title,
                parentTaskId = task.id,
                containerId = selectedContainerId
            )
            updateUiState()
            onTaskUpdatedListener?.invoke()
        }
    }

    private fun toggleSubtask(id: String) {
        if (isCreateMode) {
            val idx = id.toIntOrNull()
            if (idx != null && idx in draftSubtasks.indices) {
                draftSubtasks[idx] = draftSubtasks[idx].copy(isCompleted = !draftSubtasks[idx].isCompleted)
                updateUiState()
            }
        } else {
            taskService.toggleComplete(TaskId(id))
            updateUiState()
            onTaskUpdatedListener?.invoke()
        }
    }

    private fun deleteSubtask(id: String) {
        if (isCreateMode) {
            val idx = id.toIntOrNull()
            if (idx != null && idx in draftSubtasks.indices) {
                draftSubtasks.removeAt(idx)
                updateUiState()
            }
        } else {
            taskService.deleteTask(TaskId(id))
            referenceSnapshot = null
            updateUiState()
            onTaskUpdatedListener?.invoke()
        }
    }

    private fun editSubtask(id: String) {
        val app = requireContext().applicationContext as? HabitsApplication
        if (app?.component !== launchComponent || taskDeleted) return

        val initialTitle = if (isCreateMode) {
            val idx = id.toIntOrNull()
            if (idx != null && idx in draftSubtasks.indices) draftSubtasks[idx].title else ""
        } else {
            launchComponent.userTaskRepository.getById(TaskId(id))?.title ?: ""
        }

        CustomDialogs.showInputDialog(
            context = requireContext(),
            title = getString(R.string.task_detail_edit_subtask_title),
            initialValue = initialTitle,
            positiveText = getString(R.string.save)
        ) { rawTitle ->
            if (HabitsApplication.component !== launchComponent || taskDeleted) return@showInputDialog
            val newTitle = rawTitle.trim()
            if (newTitle.isNotBlank() && newTitle != initialTitle) {
                if (isCreateMode) {
                    val idx = id.toIntOrNull()
                    if (idx != null && idx in draftSubtasks.indices) {
                        draftSubtasks[idx] = draftSubtasks[idx].copy(title = newTitle)
                        updateUiState()
                    }
                } else {
                    try {
                        taskService.updateTask(TaskId(id), title = newTitle)
                        referenceSnapshot = null
                        updateUiState()
                        onTaskUpdatedListener?.invoke()
                    } catch (e: Exception) {
                        Toast.makeText(requireContext(), getString(R.string.task_detail_edit_subtask_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun startFocusSession() {
        val app = requireContext().applicationContext as HabitsApplication
        if (app.component !== launchComponent || taskDeleted || isCreateMode) return
        saveHandler.removeCallbacks(pendingSave)
        saveChanges()
        val id = taskId ?: return
        val manager = launchComponent.timerSessionManager
        val active = manager.snapshot()
        if (active.hasActiveSession && !manager.isCurrentTask(id)) {
            CustomDialogs.showInfoDialog(
                context = requireContext(),
                title = getString(R.string.task_detail_focus_conflict_title),
                message = getString(R.string.task_focus_conflict, active.habitName),
                positiveText = getString(android.R.string.ok)
            )
            return
        }
        if (parentFragmentManager.findFragmentByTag(TaskFocusBottomSheet.TAG) == null) {
            TaskFocusBottomSheet.newInstance(id, currentTitle).apply {
                onClosed = { if (viewReady) refreshFocusSummary() }
            }.show(parentFragmentManager, TaskFocusBottomSheet.TAG)
        }
    }

    private fun onAccrualToggleChanged(isChecked: Boolean) {
        val app = requireContext().applicationContext as? HabitsApplication
        if (app?.component !== launchComponent || taskDeleted) return
        if (selectedHabitTimeAccrualEnabled != isChecked) {
            selectedHabitTimeAccrualEnabled = isChecked
            if (isChecked) {
                selectedHabitLinkEffectiveFrom = System.currentTimeMillis()
            }
            updateUiState()
            if (!isCreateMode) {
                saveChanges()
            }
        }
    }

    private fun showHabitPicker() {
        val app = requireContext().applicationContext as? HabitsApplication
        if (app?.component !== launchComponent || taskDeleted) return

        habitPickerOptions = launchComponent.habitList
            .filter { !it.isArchived && isCompatibleHabit(it) }
            .mapNotNull { habit ->
                val uuid = habit.uuid ?: return@mapNotNull null
                TaskHabitPickerOption(
                    uuid = uuid,
                    name = habit.name,
                    unit = habit.unit,
                    color = ComposeColor(TaskThemeUtils.resolvePaletteColor(requireContext(), habit.color, palette.accent)),
                    iconRef = launchComponent.organizationFacade.getHabitVisualIdentity(uuid)?.iconRef ?: IconRef.None,
                )
            }
    }

    private fun selectHabit(uuid: String?) {
        habitPickerOptions = null
        if (HabitsApplication.component !== launchComponent || taskDeleted) return
        if (uuid == null) {
            unlinkHabit()
            return
        }

        val chosen = launchComponent.habitList.getByUUID(uuid)
            ?.takeIf { !it.isArchived && isCompatibleHabit(it) } ?: return
        val habitChanged = chosen.uuid != selectedLinkedHabitUuid
        selectedLinkedHabitUuid = chosen.uuid
        if (habitChanged) {
            selectedHabitTimeAccrualEnabled = false
            selectedHabitLinkEffectiveFrom = null
        }
        updateUiState()
        if (!isCreateMode) {
            saveChanges()
        }
    }

    private fun unlinkHabit() {
        selectedLinkedHabitUuid = null
        selectedHabitTimeAccrualEnabled = false
        selectedHabitLinkEffectiveFrom = null
        updateUiState()
        if (!isCreateMode) {
            saveChanges()
        }
    }

    private fun acceptLegacyPlan() {
        val t = currentTask ?: return
        val updated = try {
            taskService.resolveLegacyPlan(t.id, accept = true)
        } catch (_: org.isoron.uhabits.core.userTasks.InvalidLegacyPlanException) {
            CustomDialogs.showInfoDialog(
                context = requireContext(),
                title = getString(R.string.task_detail_invalid_date_title),
                message = getString(R.string.task_detail_invalid_date_message),
                positiveText = getString(android.R.string.ok)
            )
            return
        }
        currentTask = updated
        selectedDue = updated.due
        updateUiState()
        onTaskUpdatedListener?.invoke()
    }

    private fun dismissLegacyPlan() {
        val t = currentTask ?: return
        val updated = taskService.resolveLegacyPlan(t.id, accept = false)
        currentTask = updated
        selectedDue = updated.due
        updateUiState()
        onTaskUpdatedListener?.invoke()
    }

    private fun showContainerPicker() {
        if (childFragmentManager.findFragmentByTag("detailContainer") == null) {
            TaskContainerPickerBottomSheet.newInstance(selectedContainerId, "detailContainer", launchComponent.session.datasetId)
                .show(childFragmentManager, "detailContainer")
        }
    }

    private fun showDuePicker() {
        if (childFragmentManager.findFragmentByTag("detailDue") == null) {
            TaskDuePickerBottomSheet.newInstance("detailDue", selectedDue)
                .show(childFragmentManager, "detailDue")
        }
    }

    private fun showMoreOptionsMenu() {
        val context = context ?: return
        val items = mutableListOf<CharSequence>()
        items.add(getString(R.string.task_detail_delete_task))
        if (selectedLinkedHabitUuid != null) {
            items.add(getString(R.string.task_detail_unlink_habit))
        }

        CustomDialogs.showSimpleListDialog(
            context = context,
            title = getString(R.string.task_detail_actions),
            items = items
        ) { which ->
            when (which) {
                0 -> confirmDelete()
                1 -> unlinkHabit()
            }
        }
    }

    private fun submitCreateTask() {
        if (taskCreated) return
        val title = currentTitle.trim()
        if (title.isBlank()) return

        try {
            taskService.createFromDraft(
                launchComponent.db,
                launchComponent.taskTagRepository,
                TaskDraft(
                    title = title,
                    description = currentNotes.trim(),
                    due = selectedDue,
                    containerId = selectedContainerId,
                    subtasks = draftSubtasks.toList(),
                    tagIds = selectedTagIds,
                    important = selectedImportant,
                    urgent = selectedUrgent,
                    linkedHabitUuid = selectedLinkedHabitUuid,
                    habitTimeAccrualEnabled = selectedHabitTimeAccrualEnabled,
                    habitLinkEffectiveFrom = selectedHabitLinkEffectiveFrom,
                ),
            )
        } catch (e: Exception) {
            android.util.Log.e("TaskDetailBottomSheet", "Task creation failed", e)
            Toast.makeText(requireContext(), getString(R.string.task_detail_create_error), Toast.LENGTH_LONG).show()
            return
        }

        taskCreated = true
        parentFragmentManager.setFragmentResult(
            REQUEST_KEY_CREATE,
            Bundle().apply {
                putString(RESULT_ACTION, ACTION_CREATED)
            }
        )
        onTaskUpdatedListener?.invoke()
        dismiss()
    }

    private fun confirmDelete() {
        val id = taskId ?: return
        val context = context ?: return
        CustomDialogs.showConfirmDialog(
            context = context,
            title = getString(R.string.task_detail_delete_confirm_title),
            message = getString(R.string.task_detail_delete_confirm_message),
            isDestructive = true,
            positiveText = getString(R.string.delete),
            negativeText = getString(android.R.string.cancel)
        ) {
            if (HabitsApplication.component !== launchComponent || taskDeleted) return@showConfirmDialog
            saveHandler.removeCallbacks(pendingSave)
            taskService.deleteTask(id, cascadeSubtasks = true)
            taskDeleted = true
            currentTask = null
            onTaskUpdatedListener?.invoke()
            dismiss()
        }
    }

    private fun saveChanges(forceDue: Boolean = false) {
        saveHandler.removeCallbacks(pendingSave)
        if (!viewReady || taskDeleted || isCreateMode || HabitsApplication.component !== launchComponent) return
        val task = currentTask ?: return
        val rawTitle = currentTitle.trim()
        val titleChanged = rawTitle.isNotBlank() && rawTitle != task.title
        val newDesc = currentNotes.trim()
        val descriptionChanged = newDesc != task.description.trim()
        val containerChanged = selectedContainerId != task.containerId

        val importantChanged = selectedImportant != task.important
        val urgentChanged = selectedUrgent != task.urgent
        val linkChanged = selectedLinkedHabitUuid != task.linkedHabitUuid ||
            selectedHabitTimeAccrualEnabled != task.habitTimeAccrualEnabled ||
            selectedHabitLinkEffectiveFrom != task.habitLinkEffectiveFrom
        val propertiesChanged = titleChanged || descriptionChanged ||
            containerChanged || selectedDue != task.due || forceDue ||
            importantChanged || urgentChanged || linkChanged

        if (!propertiesChanged && isCompleted == task.isCompleted) {
            currentSaveStatus = ""
            updateUiState()
            return
        }

        val savedTask = try {
            taskService.runAtomic(launchComponent.db) { tasks ->
                val updatedTask = if (propertiesChanged) {
                    val habitUuidChanged = selectedLinkedHabitUuid != task.linkedHabitUuid
                    val accrualChanged = selectedHabitTimeAccrualEnabled != task.habitTimeAccrualEnabled
                    val effectiveFromChanged = selectedHabitLinkEffectiveFrom != task.habitLinkEffectiveFrom
                    val unlinking = habitUuidChanged && selectedLinkedHabitUuid == null

                    tasks.updateTask(
                        id = task.id,
                        title = rawTitle.takeIf { titleChanged },
                        description = newDesc.takeIf { descriptionChanged },
                        containerId = selectedContainerId.takeIf { containerChanged },
                        clearContainer = containerChanged && selectedContainerId == null,
                        important = if (importantChanged && selectedImportant != null) selectedImportant else null,
                        urgent = if (urgentChanged && selectedUrgent != null) selectedUrgent else null,
                        clearImportant = importantChanged && selectedImportant == null,
                        clearUrgent = urgentChanged && selectedUrgent == null,
                        due = selectedDue.takeIf { forceDue || it != task.due },
                        linkedHabitUuid = if (linkChanged && !unlinking) selectedLinkedHabitUuid.takeIf { habitUuidChanged } else null,
                        clearLinkedHabit = unlinking,
                        habitTimeAccrualEnabled = if (unlinking) false else selectedHabitTimeAccrualEnabled.takeIf { accrualChanged || habitUuidChanged },
                        habitLinkEffectiveFrom = if (unlinking) null else selectedHabitLinkEffectiveFrom.takeIf { effectiveFromChanged || habitUuidChanged },
                        clearHabitLinkEffectiveFrom = unlinking || (effectiveFromChanged && selectedHabitLinkEffectiveFrom == null),
                    )
                } else {
                    task
                }
                if (isCompleted != task.isCompleted) tasks.setCompleted(task.id, isCompleted) else updatedTask
            }
        } catch (e: Exception) {
            android.util.Log.e("TaskDetailBottomSheet", "Failed to save task", e)
            currentSaveStatus = getString(R.string.task_detail_save_error)
            updateUiState()
            return
        }

        currentTask = savedTask
        if (!titleChanged && rawTitle.isNotBlank() && savedTask.title != task.title) currentTitle = savedTask.title
        if (!descriptionChanged && savedTask.description != task.description) currentNotes = savedTask.description
        selectedContainerId = savedTask.containerId
        selectedDue = savedTask.due
        isCompleted = savedTask.isCompleted
        selectedLinkedHabitUuid = savedTask.linkedHabitUuid
        selectedHabitTimeAccrualEnabled = savedTask.habitTimeAccrualEnabled
        selectedHabitLinkEffectiveFrom = savedTask.habitLinkEffectiveFrom
        selectedImportant = savedTask.important
        selectedUrgent = savedTask.urgent
        currentSaveStatus = ""
        updateUiState()
        onTaskUpdatedListener?.invoke()
    }

    override fun onPause() {
        if (!isCreateMode && viewReady && !taskDeleted && HabitsApplication.component === launchComponent) {
            saveChanges()
        }
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (isCreateMode) {
            outState.putString("detailTitle", currentTitle)
            outState.putString("detailNotes", currentNotes)
            outState.putBundle("draftBundle", buildCurrentDraft().toBundle())
        } else {
            currentTask?.let { saved ->
                if (currentTitle != saved.title) outState.putString("detailTitle", currentTitle)
                if (currentNotes.trim() != saved.description.trim()) outState.putString("detailNotes", currentNotes)
                if (selectedLinkedHabitUuid != saved.linkedHabitUuid ||
                    selectedHabitTimeAccrualEnabled != saved.habitTimeAccrualEnabled ||
                    selectedHabitLinkEffectiveFrom != saved.habitLinkEffectiveFrom
                ) {
                    outState.putString("detailLinkedHabitUuid", selectedLinkedHabitUuid)
                    outState.putBoolean("detailHabitTimeAccrualEnabled", selectedHabitTimeAccrualEnabled)
                    outState.putLong("detailHabitLinkEffectiveFrom", selectedHabitLinkEffectiveFrom ?: 0L)
                }
            }
        }
        super.onSaveInstanceState(outState)
    }

    private fun buildCurrentDraft(): TaskDraft {
        val hasLink = selectedLinkedHabitUuid != null
        return TaskDraft(
            title = currentTitle,
            description = currentNotes,
            tagIds = selectedTagIds,
            important = selectedImportant,
            urgent = selectedUrgent,
            due = selectedDue,
            containerId = selectedContainerId,
            subtasks = draftSubtasks.toList(),
            linkedHabitUuid = selectedLinkedHabitUuid,
            habitTimeAccrualEnabled = if (hasLink) selectedHabitTimeAccrualEnabled else false,
            habitLinkEffectiveFrom = if (hasLink) selectedHabitLinkEffectiveFrom else null,
        )
    }

    override fun onDismiss(dialog: DialogInterface) {
        saveHandler.removeCallbacks(pendingSave)
        if (!isCreateMode && viewReady && !taskDeleted && HabitsApplication.component === launchComponent) {
            saveChanges()
        } else if (isCreateMode && !taskCreated) {
            val currentDraft = buildCurrentDraft()
            parentFragmentManager.setFragmentResult(
                REQUEST_KEY_CREATE,
                Bundle().apply {
                    putString(RESULT_ACTION, ACTION_COLLAPSED)
                    putBundle(RESULT_DRAFT, currentDraft.toBundle())
                }
            )
        }
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        habitPickerOptions = null
        viewReady = false
        saveHandler.removeCallbacks(pendingSave)
        super.onDestroyView()
    }

    companion object {
        const val REQUEST_KEY_CREATE = "task_detail_create_result"
        const val RESULT_ACTION = "action"
        const val ACTION_CREATED = "action_created"
        const val ACTION_COLLAPSED = "action_collapsed"
        const val RESULT_DRAFT = "draft"

        const val ARG_TASK_ID = "task_id"
        const val ARG_TASK_DRAFT = "task_draft"

        fun isCompatibleHabit(habit: org.isoron.uhabits.core.models.Habit): Boolean {
            return habit.isNumerical && org.isoron.uhabits.core.rules.HabitTimeValueConverter.normalizeUnitKey(habit.unit) == "minute"
        }

        fun getCancelButtonText(context: android.content.Context): String {
            val selectedLocale = TaskDueDisplayFormatter.selectedLocale(context)
            val ru = selectedLocale.language == "ru"
            return if (ru) "Отмена" else "Cancel"
        }

        fun newInstance(taskId: TaskId): TaskDetailBottomSheet {
            return TaskDetailBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_TASK_ID, taskId.value)
                    putString("focusDatasetId", HabitsApplication.component.session.datasetId)
                }
            }
        }

        fun newInstanceForCreate(draft: TaskDraft, datasetId: String): TaskDetailBottomSheet {
            return TaskDetailBottomSheet().apply {
                arguments = Bundle().apply {
                    putBundle(ARG_TASK_DRAFT, draft.toBundle())
                    putString("focusDatasetId", datasetId)
                }
            }
        }
    }
}
