package com.medicineapp.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.messaging.FirebaseMessaging
import com.medicineapp.MediTrackApp
import com.medicineapp.data.models.DeviceTokenRequest
import com.medicineapp.data.network.ApiResult
import com.medicineapp.data.network.safeApiCall

/** Sends this phone's FCM token to the backend (POST api/device-token/) so the server can push reminders. */
object DeviceTokenRegistrar {

    fun register(context: Context) {
        if (!MediTrackApp.graph.session.isLoggedIn) return
        runCatching {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { send(context, it) }
                .addOnFailureListener { Log.w("DeviceToken", "No FCM token: ${it.message}") }
        }.onFailure { Log.w("DeviceToken", "Firebase not available: ${it.message}") }
    }

    fun send(context: Context, token: String) {
        if (!MediTrackApp.graph.session.isLoggedIn) return
        val request = OneTimeWorkRequestBuilder<DeviceTokenWorker>()
            .setInputData(workDataOf("token" to token))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("device_token", ExistingWorkPolicy.REPLACE, request)
    }
}

class DeviceTokenWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val token = inputData.getString("token") ?: return Result.failure()
        if (!MediTrackApp.graph.session.isLoggedIn) return Result.failure()
        return when (safeApiCall { MediTrackApp.graph.network.api.saveDeviceToken(DeviceTokenRequest(token)) }) {
            is ApiResult.Success -> Result.success()
            ApiResult.NetworkError -> Result.retry()
            is ApiResult.Error -> Result.failure()
        }
    }
}
