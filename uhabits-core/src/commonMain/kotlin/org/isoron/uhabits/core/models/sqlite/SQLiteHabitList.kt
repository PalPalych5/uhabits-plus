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
package org.isoron.uhabits.core.models.sqlite

import me.tatarka.inject.annotations.Inject
import org.isoron.platform.Synchronized
import org.isoron.platform.io.runInTransaction
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.containers.facade.HabitOrganizationFacade
import org.isoron.uhabits.core.containers.facade.OrganizationAuthorityMode
import org.isoron.uhabits.core.database.AppSettingRepository
import org.isoron.uhabits.core.database.HabitData
import org.isoron.uhabits.core.database.HabitGoalData
import org.isoron.uhabits.core.database.HabitGoalRepository
import org.isoron.uhabits.core.database.HabitRepository
import org.isoron.uhabits.core.database.HabitExtensionData
import org.isoron.uhabits.core.database.HabitExtensionRepository
import org.isoron.uhabits.core.models.DayTier
import org.isoron.uhabits.core.models.HabitBlock
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitGoal
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.HabitMatcher
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.MissingDataPolicy
import org.isoron.uhabits.core.models.ModelFactory
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.core.models.memory.MemoryHabitList
import org.isoron.uhabits.core.sync.SyncManager

@Inject
class SQLiteHabitList(private val modelFactory: ModelFactory) : HabitList() {
    internal val sqlModelFactory: SQLModelFactory
        get() = modelFactory as SQLModelFactory
    private val repository: HabitRepository = sqlModelFactory.habitRepository
    private val extensionRepository: HabitExtensionRepository =
        (modelFactory as SQLModelFactory).habitExtensionRepository
    private val goalRepository: HabitGoalRepository =
        (modelFactory as SQLModelFactory).habitGoalRepository
    private val appSettingRepository: AppSettingRepository =
        (modelFactory as SQLModelFactory).appSettingRepository
    val syncManager: SyncManager =
        (modelFactory as SQLModelFactory).syncManager
    private val list: MemoryHabitList = MemoryHabitList()
    private var loaded = false

    var authorityMode: OrganizationAuthorityMode = OrganizationAuthorityMode.LEGACY
        set(value) {
            field = value
            extensionRepository.authorityMode = value
            (modelFactory as? SQLModelFactory)?.habitBlockRepository?.authorityMode = value
            syncManager.authorityMode = value
        }

    override var organizationFacade: HabitOrganizationFacade? = null
        set(value) {
            field = value
            list.organizationFacade = value
            if (value != null) {
                authorityMode = value.mode
            }
        }

    override var globalStatisticsStartDate: LocalDate? = null
        set(value) {
            field = value
            appSettingRepository.putLong(GLOBAL_STATS_START_KEY, value?.unixTime)
            list.globalStatisticsStartDate = value
            for (habit in list) {
                habit.globalStatisticsStartDate = value
                habit.recompute()
            }
            observable.notifyListeners()
        }

    private fun loadRecords() {
        if (loaded) return
        org.isoron.uhabits.core.io.HabitStartupTiming.mark("repository.load.begin")
        loaded = true
        list.removeAll()
        list.setBlocks(getBlocks())
        list.organizationFacade = organizationFacade
        globalStatisticsStartDate =
            appSettingRepository.getLong(GLOBAL_STATS_START_KEY)?.let(LocalDate::fromUnixTime)
        org.isoron.uhabits.core.io.HabitStartupTiming.mark("repository.findAll.begin")
        val records = repository.findAll()
        org.isoron.uhabits.core.io.HabitStartupTiming.mark("repository.findAll.end")
        var shouldRebuildOrder = false
        val hydrated = records.asSequence().mapIndexed { expectedPosition, rec ->
            if (rec.position != expectedPosition) shouldRebuildOrder = true
            val h = modelFactory.buildHabit()
            copyTo(rec, h)
            extensionRepository.findByHabitId(rec.id!!)?.let { extension ->
                h.dayTier = DayTier.fromString(extension.dayTier)
                h.timerEnabled = extension.timerEnabled
                h.blockId = extension.blockId
                h.statisticsStartDate = extension.statsStartTimestamp?.let(LocalDate::fromUnixTime)
                h.missingDataPolicy = MissingDataPolicy.fromInt(extension.missingDataPolicy)
            }
            h.goalHistory = goalRepository.findAllByHabitId(rec.id!!).map(::toGoal).toMutableList()
            h.globalStatisticsStartDate = globalStatisticsStartDate
            (h.originalEntries as SQLiteEntryList).habitId = h.id
            (h.originalEntries as SQLiteEntryList).habitUuid = h.uuid
            // Populate computedEntries, scores, and streaks from raw DB entries so that
            // Statistics overview / HabitCardListCache never see an empty computed cache.
            // Without this call, any sync or DB reload would leave computedEntries empty,
            // causing all habits to show 0 / UNKNOWN in the UI.
            h.recompute()
            h
        }
        list.addAllForHydration(hydrated)
        org.isoron.uhabits.core.io.HabitStartupTiming.mark("repository.hydrateRecompute.end")
        if (shouldRebuildOrder) rebuildOrder()
        org.isoron.uhabits.core.io.HabitStartupTiming.mark("repository.load.end")
    }

