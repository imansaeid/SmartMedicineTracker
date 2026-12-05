package com.medicineapp.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.medicineapp.MediTrackApp
import com.medicineapp.data.network.ApiResult
import java.util.concurrent.TimeUnit

/**
 * Sends dose answers to the server with WorkManager: it waits for a connection and retries,
 * so a dose marked offline (or from the lock screen) is never lost.
 */
object DoseSync {
    const val UNDO_WINDOW_SECONDS = 8L

    private fun name(medicineId: Int, scheduled: String) = "mark_${medicineId}_$scheduled"

    fun enqueue(context: Context, medicineId: Int, scheduled: String, taken: Boolean, delaySeconds: Long = 0) {
        DoseStore(context).mark(medicineId, scheduled, taken)
        val request = OneTimeWorkRequestBuilder<MarkDoseWorker>()
            .setInputData(workDataOf("id" to medicineId, "scheduled" to scheduled, "taken" to taken))
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name(medicineId, scheduled), ExistingWorkPolicy.REPLACE, request)
    }

    /** Undo: the answer has not been sent yet (it waits [UNDO_WINDOW_SECONDS]), so just drop it. */
    fun cancel(context: Context, medicineId: Int, scheduled: String) {
        WorkManager.getInstance(context).cancelUniqueWork(name(medicineId, scheduled))
        DoseStore(context).remove(medicineId, scheduled)
    }
}

class MarkDoseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getInt("id", 0)
        val scheduled = inputData.getString("scheduled") ?: return Result.failure()
        val taken = inputData.getBoolean("taken", true)
        if (!MediTrackApp.graph.session.isLoggedIn) return Result.failure()
        return when (val r = MediTrackApp.graph.doseRepository.mark(id, scheduled, taken)) {
            is ApiResult.Success -> {
                DoseStore(applicationContext).setSynced(id, scheduled)
                Result.success()
            }
            ApiResult.NetworkError -> Result.retry()
            is ApiResult.Error -> if (r.code >= 500 || r.code == -1) Result.retry() else Result.failure()
        }
    }
}
