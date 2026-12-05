package com.medicineapp.data.network

import com.medicineapp.BuildConfig
import com.medicineapp.data.local.AppPrefs
import com.medicineapp.data.local.SessionManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** Adds "Authorization: Bearer <token>" and reports 401 answers as an expired session. */
class AuthInterceptor(
    private val session: SessionManager,
    private val onUnauthorized: () -> Unit
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = session.token
        val request = if (token != null) {
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        } else chain.request()
        val response = chain.proceed(request)
        if (response.code == 401 && token != null) onUnauthorized()
        return response
    }
}

/**
 * Builds the Retrofit API. The server address can change at runtime (Settings → Server),
 * so the API is rebuilt whenever the saved address changes.
 */
class NetworkModule(private val prefs: AppPrefs, private val session: SessionManager) {

    private val _sessionExpired = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** Emits when the server rejects our token, so MainActivity can send the user to Login. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(session) { _sessionExpired.tryEmit(Unit) })
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BODY
                    })
                }
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedApi: ApiService? = null

    val api: ApiService
        get() {
            val url = prefs.serverUrl
            val current = cachedApi
            if (current != null && url == cachedUrl) return current
            return synchronized(this) {
                Retrofit.Builder()
                    .baseUrl(url)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(ApiService::class.java)
                    .also { cachedApi = it; cachedUrl = url }
            }
        }
}