    @Synchronized
    override fun add(habit: Habit) {
        loadRecords()
        require(list.indexOf(habit) < 0) { "habit already added" }
        habit.position = size()
        val data = copyFrom(habit)
        data.updatedAt = syncManager.now()
        val id = repository.insert(data)
        habit.id = id
        if (authorityMode == OrganizationAuthorityMode.CONTAINER_LOCAL) {
            habit.blockId = null
        }
        extensionRepository.upsert(habit.toExtensionData())
        val habitUuid = habit.uuid ?: "habit-$id"
        goalRepository.replaceAll(id, habit.normalizedGoalHistory().map { it.toGoalData(id, habitUuid) }, data.updatedAt)
        (habit.originalEntries as SQLiteEntryList).habitId = id
        (habit.originalEntries as SQLiteEntryList).habitUuid = habit.uuid
        habit.globalStatisticsStartDate = globalStatisticsStartDate
        list.add(habit)
        observable.notifyListeners()
    }

    @Synchronized
    override fun getById(id: Long): Habit? {
        loadRecords()
        return list.getById(id)
    }

    @Synchronized
    override fun getByUUID(uuid: String?): Habit? {
        loadRecords()
        return list.getByUUID(uuid)
    }

    @Synchronized
    override fun getByPosition(position: Int): Habit {
        loadRecords()
        return list.getByPosition(position)
    }

    @Synchronized
    override fun getFiltered(matcher: HabitMatcher?): HabitList {
        loadRecords()
        return list.getFiltered(matcher)
    }

    @set:Synchronized
    override var primaryOrder: Order
        get() = list.primaryOrder
        set(order) {
            list.primaryOrder = order
            observable.notifyListeners()
        }

    @set:Synchronized
    override var secondaryOrder: Order
        get() = list.secondaryOrder
        set(order) {
            list.secondaryOrder = order
            observable.notifyListeners()
        }

    @set:Synchronized
    override var dayTierSortOrder: List<DayTier>
        get() = list.dayTierSortOrder
        set(order) {
            list.dayTierSortOrder = order
            observable.notifyListeners()
        }

    @Synchronized
    override fun indexOf(h: Habit): Int {
        loadRecords()
        return list.indexOf(h)
    }

    @Synchronized
    override fun iterator(): Iterator<Habit> {
        loadRecords()
        return list.iterator()
    }

    @Synchronized
    private fun rebuildOrder() {
        val records = repository.findAll()
        for ((pos, r) in records.withIndex()) {
            if (r.position != pos) {
                r.position = pos
                repository.update(r)
            }
        }
    }

    @Synchronized
    override fun remove(h: Habit) {
        loadRecords()
        list.remove(h)
        val data = copyFrom(h)
        data.updatedAt = syncManager.now()
        data.deletedAt = data.updatedAt
        repository.update(data)
        extensionRepository.delete(h.id!!)
        rebuildOrder()
        observable.notifyListeners()
    }

