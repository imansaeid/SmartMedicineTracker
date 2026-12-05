package com.medicineapp.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * If a reminder is not answered within [AFTER_MINUTES], the dose is logged as "not taken"
 * and the reminder becomes a quiet "missed" notification (with "I took it" in case they forgot to tap).
 */
class AutoMissedWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val r = Reminder(
            inputData.getInt("id", 0), inputData.getInt("index", 0), inputData.getString("name").orEmpty(),
            inputData.getString("time").orEmpty(), inputData.getString("instruction").orEmpty(),
            inputData.getString("scheduled")
        )
        val scheduled = r.scheduledTime ?: return Result.failure()
        if (DoseStore(applicationContext).answer(r.medicineId, scheduled) != null) return Result.success()
        DoseSync.enqueue(applicationContext, r.medicineId, scheduled, taken = false)
        ReminderNotifier.showMissed(applicationContext, r)
        return Result.success()
    }

    companion object {
        const val AFTER_MINUTES = 60L

        private fun name(r: Reminder) = "missed_${r.medicineId}_${r.scheduledTime}"

        fun schedule(context: Context, r: Reminder) {
            val request = OneTimeWorkRequestBuilder<AutoMissedWorker>()
                .setInitialDelay(AFTER_MINUTES, TimeUnit.MINUTES)
                .setInputData(workDataOf(
                    "id" to r.medicineId, "index" to r.doseIndex, "name" to r.name, "time" to r.time,
                    "instruction" to r.instruction, "scheduled" to r.scheduledTime
                ))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(r), ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, r: Reminder) {
            WorkManager.getInstance(context).cancelUniqueWork(name(r))
        }
    }
}
