package com.medicineapp.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medicineapp.ui.common.Formatters
import com.medicineapp.util.LocaleHelper
import java.time.LocalDate
import java.time.LocalTime

/** Taken / Not taken / Snooze / Undo / I took it, pressed on a notification (works from the lock screen). */
class DoseActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val r0 = Reminder.from(intent) ?: return
        val r = if (r0.scheduledTime == null) r0.copy(scheduledTime = r0.scheduledFor(LocalDate.now())) else r0
        val scheduled = r.scheduledTime!!
        when (intent.action) {
            ACTION_TAKEN, ACTION_NOT_TAKEN -> {
                val taken = intent.action == ACTION_TAKEN
                AutoMissedWorker.cancel(context, r)
                // wait a few seconds before sending, so "Undo" can still cancel it
                DoseSync.enqueue(context, r.medicineId, scheduled, taken, DoseSync.UNDO_WINDOW_SECONDS)
                ReminderNotifier.showConfirmation(context, r, taken)
            }
            ACTION_UNDO -> {
                DoseSync.cancel(context, r.medicineId, scheduled)
                AutoMissedWorker.schedule(context, r)
                ReminderNotifier.showReminder(context, r)
            }
            ACTION_SNOOZE -> {
                val at = LocalTime.now().plusMinutes(SNOOZE_MINUTES).withSecond(0).withNano(0)
                NotificationHelper.scheduleSnooze(context, r, SNOOZE_MINUTES)
                ReminderNotifier.showSnoozed(context, r, Formatters.time(LocaleHelper.localized(context), at))
            }
            ACTION_TOOK_LATE -> {
                DoseSync.enqueue(context, r.medicineId, scheduled, taken = true)
                ReminderNotifier.showConfirmation(context, r, taken = true)
            }
        }
    }

    companion object {
        const val ACTION_TAKEN = "com.medicineapp.action.TAKEN"
        const val ACTION_NOT_TAKEN = "com.medicineapp.action.NOT_TAKEN"
        const val ACTION_SNOOZE = "com.medicineapp.action.SNOOZE"
        const val ACTION_UNDO = "com.medicineapp.action.UNDO"
        const val ACTION_TOOK_LATE = "com.medicineapp.action.TOOK_LATE"
        const val SNOOZE_MINUTES = 10L
    }
}