    @Synchronized
    override fun removeAll() {
        if (authorityMode == OrganizationAuthorityMode.CONTAINER_LOCAL) {
            throw UnsupportedOperationException("removeAll() hard purge is prohibited in CONTAINER_LOCAL mode")
        }
        list.removeAll()
        extensionRepository.deleteAll()
        appSettingRepository.delete(GLOBAL_STATS_START_KEY)
        repository.execSQL("delete from repetitions")
        repository.execSQL("delete from HabitGoals")
        runCatching { repository.execSQL("delete from HabitPlacementHistory") }
        runCatching { repository.execSQL("delete from HabitPlacements") }
        runCatching { repository.execSQL("delete from HabitVisualIdentities") }
        runCatching { repository.execSQL("delete from Contributions") }
        runCatching { repository.execSQL("delete from SourceRules") }
        repository.execSQL("delete from habits")
        observable.notifyListeners()
    }

    @Synchronized
    override fun reorder(from: Habit, to: Habit) {
        loadRecords()
        val fromPos = from.position
        val toPos = to.position
        list.reorder(from, to)
        if (toPos < fromPos) {
            repository.execSQL(
                "update habits set position = position + 1 " +
                    "where position >= $toPos and position < $fromPos"
            )
        } else {
            repository.execSQL(
                "update habits set position = position - 1 " +
                    "where position > $fromPos and position <= $toPos"
            )
        }
        val data = copyFrom(from)
        data.position = toPos
        repository.update(data)
        observable.notifyListeners()
    }

    @Synchronized
    override fun repair() {
        loadRecords()
        rebuildOrder()
        observable.notifyListeners()
    }

    @Synchronized
    override fun size(): Int {
        loadRecords()
        return list.size()
    }

    @Synchronized
    override fun update(habits: List<Habit>) {
        loadRecords()
        list.update(habits)
        for (h in habits) {
            val scope = h.uuid?.let { setOf(org.isoron.uhabits.core.containers.HabitRef(it)) }
            val updateBlock = { writeHabit(h, syncManager.now()) }
            if (scope != null) {
                org.isoron.uhabits.core.models.projection.EffectiveReadRevision.withMutationScope(scope, updateBlock)
            } else {
                updateBlock()
            }
        }
        observable.notifyListeners()
    }

    private fun writeHabit(habit: Habit, updatedAt: Long) {
        val data = copyFrom(habit)
        data.updatedAt = updatedAt
        data.deletedAt = null
        repository.update(data)
        extensionRepository.upsert(habit.toExtensionData())
        val id = requireNotNull(habit.id)
        val uuid = habit.uuid ?: "habit-${habit.id}"
        goalRepository.replaceAll(id, habit.normalizedGoalHistory().map { it.toGoalData(id, uuid) }, updatedAt)
        habit.globalStatisticsStartDate = globalStatisticsStartDate
    }

    @Synchronized
    internal fun updateGoal(habit: Habit, replacement: Habit, effectiveDate: LocalDate) {
        val id = requireNotNull(habit.id)
        val uuid = requireNotNull(habit.uuid)
        val updatedAt = syncManager.now()
        val retained = replacement.normalizedGoalHistory().map { it.effectiveDate.unixTime }.toSet()
        org.isoron.uhabits.core.models.projection.EffectiveReadRevision.withMutationScope(
            setOf(org.isoron.uhabits.core.containers.HabitRef(uuid))
        ) {
            sqlModelFactory.database.runInTransaction {
                val removed = goalRepository.findAllByHabitId(id).filter { it.effectiveTimestamp !in retained }
                writeHabit(replacement, updatedAt)
                removed.forEach { syncManager.enqueueGoalChange(uuid, it, deleted = true, updatedAt = updatedAt) }
                val newGoal = requireNotNull(goalRepository.findByHabitAndTimestamp(id, effectiveDate.unixTime))
                syncManager.enqueueGoalChange(uuid, newGoal, deleted = false, updatedAt = updatedAt)
            }
        }
        habit.copyFrom(replacement)
    }

    override fun onEntriesChanged() {
        list.onEntriesChanged()
        org.isoron.uhabits.core.io.HabitResortDiagnostics.measure("sqlite.notify", this) { observable.notifyListeners() }
    }

