package com.example.data.repository

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.local.AppDatabase
import com.example.data.local.DarkModePreference
import com.example.data.local.ThemePreferencesStore
import com.example.data.local.ThemePresetEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.util.UUID

class ThemeRepository(
    private val db: AppDatabase,
    private val prefs: ThemePreferencesStore,
) {
    val activeThemeId: Flow<String> = prefs.activeThemeId
    val darkModePreference: Flow<DarkModePreference> = prefs.darkModePreference

    fun observeThemes(userId: String): Flow<List<ThemePresetEntity>> =
        db.themePresetDao().observeThemesForUser(userId)

    suspend fun applyTheme(themeId: String) {
        prefs.setActiveThemeId(themeId)
    }

    suspend fun setDarkModePreference(mode: DarkModePreference) {
        prefs.setDarkModePreference(mode)
    }

    suspend fun resetToDefault() {
        prefs.setActiveThemeId("mood_calm_dark")
        prefs.setDarkModePreference(DarkModePreference.SYSTEM)
    }

    suspend fun saveCustomTheme(
        userId: String,
        existingId: String?,
        name: String,
        moodKey: String,
        isDark: Boolean,
        backgroundHex: String,
        gradientEndHex: String,
        gradientAngleDeg: Int,
        bubbleSentHex: String,
        bubbleReceivedHex: String,
        accentHex: String,
        textPrimaryHex: String,
        textSecondaryHex: String,
        navBarHex: String,
        buttonHex: String,
        wallpaperPattern: String,
    ): Result<ThemePresetEntity> {
        val cleanName = name.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Theme name must be at least 2 characters."))
        }
        val id = if (!existingId.isNullOrBlank() && !existingId.startsWith("mood_")) {
            existingId
        } else {
            "theme_${UUID.randomUUID().toString().take(10)}"
        }
        val entity = ThemePresetEntity(
            id = id,
            ownerUserId = userId,
            name = cleanName,
            moodKey = moodKey,
            isDark = isDark,
            isBuiltIn = false,
            backgroundHex = normalizeHex(backgroundHex, "#0B1120"),
            gradientEndHex = normalizeHex(gradientEndHex, "#172554"),
            gradientAngleDeg = gradientAngleDeg.coerceIn(0, 360),
            bubbleSentHex = normalizeHex(bubbleSentHex, "#3B82F6"),
            bubbleReceivedHex = normalizeHex(bubbleReceivedHex, "#1E293B"),
            accentHex = normalizeHex(accentHex, "#60A5FA"),
            textPrimaryHex = normalizeHex(textPrimaryHex, if (isDark) "#F8FAFC" else "#0F172A"),
            textSecondaryHex = normalizeHex(textSecondaryHex, if (isDark) "#94A3B8" else "#475569"),
            navBarHex = normalizeHex(navBarHex, if (isDark) "#090E1A" else "#FFFFFF"),
            buttonHex = normalizeHex(buttonHex, "#3B82F6"),
            wallpaperPattern = wallpaperPattern,
            updatedAt = System.currentTimeMillis(),
        )
        db.themePresetDao().upsertTheme(entity)
        prefs.setActiveThemeId(entity.id)
        return Result.success(entity)
    }

    suspend fun renameCustomTheme(themeId: String, newName: String): Result<Unit> {
        val clean = newName.trim()
        if (clean.length < 2) return Result.failure(IllegalArgumentException("Name too short."))
        val existing = db.themePresetDao().getTheme(themeId)
            ?: return Result.failure(IllegalStateException("Theme not found"))
        if (existing.isBuiltIn) {
            return Result.failure(IllegalStateException("Built-in mood presets cannot be renamed."))
        }
        db.themePresetDao().upsertTheme(existing.copy(name = clean, updatedAt = System.currentTimeMillis()))
        return Result.success(Unit)
    }

    suspend fun deleteCustomTheme(themeId: String) {
        db.themePresetDao().deleteCustomTheme(themeId)
    }

    suspend fun assignConversationTheme(conversationId: String, themeId: String?) {
        db.conversationDao().setCustomTheme(conversationId, themeId)
    }

    fun exportPresetShareCode(theme: ThemePresetEntity): String {
        return JSONObject().apply {
            put("v", 1)
            put("name", theme.name)
            put("mood", theme.moodKey)
            put("dark", theme.isDark)
            put("bg", theme.backgroundHex)
            put("bgEnd", theme.gradientEndHex)
            put("angle", theme.gradientAngleDeg)
            put("sent", theme.bubbleSentHex)
            put("recv", theme.bubbleReceivedHex)
            put("accent", theme.accentHex)
            put("txt1", theme.textPrimaryHex)
            put("txt2", theme.textSecondaryHex)
            put("nav", theme.navBarHex)
            put("btn", theme.buttonHex)
            put("wall", theme.wallpaperPattern)
        }.toString()
    }

    suspend fun importPresetShareCode(userId: String, shareCode: String): Result<ThemePresetEntity> {
        return try {
            val json = JSONObject(shareCode.trim())
            saveCustomTheme(
                userId = userId,
                existingId = null,
                name = json.optString("name", "Imported Vibe"),
                moodKey = json.optString("mood", "Custom"),
                isDark = json.optBoolean("dark", true),
                backgroundHex = json.optString("bg", "#0B1120"),
                gradientEndHex = json.optString("bgEnd", "#172554"),
                gradientAngleDeg = json.optInt("angle", 135),
                bubbleSentHex = json.optString("sent", "#3B82F6"),
                bubbleReceivedHex = json.optString("recv", "#1E293B"),
                accentHex = json.optString("accent", "#60A5FA"),
                textPrimaryHex = json.optString("txt1", "#F8FAFC"),
                textSecondaryHex = json.optString("txt2", "#94A3B8"),
                navBarHex = json.optString("nav", "#090E1A"),
                buttonHex = json.optString("btn", "#3B82F6"),
                wallpaperPattern = json.optString("wall", "AURORA_MIST"),
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid theme preset code."))
        }
    }

    companion object {
        fun normalizeHex(input: String, fallback: String): String {
            val cleaned = input.trim().removePrefix("#").uppercase()
            return if (cleaned.matches(Regex("^[0-9A-F]{6}$"))) "#$cleaned" else fallback
        }

        fun parseColorSafe(hex: String, fallback: Color = Color(0xFF3B82F6)): Color {
            val clean = hex.trim().removePrefix("#")
            return runCatching {
                when (clean.length) {
                    6 -> Color(("FF$clean").toLong(16))
                    8 -> Color(clean.toLong(16))
                    else -> fallback
                }
            }.getOrDefault(fallback)
        }

        /**
         * Ensures accessible readable foreground text regardless of user-selected background or bubble color.
         */
        fun accessibleOnColor(background: Color): Color {
            return if (background.luminance() > 0.42f) Color(0xFF0F172A) else Color(0xFFF8FAFC)
        }
    }
}
