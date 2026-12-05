package com.medicineapp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.UpdateProfileRequest
import com.medicineapp.data.network.ApiResult
import com.medicineapp.data.network.safeApiCall
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Year

enum class HealthList { CONDITIONS, ALLERGIES }

/** Snapshot of everything the profile screen shows. */
data class ProfileUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val errorRes: Int? = null,
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val gender: String = "",
    val birthYear: Int = 0,
    val heightCm: Int = 0,
    val weightKg: Float = 0f,
    val conditions: List<String> = emptyList(),
    val allergies: List<String> = emptyList(),
    val conditionsReviewed: Boolean = false,
    val allergiesReviewed: Boolean = false,
    val safetyActive: Boolean = false,
    val saving: Boolean = false,
    val sheetErrorRes: Int? = null,
    val sheetErrorText: String? = null,
    /** bumps when a sheet saved successfully, so it can close */
    val savedCount: Int = 0
) {
    val age: Int? get() = birthYear.takeIf { it > 0 }?.let { Year.now().value - it }
    val bmi: Float? get() = if (heightCm > 0 && weightKg > 0) weightKg / ((heightCm / 100f) * (heightCm / 100f)) else null

    /** Each item the safety checks can use. Name + email are always there. */
    private val checks: List<Pair<Boolean, Int>>
        get() = listOf(
            true to 0, true to 0,
            phone.isNotBlank() to R.string.missing_phone,
            gender.isNotBlank() to R.string.missing_gender,
            (birthYear > 0) to R.string.missing_birth,
            (heightCm > 0 && weightKg > 0) to R.string.missing_body,
            (conditions.isNotEmpty() || conditionsReviewed) to R.string.missing_conditions,
            (allergies.isNotEmpty() || allergiesReviewed) to R.string.missing_allergies,
            safetyActive to R.string.missing_safety
        )

    val completion: Int get() = checks.count { it.first } * 100 / checks.size
    /** What to fill next (string res), or null when complete */
    val nextMissing: Int? get() = checks.firstOrNull { !it.first }?.second
}

class ProfileViewModel : ViewModel() {
    private val graph = MediTrackApp.graph
    private val session get() = graph.session

    private val _state = MutableStateFlow(fromSession(ProfileUiState()))
    val state: StateFlow<ProfileUiState> = _state
    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val birthYears: List<Int> = Year.now().value.let { now -> ((now - 100)..(now - 12)).reversed().toList() }

    init { load() }

    private fun fromSession(s: ProfileUiState) = s.copy(
        name = session.name, email = session.email, phone = session.phone, gender = session.gender,
        birthYear = session.birthYear, heightCm = session.heightCm, weightKg = session.weightKg,
        conditionsReviewed = session.conditionsReviewed, allergiesReviewed = session.allergiesReviewed
    )

    fun refresh() = load(pull = true)

    fun load(pull: Boolean = false) {
        _state.update { fromSession(it).copy(loading = !pull && it.loading, refreshing = pull, errorRes = null) }
        viewModelScope.launch {
            val health = graph.healthRepository
            val d = async { health.getDiseases() }
            val a = async { health.getAllergies() }
            val sp = async { health.isSafetyProfileActive() }
            val dr = d.await(); val ar = a.await(); val sr = sp.await()
            val network = listOf(dr, ar, sr).any { it is ApiResult.NetworkError }
            _state.update {
                it.copy(
                    loading = false, refreshing = false,
                    conditions = (dr as? ApiResult.Success)?.data ?: it.conditions,
                    allergies = (ar as? ApiResult.Success)?.data ?: it.allergies,
                    safetyActive = (sr as? ApiResult.Success)?.data?.active ?: it.safetyActive,
                    errorRes = if (network) R.string.error_network else null
                )
            }
        }
    }

    fun setSafety(active: Boolean) {
        if (_state.value.safetyActive == active) return
        _state.update { it.copy(safetyActive = active) }
        viewModelScope.launch {
            val r = graph.healthRepository.setSafetyProfile(active)
            if (r is ApiResult.Success) {
                _messages.send(if (active) R.string.safety_turned_on else R.string.safety_turned_off)
            } else {
                _state.update { it.copy(safetyActive = !active) }
                _messages.send(if (r is ApiResult.NetworkError) R.string.error_network else R.string.error_generic)
            }
        }
    }

    fun saveList(kind: HealthList, names: List<String>) {
        _state.update { it.copy(saving = true, sheetErrorRes = null, sheetErrorText = null) }
        viewModelScope.launch {
            val health = graph.healthRepository
            val r = if (kind == HealthList.CONDITIONS) health.saveDiseases(names) else health.saveAllergies(names)
            if (r is ApiResult.Success) {
                if (kind == HealthList.CONDITIONS) session.conditionsReviewed = true else session.allergiesReviewed = true
                _state.update {
                    fromSession(it).copy(
                        saving = false, savedCount = it.savedCount + 1,
                        conditions = if (kind == HealthList.CONDITIONS) names else it.conditions,
                        allergies = if (kind == HealthList.ALLERGIES) names else it.allergies
                    )
                }
                _messages.send(R.string.profile_saved)
            } else {
                _state.update { it.copy(saving = false, sheetErrorRes = if (r is ApiResult.NetworkError) R.string.error_network else R.string.error_generic) }
            }
        }
    }

    fun savePersonal(name: String, email: String, phone: String, gender: String, birthYear: Int, height: Int, weight: Float) {
        _state.update { it.copy(saving = true, sheetErrorRes = null, sheetErrorText = null) }
        viewModelScope.launch {
            val nameChanged = name.trim() != session.name
            val emailChanged = !email.trim().equals(session.email, ignoreCase = true)
            if (nameChanged || emailChanged) {
                val r = safeApiCall {
                    graph.network.api.updateProfile(
                        UpdateProfileRequest(name.trim().takeIf { nameChanged }, email.trim().takeIf { emailChanged })
                    )
                }
                if (r !is ApiResult.Success) {
                    _state.update {
                        it.copy(
                            saving = false,
                            sheetErrorRes = when {
                                r is ApiResult.NetworkError -> R.string.error_network
                                emailChanged && (r as? ApiResult.Error)?.code?.let { c -> c >= 500 } == true -> R.string.error_email_in_use
                                (r as? ApiResult.Error)?.code?.let { c -> c in 400..499 } != true -> R.string.error_generic
                                (r as? ApiResult.Error)?.message == null -> R.string.error_generic
                                else -> null
                            },
                            sheetErrorText = (r as? ApiResult.Error)?.message?.takeIf { (r.code) in 400..499 }
                        )
                    }
                    return@launch
                }
                session.name = name.trim()
                session.email = email.trim()
            }
            // kept on the phone until the backend stores them
            session.phone = phone.trim()
            session.gender = gender
            session.birthYear = birthYear
            session.heightCm = height
            session.weightKg = weight
            _state.update { fromSession(it).copy(saving = false, savedCount = it.savedCount + 1) }
            _messages.send(R.string.profile_saved)
        }
    }

    fun clearSheetError() = _state.update { it.copy(sheetErrorRes = null, sheetErrorText = null) }
}
