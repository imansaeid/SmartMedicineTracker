package com.medicineapp.data.repository

import com.medicineapp.data.local.SessionManager
import com.medicineapp.data.models.LoginRequest
import com.medicineapp.data.models.RegisterRequest
import com.medicineapp.data.network.ApiResult
import com.medicineapp.data.network.NetworkModule
import com.medicineapp.data.network.safeApiCall

class AuthRepository(
    private val network: NetworkModule,
    private val session: SessionManager
) {

    /** Signs in and stores the token. Returns the user's name on success. */
    suspend fun login(email: String, password: String): ApiResult<String> {
        val cleanEmail = email.trim().lowercase()
        return when (val result = safeApiCall { network.api.login(LoginRequest(cleanEmail, password)) }) {
            is ApiResult.Success -> {
                val body = result.data
                val token = body.token
                val id = body.userId
                if (token != null && id != null) {
                    session.saveLogin(token, id, body.name.orEmpty(), cleanEmail)
                    ApiResult.Success(body.name.orEmpty(), result.code)
                } else {
                    ApiResult.Error(result.code, body.error, null)
                }
            }
            is ApiResult.Error -> result
            ApiResult.NetworkError -> ApiResult.NetworkError
        }
    }

    suspend fun register(name: String, email: String, password: String): ApiResult<Unit> {
        val request = RegisterRequest(name.trim(), email.trim().lowercase(), password)
        return when (val result = safeApiCall { network.api.register(request) }) {
            is ApiResult.Success -> ApiResult.Success(Unit, result.code)
            is ApiResult.Error -> result
            ApiResult.NetworkError -> ApiResult.NetworkError
        }
    }

    fun logout() = session.clear()
}
