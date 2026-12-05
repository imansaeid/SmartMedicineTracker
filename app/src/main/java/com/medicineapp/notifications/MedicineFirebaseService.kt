package com.medicineapp.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.medicineapp.MediTrackApp

/**
 * Server push (FCM). Local alarms already remind the user, so a push for a dose that was just
 * shown by an alarm is skipped (dedupe). A data message with dose details gets the full action notification.
 */
class MedicineFirebaseService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        if (!MediTrackApp.graph.session.isLoggedIn) return
        val data = message.data
        val medicineId = data["medicine_id"]?.toIntOrNull()
        val title = message.notification?.title ?: data["title"].orEmpty()
        val body = message.notification?.body ?: data["body"].orEmpty()
        val store = DoseStore(this)

        if (medicineId != null && data["time"] != null) {
            val r = Reminder(
                medicineId, data["dose_index"]?.toIntOrNull() ?: 0, data["medicine_name"].orEmpty(),
                data["time"]!!.take(5), "", data["scheduled_time"]
            )
            if (store.firedRecently(medicineId, null)) return
            store.markFired(medicineId, r.name)
            ReminderNotifier.showReminder(this, r)
            return
        }
        // Plain push ("Time to take Parol!"): skip if an alarm for that medicine just fired
        if (store.firedRecently(null, body)) return
        if (title.isNotBlank() || body.isNotBlank()) ReminderNotifier.showSimple(this, title, body)
    }

    override fun onNewToken(token: String) {
        DeviceTokenRegistrar.send(this, token)
    }
}
