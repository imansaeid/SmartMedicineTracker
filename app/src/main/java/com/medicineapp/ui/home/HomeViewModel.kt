package com.medicineapp.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.DoseDaySummary
import com.medicineapp.data.network.ApiResult
import com.medicineapp.domain.Dose
import com.medicineapp.domain.DoseStatus
import com.medicineapp.domain.TodayPlanBuilder
import com.medicineapp.notifications.AutoMissedWorker
import com.medicineapp.notifications.DoseStore
import com.medicineapp.notifications.DoseSync
import com.medicineapp.notifications.Reminder
import com.medicineapp.notifications.ReminderNotifier
import com.medicineapp.notifications.ReminderSync
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val errorRes: Int? = null,
    val hasMedicines: Boolean = true,
    val doses: List<Dose> = emptyList(),
    val streakDays: Int = 0,
    val safetyActive: Boolean? = null,
    val interactionCount: Int = 0
) {
    val total get() = doses.size
    val answered get() = doses.count { it.status == DoseStatus.TAKEN || it.status == DoseStatus.MISSED }
    val taken get() = doses.count { it.status == DoseStatus.TAKEN }
    /** The dose to show in the big card: the earliest late one, otherwise the next upcoming one. */
    val nextDose get() = doses.firstOrNull { it.status == DoseStatus.LATE }
        ?: doses.firstOrNull { it.status == DoseStatus.UPCOMING }
}

class HomeViewModel : ViewModel() {

    private val graph = MediTrackApp.graph

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    /** One-off messages (string resources) for a snackbar */
    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init { load() }

    fun refresh() = load(pullToRefresh = true)

    /** Reload without the big spinner (e.g. when coming back to the tab). */
    fun reloadQuietly() = load(quiet = true)

    private fun load(pullToRefresh: Boolean = false, quiet: Boolean = false) {
        _state.update {
            it.copy(
                loading = !pullToRefresh && !quiet && it.doses.isEmpty(),
                refreshing = pullToRefresh,
                errorRes = null
            )
        }
        viewModelScope.launch {
            val meds = graph.medicineRepository
            val doses = graph.doseRepository
            val medicinesCall = async { meds.myMedicines() }
            val schedulesCall = async { meds.schedules() }
            val historyCall = async { doses.history() }
            val safetyCall = async { graph.healthRepository.isSafetyProfileActive() }
            val interactionsCall = async { meds.interactionCount() }
            val thisMonth = YearMonth.now()
            val summaryNow = async { doses.summary(thisMonth.toString()) }
            val summaryPrev = async { doses.summary(thisMonth.minusMonths(1).toString()) }

            val medicines = medicinesCall.await()
            val schedules = schedulesCall.await()
            val history = historyCall.await()

            if (medicines !is ApiResult.Success || schedules !is ApiResult.Success) {
                val network = medicines is ApiResult.NetworkError || schedules is ApiResult.NetworkError
                _state.update {
                    it.copy(loading = false, refreshing = false,
                        errorRes = if (network) R.string.error_network else R.string.error_generic)
                }
                return@launch
            }

            val store = DoseStore(MediTrackApp.instance)
            // answers given offline / from notifications that the server doesn't have yet
            val logs = (history as? ApiResult.Success)?.data.orEmpty() + store.pendingLogs()
            ReminderSync.sync(MediTrackApp.instance, medicines.data, schedules.data)
            val plan = TodayPlanBuilder.build(medicines.data, schedules.data, logs)
            val summary = (summaryNow.await() as? ApiResult.Success)?.data.orEmpty() +
                (summaryPrev.await() as? ApiResult.Success)?.data.orEmpty()

            _state.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    hasMedicines = medicines.data.isNotEmpty(),
                    doses = plan,
                    streakDays = streak(summary, plan),
                    safetyActive = (safetyCall.await() as? ApiResult.Success)?.data?.active,
                    interactionCount = (interactionsCall.await() as? ApiResult.Success)?.data?.interactionCount ?: 0
                )
            }
        }
    }

    /** Days in a row (ending yesterday, or today when today is complete) with no missed dose. */
    private fun streak(summary: List<DoseDaySummary>, today: List<Dose>): Int {
        val green = summary.filter { it.status == "green" }.map { it.date }.toSet()
        val todayDone = today.isNotEmpty() && today.all { it.status == DoseStatus.TAKEN }
        var day = if (todayDone) LocalDate.now() else LocalDate.now().minusDays(1)
        var count = 0
        while (day.toString() in green || (day == LocalDate.now() && todayDone)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** Taken / Not taken. Updates the screen at once, then tells the server (or queues it when offline). */
    fun mark(dose: Dose, taken: Boolean) {
        val newStatus = if (taken) DoseStatus.TAKEN else DoseStatus.MISSED
        val before = _state.value.doses
        val ctx = MediTrackApp.instance
        val scheduled = dose.scheduledTimeFor(LocalDate.now())
        val doseIndex = before.filter { it.medicine.medicineId == dose.medicine.medicineId }
            .sortedBy { it.time }.indexOfFirst { it.time == dose.time }.coerceAtLeast(0)
        _state.update { s -> s.copy(doses = s.doses.map { if (it.sameAs(dose)) it.copy(status = newStatus) else it }) }

        // the reminder for this dose is answered: remove it and stop the auto-missed timer
        val reminder = Reminder(dose.medicine.medicineId, doseIndex, dose.title, "%02d:%02d".format(dose.time.hour, dose.time.minute), "", scheduled)
        ReminderNotifier.cancel(ctx, reminder)
        AutoMissedWorker.cancel(ctx, reminder)

        viewModelScope.launch {
            when (val result = graph.doseRepository.mark(dose.medicine.medicineId, scheduled, taken)) {
                is ApiResult.Success -> {
                    DoseStore(ctx).mark(dose.medicine.medicineId, scheduled, taken, synced = true)
                    _messages.send(if (taken) R.string.dose_logged_taken else R.string.dose_logged_missed)
                    reloadQuietly() // streak & ring
                }
                ApiResult.NetworkError -> {
                    // keep the answer and send it when the connection is back
                    DoseSync.enqueue(ctx, dose.medicine.medicineId, scheduled, taken)
                    _messages.send(R.string.dose_saved_offline)
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(doses = before) }
                    _messages.send(R.string.error_generic)
                }
            }
        }
    }

    private fun Dose.sameAs(other: Dose) =
        medicine.medicineId == other.medicine.medicineId && time == other.time
}
