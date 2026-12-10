package com.example.data.repository

import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.DeviceSessionEntity
import com.example.data.local.EmailOtpChallengeEntity
import com.example.data.local.ThemePreferencesStore
import com.example.data.local.UserEntity
import com.example.data.remote.EmailOtpRequestDto
import com.example.data.remote.EmailOtpVerifyDto
import com.example.data.remote.VibeChatApiService
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AuthRepository(
    private val db: AppDatabase,
    private val prefs: ThemePreferencesStore,
    private val crypto: CryptoManager,
    private val seedManager: SeedDataManager,
) {
    data class OtpDispatchResult(
        val targetEmail: String,
        val deliveredVia: String, // "GMAIL_SMTP" or "LOCAL_PREVIEW"
        val expiresInSeconds: Int,
        val previewCode: String?,
        val message: String,
    )

    val activeUserIdFlow: Flow<String?> = prefs.activeUserId
    val backendUrlFlow: Flow<String> = prefs.backendUrl

    fun observeUser(uid: String): Flow<UserEntity?> = db.userDao().observeUser(uid)
    fun observeSessions(uid: String): Flow<List<DeviceSessionEntity>> = db.deviceSessionDao().observeSessionsForUser(uid)

    suspend fun saveBackendUrl(url: String) {
        prefs.setBackendUrl(url.trim())
    }

    private fun resolveActiveApiService(rawUrl: String): VibeChatApiService? {
        val clean = rawUrl.trim()
        if (clean.isBlank() || clean.contains("api.vibechat.example.com")) return null
        return VibeChatApiService.create(clean)
    }

    suspend fun requestEmailOtp(
        email: String,
        isRegister: Boolean,
        username: String = "",
        displayName: String = "",
    ): Result<OtpDispatchResult> {
        val cleanEmail = email.trim().lowercase()
        val cleanUser = username.trim().lowercase()
        val cleanName = displayName.trim()

        if (!cleanEmail.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid Gmail / email address."))
        }
        if (isRegister) {
            if (!cleanUser.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                return Result.failure(IllegalArgumentException("Username must be 3–24 lowercase letters, numbers, or underscores."))
            }
            if (cleanName.length < 2) {
                return Result.failure(IllegalArgumentException("Display name must be at least 2 characters."))
            }
        }

        val apiService = resolveActiveApiService(prefs.backendUrl.first())
        val purpose = if (isRegister) "REGISTER" else "LOGIN"

        if (apiService != null) {
            return runCatching {
                val resp = apiService.requestEmailOtp(
                    EmailOtpRequestDto(
                        email = cleanEmail,
                        purpose = purpose,
                        username = cleanUser.takeIf { isRegister },
                        displayName = cleanName.takeIf { isRegister },
                    )
                )
                OtpDispatchResult(
                    targetEmail = cleanEmail,
                    deliveredVia = resp.deliveredVia,
                    expiresInSeconds = resp.expiresInSeconds,
                    previewCode = null,
                    message = resp.message,
                )
            }
        }

        // Local Preview Mode (no external SMTP backend configured yet)
        if (isRegister) {
            if (db.userDao().getUserByUsername(cleanUser) != null) {
                return Result.failure(IllegalStateException("Username @$cleanUser is already taken."))
            }
            if (db.userDao().getUserByEmail(cleanEmail) != null) {
                return Result.failure(IllegalStateException("An account with $cleanEmail already exists. Switch to Sign In."))
            }
        } else {
            val existing = db.userDao().getUserByEmail(cleanEmail)
                ?: return Result.failure(IllegalArgumentException("No account found for $cleanEmail. Switch to Create Account first."))
            if (existing.accountStatus == "SUSPENDED") {
                return Result.failure(IllegalStateException("This account has been suspended by an administrator."))
            }
        }

        val challengeKey = "$purpose:$cleanEmail"
        val existingChallenge = db.emailOtpDao().getChallenge(challengeKey)
        val now = System.currentTimeMillis()
        if (existingChallenge != null && existingChallenge.lockedUntilMs > now) {
            val sec = ((existingChallenge.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("OTP verification locked due to failed attempts. Try again in ${sec}s."))
        }

        val otpCode = crypto.generateNumericOtp(6)
        val otpHash = crypto.hashSecret(otpCode)
        db.emailOtpDao().upsertChallenge(
            EmailOtpChallengeEntity(
                challengeKey = challengeKey,
                email = cleanEmail,
                purpose = purpose,
                otpHash = otpHash,
                expiresAtMs = now + 600_000L, // 10 minutes
                attemptsUsed = 0,
                lockedUntilMs = 0L,
                pendingUsername = cleanUser,
                pendingDisplayName = cleanName,
                createdAt = now,
            )
        )
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = cleanEmail,
                actorRole = "MEMBER",
                action = "EMAIL_OTP_ISSUED",
                targetId = cleanEmail,
                outcome = "LOCAL_PREVIEW",
                details = "Issued 6-digit $purpose OTP challenge for $cleanEmail (valid 10m)",
            )
        )
        return Result.success(
            OtpDispatchResult(
                targetEmail = cleanEmail,
                deliveredVia = "LOCAL_PREVIEW",
                expiresInSeconds = 600,
                previewCode = otpCode,
                message = "No SMTP server connected — using Local Preview verification code.",
            )
        )
    }

    suspend fun verifyEmailOtp(
        email: String,
        code: String,
        isRegister: Boolean,
        username: String = "",
        displayName: String = "",
    ): Result<UserEntity> {
        val cleanEmail = email.trim().lowercase()
        val cleanCode = code.trim()
        if (!cleanCode.matches(Regex("^\\d{6}$"))) {
            return Result.failure(IllegalArgumentException("Enter the 6-digit verification code."))
        }

        val apiService = resolveActiveApiService(prefs.backendUrl.first())
        val purpose = if (isRegister) "REGISTER" else "LOGIN"

        if (apiService != null) {
            return runCatching {
                val existingLocal = db.userDao().getUserByEmail(cleanEmail)
                val keys = if (existingLocal != null && existingLocal.publicKeyBase64.isNotBlank()) {
                    CryptoManager.KeyPairMaterial(existingLocal.publicKeyBase64, existingLocal.privateKeyBase64)
                } else {
                    crypto.generateIdentityKeyPair()
                }
                val resp = apiService.verifyEmailOtp(
                    EmailOtpVerifyDto(
                        email = cleanEmail,
                        code = cleanCode,
                        purpose = purpose,
                        username = username.trim().lowercase().takeIf { isRegister },
                        displayName = displayName.trim().takeIf { isRegister },
                        publicKeyBase64 = keys.publicKeyBase64,
                    )
                )
                val user = (existingLocal ?: UserEntity(
                    uid = resp.uid,
                    username = resp.username,
                    displayName = resp.displayName,
                    email = resp.email,
                    bio = "New on ES • E2EE Enabled",
                    publicKeyBase64 = keys.publicKeyBase64,
                    privateKeyBase64 = keys.privateKeyBase64,
                )).copy(
                    uid = resp.uid,
                    username = resp.username,
                    displayName = resp.displayName,
                    email = resp.email,
                    role = resp.role,
                    isOnline = true,
                    updatedAt = System.currentTimeMillis(),
                )
                db.userDao().upsertUser(user)
                recordSession(user.uid, isAdmin = false)
                seedManager.ensureBuiltInDataSeeded()
                seedManager.ensureWorkspaceStarterData(user.uid)
                prefs.setActiveUserId(user.uid)
                user
            }
        }

        val challengeKey = "$purpose:$cleanEmail"
        val challenge = db.emailOtpDao().getChallenge(challengeKey)
            ?: return Result.failure(IllegalStateException("Request a verification code first."))
        val now = System.currentTimeMillis()
        if (challenge.lockedUntilMs > now) {
            val sec = ((challenge.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("Account locked due to too many invalid codes. Try again in ${sec}s."))
        }
        if (challenge.expiresAtMs < now) {
            db.emailOtpDao().deleteChallenge(challengeKey)
            return Result.failure(IllegalStateException("Verification code expired. Request a new code."))
        }

        if (!crypto.verifySecret(cleanCode, challenge.otpHash)) {
            val failures = challenge.attemptsUsed + 1
            val lockUntil = if (failures >= 5) now + 60_000L else 0L
            db.emailOtpDao().upsertChallenge(
                challenge.copy(attemptsUsed = failures, lockedUntilMs = lockUntil)
            )
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = cleanEmail,
                    actorRole = "MEMBER",
                    action = "OTP_VERIFY_ATTEMPT",
                    targetId = cleanEmail,
                    outcome = if (lockUntil > 0) "LOCKED" else "DENIED",
                    details = "Invalid 6-digit OTP attempt #$failures for $cleanEmail",
                )
            )
            return Result.failure(
                IllegalArgumentException(
                    if (lockUntil > 0) "Verification locked for 60s due to repeated invalid codes."
                    else "Incorrect verification code (${5 - failures} attempts remaining)."
                )
            )
        }

        // Single-use OTP: remove challenge after successful match
        db.emailOtpDao().deleteChallenge(challengeKey)

        if (isRegister) {
            val finalUser = challenge.pendingUsername.ifBlank { username.trim().lowercase() }
            val finalName = challenge.pendingDisplayName.ifBlank { displayName.trim() }
            if (db.userDao().getUserByUsername(finalUser) != null) {
                return Result.failure(IllegalStateException("Username @$finalUser is already taken."))
            }
            if (db.userDao().getUserByEmail(cleanEmail) != null) {
                return Result.failure(IllegalStateException("An account with $cleanEmail already exists."))
            }

            val uid = "usr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val keys = crypto.generateIdentityKeyPair()
            val user = UserEntity(
                uid = uid,
                username = finalUser,
                displayName = finalName,
                email = cleanEmail,
                bio = "New on ES • E2EE Enabled",
                role = "MEMBER",
                accountStatus = "ACTIVE",
                passwordHash = "",
                publicKeyBase64 = keys.publicKeyBase64,
                privateKeyBase64 = keys.privateKeyBase64,
            )
            db.userDao().upsertUser(user)
            recordSession(uid, isAdmin = false)
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = uid,
                    actorRole = "MEMBER",
                    action = "USER_REGISTER_OTP",
                    targetId = uid,
                    outcome = "SUCCESS",
                    details = "Verified $cleanEmail via OTP & generated ECDH P-256 identity keypair",
                )
            )
            seedManager.ensureBuiltInDataSeeded()
            seedManager.ensureWorkspaceStarterData(uid)
            prefs.setActiveUserId(uid)
            return Result.success(user)
        } else {
            val existing = db.userDao().getUserByEmail(cleanEmail)
                ?: return Result.failure(IllegalArgumentException("No account found for $cleanEmail."))
            if (existing.accountStatus == "SUSPENDED") {
                return Result.failure(IllegalStateException("This account has been suspended by an administrator."))
            }
            val updated = existing.copy(failedLoginCount = 0, lockedUntilMs = 0L, isOnline = true, updatedAt = now)
            db.userDao().updateUser(updated)
            recordSession(existing.uid, isAdmin = false)
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = existing.uid,
                    actorRole = existing.role,
                    action = "USER_LOGIN_OTP",
                    targetId = existing.uid,
                    outcome = "SUCCESS",
                    details = "Verified Gmail/Email OTP login for $cleanEmail",
                )
            )
            seedManager.ensureBuiltInDataSeeded()
            seedManager.ensureWorkspaceStarterData(existing.uid)
            prefs.setActiveUserId(existing.uid)
            return Result.success(updated)
        }
    }

    suspend fun updateProfile(
        uid: String,
        displayName: String,
        bio: String,
        moodEmoji: String,
        moodText: String,
        onlineVisible: Boolean,
    ): Result<Unit> {
        val user = db.userDao().getUser(uid) ?: return Result.failure(IllegalStateException("User not found"))
        if (displayName.isBlank()) return Result.failure(IllegalArgumentException("Display name cannot be blank"))
        db.userDao().updateUser(
            user.copy(
                displayName = displayName.trim().take(40),
                bio = bio.trim().take(160),
                moodEmoji = moodEmoji.take(8),
                moodText = moodText.trim().take(24),
                onlineVisible = onlineVisible,
                updatedAt = System.currentTimeMillis(),
            )
        )
        return Result.success(Unit)
    }

    suspend fun revokeSession(sessionId: String) {
        db.deviceSessionDao().revokeSession(sessionId)
    }

    suspend fun signOut(uid: String) {
        db.userDao().getUser(uid)?.let {
            db.userDao().updateUser(it.copy(isOnline = false, updatedAt = System.currentTimeMillis()))
        }
        prefs.setActiveUserId(null)
    }

    suspend fun exportAccountJson(uid: String): String {
        val user = db.userDao().getUser(uid)
        val themes = db.themePresetDao().observeThemesForUser(uid).first().filter { !it.isBuiltIn }
        val convs = db.conversationDao().observeNormalConversations(false).first()
        return JSONObject().apply {
            put("exportedAt", System.currentTimeMillis())
            put("app", "ES")
            put("account", JSONObject().apply {
                put("uid", user?.uid)
                put("username", user?.username)
                put("displayName", user?.displayName)
                put("email", user?.email)
                put("bio", user?.bio)
                put("mood", "${user?.moodEmoji} ${user?.moodText}")
                put("publicKeyBase64", user?.publicKeyBase64)
            })
            put("customThemesCount", themes.size)
            put("conversations", JSONArray(convs.map { it.title }))
        }.toString(2)
    }

    suspend fun deleteAccount(uid: String): Result<Unit> {
        db.deviceSessionDao().deleteSessionsForUser(uid)
        db.secretBloomDao().deleteConfig(uid)
        db.themePresetDao().deleteUserThemes(uid)
        db.storyDao().deleteStoriesByAuthor(uid)
        db.messageDao().deleteMessagesBySender(uid)
        db.userDao().deleteUser(uid)
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = uid,
                actorRole = "MEMBER",
                action = "ACCOUNT_DELETED",
                targetId = uid,
                outcome = "SUCCESS",
                details = "User permanently deleted local account, sessions, keys, and themes",
            )
        )
        prefs.setActiveUserId(null)
        return Result.success(Unit)
    }

    private suspend fun recordSession(uid: String, isAdmin: Boolean) {
        val deviceLabel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        db.deviceSessionDao().upsertSession(
            DeviceSessionEntity(
                sessionId = "sess_${UUID.randomUUID().toString().take(10)}",
                userId = uid,
                deviceName = deviceLabel,
                platform = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                ipHint = "OTP Verified / TLS",
                isAdminSession = isAdmin,
                isCurrent = true,
            )
        )
    }
}
