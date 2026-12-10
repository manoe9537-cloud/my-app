package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vibeDataStore: DataStore<Preferences> by preferencesDataStore(name = "vibechat_prefs")

enum class DarkModePreference { SYSTEM, LIGHT, DARK }

enum class SecretBloomTriggerMode(val label: String, val hint: String) {
    LONG_PRESS_BRAND("Long-press ES Emblem", "Press and hold the ES crest in the Chats header for 1s."),
    TRIPLE_TAP_TITLE("Triple-tap Chats Title", "Tap 'ES' three times quickly in the Chats top bar."),
    SEARCH_KEYWORD("Secret Search Keyword", "Type '#bloom' inside the Chats search bar."),
}

enum class NotificationSoundOption(val label: String) {
    CRYSTAL_CHIME("Crystal Chime"),
    LOTUS_DROP("Lotus Drop"),
    AURORA_PULSE("Aurora Pulse"),
    SOFT_BELL("Soft Bell"),
    SILENT("Silent"),
}

class ThemePreferencesStore(private val context: Context) {
    private object Keys {
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val DARK_MODE_PREF = stringPreferencesKey("dark_mode_pref")
        val NOTIFICATION_SOUND = stringPreferencesKey("notification_sound")
        val BLOOM_TRIGGER_MODE = stringPreferencesKey("bloom_trigger_mode")
        val BACKEND_URL = stringPreferencesKey("backend_url")
    }

    val activeUserId: Flow<String?> = context.vibeDataStore.data.map { it[Keys.ACTIVE_USER_ID] }

    val activeThemeId: Flow<String> = context.vibeDataStore.data.map {
        it[Keys.ACTIVE_THEME_ID] ?: "mood_calm_dark"
    }

    val darkModePreference: Flow<DarkModePreference> = context.vibeDataStore.data.map { prefs ->
        enumValues<DarkModePreference>().firstOrNull { it.name == prefs[Keys.DARK_MODE_PREF] }
            ?: DarkModePreference.SYSTEM
    }

    val notificationSound: Flow<NotificationSoundOption> = context.vibeDataStore.data.map { prefs ->
        enumValues<NotificationSoundOption>().firstOrNull { it.name == prefs[Keys.NOTIFICATION_SOUND] }
            ?: NotificationSoundOption.CRYSTAL_CHIME
    }

    val bloomTriggerMode: Flow<SecretBloomTriggerMode> = context.vibeDataStore.data.map { prefs ->
        enumValues<SecretBloomTriggerMode>().firstOrNull { it.name == prefs[Keys.BLOOM_TRIGGER_MODE] }
            ?: SecretBloomTriggerMode.LONG_PRESS_BRAND
    }

    val backendUrl: Flow<String> = context.vibeDataStore.data.map {
        it[Keys.BACKEND_URL] ?: ""
    }

    suspend fun setActiveUserId(uid: String?) {
        context.vibeDataStore.edit { prefs ->
            if (uid == null) prefs.remove(Keys.ACTIVE_USER_ID)
            else prefs[Keys.ACTIVE_USER_ID] = uid
        }
    }

    suspend fun setActiveThemeId(themeId: String) {
        context.vibeDataStore.edit { it[Keys.ACTIVE_THEME_ID] = themeId }
    }

    suspend fun setDarkModePreference(mode: DarkModePreference) {
        context.vibeDataStore.edit { it[Keys.DARK_MODE_PREF] = mode.name }
    }

    suspend fun setNotificationSound(sound: NotificationSoundOption) {
        context.vibeDataStore.edit { it[Keys.NOTIFICATION_SOUND] = sound.name }
    }

    suspend fun setBloomTriggerMode(mode: SecretBloomTriggerMode) {
        context.vibeDataStore.edit { it[Keys.BLOOM_TRIGGER_MODE] = mode.name }
    }

    suspend fun setBackendUrl(url: String) {
        context.vibeDataStore.edit { it[Keys.BACKEND_URL] = url.trim() }
    }
}
