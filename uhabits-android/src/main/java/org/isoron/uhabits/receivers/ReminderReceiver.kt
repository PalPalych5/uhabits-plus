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
package org.isoron.uhabits.receivers

import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Build.VERSION.SDK_INT
import android.util.Log
import org.isoron.platform.time.LocalDate
import org.isoron.platform.time.computeToday
import org.isoron.platform.time.getToday
import org.isoron.platform.time.setToday
import org.isoron.uhabits.core.commands.CreateRepetitionCommand
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.core.models.Habit

/**
 * The Android BroadcastReceiver for Loop Habit Tracker.
 *
 * All broadcast messages are received and processed by this class.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action == null) return
        val app = context.applicationContext as? HabitsApplication ?: return
        val appComponent = app.component
        setToday(computeToday(appComponent.preferences.midnightDelayHours, 0))
        if (!appComponent.session.capabilities.remindersEnabled) {
            Log.i(TAG, "Reminders disabled in active session, ignoring intent")
            return
        }
        lastReceivedIntent = intent
        val habits = appComponent.habitList
        val reminderController = appComponent.reminderController
        Log.i(TAG, String.format("Received intent: %s", intent.toString()))
        var habit: Habit? = null
        val todayMillis = getToday().unixTime
        val data = intent.data
        if (data != null) habit = habits.getById(ContentUris.parseId(data))
        if (habit != null && !org.isoron.uhabits.intents.NotificationIntentIdentity.accepts(intent, appComponent.session, habit)) {
            Log.w(TAG, "Rejected reminder intent for habit ${habit.id} due to dataset or identity mismatch")
            return
        }
        val timestamp = intent.getLongExtra("timestamp", todayMillis)
        val reminderTime = intent.getLongExtra("reminderTime", todayMillis)
        try {
            when (intent.action) {
                ACTION_SHOW_REMINDER -> {
                    if (habit == null) return
                    Log.d(
                        "ReminderReceiver",
                        String.format(
                            "onShowReminder habit=%d timestamp=%d reminderTime=%d",
                            habit.id,
                            timestamp,
                            reminderTime
                        )
                    )
                    reminderController.onShowReminder(
                        habit,
                        LocalDate.fromUnixTime(timestamp),
                        reminderTime
                    )
                }
                ACTION_DISMISS_REMINDER -> {
                    if (habit == null) return
                    Log.d("ReminderReceiver", String.format("onDismiss habit=%d", habit.id))
                    reminderController.onDismiss(habit)
                }
                ACTION_SNOOZE_REMINDER -> {
                    if (habit == null) return
                    if (SDK_INT < Build.VERSION_CODES.S) {
                        Log.d(
                            "ReminderReceiver",
                            String.format("onSnoozePressed habit=%d", habit.id)
                        )
                        reminderController.onSnoozePressed(habit, context)
                    } else {
                        Log.w(
                            "ReminderReceiver",
                            String.format(
                                "onSnoozePressed habit=%d, should be deactivated in recent versions.",
                                habit.id
                            )
                        )
                    }
                }
                ACTION_ADD_REPETITION, WidgetReceiver.ACTION_ADD_REPETITION -> {
                    if (habit == null) return
                    val date = LocalDate.fromUnixTime(timestamp)
                    Log.d("ReminderReceiver", "onAddRepetition habit=${habit.id} date=$date")
                    val entry = habit.originalEntries.get(date)
                    val pending = goAsync()
                    appComponent.commandRunner.runWithCompletion(
                        CreateRepetitionCommand(habits, habit, date, Entry.YES_MANUAL, entry.notes)
                    ) { error ->
                        try {
                            if (error == null) appComponent.notificationTray.cancel(habit)
                            else Log.e(TAG, "Could not save reminder action", error)
                        } finally { pending.finish() }
                    }
                }
                ACTION_REMOVE_REPETITION, WidgetReceiver.ACTION_REMOVE_REPETITION -> {
                    if (habit == null) return
                    val date = LocalDate.fromUnixTime(timestamp)
                    Log.d("ReminderReceiver", "onRemoveRepetition habit=${habit.id} date=$date")
                    val entry = habit.originalEntries.get(date)
                    val pending = goAsync()
                    appComponent.commandRunner.runWithCompletion(
                        CreateRepetitionCommand(habits, habit, date, Entry.NO, entry.notes)
                    ) { error ->
                        try {
                            if (error == null) appComponent.notificationTray.cancel(habit)
                            else Log.e(TAG, "Could not save reminder action", error)
                        } finally { pending.finish() }
                    }
                }
                Intent.ACTION_BOOT_COMPLETED -> {
                    Log.d("ReminderReceiver", "onBootCompleted")
                    reminderController.onBootCompleted()
                }
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "could not process intent", e)
        }
    }

    companion object {
        const val ACTION_ADD_REPETITION = "org.isoron.uhabits.ACTION_ADD_REPETITION"
        const val ACTION_REMOVE_REPETITION = "org.isoron.uhabits.ACTION_REMOVE_REPETITION"
        const val ACTION_DISMISS_REMINDER = "org.isoron.uhabits.ACTION_DISMISS_REMINDER"
        const val ACTION_SHOW_REMINDER = "org.isoron.uhabits.ACTION_SHOW_REMINDER"
        const val ACTION_SNOOZE_REMINDER = "org.isoron.uhabits.ACTION_SNOOZE_REMINDER"
        private const val TAG = "ReminderReceiver"
        var lastReceivedIntent: Intent? = null
            private set

        fun clearLastReceivedIntent() {
            lastReceivedIntent = null
        }
    }
}
