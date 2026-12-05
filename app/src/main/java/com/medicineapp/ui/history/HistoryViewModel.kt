package com.medicineapp.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.DoseDaySummary
import com.medicineapp.data.models.DoseLog
import com.medicineapp.data.models.MedicineSchedule
import com.medicineapp.data.models.UserMedicine
import com.medicineapp.data.network.ApiResult
import com.medicineapp.domain.Dose
import com.medicineapp.domain.DoseStatus
import com.medicineapp.domain.TodayPlanBuilder
import com.medicineapp.notifications.DoseStore
import com.medicineapp.notifications.DoseSync
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** Colour of a calendar day. */
enum class DayState { NONE, ALL_TAKEN, MISSED, PARTIAL, FUTURE }

data class HistoryUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val errorRes: Int? = null,
    val month: YearMonth = YearMonth.now(),
    val selected: LocalDate = LocalDate.now(),
    val days: Map<LocalDate, DayState> = emptyMap(),
    val dayDoses: List<Dose> = emptyList(),
    val monthTaken: Int = 0,
    val monthMissed: Int = 0
) {
    /** % of answered-or-due doses that were taken this month (null when nothing was due) */
    val adherence: Int? get() = (monthTaken + monthMissed).takeIf { it > 0 }?.let { monthTaken * 100 / it }
}

class HistoryViewModel : ViewModel() {
    private val graph = MediTrackApp.graph

    private val _state = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = _state
    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var medicines: List<UserMedicine> = emptyList()
    private var schedules: List<MedicineSchedule> = emptyList()
    private var logs: List<DoseLog> = emptyList()
    private val summaries = HashMap<YearMonth, List<DoseDaySummary>>()

    init { load() }

    fun refresh() = load(pull = true)
    fun reloadQuietly() = load(quiet = true)

    private fun load(pull: Boolean = false, quiet: Boolean = false) {
        _state.update { it.copy(loading = !pull && !quiet && medicines.isEmpty(), refreshing = pull, errorRes = null) }
        viewModelScope.launch {
            val m = async { graph.medicineRepository.myMedicines() }
            val s = async { graph.medicineRepository.schedules() }
            val h = async { graph.doseRepository.history() }
            val mr = m.await(); val sr = s.await(); val hr = h.await()
            if (mr !is ApiResult.Success || sr !is ApiResult.Success) {
                val network = mr is ApiResult.NetworkError || sr is ApiResult.NetworkError
                _state.update { it.copy(loading = false, refreshing = false,
                    errorRes = if (network) R.string.error_network else R.string.error_generic) }
                return@launch
            }
            medicines = mr.data
            schedules = sr.data
            logs = (hr as? ApiResult.Success)?.data.orEmpty() + DoseStore(MediTrackApp.instance).pendingLogs()
            summaries.clear()
            loadSummary(_state.value.month)
            _state.update { it.copy(loading = false, refreshing = false) }
            recompute()
        }
    }

    /** The server's per-day summary covers days whose medicine was deleted since. */
    private suspend fun loadSummary(month: YearMonth) {
        if (summaries.containsKey(month)) return
        (graph.doseRepository.summary(month.toString()) as? ApiResult.Success)?.let { summaries[month] = it.data }
    }

    fun showMonth(month: YearMonth) {
        if (month.isAfter(YearMonth.now().plusMonths(1))) return
        val selected = if (month == YearMonth.from(LocalDate.now())) LocalDate.now() else month.atDay(1)
        _state.update { it.copy(month = month, selected = selected) }
        recompute()
        viewModelScope.launch { loadSummary(month); recompute() }
    }

    fun select(date: LocalDate) {
        _state.update { it.copy(selected = date) }
        recompute()
    }

    private fun recompute() {
        val s = _state.value
        val today = LocalDate.now()
        val summaryByDay = summaries[s.month].orEmpty().associateBy { it.date }
        val days = HashMap<LocalDate, DayState>()
        var taken = 0
        var missed = 0
        for (d in 1..s.month.lengthOfMonth()) {
            val date = s.month.atDay(d)
            if (date.isAfter(today)) { days[date] = DayState.FUTURE; continue }
            val plan = TodayPlanBuilder.build(medicines, schedules, logs, date)
            val t = plan.count { it.status == DoseStatus.TAKEN }
            val miss = plan.count { it.status == DoseStatus.MISSED || (it.status == DoseStatus.LATE && date.isBefore(today)) }
            taken += t; missed += miss
            days[date] = when {
                plan.isEmpty() -> when (summaryByDay[date.toString()]?.status) {
                    "green" -> DayState.ALL_TAKEN
                    "red" -> DayState.MISSED
                    else -> DayState.NONE
                }
                miss > 0 -> DayState.MISSED
                t == plan.size -> DayState.ALL_TAKEN
                else -> DayState.PARTIAL
            }
        }
        val dayDoses = TodayPlanBuilder.build(medicines, schedules, logs, s.selected)
            .let { if (s.selected.isAfter(today)) it.map { d -> d.copy(status = DoseStatus.UPCOMING) } else it }
        _state.update { it.copy(days = days, dayDoses = dayDoses, monthTaken = taken, monthMissed = missed) }
    }

    /** Log a dose of the selected day afterwards (e.g. forgot to tap the notification yesterday). */
    fun mark(dose: Dose, taken: Boolean) {
        val date = _state.value.selected
        val scheduled = dose.scheduledTimeFor(date)
        val id = dose.medicine.medicineId
        logs = logs + DoseLog(-1, 0, id, scheduled, taken, null)
        recompute()
        viewModelScope.launch {
            when (graph.doseRepository.mark(id, scheduled, taken)) {
                is ApiResult.Success -> _messages.send(if (taken) R.string.dose_logged_taken else R.string.dose_logged_missed)
                ApiResult.NetworkError -> {
                    DoseSync.enqueue(MediTrackApp.instance, id, scheduled, taken)
                    _messages.send(R.string.dose_saved_offline)
                }
                is ApiResult.Error -> {
                    logs = logs.dropLast(1)
                    recompute()
                    _messages.send(R.string.error_generic)
                }
            }
        }
    }
}
