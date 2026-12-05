package com.medicineapp.ui.medicines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.network.ApiResult
import com.medicineapp.domain.MedicineOverview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MedicinesUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val errorRes: Int? = null,
    val all: List<MedicineOverview> = emptyList(),
    val showCompleted: Boolean = false,
    val query: String = ""
) {
    val visible: List<MedicineOverview>
        get() = all.filter { it.completed == showCompleted }
            .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
}

class MedicinesViewModel : ViewModel() {
    private val repo = MediTrackApp.graph.medicineRepository

    private val _state = MutableStateFlow(MedicinesUiState())
    val state: StateFlow<MedicinesUiState> = _state

    init { load() }

    fun refresh() = load(pull = true)
    fun reloadQuietly() = load(quiet = true)

    fun setFilter(completed: Boolean) = _state.update { it.copy(showCompleted = completed) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    private fun load(pull: Boolean = false, quiet: Boolean = false) {
        _state.update { it.copy(loading = !pull && !quiet && it.all.isEmpty(), refreshing = pull, errorRes = null) }
        viewModelScope.launch {
            val meds = async { repo.myMedicines() }
            val schedules = async { repo.schedules() }
            val m = meds.await()
            val s = schedules.await()
            if (m is ApiResult.Success && s is ApiResult.Success) {
                _state.update {
                    it.copy(loading = false, refreshing = false, all = MedicineOverview.combine(m.data, s.data))
                }
            } else {
                val network = m is ApiResult.NetworkError || s is ApiResult.NetworkError
                _state.update {
                    it.copy(loading = false, refreshing = false,
                        errorRes = if (network) R.string.error_network else R.string.error_generic)
                }
            }
        }
    }
}
