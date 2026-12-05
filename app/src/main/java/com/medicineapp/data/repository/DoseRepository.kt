package com.medicineapp.data.repository

import com.medicineapp.data.models.MarkDoseRequest
import com.medicineapp.data.network.NetworkModule
import com.medicineapp.data.network.safeApiCall

class DoseRepository(private val network: NetworkModule) {
    private val api get() = network.api

    suspend fun mark(medicineId: Int, scheduledTime: String, taken: Boolean) =
        safeApiCall { api.markDose(MarkDoseRequest(medicineId, scheduledTime, taken)) }

    suspend fun history() = safeApiCall { api.getDoseHistory() }

    /** month = "2026-12" */
    suspend fun summary(month: String) = safeApiCall { api.getDoseSummary(month) }
}