    override fun resort() {
        org.isoron.uhabits.core.io.HabitResortDiagnostics.measure("sqlite.blocks", this) { list.setBlocks(getBlocks()) }
        org.isoron.uhabits.core.io.HabitResortDiagnostics.measure("sqlite.facadeAssignment", this) { list.organizationFacade = organizationFacade }
        org.isoron.uhabits.core.io.HabitResortDiagnostics.measure("sqlite.explicitResort", this) { list.resort() }
        org.isoron.uhabits.core.io.HabitResortDiagnostics.measure("sqlite.notify", this) { observable.notifyListeners() }
    }

    @Synchronized
    fun reload() {
        loaded = false
    }

    @Synchronized
    fun reloadAndNotify() {
        loaded = false
        observable.notifyListeners()
    }

    override fun getBlocks(): List<HabitBlock> {
        val blockRepository = (modelFactory as SQLModelFactory).habitBlockRepository
        return blockRepository.findAll().map {
            HabitBlock(
                id = it.id,
                name = it.name,
                color = PaletteColor(it.color),
                icon = it.icon,
                position = it.position,
                isArchived = it.isArchived
            )
        }
    }

    companion object {
        private fun Habit.toExtensionData(): HabitExtensionData = HabitExtensionData(
            habitId = id!!,
            dayTier = dayTier.name,
            timerEnabled = timerEnabled,
            blockId = blockId,
            statsStartTimestamp = statisticsStartDate?.unixTime,
            missingDataPolicy = missingDataPolicy?.value
        )

        private fun HabitGoal.toGoalData(habitId: Long, habitUuid: String): HabitGoalData = HabitGoalData(
            habitId = habitId,
            uuid = "$habitUuid:goal:${effectiveDate.unixTime}",
            effectiveTimestamp = effectiveDate.unixTime,
            freqNum = frequency.numerator,
            freqDen = frequency.denominator,
            targetType = targetType.value,
            targetValue = targetValue,
            unit = unit
        )

        private fun toGoal(data: HabitGoalData): HabitGoal = HabitGoal(
            effectiveDate = LocalDate.fromUnixTime(data.effectiveTimestamp),
            frequency = Frequency(data.freqNum, data.freqDen),
            targetType = NumericalHabitType.fromInt(data.targetType),
            targetValue = data.targetValue,
            unit = data.unit
        )

        fun copyFrom(habit: Habit): HabitData {
            val (numerator, denominator) = habit.frequency
            return HabitData(
                id = habit.id,
                name = habit.name,
                description = habit.description,
                question = habit.question,
                freqNum = numerator,
                freqDen = denominator,
                color = habit.color.paletteIndex,
                position = habit.position,
                reminderHour = habit.reminder?.hour,
                reminderMin = habit.reminder?.minute,
                reminderDays = habit.reminder?.days?.toInteger() ?: 0,
                highlight = 0,
                archived = if (habit.isArchived) 1 else 0,
                type = habit.type.value,
                targetValue = habit.targetValue,
                targetType = habit.targetType.value,
                unit = habit.unit,
                uuid = habit.uuid
            )
        }

        fun copyTo(data: HabitData, habit: Habit) {
            habit.id = data.id
            habit.name = data.name
            habit.description = data.description
            habit.question = data.question
            habit.frequency = Frequency(data.freqNum, data.freqDen)
            habit.color = PaletteColor(data.color)
            habit.isArchived = data.archived != 0
            habit.type = HabitType.fromInt(data.type)
            habit.targetType = NumericalHabitType.fromInt(data.targetType)
            habit.targetValue = data.targetValue
            habit.unit = data.unit
            habit.position = data.position
            habit.uuid = data.uuid ?: habit.uuid ?: @OptIn(kotlin.uuid.ExperimentalUuidApi::class) kotlin.uuid.Uuid.random().toHexString()
            if (data.reminderHour != null && data.reminderMin != null) {
                habit.reminder = Reminder(
                    data.reminderHour!!,
                    data.reminderMin!!,
                    WeekdayList(data.reminderDays)
                )
            }
        }

        private const val GLOBAL_STATS_START_KEY = "global_stats_start_timestamp"
    }
}
