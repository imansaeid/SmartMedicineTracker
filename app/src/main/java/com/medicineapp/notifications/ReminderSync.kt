package com.medicineapp.notifications

import android.content.Context
import com.medicineapp.data.models.MedicineSchedule
import com.medicineapp.data.models.UserMedicine
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.domain.MedicineOverview
import com.medicineapp.util.LocaleHelper

/**
 * Makes the phone's alarms match the server: one alarm per dose time of every active medicine.
 * Runs after Home loads, so reminders also work after reinstalling or signing in on a new phone.
 */
object ReminderSync {
    fun sync(context: Context, medicines: List<UserMedicine>, schedules: List<MedicineSchedule>) {
        val ctx = LocaleHelper.localized(context)
        MedicineOverview.combine(medicines, schedules).forEach { item ->
            if (item.completed) {
                repeat(4) { NotificationHelper.cancelReminder(context, item.id, it) }
                return@forEach
            }
            item.times.forEachIndexed { i, t ->
                if (i > 3) return@forEachIndexed
                val ins = item.instructions.getOrNull(i) ?: DoseInstruction.NONE
                NotificationHelper.scheduleReminder(
                    context, item.id, item.medicine.medicineName ?: item.title,
                    "%02d:%02d".format(t.hour, t.minute),
                    if (ins == DoseInstruction.NONE) "" else ctx.getString(ins.label), i
                )
            }
            // times removed since last sync
            for (i in item.times.size until 4) NotificationHelper.cancelReminder(context, item.id, i)
        }
    }
}
