package com.medicineapp

import android.content.Context
import com.medicineapp.data.local.AppPrefs
import com.medicineapp.data.local.SessionManager
import com.medicineapp.data.network.NetworkModule
import com.medicineapp.data.repository.AuthRepository
import com.medicineapp.data.repository.HealthRepository

/**
 * Simple dependency container (manual dependency injection).
 * Created once in [MediTrackApp]; ViewModels read their repositories from here.
 */
class AppGraph(context: Context) {
    val prefs = AppPrefs(context)
    val session = SessionManager(context)
    val network = NetworkModule(prefs, session)

    val authRepository by lazy { AuthRepository(network, session) }
    val healthRepository by lazy { HealthRepository(network) }
}
