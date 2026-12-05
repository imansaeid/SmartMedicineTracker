package com.medicineapp.ui.medicines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.DoseLog
import com.medicineapp.data.models.UpdateMedicineRequest
import com.medicineapp.data.network.ApiResult
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.domain.DoseTimes
import com.medicineapp.domain.MedicineOverview
import com.medicineapp.notifications.NotificationHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Taken / scheduled count of one day in the 7-day strip. null = nothing scheduled that day. */
data class DayAdherence(val date: LocalDate, val taken: Int, val total: Int)

data class MedicineDetailUiState(
    val loading: Boolean = true,
    val errorRes: Int? = null,
    val item: MedicineOverview? = null,
    val week: List<DayAdherence> = emptyList(),
    val saving: Boolean = false,
    val editErrorRes: Int? = null
)

sealed interface DetailEvent {
    data object Deleted : DetailEvent
    data object Updated : DetailEvent
    data class Error(val res: Int) : DetailEvent
}

class MedicineDetailViewModel(handle: SavedStateHandle) : ViewModel() {
    private val medicineId: Int = handle[MedicineDetailFragment.ARG_ID] ?: -1
    private val medicines = MediTrackApp.graph.medicineRepository
    private val doses = MediTrackApp.graph.doseRepository

    private val _state = MutableStateFlow(MedicineDetailUiState())
    val state: StateFlow<MedicineDetailUiState> = _state
    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = it.item == null, errorRes = null) }
        viewModelScope.launch {
            val m = async { medicines.myMedicines() }
            val s = async { medicines.schedules() }
            val h = async { doses.history() }
            val mr = m.await(); val sr = s.await(); val hr = h.await()
            if (mr !is ApiResult.Success || sr !is ApiResult.Success) {
                val network = mr is ApiResult.NetworkError || sr is ApiResult.NetworkError
                _state.update { it.copy(loading = false, errorRes = if (network) R.string.error_network else R.string.error_generic) }
                return@launch
            }
            val item = MedicineOverview.combine(mr.data, sr.data).firstOrNull { it.id == medicineId }
            if (item == null) {
                _state.update { it.copy(loading = false, errorRes = R.string.error_generic) }
                return@launch
            }
            val logs = (hr as? ApiResult.Success)?.data.orEmpty()
            _state.update { it.copy(loading = false, item = item, week = lastWeek(item, logs)) }
        }
    }

    private fun lastWeek(item: MedicineOverview, logs: List<DoseLog>): List<DayAdherence> {
        val today = LocalDate.now()
        val mine = logs.filter { it.medicine == item.id && it.taken }
            .mapNotNull { DoseTimes.parseServerDateTime(it.scheduledTime)?.toLocalDate() }
        val start = runCatching { LocalDate.parse(item.medicine.startDate) }.getOrNull()
        val end = item.medicine.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return (6 downTo 0).map { back ->
            val day = today.minusDays(back.toLong())
            val active = (start == null || !day.isBefore(start)) && (end == null || !day.isAfter(end))
            val total = if (active) item.times.size else 0
            DayAdherence(day, mine.count { it == day }.coerceAtMost(total), total)
        }
    }

    fun save(dosage: String, endDate: LocalDate?, instructions: List<DoseInstruction>) {
        val item = _state.value.item ?: return
        if (item.permanent.not() && endDate != null) {
            val start = runCatching { LocalDate.parse(item.medicine.startDate) }.getOrNull()
            if (start != null && endDate.isBefore(start)) {
                _state.update { it.copy(editErrorRes = R.string.error_end_before_start) }
                return
            }
        }
        _state.update { it.copy(saving = true, editErrorRes = null) }
        viewModelScope.launch {
            val request = UpdateMedicineRequest(
                dosage = dosage.trim().ifBlank { null },
                instructions = DoseInstruction.encode(instructions),
                endDate = if (item.permanent) null else endDate?.toString(),
                durationType = if (item.permanent) "permanent" else "temporary"
            )
            when (val r = medicines.update(item.id, request)) {
                is ApiResult.Success -> {
                    rescheduleReminders(item.copy(instructions = instructions))
                    _state.update { it.copy(saving = false) }
                    _events.send(DetailEvent.Updated)
                    load()
                }
                else -> _state.update {
                    it.copy(saving = false,
                        editErrorRes = if (r is ApiResult.NetworkError) R.string.error_network else R.string.error_generic)
                }
            }
        }
    }

    fun delete() {
        val item = _state.value.item ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            when (val r = medicines.delete(item.id)) {
                is ApiResult.Success -> {
                    val ctx = MediTrackApp.instance
                    repeat(MAX_DOSES) { NotificationHelper.cancelReminder(ctx, item.id, it) }
                    _events.send(DetailEvent.Deleted)
                }
                else -> {
                    _state.update { it.copy(saving = false) }
                    _events.send(DetailEvent.Error(if (r is ApiResult.NetworkError) R.string.error_network else R.string.error_generic))
                }
            }
        }
    }

    private fun rescheduleReminders(item: MedicineOverview) {
        val ctx = MediTrackApp.instance
        item.times.forEachIndexed { i, t ->
            NotificationHelper.scheduleReminder(
                ctx, item.id, item.title, "%02d:%02d".format(t.hour, t.minute),
                item.instructions.getOrNull(i)?.takeIf { it != DoseInstruction.NONE }?.let { ctx.getString(it.label) }.orEmpty(),
                i
            )
        }
    }

    companion object { const val MAX_DOSES = 4 }
}
