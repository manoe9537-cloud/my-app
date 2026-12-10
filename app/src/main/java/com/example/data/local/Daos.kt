package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE uid = :uid")
    fun observeUser(uid: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE uid = :uid")
    suspend fun getUser(uid: String): UserEntity?

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE uid != :excludeUid ORDER BY isFavoriteContact DESC, displayName ASC")
    fun observeContacts(excludeUid: String): Flow<List<UserEntity>>

    @Query("SELECT * FROM users ORDER BY createdAt DESC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")
    suspend fun countAdmins(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("DELETE FROM users WHERE uid = :uid")
    suspend fun deleteUser(uid: String)
}

@Dao
interface DeviceSessionDao {
    @Query("SELECT * FROM device_sessions WHERE userId = :userId ORDER BY lastActiveAt DESC")
    fun observeSessionsForUser(userId: String): Flow<List<DeviceSessionEntity>>

    @Query("SELECT * FROM device_sessions WHERE isAdminSession = 1 ORDER BY lastActiveAt DESC")
    fun observeAdminSessions(): Flow<List<DeviceSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: DeviceSessionEntity)

    @Query("UPDATE device_sessions SET isRevoked = 1 WHERE sessionId = :sessionId")
    suspend fun revokeSession(sessionId: String)

    @Query("DELETE FROM device_sessions WHERE userId = :userId")
    suspend fun deleteSessionsForUser(userId: String)
}

@Dao
interface EmailOtpDao {
    @Query("SELECT * FROM email_otp_challenges WHERE challengeKey = :key LIMIT 1")
    suspend fun getChallenge(key: String): EmailOtpChallengeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChallenge(challenge: EmailOtpChallengeEntity)

    @Query("DELETE FROM email_otp_challenges WHERE challengeKey = :key")
    suspend fun deleteChallenge(key: String)
}

@Dao
interface ConversationDao {
    @Query(
        "SELECT * FROM conversations WHERE isHiddenInBloom = 0 AND isArchived = :archived ORDER BY isFavorite DESC, lastMessageAt DESC"
    )
    fun observeNormalConversations(archived: Boolean = false): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isHiddenInBloom = 1 ORDER BY lastMessageAt DESC")
    fun observeSecretBloomConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    fun observeConversation(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getConversation(id: String): ConversationEntity?

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun countConversations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET isHiddenInBloom = :hidden WHERE id = :id")
    suspend fun setHiddenInBloom(id: String, hidden: Boolean)

    @Query("UPDATE conversations SET isMuted = :muted WHERE id = :id")
    suspend fun setMuted(id: String, muted: Boolean)

    @Query("UPDATE conversations SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("UPDATE conversations SET customThemeId = :themeId WHERE id = :id")
    suspend fun setCustomTheme(id: String, themeId: String?)

    @Query("UPDATE conversations SET disappearingSeconds = :seconds WHERE id = :id")
    suspend fun setDisappearingTimer(id: String, seconds: Long)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :id")
    suspend fun clearUnread(id: String)

    @Query("UPDATE conversations SET pinnedMessageId = :messageId WHERE id = :id")
    suspend fun setPinnedMessage(id: String, messageId: String?)
}

@Dao
interface MessageDao {
    @Query(
        "SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt DESC LIMIT :limit"
    )
    fun observeMessagesPaged(conversationId: String, limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getAllMessagesForConversation(conversationId: String): List<MessageEntity>

    @Query(
        """
        SELECT m.* FROM messages m
        INNER JOIN conversations c ON m.conversationId = c.id
        WHERE c.isHiddenInBloom = :inHiddenBloom
          AND m.isDeleted = 0
          AND m.plainPreviewCache LIKE '%' || :query || '%'
        ORDER BY m.createdAt DESC LIMIT 50
        """
    )
    suspend fun searchMessages(query: String, inHiddenBloom: Boolean): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages")
    fun observeTotalMessageCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getMessage(id: String): MessageEntity?

    @Query("DELETE FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :nowMs")
    suspend fun deleteExpiredMessages(nowMs: Long)

    @Query("DELETE FROM messages WHERE senderId = :uid")
    suspend fun deleteMessagesBySender(uid: String)
}

@Dao
interface ThemePresetDao {
    @Query(
        "SELECT * FROM theme_presets WHERE ownerUserId = :userId OR isBuiltIn = 1 ORDER BY isBuiltIn DESC, updatedAt DESC"
    )
    fun observeThemesForUser(userId: String): Flow<List<ThemePresetEntity>>

    @Query("SELECT * FROM theme_presets WHERE id = :id")
    suspend fun getTheme(id: String): ThemePresetEntity?

    @Query("SELECT COUNT(*) FROM theme_presets")
    suspend fun countThemes(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTheme(theme: ThemePresetEntity)

    @Query("DELETE FROM theme_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomTheme(id: String)

    @Query("DELETE FROM theme_presets WHERE ownerUserId = :userId AND isBuiltIn = 0")
    suspend fun deleteUserThemes(userId: String)
}

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories WHERE expiresAt > :nowMs ORDER BY createdAt DESC")
    fun observeActiveStories(nowMs: Long): Flow<List<StoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStory(story: StoryEntity)

    @Query("DELETE FROM stories WHERE authorId = :uid")
    suspend fun deleteStoriesByAuthor(uid: String)
}

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY startedAt DESC")
    fun observeCallLogs(): Flow<List<CallLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCallLog(callLog: CallLogEntity)
}

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports ORDER BY createdAt DESC")
    fun observeAllReports(): Flow<List<ReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: ReportEntity)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE userId = :userId ORDER BY remindAt ASC")
    fun observeReminders(userId: String): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("UPDATE reminders SET isCompleted = 1 WHERE id = :id")
    suspend fun markCompleted(id: String)
}

@Dao
interface SecretBloomDao {
    @Query("SELECT * FROM secret_bloom_config WHERE userId = :userId")
    fun observeConfig(userId: String): Flow<SecretBloomConfigEntity?>

    @Query("SELECT * FROM secret_bloom_config WHERE userId = :userId")
    suspend fun getConfig(userId: String): SecretBloomConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: SecretBloomConfigEntity)

    @Query("DELETE FROM secret_bloom_config WHERE userId = :userId")
    suspend fun deleteConfig(userId: String)
}

@Dao
interface FeatureConfigDao {
    @Query("SELECT * FROM feature_configs ORDER BY key ASC")
    fun observeFeatures(): Flow<List<FeatureConfigEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeature(feature: FeatureConfigEntity)
}
