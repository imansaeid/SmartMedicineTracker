package com.medicineapp.ui.auth.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.network.ApiResult
import com.medicineapp.util.Validators
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/** Field errors of step 1 (string resources, null = valid). */
data class AccountErrors(
    val name: Int? = null,
    val email: Int? = null,
    val phone: Int? = null,
    val password: Int? = null,
    val confirm: Int? = null
) {
    val isValid get() = listOf(name, email, phone, password, confirm).all { it == null }
}

data class RegisterUiState(
    val step: Int = 1,
    val loading: Boolean = false,
    val accountErrors: AccountErrors = AccountErrors(),
    val genderError: Boolean = false,
    val birthYearError: Boolean = false,
    val errorRes: Int? = null,
    val serverError: String? = null
)

sealed class RegisterEvent {
    /** Account created and signed in. */
    data class Done(val name: String, val profileSaved: Boolean) : RegisterEvent()
    /** Account created but automatic sign-in failed: go to Login. */
    data object GoToLogin : RegisterEvent()
}

/**
 * Four-step sign-up: account → about you → chronic conditions → allergies.
 * Everything typed is kept here, so going back and forth (or rotating) loses nothing.
 */
class RegisterViewModel : ViewModel() {

    private val graph = MediTrackApp.graph

    // ── Form data ──
    var name = ""; var email = ""; var phone = ""; var password = ""; var confirm = ""
    var gender = ""          // "female" | "male"
    var birthYear = 0
    val conditions = linkedSetOf<String>()
    val customConditions = linkedSetOf<String>()
    val allergies = linkedSetOf<String>()
    val customAllergies = linkedSetOf<String>()
    var safetyActive = true

    val birthYears: List<Int> = Calendar.getInstance().get(Calendar.YEAR).let { now ->
        ((now - 100)..(now - 12)).reversed().toList()
    }

    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state

    private val _events = Channel<RegisterEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun ageFor(year: Int) = Calendar.getInstance().get(Calendar.YEAR) - year

    fun next() {
        val s = _state.value
        when (s.step) {
            1 -> {
                val errors = validateAccount()
                _state.update { it.copy(accountErrors = errors, errorRes = null, serverError = null) }
                if (errors.isValid) goTo(2)
            }
            2 -> {
                val gErr = gender.isEmpty()
                val yErr = birthYear == 0
                _state.update { it.copy(genderError = gErr, birthYearError = yErr) }
                if (!gErr && !yErr) goTo(3)
            }
            3 -> goTo(4)
            4 -> submit()
        }
    }

    /** @return false when already on the first step (the screen should close). */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == 1 || _state.value.loading) return step != 1
        goTo(step - 1)
        return true
    }

    private fun goTo(step: Int) = _state.update { it.copy(step = step, errorRes = null, serverError = null) }

    private fun validateAccount() = AccountErrors(
        name = if (name.isBlank()) R.string.error_required else null,
        email = when {
            email.isBlank() -> R.string.error_required
            !Validators.isEmail(email) -> R.string.error_email
            else -> null
        },
        phone = if (!Validators.isPhoneOrEmpty(phone)) R.string.error_phone else null,
        password = if (!Validators.isPassword(password)) R.string.error_password_short else null,
        confirm = if (confirm != password) R.string.error_password_match else null
    )

    private fun submit() {
        _state.update { it.copy(loading = true, errorRes = null, serverError = null) }
        viewModelScope.launch {
            when (val reg = graph.authRepository.register(name, email, password)) {
                is ApiResult.Error -> {
                    val taken = reg.message?.contains("already", ignoreCase = true) == true
                    _state.update {
                        it.copy(
                            loading = false,
                            // Email problems belong to step 1: send the user back there
                            step = if (taken) 1 else it.step,
                            accountErrors = if (taken) AccountErrors(email = R.string.register_email_taken) else it.accountErrors,
                            errorRes = if (taken) R.string.register_email_taken else if (reg.message == null) R.string.error_generic else null,
                            serverError = if (taken) null else reg.message
                        )
                    }
                    return@launch
                }
                ApiResult.NetworkError -> {
                    _state.update { it.copy(loading = false, errorRes = R.string.error_network) }
                    return@launch
                }
                is ApiResult.Success -> Unit
            }

            // Account exists → sign in to get a token for the health-profile calls
            if (graph.authRepository.login(email, password) !is ApiResult.Success) {
                _events.send(RegisterEvent.GoToLogin)
                return@launch
            }

            // Profile details the server does not store yet stay on the device
            graph.session.phone = phone.trim()
            graph.session.gender = gender
            graph.session.birthYear = birthYear
            graph.session.conditionsReviewed = true
            graph.session.allergiesReviewed = true

            val health = graph.healthRepository
            val results = listOf(
                health.saveDiseases((conditions + customConditions).toList()),
                health.saveAllergies((allergies + customAllergies).toList()),
                health.setSafetyProfile(safetyActive)
            )
            _events.send(RegisterEvent.Done(name.trim(), results.all { it is ApiResult.Success }))
        }
    }
}
