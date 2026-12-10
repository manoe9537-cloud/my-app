package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.ThemePreferencesStore
import com.example.data.remote.RealtimeSignalingClient
import com.example.data.repository.AdminRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallEngine
import com.example.data.repository.MessagingRepository
import com.example.data.repository.SecretBloomRepository
import com.example.data.repository.SeedDataManager
import com.example.data.repository.SocialRepository
import com.example.data.repository.ThemeRepository
import com.example.security.CryptoManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val prefs: ThemePreferencesStore by lazy { ThemePreferencesStore(appContext) }
    val crypto: CryptoManager by lazy { CryptoManager() }
    val signaling: RealtimeSignalingClient by lazy { RealtimeSignalingClient() }
    val seedManager: SeedDataManager by lazy { SeedDataManager(database, crypto) }

    val authRepository: AuthRepository by lazy {
        AuthRepository(database, prefs, crypto, seedManager)
    }
    val messagingRepository: MessagingRepository by lazy {
        MessagingRepository(database, crypto, signaling)
    }
    val themeRepository: ThemeRepository by lazy {
        ThemeRepository(database, prefs)
    }
    val secretBloomRepository: SecretBloomRepository by lazy {
        SecretBloomRepository(database, prefs, crypto)
    }
    val adminRepository: AdminRepository by lazy {
        AdminRepository(database, prefs, crypto)
    }
    val socialRepository: SocialRepository by lazy {
        SocialRepository(database, crypto)
    }
    val callEngine: CallEngine by lazy {
        CallEngine(appContext, database, signaling)
    }
}
