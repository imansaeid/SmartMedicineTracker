package com.medicineapp.data.repository

import com.medicineapp.data.models.SafetyProfile
import com.medicineapp.data.models.SaveAllergiesRequest
import com.medicineapp.data.models.SaveDiseasesRequest
import com.medicineapp.data.network.ApiResult
import com.medicineapp.data.network.NetworkModule
import com.medicineapp.data.network.safeApiCall

/** Chronic diseases, drug allergies and the safety-profile switch. */
class HealthRepository(private val network: NetworkModule) {

    suspend fun getDiseases(): ApiResult<List<String>> =
        when (val r = safeApiCall { network.api.getChronicDiseases() }) {
            is ApiResult.Success -> ApiResult.Success(r.data.map { it.diseaseName }, r.code)
            is ApiResult.Error -> r
            ApiResult.NetworkError -> ApiResult.NetworkError
        }

    suspend fun saveDiseases(names: List<String>) =
        safeApiCall { network.api.saveChronicDiseases(SaveDiseasesRequest(names)) }

    suspend fun getAllergies(): ApiResult<List<String>> =
        when (val r = safeApiCall { network.api.getAllergies() }) {
            is ApiResult.Success -> ApiResult.Success(r.data.map { it.allergyName }, r.code)
            is ApiResult.Error -> r
            ApiResult.NetworkError -> ApiResult.NetworkError
        }

    suspend fun saveAllergies(names: List<String>) =
        safeApiCall { network.api.saveAllergies(SaveAllergiesRequest(names)) }

    suspend fun isSafetyProfileActive() =
        safeApiCall { network.api.getSafetyProfile() }

    suspend fun setSafetyProfile(active: Boolean) =
        safeApiCall { network.api.setSafetyProfile(SafetyProfile(active)) }
}
