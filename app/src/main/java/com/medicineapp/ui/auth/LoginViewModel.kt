package com.medicineapp.ui.auth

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

data class LoginUiState(
    val loading: Boolean = false,
    val emailError: Int? = null,
    val passwordError: Int? = null,
    /** Message from the server, shown as is */
    val serverError: String? = null,
    /** Our own message (string resource) */
    val errorRes: Int? = null
)

class LoginViewModel : ViewModel() {

    private val repo = MediTrackApp.graph.authRepository

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state

    private val _loggedIn = Channel<Unit>(Channel.BUFFERED)
    val loggedIn = _loggedIn.receiveAsFlow()

    fun login(email: String, password: String) {
        val emailError = when {
            email.isBlank() -> R.string.error_required
            !Validators.isEmail(email) -> R.string.error_email
            else -> null
        }
        val passwordError = if (password.isEmpty()) R.string.error_required else null
        _state.value = LoginUiState(emailError = emailError, passwordError = passwordError)
        if (emailError != null || passwordError != null) return

        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            when (val result = repo.login(email, password)) {
                is ApiResult.Success -> _loggedIn.send(Unit)
                is ApiResult.Error -> _state.update {
                    it.copy(
                        loading = false,
                        errorRes = when {
                            result.code == 400 -> R.string.login_failed
                            result.message == null -> R.string.error_generic
                            else -> null
                        },
                        serverError = if (result.code == 400) null else result.message
                    )
                }
                ApiResult.NetworkError -> _state.update { it.copy(loading = false, errorRes = R.string.error_network) }
            }
        }
    }
}
