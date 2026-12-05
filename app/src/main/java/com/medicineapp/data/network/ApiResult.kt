package com.medicineapp.data.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import retrofit2.Response
import java.io.IOException

/** Result of one API call, so screens never deal with exceptions or raw HTTP codes. */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T, val code: Int) : ApiResult<T>()

    /** The server answered with an error code. [raw] is the error body (useful for 409 answers). */
    data class Error(val code: Int, val message: String?, val raw: String?) : ApiResult<Nothing>()

    /** No answer at all (no internet, wrong server address, timeout). */
    data object NetworkError : ApiResult<Nothing>()
}

private val gson = Gson()

suspend fun <T> safeApiCall(call: suspend () -> Response<T>): ApiResult<T> = try {
    val response = call()
    val body = response.body()
    if (response.isSuccessful && body != null) {
        ApiResult.Success(body, response.code())
    } else {
        val raw = response.errorBody()?.string()
        ApiResult.Error(response.code(), extractMessage(raw), raw)
    }
} catch (e: IOException) {
    ApiResult.NetworkError
} catch (e: Exception) {
    ApiResult.Error(-1, e.message, null)
}

/** Django answers {"error": "..."} or {"message": "..."} */
private fun extractMessage(raw: String?): String? = try {
    val json = gson.fromJson(raw, JsonObject::class.java)
    json?.get("error")?.asString ?: json?.get("message")?.asString
} catch (e: Exception) {
    null
}

/** Parse an error body into a model (e.g. the 409 answer of medicines/add/). */
inline fun <reified T> ApiResult.Error.parse(): T? = try {
    com.google.gson.Gson().fromJson(raw, T::class.java)
} catch (e: Exception) {
    null
}
