package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.CallLogEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.StoryEntity
import com.example.data.local.UserEntity
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class SocialRepository(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
) {
    fun observeContacts(excludeUid: String): Flow<List<UserEntity>> =
        db.userDao().observeContacts(excludeUid)

    fun observeActiveStories(): Flow<List<StoryEntity>> =
        db.storyDao().observeActiveStories(System.currentTimeMillis())

    fun observeCallLogs(): Flow<List<CallLogEntity>> =
        db.callLogDao().observeCallLogs()

    fun observeReminders(userId: String): Flow<List<ReminderEntity>> =
        db.reminderDao().observeReminders(userId)

    suspend fun toggleFavoriteContact(contact: UserEntity) {
        db.userDao().updateUser(contact.copy(isFavoriteContact = !contact.isFavoriteContact))
    }

    suspend fun addContactByUsername(username: String, displayName: String): Result<UserEntity> {
        val clean = username.trim().lowercase().removePrefix("@")
        if (!clean.matches(Regex("^[a-z0-9_]{3,24}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid username (3–24 lowercase chars/numbers/_)."))
        }
        val existing = db.userDao().getUserByUsername(clean)
        if (existing != null) return Result.success(existing)

        val keys = crypto.generateIdentityKeyPair()
        val contact = UserEntity(
            uid = "contact_${UUID.randomUUID().toString().take(8)}",
            username = clean,
            displayName = displayName.trim().ifBlank { clean },
            email = "$clean@vibechat.social",
            bio = "Connected via ES QR / Username",
            moodEmoji = "✨",
            moodText = "Connected",
            avatarColorHex = "#38BDF8",
            publicKeyBase64 = keys.publicKeyBase64,
            privateKeyBase64 = keys.privateKeyBase64,
        )
        db.userDao().upsertUser(contact)
        return Result.success(contact)
    }

    suspend fun publishStory(
        author: UserEntity,
        caption: String,
        moodTag: String,
        bgHex: String,
        gradientEndHex: String,
        mediaUri: String? = null,
    ): Result<StoryEntity> {
        val clean = caption.trim()
        if (clean.isBlank() && mediaUri == null) {
            return Result.failure(IllegalArgumentException("Add a caption or photo for your story."))
        }
        val now = System.currentTimeMillis()
        val story = StoryEntity(
            id = "story_${UUID.randomUUID().toString().take(10)}",
            authorId = author.uid,
            authorName = author.displayName,
            authorUsername = author.username,
            moodTag = moodTag,
            caption = clean.take(180),
            backgroundHex = bgHex,
            gradientEndHex = gradientEndHex,
            mediaUri = mediaUri,
            expiresAt = now + 86_400_000L,
            createdAt = now,
        )
        db.storyDao().upsertStory(story)
        return Result.success(story)
    }

    suspend fun markStoryViewed(story: StoryEntity, viewerUid: String) {
        val viewers = story.viewedByCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (viewers.add(viewerUid)) {
            db.storyDao().upsertStory(story.copy(viewedByCsv = viewers.joinToString(",")))
        }
    }

    suspend fun markReminderCompleted(id: String) {
        db.reminderDao().markCompleted(id)
    }
}
