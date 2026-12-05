package com.medicineapp.data.network

import com.medicineapp.data.models.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Every endpoint of the Django backend.
 * The Authorization header is added automatically by [AuthInterceptor].
 */
interface ApiService {

    // ── Auth ──────────────────────────────────────────
    @POST("api/register/")
    suspend fun register(@Body body: RegisterRequest): Response<AuthResponse>

    @POST("api/login/")
    suspend fun login(@Body body: LoginRequest): Response<AuthResponse>

    @PUT("api/profile/update/")
    suspend fun updateProfile(@Body body: UpdateProfileRequest): Response<GenericResponse>

    // ── Catalog ───────────────────────────────────────
    @GET("api/medicines/search/")
    suspend fun searchMedicine(@Query("q") query: String): Response<List<Medicine>>

    // ── User medicines ────────────────────────────────
    @GET("api/medicines/")
    suspend fun getUserMedicines(): Response<List<UserMedicine>>

    @POST("api/medicines/add/")
    suspend fun addMedicine(@Body body: AddMedicineRequest): Response<AddMedicineResponse>

    @PUT("api/medicines/{id}/update/")
    suspend fun updateMedicine(
        @Path("id") medicineId: Int,
        @Body body: UpdateMedicineRequest
    ): Response<GenericResponse>

    @DELETE("api/medicines/{id}/delete/")
    suspend fun deleteMedicine(@Path("id") medicineId: Int): Response<GenericResponse>

    // ── Interactions ──────────────────────────────────
    @GET("api/interactions/count/")
    suspend fun getInteractionCount(): Response<InteractionCountResponse>

    @GET("api/interactions/check/")
    suspend fun checkInteraction(
        @Query("drug1") drug1: String,
        @Query("drug2") drug2: String
    ): Response<InteractionResponse>

    // ── Schedules ─────────────────────────────────────
    @GET("api/schedules/")
    suspend fun getSchedules(): Response<List<MedicineSchedule>>

    @POST("api/schedules/add/")
    suspend fun addSchedule(@Body body: AddScheduleRequest): Response<MedicineSchedule>

    // ── Doses ─────────────────────────────────────────
    @POST("api/doses/mark/")
    suspend fun markDose(@Body body: MarkDoseRequest): Response<MarkDoseResponse>

    @GET("api/doses/history/")
    suspend fun getDoseHistory(): Response<List<DoseLog>>

    @GET("api/doses/summary/")
    suspend fun getDoseSummary(@Query("month") month: String): Response<List<DoseDaySummary>>

    // ── Health profile ────────────────────────────────
    @GET("api/chronic-diseases/")
    suspend fun getChronicDiseases(): Response<List<ChronicDisease>>

    @POST("api/chronic-diseases/")
    suspend fun saveChronicDiseases(@Body body: SaveDiseasesRequest): Response<SaveDiseasesResponse>

    @GET("api/allergies/")
    suspend fun getAllergies(): Response<List<DrugAllergy>>

    @POST("api/allergies/")
    suspend fun saveAllergies(@Body body: SaveAllergiesRequest): Response<SaveAllergiesResponse>

    @GET("api/safety-profile/")
    suspend fun getSafetyProfile(): Response<SafetyProfile>

    @POST("api/safety-profile/")
    suspend fun setSafetyProfile(@Body body: SafetyProfile): Response<SafetyProfile>

    // ── AI (Gemini) ───────────────────────────────────
    @POST("api/identify-medicine/")
    suspend fun identifyMedicine(@Body body: IdentifyRequest): Response<IdentifyResponse>

    @POST("api/medicines/ai-save/")
    suspend fun aiSave(@Body body: AiSaveRequest): Response<AiSaveResponse>

    // ── Push notifications ────────────────────────────
    @POST("api/device-token/")
    suspend fun saveDeviceToken(@Body body: DeviceTokenRequest): Response<GenericResponse>
}
