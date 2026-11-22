package org.isoron.uhabits.core.commands

import org.isoron.platform.io.runInTransaction
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.containers.HabitRef
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.projection.EffectiveReadRevision
import org.isoron.uhabits.core.models.sqlite.SQLiteEntryList
import org.isoron.uhabits.core.models.sqlite.SQLiteHabitList

data class AddNumericalEntryOpCommand(
    val habitList: HabitList,
    val habit: Habit,
    val date: LocalDate,
    val deltaValue: Int,
    val notes: String,
    val opType: String = "timer_delta",
    val creditId: Long? = null
) : Command {
    override fun run() {
        if (deltaValue == 0) return
        val entries = habit.originalEntries as? SQLiteEntryList ?: return
        val sqlList = habitList as? SQLiteHabitList ?: return
        val manager = sqlList.syncManager
        val write = {
            val factory = sqlList.sqlModelFactory
            factory.database.runInTransaction {
                val receiptKey = creditId?.let { "legacy_timer_credit:${habit.uuid}" }
                if (receiptKey != null && factory.appSettingRepository.getLong(receiptKey) == creditId) {
                    return@runInTransaction
                }
                val current = entries.readStoredValue(date)
                val previous = if (current == Entry.UNKNOWN || current == Entry.SKIP) 0 else current
                val sum = previous.toLong() + deltaValue
                require(sum in 0L..Entry.MAX_SCALED_VALUE.toLong()) {
                    "Numerical entry accumulation out of range: $sum (oldValue=$previous, deltaValue=$deltaValue)"
                }
                entries.writeDeltaValue(date, sum.toInt(), notes)
                manager.recordEntryOp(habit, date, deltaValue, opType, notes, notifyQueueAppended = null)
                if (receiptKey != null) factory.appSettingRepository.putLong(receiptKey, creditId)
            }
        }
        val ref = habit.uuid?.let(::HabitRef)
        if (ref == null) write() else EffectiveReadRevision.withMutationScope(setOf(ref), write)
        entries.invalidate()
        runCatching { manager.onQueueAppended?.invoke() }
        habit.recompute()
        habit.observable.notifyListeners()
        habit.id?.let { habitList.refreshHabitFromDatabase(it, habit) }
        habitList.resort()
    }
}
