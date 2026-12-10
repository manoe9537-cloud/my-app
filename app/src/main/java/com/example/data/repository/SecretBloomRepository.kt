package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.SecretBloomConfigEntity
import com.example.data.local.SecretBloomTriggerMode
import com.example.data.local.ThemePreferencesStore
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Secret Bloom Vault Repository:
 * Protects hidden conversations behind a separate PBKDF2-HMAC-SHA256 credential,
 * rate-limited unlock attempts, SHA-256 recovery codes, and privacy-preserving notification previews.
 */
class SecretBloomRepository(
    private val db: AppDatabase,
    private val prefs: ThemePreferencesStore,
    private val crypto: CryptoManager,
) {
    val triggerModeFlow: Flow<SecretBloomTriggerMode> = prefs.bloomTriggerMode

    fun observeConfig(userId: String): Flow<SecretBloomConfigEntity?> =
        db.secretBloomDao().observeConfig(userId)

    fun observeHiddenConversations(): Flow<List<ConversationEntity>> =
        db.conversationDao().observeSecretBloomConversations()

    suspend fun setupSecretBloom(
        userId: String,
        passcode: String,
        hideNotifications: Boolean = true,
    ): Result<List<String>> {
        if (passcode.length < 4) {
            return Result.failure(IllegalArgumentException("Secret Bloom passcode must be at least 4 characters."))
        }
        val hash = crypto.hashSecret(passcode)
        val recoveryCodes = crypto.generateRecoveryCodes(6)
        val hashedCodes = recoveryCodes.joinToString(",") { crypto.sha256Hex(it) }
        db.secretBloomDao().upsertConfig(
            SecretBloomConfigEntity(
                userId = userId,
                isConfigured = true,
                credentialHash = hash,
                recoveryCodesHashCsv = hashedCodes,
                failedAttempts = 0,
                lockedUntilMs = 0L,
                hideNotificationContent = hideNotifications,
                updatedAt = System.currentTimeMillis(),
            )
        )
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = userId,
                actorRole = "MEMBER",
                action = "SECRET_BLOOM_CONFIGURED",
                targetId = userId,
                outcome = "SUCCESS",
                details = "Configured Secret Bloom vault with PBKDF2 passcode and 6 recovery codes",
            )
        )
        return Result.success(recoveryCodes)
    }

    suspend fun verifyUnlock(userId: String, passcode: String): Result<Unit> {
        val config = db.secretBloomDao().getConfig(userId)
            ?: return Result.failure(IllegalStateException("Secret Bloom is not configured yet."))
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("Secret Bloom is not configured yet."))
        }
        val now = System.currentTimeMillis()
        if (config.lockedUntilMs > now) {
            val sec = ((config.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("Vault locked for ${sec}s after repeated failed attempts."))
        }

        if (!crypto.verifySecret(passcode, config.credentialHash)) {
            val attempts = config.failedAttempts + 1
            val lockUntil = if (attempts >= 5) now + 120_000L else 0L
            db.secretBloomDao().upsertConfig(
                config.copy(failedAttempts = attempts, lockedUntilMs = lockUntil, updatedAt = now)
            )
            db.auditLogDao().insertAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID()}",
                    actorUserId = userId,
                    actorRole = "MEMBER",
                    action = "SECRET_BLOOM_UNLOCK",
                    targetId = userId,
                    outcome = if (lockUntil > 0) "LOCKED" else "DENIED",
                    details = "Invalid Secret Bloom unlock attempt #$attempts",
                )
            )
            return Result.failure(
                IllegalArgumentException(
                    if (lockUntil > 0) "Vault locked for 120s."
                    else "Incorrect passcode (${5 - attempts} attempts left)."
                )
            )
        }

        db.secretBloomDao().upsertConfig(config.copy(failedAttempts = 0, lockedUntilMs = 0L, updatedAt = now))
        return Result.success(Unit)
    }

    suspend fun recoverWithCode(
        userId: String,
        recoveryCode: String,
        newPasscode: String,
    ): Result<List<String>> {
        val config = db.secretBloomDao().getConfig(userId)
            ?: return Result.failure(IllegalStateException("Secret Bloom is not configured."))
        if (newPasscode.length < 4) {
            return Result.failure(IllegalArgumentException("New passcode must be at least 4 characters."))
        }
        val candidateHash = crypto.sha256Hex(recoveryCode.trim().uppercase())
        val storedHashes = config.recoveryCodesHashCsv.split(",").filter { it.isNotBlank() }
        if (candidateHash !in storedHashes) {
            return Result.failure(IllegalArgumentException("Invalid recovery code."))
        }
        return setupSecretBloom(userId, newPasscode, config.hideNotificationContent)
    }

    suspend fun moveConversationToBloom(userId: String, conversationId: String): Result<Unit> {
        val config = db.secretBloomDao().getConfig(userId)
        if (config == null || !config.isConfigured) {
            return Result.failure(IllegalStateException("Configure your Secret Bloom passcode first."))
        }
        db.conversationDao().setHiddenInBloom(conversationId, true)
        return Result.success(Unit)
    }

    suspend fun restoreConversationToInbox(conversationId: String) {
        db.conversationDao().setHiddenInBloom(conversationId, false)
    }

    suspend fun searchHiddenMessages(query: String): List<MessageEntity> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return db.messageDao().searchMessages(clean, inHiddenBloom = true)
    }

    suspend fun setTriggerMode(mode: SecretBloomTriggerMode) {
        prefs.setBloomTriggerMode(mode)
    }

    suspend fun setHideNotificationContent(userId: String, hide: Boolean) {
        val config = db.secretBloomDao().getConfig(userId) ?: return
        db.secretBloomDao().upsertConfig(config.copy(hideNotificationContent = hide))
    }

    fun formatNotificationPreview(hideContent: Boolean, senderName: String, body: String): String {
        return if (hideContent) {
            "ES: New protected activity"
        } else {
            "$senderName: $body"
        }
    }
}
