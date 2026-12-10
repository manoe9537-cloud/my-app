package com.example.data.repository

import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.DeviceSessionEntity
import com.example.data.local.EmailOtpChallengeEntity
import com.example.data.local.FeatureConfigEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ThemePreferencesStore
import com.example.data.local.UserEntity
import com.example.data.remote.EmailOtpRequestDto
import com.example.data.remote.VibeChatApiService
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Role-based Admin Repository (Passwordless):
 * - Zero hardcoded passwords in the APK.
 * - Supports First-Run Cryptographic Operator Claim only when zero ADMIN accounts exist,
 *   verifying a 6-digit Gmail/Email OTP and enrolling an RFC 6238 TOTP MFA secret.
 * - Enforces ADMIN role + Gmail/Email OTP + TOTP MFA + login rate limiting + audit logging.
 * - Never exposes private E2EE message bodies or Secret Bloom chat contents.
 */
class AdminRepository(
    private val db: AppDatabase,
    private val prefs: ThemePreferencesStore,
    private val crypto: CryptoManager,
) {
    fun observeAllUsers(): Flow<List<UserEntity>> = db.userDao().observeAllUsers()
    fun observeAllReports(): Flow<List<ReportEntity>> = db.reportDao().observeAllReports()
    fun observeAuditLogs(): Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecentAuditLogs()
    fun observeFeatureConfigs(): Flow<List<FeatureConfigEntity>> = db.featureConfigDao().observeFeatures()
    fun observeTotalMessageCount(): Flow<Int> = db.messageDao().observeTotalMessageCount()
    fun observeAdminSessions(): Flow<List<DeviceSessionEntity>> = db.deviceSessionDao().observeAdminSessions()

    suspend fun hasClaimedAdmin(): Boolean = db.userDao().countAdmins() > 0

    suspend fun requestAdminEmailOtp(userId: String): Result<AuthRepository.OtpDispatchResult> {
        val user = db.userDao().getUser(userId)
            ?: return Result.failure(SecurityException("Account not found."))
        if (hasClaimedAdmin() && user.role != "ADMIN") {
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = user.uid,
                    actorRole = user.role,
                    action = "UNAUTHORIZED_ADMIN_ACCESS",
                    targetId = "admin_otp",
                    outcome = "DENIED",
                    details = "Non-admin @${user.username} requested Admin OTP",
                )
            )
            return Result.failure(SecurityException("Access denied: account lacks ADMIN role."))
        }

        val cleanEmail = user.email.trim().lowercase()
        val rawUrl = prefs.backendUrl.first().trim()
        val apiService = if (rawUrl.isNotBlank() && !rawUrl.contains("api.vibechat.example.com")) {
            VibeChatApiService.create(rawUrl)
        } else null

        if (apiService != null) {
            return runCatching {
                val resp = apiService.requestEmailOtp(
                    EmailOtpRequestDto(email = cleanEmail, purpose = "ADMIN_MFA")
                )
                AuthRepository.OtpDispatchResult(
                    targetEmail = cleanEmail,
                    deliveredVia = resp.deliveredVia,
                    expiresInSeconds = resp.expiresInSeconds,
                    previewCode = null,
                    message = resp.message,
                )
            }
        }

        val code = crypto.generateNumericOtp(6)
        val now = System.currentTimeMillis()
        db.emailOtpDao().upsertChallenge(
            EmailOtpChallengeEntity(
                challengeKey = "ADMIN_MFA:$cleanEmail",
                email = cleanEmail,
                purpose = "ADMIN_MFA",
                otpHash = crypto.hashSecret(code),
                expiresAtMs = now + 600_000L,
                attemptsUsed = 0,
                lockedUntilMs = 0L,
                createdAt = now,
            )
        )
        return Result.success(
            AuthRepository.OtpDispatchResult(
                targetEmail = cleanEmail,
                deliveredVia = "LOCAL_PREVIEW",
                expiresInSeconds = 600,
                previewCode = code,
                message = "No SMTP server connected — Local Preview Admin verification code ready.",
            )
        )
    }

    suspend fun claimInitialAdmin(
        userId: String,
        emailOtpCode: String,
    ): Result<String> {
        if (db.userDao().countAdmins() > 0) {
            return Result.failure(SecurityException("An administrator already exists. Unauthorized claim denied."))
        }
        val user = db.userDao().getUser(userId)
            ?: return Result.failure(IllegalStateException("Authenticated account required."))
        val challengeKey = "ADMIN_MFA:${user.email.trim().lowercase()}"
        val challenge = db.emailOtpDao().getChallenge(challengeKey)
            ?: return Result.failure(IllegalStateException("Request a Gmail verification code first."))
        val now = System.currentTimeMillis()
        if (challenge.expiresAtMs < now) {
            db.emailOtpDao().deleteChallenge(challengeKey)
            return Result.failure(IllegalStateException("Verification code expired. Request a new code."))
        }
        if (!crypto.verifySecret(emailOtpCode.trim(), challenge.otpHash)) {
            return Result.failure(SecurityException("Invalid Gmail verification code."))
        }
        db.emailOtpDao().deleteChallenge(challengeKey)

        val mfaSecret = crypto.generateTotpSecretBase32()
        db.userDao().updateUser(
            user.copy(
                role = "ADMIN",
                mfaSecretBase32 = mfaSecret,
                updatedAt = now,
            )
        )
        recordAdminSession(user.uid)
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = user.uid,
                actorRole = "ADMIN",
                action = "ADMIN_OPERATOR_CLAIMED",
                targetId = user.uid,
                outcome = "SUCCESS",
                details = "Initial operator claimed ADMIN role with Gmail OTP + RFC 6238 TOTP MFA",
            )
        )
        return Result.success(mfaSecret)
    }

    suspend fun authenticateAdmin(
        userId: String,
        emailOtpCode: String,
        totpCode: String,
    ): Result<DeviceSessionEntity> {
        val user = db.userDao().getUser(userId)
            ?: return Result.failure(SecurityException("Account not found."))
        val now = System.currentTimeMillis()
        if (user.role != "ADMIN") {
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = user.uid,
                    actorRole = user.role,
                    action = "UNAUTHORIZED_ADMIN_ACCESS",
                    targetId = "admin_panel",
                    outcome = "DENIED",
                    details = "Non-admin @${user.username} attempted Admin Command elevation",
                )
            )
            return Result.failure(SecurityException("Access denied: account lacks ADMIN role claim."))
        }
        if (user.lockedUntilMs > now) {
            val sec = ((user.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("Admin login locked for ${sec}s."))
        }

        val challengeKey = "ADMIN_MFA:${user.email.trim().lowercase()}"
        val challenge = db.emailOtpDao().getChallenge(challengeKey)
        val validEmailOtp = challenge != null &&
            challenge.expiresAtMs >= now &&
            crypto.verifySecret(emailOtpCode.trim(), challenge.otpHash)
        val validMfa = user.mfaSecretBase32.isNotBlank() && crypto.verifyTotpCode(user.mfaSecretBase32, totpCode)

        if (!validEmailOtp || !validMfa) {
            val failures = user.failedLoginCount + 1
            val lockUntil = if (failures >= 5) now + 120_000L else 0L
            db.userDao().updateUser(user.copy(failedLoginCount = failures, lockedUntilMs = lockUntil))
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = user.uid,
                    actorRole = "ADMIN",
                    action = "ADMIN_AUTH_FAILED",
                    targetId = "admin_panel",
                    outcome = if (lockUntil > 0) "LOCKED" else "DENIED",
                    details = "Failed admin Gmail OTP/MFA attempt #$failures",
                )
            )
            return Result.failure(SecurityException("Invalid Gmail verification code or TOTP MFA code."))
        }

        db.emailOtpDao().deleteChallenge(challengeKey)
        db.userDao().updateUser(user.copy(failedLoginCount = 0, lockedUntilMs = 0L))
        val session = recordAdminSession(user.uid)
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = user.uid,
                actorRole = "ADMIN",
                action = "ADMIN_LOGIN",
                targetId = session.sessionId,
                outcome = "SUCCESS",
                details = "Verified Admin Gmail OTP + TOTP MFA",
            )
        )
        return Result.success(session)
    }

    fun currentTotpPreviewForEnrollment(secretBase32: String): String =
        crypto.computeTotpCode(secretBase32)

    suspend fun setUserSuspended(adminUid: String, targetUid: String, suspend: Boolean): Result<Unit> {
        val admin = db.userDao().getUser(adminUid)
        if (admin?.role != "ADMIN") return Result.failure(SecurityException("ADMIN role required."))
        if (adminUid == targetUid) return Result.failure(IllegalArgumentException("Cannot suspend yourself."))
        val target = db.userDao().getUser(targetUid)
            ?: return Result.failure(IllegalStateException("Target user not found."))
        val status = if (suspend) "SUSPENDED" else "ACTIVE"
        db.userDao().updateUser(target.copy(accountStatus = status, updatedAt = System.currentTimeMillis()))
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = adminUid,
                actorRole = "ADMIN",
                action = if (suspend) "USER_SUSPENDED" else "USER_RESTORED",
                targetId = targetUid,
                outcome = "SUCCESS",
                details = "Set @${target.username} status to $status",
            )
        )
        return Result.success(Unit)
    }

    suspend fun resolveReport(adminUid: String, report: ReportEntity, newStatus: String): Result<Unit> {
        val admin = db.userDao().getUser(adminUid)
        if (admin?.role != "ADMIN") return Result.failure(SecurityException("ADMIN role required."))
        db.reportDao().upsertReport(report.copy(status = newStatus, reviewedByAdminId = adminUid))
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = adminUid,
                actorRole = "ADMIN",
                action = "REPORT_MODERATED",
                targetId = report.id,
                outcome = "SUCCESS",
                details = "Marked report against @${report.targetUsername} as $newStatus",
            )
        )
        return Result.success(Unit)
    }

    suspend fun toggleFeature(adminUid: String, feature: FeatureConfigEntity, enabled: Boolean): Result<Unit> {
        val admin = db.userDao().getUser(adminUid)
        if (admin?.role != "ADMIN") return Result.failure(SecurityException("ADMIN role required."))
        db.featureConfigDao().upsertFeature(
            feature.copy(enabled = enabled, updatedBy = adminUid, updatedAt = System.currentTimeMillis())
        )
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = adminUid,
                actorRole = "ADMIN",
                action = "FEATURE_CONFIG_CHANGED",
                targetId = feature.key,
                outcome = "SUCCESS",
                details = "Set ${feature.key} = $enabled",
            )
        )
        return Result.success(Unit)
    }

    suspend fun sendSystemBroadcastAudit(adminUid: String, title: String, message: String): Result<Unit> {
        val admin = db.userDao().getUser(adminUid)
        if (admin?.role != "ADMIN") return Result.failure(SecurityException("ADMIN role required."))
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = adminUid,
                actorRole = "ADMIN",
                action = "PUSH_BROADCAST_DISPATCHED",
                targetId = "all_devices",
                outcome = "SUCCESS",
                details = "Notification '$title': ${message.take(100)}",
            )
        )
        return Result.success(Unit)
    }

    suspend fun revokeAdminSession(adminUid: String, sessionId: String): Result<Unit> {
        val admin = db.userDao().getUser(adminUid)
        if (admin?.role != "ADMIN") return Result.failure(SecurityException("ADMIN role required."))
        db.deviceSessionDao().revokeSession(sessionId)
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = adminUid,
                actorRole = "ADMIN",
                action = "ADMIN_SESSION_REVOKED",
                targetId = sessionId,
                outcome = "SUCCESS",
                details = "Revoked session $sessionId",
            )
        )
        return Result.success(Unit)
    }

    private suspend fun recordAdminSession(uid: String): DeviceSessionEntity {
        val session = DeviceSessionEntity(
            sessionId = "adm_${UUID.randomUUID().toString().take(10)}",
            userId = uid,
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
            platform = "Android ${Build.VERSION.RELEASE}",
            ipHint = "OTP + MFA Verified Session",
            isAdminSession = true,
            isCurrent = true,
        )
        db.deviceSessionDao().upsertSession(session)
        return session
    }
}
