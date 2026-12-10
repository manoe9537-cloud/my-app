package com.example.data.remote

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class EmailOtpRequestDto(
    val email: String,
    val purpose: String, // REGISTER, LOGIN, ADMIN_MFA
    val username: String? = null,
    val displayName: String? = null,
)

@JsonClass(generateAdapter = true)
data class EmailOtpRequestResponseDto(
    val sent: Boolean,
    val deliveredVia: String,
    val expiresInSeconds: Int,
    val message: String,
)

@JsonClass(generateAdapter = true)
data class EmailOtpVerifyDto(
    val email: String,
    val code: String,
    val purpose: String,
    val username: String? = null,
    val displayName: String? = null,
    val publicKeyBase64: String? = null,
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    val uid: String,
    val username: String,
    val displayName: String,
    val email: String,
    val token: String,
    val role: String,
    val mfaRequired: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class MessageSyncDto(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val ciphertextBase64: String,
    val ivBase64: String,
    val messageType: String,
    val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class CallSignalDto(
    val callId: String,
    val fromUid: String,
    val toUid: String,
    val callType: String,
    val signalType: String, // OFFER, ANSWER, ICE_CANDIDATE, HANGUP, REJECT
    val sdpOrCandidate: String,
    val timestamp: Long,
)

@JsonClass(generateAdapter = true)
data class AdminStatsDto(
    val totalUsers: Int,
    val activeUsers: Int,
    val openReports: Int,
    val totalMessagesEncrypted: Long,
    val serverUptimeSeconds: Long,
)

interface VibeChatApiService {
    @POST("api/auth/otp/request")
    suspend fun requestEmailOtp(@Body body: EmailOtpRequestDto): EmailOtpRequestResponseDto

    @POST("api/auth/otp/verify")
    suspend fun verifyEmailOtp(@Body body: EmailOtpVerifyDto): AuthResponseDto

    @POST("api/messages")
    suspend fun sendMessage(
        @Header("Authorization") bearer: String,
        @Body body: MessageSyncDto,
    ): MessageSyncDto

    @POST("api/calls/signal")
    suspend fun sendCallSignal(
        @Header("Authorization") bearer: String,
        @Body body: CallSignalDto,
    )

    @GET("api/admin/stats")
    suspend fun getAdminStats(@Header("Authorization") bearer: String): AdminStatsDto

    @DELETE("api/account")
    suspend fun deleteAccount(@Header("Authorization") bearer: String)

    companion object {
        fun create(baseUrl: String): VibeChatApiService? {
            val trimmed = baseUrl.trim()
            if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null
            val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
            return Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create())
                .build()
                .create(VibeChatApiService::class.java)
        }
    }
}
