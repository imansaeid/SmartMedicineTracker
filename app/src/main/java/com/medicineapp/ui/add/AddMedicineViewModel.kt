package com.medicineapp.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.AddMedicineRequest
import com.medicineapp.data.models.AddMedicineResponse
import com.medicineapp.data.models.AddScheduleRequest
import com.medicineapp.data.models.Medicine
import com.medicineapp.data.models.UserMedicine
import com.medicineapp.data.network.ApiResult
import com.medicineapp.data.network.parse
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.notifications.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

enum class WarningKind { HIGH, MEDIUM, LOW, ALLERGY }

/** What the warning screen shows. [blocking] = the medicine is NOT added yet and needs "Add anyway". */
data class SafetyWarning(
    val kind: WarningKind,
    val newName: String,
    val otherName: String?,
    val description: String?,
    val blocking: Boolean
)

data class DoseSlot(val time: LocalTime, val instruction: DoseInstruction = DoseInstruction.NONE)

data class AddUiState(
    val step: Int = 0,
    // step 1
    val query: String = "",
    val searching: Boolean = false,
    val results: List<Medicine> = emptyList(),
    val searched: Boolean = false,
    val selected: Medicine? = null,
    // step 2
    val dosage: String = "",
    val permanent: Boolean = true,
    val durationDays: Int = 7,
    val customDuration: Boolean = false,
    val customDaysText: String = "",
    val startDate: LocalDate = LocalDate.now(),
    // step 3
    val doses: List<DoseSlot> = defaultSlots(1),
    // saving
    val saving: Boolean = false,
    val errorRes: Int? = null,
    val errorText: String? = null,
    val warning: SafetyWarning? = null,
    val pendingMessage: String? = null
) {
    val days: Int? get() = if (customDuration) customDaysText.toIntOrNull() else durationDays
    val endDate: LocalDate? get() = if (permanent) null else days?.let { startDate.plusDays((it - 1).toLong()) }
}

fun defaultSlots(n: Int): List<DoseSlot> = when (n) {
    1 -> listOf("09:00")
    2 -> listOf("09:00", "21:00")
    3 -> listOf("08:00", "14:00", "20:00")
    else -> listOf("08:00", "12:00", "16:00", "20:00")
}.map { DoseSlot(LocalTime.parse(it)) }

sealed interface AddEvent {
    data object ShowWarning : AddEvent
    data class Finished(val message: String) : AddEvent
}

class AddMedicineViewModel : ViewModel() {
    private val medicines = MediTrackApp.graph.medicineRepository
    private val health = MediTrackApp.graph.healthRepository

    private val _state = MutableStateFlow(AddUiState())
    val state: StateFlow<AddUiState> = _state
    private val _events = Channel<AddEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var searchJob: Job? = null
    private var allergies: List<String> = emptyList()
    private var myMedicines: List<UserMedicine> = emptyList()
    private var allergyAccepted = false
    private var interactionAccepted = false

    init {
        viewModelScope.launch {
            (health.getAllergies() as? ApiResult.Success)?.let { allergies = it.data }
        }
        viewModelScope.launch {
            (medicines.myMedicines() as? ApiResult.Success)?.let { myMedicines = it.data }
        }
    }

