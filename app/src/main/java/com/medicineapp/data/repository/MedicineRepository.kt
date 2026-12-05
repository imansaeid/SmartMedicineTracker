package com.medicineapp.data.repository

import com.medicineapp.data.models.*
import com.medicineapp.data.network.NetworkModule
import com.medicineapp.data.network.safeApiCall

class MedicineRepository(private val network: NetworkModule) {
    private val api get() = network.api

    suspend fun myMedicines() = safeApiCall { api.getUserMedicines() }
    suspend fun search(query: String) = safeApiCall { api.searchMedicine(query) }
    suspend fun add(request: AddMedicineRequest) = safeApiCall { api.addMedicine(request) }
    suspend fun update(id: Int, request: UpdateMedicineRequest) = safeApiCall { api.updateMedicine(id, request) }
    suspend fun delete(id: Int) = safeApiCall { api.deleteMedicine(id) }

    suspend fun schedules() = safeApiCall { api.getSchedules() }
    suspend fun addSchedule(request: AddScheduleRequest) = safeApiCall { api.addSchedule(request) }

    suspend fun interactionCount() = safeApiCall { api.getInteractionCount() }

    suspend fun identify(text: String) = safeApiCall { api.identifyMedicine(IdentifyRequest(text)) }
    suspend fun aiSave(request: AiSaveRequest) = safeApiCall { api.aiSave(request) }
}
