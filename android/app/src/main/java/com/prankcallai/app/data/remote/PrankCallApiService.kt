package com.prankcallai.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class InitiateCallApiRequest(
    @SerializedName("recipient_number") val recipientNumber: String,
    @SerializedName("recipient_name") val recipientName: String,
    @SerializedName("character_id") val characterId: String,
    val language: String,
    val scenario: String,
    @SerializedName("caller_id") val callerId: String?,
    @SerializedName("duration_limit_sec") val durationLimitSec: Int,
    val mode: String,
    @SerializedName("ai_disclosure_confirmed") val aiDisclosureConfirmed: Boolean,
    @SerializedName("recipient_consent_confirmed") val recipientConsentConfirmed: Boolean,
    @SerializedName("consent_to_transcribe") val consentToTranscribe: Boolean
)

data class CallApiResponse(
    @SerializedName("call_id") val callId: String,
    val provider: String,
    @SerializedName("provider_call_sid") val providerCallSid: String?,
    val mode: String,
    @SerializedName("recipient_number") val recipientNumber: String,
    @SerializedName("recipient_name") val recipientName: String,
    @SerializedName("caller_id") val callerId: String,
    @SerializedName("character_id") val characterId: String,
    @SerializedName("character_name") val characterName: String,
    val language: String,
    val scenario: String,
    @SerializedName("duration_limit_sec") val durationLimitSec: Int,
    val status: String,
    @SerializedName("provider_raw_status") val providerRawStatus: String?,
    @SerializedName("failure_reason") val failureReason: String?,
    @SerializedName("duration_sec") val durationSec: Int,
    @SerializedName("estimated_cost_inr") val estimatedCostInr: Double?,
    @SerializedName("actual_cost_inr") val actualCostInr: Double?,
    @SerializedName("opening_greeting") val openingGreeting: String?,
    @SerializedName("provider_stream_closed") val providerStreamClosed: Boolean?,
    val transcript: List<TranscriptApiItem>?
)

data class TranscriptApiItem(
    val speaker: String,
    val text: String,
    val provider: String?,
    @SerializedName("created_at") val createdAt: String?
)

data class EndCallApiRequest(
    @SerializedName("call_id") val callId: String,
    val reason: String = "Ended by user"
)

data class AiRespondApiRequest(
    @SerializedName("call_id") val callId: String?,
    @SerializedName("character_id") val characterId: String,
    @SerializedName("recipient_name") val recipientName: String,
    val language: String,
    val scenario: String,
    val history: List<Map<String, String>>,
    @SerializedName("user_message") val userMessage: String
)

data class AiRespondApiResponse(
    val response: String,
    val provider: String,
    @SerializedName("character_id") val characterId: String,
    @SerializedName("character_name") val characterName: String,
    @SerializedName("should_end_call") val shouldEndCall: Boolean,
    @SerializedName("opt_out_requested") val optOutRequested: Boolean
)

data class ProviderStatusApiResponse(
    val provider: String,
    val configured: Boolean,
    @SerializedName("streaming_supported") val streamingSupported: Boolean,
    @SerializedName("streaming_ready") val streamingReady: Boolean,
    @SerializedName("authorized_caller_ids") val authorizedCallerIds: List<String>,
    val region: String,
    @SerializedName("estimated_cost_per_min_inr") val estimatedCostPerMinInr: Double?,
    @SerializedName("missing_env_vars") val missingEnvVars: List<String>,
    @SerializedName("stt_configured") val sttConfigured: Boolean,
    @SerializedName("tts_configured") val ttsConfigured: Boolean,
    @SerializedName("ollama_available") val ollamaAvailable: Boolean,
    @SerializedName("ollama_model") val ollamaModel: String?,
    val notes: List<String>
)

data class CallHistoryApiResponse(
    val calls: List<CallApiResponse>,
    val count: Int
)

data class OptOutApiRequest(
    @SerializedName("phone_number") val phoneNumber: String,
    val reason: String = "Added from app"
)

data class OptOutListApiResponse(
    @SerializedName("opt_outs") val optOuts: List<OptOutApiItem>
)

data class OptOutApiItem(
    @SerializedName("phone_number") val phoneNumber: String,
    val reason: String?,
    @SerializedName("created_at") val createdAt: String?
)

interface PrankCallApiService {
    @GET("/api/providers/status")
    suspend fun getProviderStatus(): Response<ProviderStatusApiResponse>

    @POST("/api/calls/initiate")
    suspend fun initiateCall(@Body request: InitiateCallApiRequest): Response<CallApiResponse>

    @POST("/api/calls/end")
    suspend fun endCall(@Body request: EndCallApiRequest): Response<CallApiResponse>

    @GET("/api/calls/status/{call_id}")
    suspend fun getCallStatus(
        @Path("call_id") callId: String,
        @Query("sync_provider") syncProvider: Boolean = true
    ): Response<CallApiResponse>

    @GET("/api/calls/history")
    suspend fun getCallHistory(@Query("limit") limit: Int = 50): Response<CallHistoryApiResponse>

    @DELETE("/api/calls/history/{call_id}")
    suspend fun deleteCallRecord(@Path("call_id") callId: String): Response<Map<String, Any>>

    @DELETE("/api/calls/history")
    suspend fun clearAllHistory(): Response<Map<String, Any>>

    @POST("/api/ai/respond")
    suspend fun aiRespond(@Body request: AiRespondApiRequest): Response<AiRespondApiResponse>

    @GET("/api/opt-out")
    suspend fun listOptOuts(): Response<OptOutListApiResponse>

    @POST("/api/opt-out")
    suspend fun addOptOut(@Body request: OptOutApiRequest): Response<Map<String, Any>>

    @DELETE("/api/opt-out/{phone_number}")
    suspend fun removeOptOut(@Path("phone_number") phoneNumber: String): Response<Map<String, Any>>
}
