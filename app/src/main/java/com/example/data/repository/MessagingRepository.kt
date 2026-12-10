package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.ReportEntity
import com.example.data.remote.RealtimeSignalingClient
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.crypto.SecretKey

class MessagingRepository(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
    private val signaling: RealtimeSignalingClient,
) {
    fun observeNormalConversations(archived: Boolean = false): Flow<List<ConversationEntity>> =
        db.conversationDao().observeNormalConversations(archived)

    fun observeSecretBloomConversations(): Flow<List<ConversationEntity>> =
        db.conversationDao().observeSecretBloomConversations()

    fun observeConversation(id: String): Flow<ConversationEntity?> =
        db.conversationDao().observeConversation(id)

    fun observeMessagesPaged(conversationId: String, limit: Int): Flow<List<MessageEntity>> =
        db.messageDao().observeMessagesPaged(conversationId, limit)

    suspend fun clearUnread(conversationId: String) {
        db.conversationDao().clearUnread(conversationId)
    }

    suspend fun sweepExpiredMessages() {
        db.messageDao().deleteExpiredMessages(System.currentTimeMillis())
    }

    suspend fun sendMessage(
        conversationId: String,
        senderId: String,
        senderName: String,
        body: String,
        messageType: String = "TEXT",
        mediaUri: String? = null,
        mediaLabel: String? = null,
        mediaSizeBytes: Long = 0L,
        durationMs: Long = 0L,
        replyToMessageId: String? = null,
        replyPreview: String? = null,
    ): Result<MessageEntity> {
        val cleanBody = body.trim()
        if (cleanBody.isBlank() && mediaUri == null) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val conv = db.conversationDao().getConversation(conversationId)
            ?: return Result.failure(IllegalStateException("Conversation not found."))

        val now = System.currentTimeMillis()
        val key = deriveKeyForConversation(conv, senderId)
        val encrypted = crypto.encryptAesGcm(cleanBody, key, conversationId)
        val expiresAt = if (conv.disappearingSeconds > 0L) now + conv.disappearingSeconds * 1000L else null

        val detectedUrl = extractFirstUrl(cleanBody)
        val msg = MessageEntity(
            id = "msg_${UUID.randomUUID().toString().replace("-", "").take(14)}",
            conversationId = conversationId,
            senderId = senderId,
            senderName = senderName,
            ciphertextBase64 = encrypted.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            isEncrypted = true,
            plainPreviewCache = cleanBody,
            messageType = messageType,
            mediaUri = mediaUri,
            mediaLabel = mediaLabel,
            mediaSizeBytes = mediaSizeBytes,
            durationMs = durationMs,
            linkUrl = detectedUrl,
            linkTitle = detectedUrl?.let { "Encrypted Link Preview • ${it.removePrefix("https://").removePrefix("http://").substringBefore("/")}" },
            replyToMessageId = replyToMessageId,
            replyPreview = replyPreview?.take(80),
            deliveryStatus = "DELIVERED",
            expiresAt = expiresAt,
            createdAt = now,
            updatedAt = now,
        )
        db.messageDao().upsertMessage(msg)

        val previewText = when (messageType) {
            "VOICE" -> "🎤 Voice note (${durationMs / 1000}s)"
            "IMAGE" -> "🖼️ Photo shared"
            "VIDEO" -> "🎬 Video shared"
            "DOCUMENT" -> "📄 ${mediaLabel ?: "Document"}"
            "CONTACT" -> "👤 Contact: ${mediaLabel ?: cleanBody}"
            "STICKER" -> "✨ Sticker"
            else -> cleanBody.take(70)
        }
        db.conversationDao().upsertConversation(
            conv.copy(
                lastMessagePreview = previewText,
                lastMessageAt = now,
            )
        )
        signaling.sendJsonEvent(
            "MESSAGE_SENT",
            mapOf(
                "conversationId" to conversationId,
                "messageId" to msg.id,
                "ciphertextBase64" to msg.ciphertextBase64,
                "ivBase64" to msg.ivBase64,
            )
        )
        return Result.success(msg)
    }

    suspend fun decryptMessageBody(message: MessageEntity, currentUserId: String): String {
        if (message.isDeleted) return "This message was deleted"
        if (!message.isEncrypted) return message.plainPreviewCache
        val conv = db.conversationDao().getConversation(message.conversationId) ?: return message.plainPreviewCache
        val key = deriveKeyForConversation(conv, currentUserId)
        return runCatching {
            crypto.decryptAesGcm(message.ciphertextBase64, message.ivBase64, key, message.conversationId)
        }.getOrElse {
            message.plainPreviewCache
        }
    }

    suspend fun editMessage(messageId: String, senderId: String, newText: String): Result<Unit> {
        val clean = newText.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Edited text cannot be blank."))
        val msg = db.messageDao().getMessage(messageId)
            ?: return Result.failure(IllegalStateException("Message not found."))
        if (msg.senderId != senderId) {
            return Result.failure(SecurityException("Only the sender can edit this message."))
        }
        val conv = db.conversationDao().getConversation(msg.conversationId)
            ?: return Result.failure(IllegalStateException("Conversation not found."))
        val key = deriveKeyForConversation(conv, senderId)
        val encrypted = crypto.encryptAesGcm(clean, key, conv.id)
        db.messageDao().upsertMessage(
            msg.copy(
                ciphertextBase64 = encrypted.ciphertextBase64,
                ivBase64 = encrypted.ivBase64,
                plainPreviewCache = clean,
                isEdited = true,
                updatedAt = System.currentTimeMillis(),
            )
        )
        return Result.success(Unit)
    }

    suspend fun deleteMessage(messageId: String, requesterId: String): Result<Unit> {
        val msg = db.messageDao().getMessage(messageId)
            ?: return Result.failure(IllegalStateException("Message not found."))
        val conv = db.conversationDao().getConversation(msg.conversationId)
        val isGroupAdmin = conv?.groupAdminIdsCsv?.split(",")?.contains(requesterId) == true
        if (msg.senderId != requesterId && !isGroupAdmin) {
            return Result.failure(SecurityException("Insufficient permission to delete this message."))
        }
        db.messageDao().upsertMessage(
            msg.copy(
                isDeleted = true,
                plainPreviewCache = "This message was deleted",
                ciphertextBase64 = "",
                ivBase64 = "",
                updatedAt = System.currentTimeMillis(),
            )
        )
        return Result.success(Unit)
    }

    suspend fun toggleReaction(messageId: String, emoji: String) {
        val msg = db.messageDao().getMessage(messageId) ?: return
        val map = LinkedHashMap<String, Int>()
        if (msg.reactionsCsv.isNotBlank()) {
            msg.reactionsCsv.split(",").forEach { token ->
                val parts = token.split(":")
                if (parts.size == 2) {
                    map[parts[0]] = parts[1].toIntOrNull() ?: 1
                }
            }
        }
        val current = map[emoji] ?: 0
        if (current > 0) map[emoji] = current + 1 else map[emoji] = 1
        val serialized = map.entries.joinToString(",") { "${it.key}:${it.value}" }
        db.messageDao().upsertMessage(msg.copy(reactionsCsv = serialized))
    }

    suspend fun togglePinMessage(conversationId: String, messageId: String) {
        val msg = db.messageDao().getMessage(messageId) ?: return
        val newPinned = !msg.isPinned
        db.messageDao().upsertMessage(msg.copy(isPinned = newPinned))
        db.conversationDao().setPinnedMessage(conversationId, if (newPinned) messageId else null)
    }

    suspend fun forwardMessage(
        sourceMessage: MessageEntity,
        targetConversationId: String,
        senderId: String,
        senderName: String,
    ): Result<MessageEntity> {
        val plain = decryptMessageBody(sourceMessage, senderId)
        return sendMessage(
            conversationId = targetConversationId,
            senderId = senderId,
            senderName = senderName,
            body = "↪ Forwarded: $plain",
            messageType = sourceMessage.messageType,
            mediaUri = sourceMessage.mediaUri,
            mediaLabel = sourceMessage.mediaLabel,
            mediaSizeBytes = sourceMessage.mediaSizeBytes,
        )
    }

    suspend fun searchNormalMessages(query: String): List<MessageEntity> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return db.messageDao().searchMessages(clean, inHiddenBloom = false)
    }

    suspend fun createOrOpenDirectChat(currentUserId: String, peerUid: String): Result<ConversationEntity> {
        val peer = db.userDao().getUser(peerUid)
            ?: return Result.failure(IllegalStateException("Contact not found."))
        val convId = "conv_${listOf(currentUserId, peerUid).sorted().joinToString("_")}"
        val existing = db.conversationDao().getConversation(convId)
        if (existing != null) return Result.success(existing)

        val conv = ConversationEntity(
            id = convId,
            title = peer.displayName,
            subtitle = "${peer.moodText} • E2EE Active",
            isGroup = false,
            avatarColorHex = peer.avatarColorHex,
            lastMessagePreview = "Encrypted channel ready",
            participantIdsCsv = "$currentUserId,$peerUid",
            peerPresenceText = if (peer.isOnline && peer.onlineVisible) "Online now" else "Offline",
            peerPublicKeyBase64 = peer.publicKeyBase64,
            isE2eeEnabled = true,
        )
        db.conversationDao().upsertConversation(conv)
        return Result.success(conv)
    }

    suspend fun createGroupChat(
        creatorId: String,
        title: String,
        memberIds: List<String>,
    ): Result<ConversationEntity> {
        val clean = title.trim()
        if (clean.length < 2) return Result.failure(IllegalArgumentException("Group title too short."))
        val allParticipants = (listOf(creatorId) + memberIds).distinct()
        val inviteCode = "VIBE-${UUID.randomUUID().toString().take(6).uppercase()}"
        val conv = ConversationEntity(
            id = "grp_${UUID.randomUUID().toString().take(10)}",
            title = clean,
            subtitle = "${allParticipants.size} members • Group",
            isGroup = true,
            avatarColorHex = "#6366F1",
            lastMessagePreview = "Group created • Invite code $inviteCode",
            participantIdsCsv = allParticipants.joinToString(","),
            groupAdminIdsCsv = creatorId,
            groupInviteCode = inviteCode,
            peerPresenceText = "${allParticipants.size} members",
            isE2eeEnabled = true,
        )
        db.conversationDao().upsertConversation(conv)
        return Result.success(conv)
    }

    suspend fun setMuted(conversationId: String, muted: Boolean) = db.conversationDao().setMuted(conversationId, muted)
    suspend fun setArchived(conversationId: String, archived: Boolean) = db.conversationDao().setArchived(conversationId, archived)
    suspend fun setDisappearingTimer(conversationId: String, seconds: Long) = db.conversationDao().setDisappearingTimer(conversationId, seconds)

    suspend fun setContactBlocked(peerUid: String, blocked: Boolean) {
        val peer = db.userDao().getUser(peerUid) ?: return
        db.userDao().updateUser(peer.copy(isBlocked = blocked))
    }

    suspend fun reportUser(
        reporterId: String,
        targetUid: String,
        targetUsername: String,
        reason: String,
        details: String,
    ) {
        db.reportDao().upsertReport(
            ReportEntity(
                id = "rep_${UUID.randomUUID().toString().take(10)}",
                reporterId = reporterId,
                targetUserId = targetUid,
                targetUsername = targetUsername,
                reason = reason,
                details = details.trim().take(300),
            )
        )
        db.auditLogDao().insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID()}",
                actorUserId = reporterId,
                actorRole = "MEMBER",
                action = "ABUSE_REPORT_FILED",
                targetId = targetUid,
                outcome = "SUCCESS",
                details = "Reported @$targetUsername for $reason",
            )
        )
    }

    suspend fun addMessageReminder(userId: String, conversationId: String, messageId: String, note: String, delayMinutes: Long) {
        db.reminderDao().upsertReminder(
            ReminderEntity(
                id = "rem_${UUID.randomUUID().toString().take(10)}",
                userId = userId,
                conversationId = conversationId,
                messageId = messageId,
                note = note.take(120),
                remindAt = System.currentTimeMillis() + delayMinutes * 60_000L,
            )
        )
    }

    private suspend fun deriveKeyForConversation(conv: ConversationEntity, currentUserId: String): SecretKey {
        val user = db.userDao().getUser(currentUserId)
        val priv = user?.privateKeyBase64.orEmpty()
        return if (!conv.isGroup && priv.isNotBlank() && conv.peerPublicKeyBase64.isNotBlank()) {
            runCatching {
                crypto.deriveSharedConversationKey(priv, conv.peerPublicKeyBase64, conv.id)
            }.getOrElse {
                crypto.deriveLocalVaultKey(conv.id, currentUserId)
            }
        } else {
            crypto.deriveLocalVaultKey(conv.id, currentUserId)
        }
    }

    private fun extractFirstUrl(text: String): String? {
        val regex = Regex("https?://[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+")
        return regex.find(text)?.value
    }
}
