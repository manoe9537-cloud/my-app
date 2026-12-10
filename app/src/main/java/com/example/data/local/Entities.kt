package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true), Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val uid: String,
    val username: String,
    val displayName: String,
    val email: String,
    val bio: String = "",
    val moodEmoji: String = "✨",
    val moodText: String = "Vibing",
    val moodPresetId: String = "mood_calm",
    val avatarColorHex: String = "#6C63FF",
    val onlineVisible: Boolean = true,
    val isOnline: Boolean = true,
    val role: String = "MEMBER", // MEMBER, MODERATOR, ADMIN
    val accountStatus: String = "ACTIVE", // ACTIVE, SUSPENDED
    val passwordHash: String = "",
    val failedLoginCount: Int = 0,
    val lockedUntilMs: Long = 0L,
    val mfaSecretBase32: String = "",
    val publicKeyBase64: String = "",
    val privateKeyBase64: String = "",
    val isFavoriteContact: Boolean = false,
    val isBlocked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "device_sessions", indices = [Index("userId")])
data class DeviceSessionEntity(
    @PrimaryKey val sessionId: String,
    val userId: String,
    val deviceName: String,
    val platform: String,
    val ipHint: String,
    val isAdminSession: Boolean = false,
    val isCurrent: Boolean = false,
    val isRevoked: Boolean = false,
    val lastActiveAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "email_otp_challenges")
data class EmailOtpChallengeEntity(
    @PrimaryKey val challengeKey: String,
    val email: String,
    val purpose: String, // REGISTER, LOGIN, ADMIN_MFA
    val otpHash: String,
    val expiresAtMs: Long,
    val attemptsUsed: Int = 0,
    val lockedUntilMs: Long = 0L,
    val pendingUsername: String = "",
    val pendingDisplayName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String = "",
    val isGroup: Boolean = false,
    val avatarColorHex: String = "#5B6CFF",
    val isHiddenInBloom: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val isFavorite: Boolean = false,
    val disappearingSeconds: Long = 0L, // 0 = off
    val customThemeId: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageAt: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val pinnedMessageId: String? = null,
    val participantIdsCsv: String = "",
    val groupAdminIdsCsv: String = "",
    val groupInviteCode: String = "",
    val peerPresenceText: String = "Online",
    val peerIsTyping: Boolean = false,
    val peerPublicKeyBase64: String = "",
    val isE2eeEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "messages",
    indices = [Index("conversationId"), Index("createdAt")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val ciphertextBase64: String,
    val ivBase64: String,
    val isEncrypted: Boolean = true,
    val plainPreviewCache: String = "",
    val messageType: String = "TEXT", // TEXT, VOICE, IMAGE, VIDEO, DOCUMENT, CONTACT, STICKER, SYSTEM
    val mediaUri: String? = null,
    val mediaLabel: String? = null,
    val mediaSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val linkUrl: String? = null,
    val linkTitle: String? = null,
    val replyToMessageId: String? = null,
    val replyPreview: String? = null,
    val reactionsCsv: String = "", // e.g., "❤️:2,🔥:1"
    val isPinned: Boolean = false,
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val deliveryStatus: String = "SENT", // SENDING, SENT, DELIVERED, READ
    val expiresAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "theme_presets", indices = [Index("ownerUserId")])
data class ThemePresetEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val name: String,
    val moodKey: String,
    val isDark: Boolean,
    val isBuiltIn: Boolean = false,
    val backgroundHex: String,
    val gradientEndHex: String,
    val gradientAngleDeg: Int = 135,
    val bubbleSentHex: String,
    val bubbleReceivedHex: String,
    val accentHex: String,
    val textPrimaryHex: String,
    val textSecondaryHex: String,
    val navBarHex: String,
    val buttonHex: String,
    val wallpaperPattern: String = "AURORA_MIST", // SOLID, AURORA_MIST, CONSTELLATION, SILK_WAVES, BOTANICAL
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val authorName: String,
    val authorUsername: String,
    val moodTag: String,
    val caption: String,
    val backgroundHex: String,
    val gradientEndHex: String,
    val mediaUri: String? = null,
    val viewedByCsv: String = "",
    val expiresAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val peerName: String,
    val callType: String, // AUDIO, VIDEO
    val direction: String, // INCOMING, OUTGOING, MISSED
    val status: String, // RINGING, CONNECTED, ENDED, REJECTED, FAILED
    val durationSeconds: Long = 0L,
    val signalingProtocol: String = "WebRTC-SDP/ICE",
    val startedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val id: String,
    val reporterId: String,
    val targetUserId: String,
    val targetUsername: String,
    val reason: String,
    val details: String,
    val status: String = "OPEN", // OPEN, REVIEWED, ACTION_TAKEN, DISMISSED
    val reviewedByAdminId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val actorUserId: String,
    val actorRole: String,
    val action: String,
    val targetId: String,
    val outcome: String, // SUCCESS, DENIED, LOCKED
    val details: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val conversationId: String,
    val messageId: String,
    val note: String,
    val remindAt: Long,
    val isCompleted: Boolean = false,
)

@Entity(tableName = "secret_bloom_config")
data class SecretBloomConfigEntity(
    @PrimaryKey val userId: String,
    val isConfigured: Boolean = false,
    val credentialHash: String = "",
    val recoveryCodesHashCsv: String = "",
    val triggerMode: String = "LONG_PRESS_BRAND", // LONG_PRESS_BRAND, TRIPLE_TAP_TITLE, SEARCH_KEYWORD
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L,
    val hideNotificationContent: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "feature_configs")
data class FeatureConfigEntity(
    @PrimaryKey val key: String,
    val label: String,
    val enabled: Boolean,
    val description: String,
    val updatedBy: String = "system",
    val updatedAt: Long = System.currentTimeMillis(),
)
