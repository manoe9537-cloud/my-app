package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        DeviceSessionEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ThemePresetEntity::class,
        StoryEntity::class,
        CallLogEntity::class,
        ReportEntity::class,
        AuditLogEntity::class,
        ReminderEntity::class,
        SecretBloomConfigEntity::class,
        FeatureConfigEntity::class,
        EmailOtpChallengeEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun deviceSessionDao(): DeviceSessionDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun themePresetDao(): ThemePresetDao
    abstract fun storyDao(): StoryDao
    abstract fun callLogDao(): CallLogDao
    abstract fun reportDao(): ReportDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun reminderDao(): ReminderDao
    abstract fun secretBloomDao(): SecretBloomDao
    abstract fun featureConfigDao(): FeatureConfigDao
    abstract fun emailOtpDao(): EmailOtpDao

    companion object {
        fun build(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "vibechat_encrypted_store.db",
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
