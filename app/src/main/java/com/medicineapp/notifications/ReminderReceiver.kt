package com.medicineapp.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medicineapp.MediTrackApp
import java.time.LocalDate

/** An alarm fired: show the reminder (unless already answered), start the auto-missed timer, set tomorrow's alarm. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val r0 = Reminder.from(intent) ?: return
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        val r = r0.copy(scheduledTime = r0.scheduledTime ?: r0.scheduledFor(LocalDate.now()))

        if (!snooze) NotificationHelper.scheduleNextDay(context, r)
        if (!MediTrackApp.graph.session.isLoggedIn) return

        val store = DoseStore(context)
        if (store.answer(r.medicineId, r.scheduledTime!!) != null) return // answered in the app already
        store.markFired(r.medicineId, r.name)
        ReminderNotifier.showReminder(context, r)
        if (!snooze) AutoMissedWorker.schedule(context, r)
    }

    companion object { const val EXTRA_SNOOZE = "snooze" }
}