    // ── Step 1: find ─────────────────────────────────
    fun setQuery(q: String) {
        if (q == _state.value.query) return
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        if (q.trim().length < 2) {
            _state.update { it.copy(searching = false, results = emptyList(), searched = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350) // debounce while typing
            _state.update { it.copy(searching = true) }
            val r = medicines.search(q.trim())
            _state.update {
                when (r) {
                    is ApiResult.Success -> it.copy(searching = false, searched = true, results = r.data.distinctBy { m -> m.catalogId })
                    is ApiResult.NetworkError -> it.copy(searching = false, errorRes = R.string.error_network)
                    else -> it.copy(searching = false, searched = true, results = emptyList())
                }
            }
        }
    }

    fun select(m: Medicine?) {
        allergyAccepted = false
        interactionAccepted = false
        _state.update { it.copy(selected = m, errorRes = null, errorText = null) }
    }

    /** Called after an AI scan saved/found the medicine in the catalog. */
    fun selectFromScan(catalogId: Int, name: String, ingredient: String?) {
        select(Medicine(catalogId, name, ingredient, null, null, null, null, null, null))
    }

    // ── Step 2: how ──────────────────────────────────
    fun setDosage(d: String) = _state.update { it.copy(dosage = d) }
    fun setPermanent(p: Boolean) = _state.update { it.copy(permanent = p, errorRes = null) }
    fun setDuration(days: Int) = _state.update { it.copy(durationDays = days, customDuration = false, errorRes = null) }
    fun setCustomDuration() = _state.update { it.copy(customDuration = true) }
    fun setCustomDays(t: String) = _state.update { it.copy(customDaysText = t, errorRes = null) }
    fun setStartDate(d: LocalDate) = _state.update { it.copy(startDate = d) }

    // ── Step 3: when ─────────────────────────────────
    fun setFrequency(n: Int) = _state.update { s ->
        if (s.doses.size == n) s else {
            val defaults = defaultSlots(n)
            // keep what the user already chose for the first doses
            s.copy(doses = defaults.mapIndexed { i, d -> s.doses.getOrNull(i) ?: d }, errorRes = null)
        }
    }

    fun setTime(index: Int, t: LocalTime) = _state.update { s ->
        s.copy(doses = s.doses.mapIndexed { i, d -> if (i == index) d.copy(time = t) else d }, errorRes = null)
    }

    fun setInstruction(index: Int, ins: DoseInstruction) = _state.update { s ->
        s.copy(doses = s.doses.mapIndexed { i, d -> if (i == index) d.copy(instruction = ins) else d })
    }

    // ── Navigation between steps ─────────────────────
    /** Returns false when the current step is not valid (error is put in state). */
    fun next() {
        val s = _state.value
        val error = when (s.step) {
            0 -> if (s.selected == null) R.string.error_select_medicine else null
            1 -> if (!s.permanent && (s.days == null || s.days!! !in 1..365)) R.string.error_days else null
            else -> if (s.doses.map { it.time }.distinct().size != s.doses.size) R.string.error_duplicate_time else null
        }
        if (error != null) {
            _state.update { it.copy(errorRes = error, errorText = null) }
            return
        }
        if (s.step < 2) _state.update { it.copy(step = it.step + 1, errorRes = null, errorText = null) }
        else save()
    }

    /** false = already on the first step (leave the wizard). */
    fun back(): Boolean {
        if (_state.value.step == 0) return false
        _state.update { it.copy(step = it.step - 1, errorRes = null, errorText = null) }
        return true
    }

    // ── Save ─────────────────────────────────────────
    private fun save() {
        val s = _state.value
        val med = s.selected ?: return

        // 1. Local allergy check (the server does not check allergies yet)
        if (!allergyAccepted) {
            val hit = allergyMatch(med)
            if (hit != null) {
                _state.update {
                    it.copy(warning = SafetyWarning(WarningKind.ALLERGY, med.name, hit, null, blocking = true))
                }
                viewModelScope.launch { _events.send(AddEvent.ShowWarning) }
                return
            }
        }
        post(confirmed = interactionAccepted)
    }

    /** "Add anyway" on the warning screen. */
    fun acceptWarning() {
        when (_state.value.warning?.kind) {
            WarningKind.ALLERGY -> allergyAccepted = true
            else -> interactionAccepted = true
        }
        _state.update { it.copy(errorRes = null, errorText = null) }
        save()
    }

    fun clearError() = _state.update { it.copy(errorRes = null, errorText = null) }

    private fun post(confirmed: Boolean) {
        val s = _state.value
        val med = s.selected ?: return
        _state.update { it.copy(saving = true, errorRes = null, errorText = null) }
        viewModelScope.launch {
            val request = AddMedicineRequest(
                catalog = med.catalogId,
                dosage = s.dosage.trim().ifBlank { null },
                instructions = DoseInstruction.encode(s.doses.sortedBy { it.time }.map { it.instruction }),
                startDate = s.startDate.toString(),
                endDate = s.endDate?.toString(),
                durationType = if (s.permanent) "permanent" else "temporary",
                confirmed = confirmed
            )
            when (val r = medicines.add(request)) {
                is ApiResult.Success -> onAdded(r.data, med)
                is ApiResult.Error -> {
                    val body = r.parse<AddMedicineResponse>()
                    val blocked = r.code == 409 || body?.requiresConfirmation == true ||
                        (body?.allowed == false && body.severity != null)
                    when {
                        blocked && !confirmed -> {
                            _state.update {
                                it.copy(saving = false, warning = SafetyWarning(
                                    kind = if (body?.allergy != null) WarningKind.ALLERGY else WarningKind.HIGH,
                                    newName = med.name,
                                    otherName = body?.allergy ?: conflictingMedicine(med),
                                    description = body?.description,
                                    blocking = true
                                ))
                            }
                            _events.send(AddEvent.ShowWarning)
                        }
                        // The server refused even after the user confirmed (old backend without "confirmed")
                        blocked -> _state.update { it.copy(saving = false, errorRes = R.string.warn_server_blocked) }
                        else -> _state.update { it.copy(saving = false, errorRes = null, errorText = r.message ?: MediTrackApp.instance.getString(R.string.error_generic)) }
                    }
                }
                ApiResult.NetworkError -> _state.update { it.copy(saving = false, errorRes = R.string.error_network) }
            }
        }
    }

    private suspend fun onAdded(response: AddMedicineResponse, med: Medicine) {
        val s = _state.value
        val ctx = MediTrackApp.instance
        val saved = response.data
        val id = saved?.medicineId
        var scheduleFailed = id == null
        if (id != null) {
            s.doses.sortedBy { it.time }.forEachIndexed { i, d ->
                val r = medicines.addSchedule(
                    AddScheduleRequest(id, "%02d:%02d:00".format(d.time.hour, d.time.minute), "daily", null)
                )
                if (r !is ApiResult.Success) scheduleFailed = true
                NotificationHelper.scheduleReminder(
                    ctx, id, med.name, "%02d:%02d".format(d.time.hour, d.time.minute),
                    if (d.instruction == DoseInstruction.NONE) "" else ctx.getString(d.instruction.label), i
                )
            }
        }
        val severity = response.severity?.trim()?.lowercase()
        val note = when {
            response.warning == true && severity == "high" -> WarningKind.HIGH
            response.warning == true && severity == "medium" -> WarningKind.MEDIUM
            response.warning == true && severity == "low" -> WarningKind.LOW
            response.allergy != null -> WarningKind.ALLERGY
            else -> null
        }
        val message = when {
            scheduleFailed -> ctx.getString(R.string.schedule_failed)
            note != null || allergyAccepted || interactionAccepted -> ctx.getString(R.string.add_success_warning, med.name)
            else -> ctx.getString(R.string.add_success, med.name)
        }
        if (note != null && !interactionAccepted) {
            // Added, but show the user a non-blocking safety note first
            _state.update {
                it.copy(saving = false, warning = SafetyWarning(
                    note, med.name, response.allergy ?: conflictingMedicine(med), response.description, blocking = false
                ), pendingMessage = message)
            }
            _events.send(AddEvent.ShowWarning)
        } else {
            _state.update { it.copy(saving = false) }
            _events.send(AddEvent.Finished(message))
        }
    }

    /** Message to show after the user closes the non-blocking note. */
    fun finishAfterNote() {
        viewModelScope.launch {
            _events.send(AddEvent.Finished(_state.value.pendingMessage ?: ""))
        }
    }

    private fun allergyMatch(med: Medicine): String? {
        val haystack = listOfNotNull(med.name, med.activeIngredient).joinToString(" ").lowercase()
        return allergies.firstOrNull { a ->
            val key = a.trim().lowercase()
            key.length >= 3 && (key in haystack || haystack.split(Regex("[\\s,/+]+")).any { w -> w.length >= 3 && w in key })
        }
    }

    /** Best guess of which of the user's medicines conflicts (the API does not name it). */
    private fun conflictingMedicine(med: Medicine): String? {
        val cw = med.conflictsWith?.trim()?.lowercase()?.takeIf { it.length >= 3 } ?: return null
        return myMedicines.firstOrNull { um ->
            val n = um.medicineName.orEmpty().lowercase()
            n.isNotEmpty() && (cw in n || n in cw)
        }?.medicineName
    }
}
