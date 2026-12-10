package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.CallLogEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.FeatureConfigEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ReportEntity
import com.example.data.local.StoryEntity
import com.example.data.local.ThemePresetEntity
import com.example.data.local.UserEntity
import com.example.security.CryptoManager

class SeedDataManager(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
) {
    suspend fun ensureBuiltInDataSeeded() {
        if (db.themePresetDao().countThemes() == 0) {
            builtInMoodPresets().forEach { db.themePresetDao().upsertTheme(it) }
        }
        seedFeatureConfigs()
    }

    suspend fun ensureWorkspaceStarterData(currentUserId: String) {
        if (db.conversationDao().countConversations() > 0) return

        val now = System.currentTimeMillis()
        val ariaKey = crypto.generateIdentityKeyPair()
        val liamKey = crypto.generateIdentityKeyPair()
        val mayaKey = crypto.generateIdentityKeyPair()

        val contacts = listOf(
            UserEntity(
                uid = "contact_aria",
                username = "aria_vibe",
                displayName = "Aria Chen",
                email = "aria@vibechat.social",
                bio = "Product designer • Chasing soft neon sunsets",
                moodEmoji = "🌸",
                moodText = "Dreamy",
                moodPresetId = "mood_dreamy",
                avatarColorHex = "#E879F9",
                isOnline = true,
                publicKeyBase64 = ariaKey.publicKeyBase64,
                privateKeyBase64 = ariaKey.privateKeyBase64,
                isFavoriteContact = true,
            ),
            UserEntity(
                uid = "contact_liam",
                username = "liam_nova",
                displayName = "Liam Patel",
                email = "liam@vibechat.social",
                bio = "Audio engineer • Late night synth sessions",
                moodEmoji = "🎧",
                moodText = "Focus",
                moodPresetId = "mood_focus",
                avatarColorHex = "#38BDF8",
                isOnline = true,
                publicKeyBase64 = liamKey.publicKeyBase64,
                privateKeyBase64 = liamKey.privateKeyBase64,
                isFavoriteContact = true,
            ),
            UserEntity(
                uid = "contact_maya",
                username = "maya_bloom",
                displayName = "Maya Alvarez",
                email = "maya@vibechat.social",
                bio = "Botanical illustrator & minimalist",
                moodEmoji = "🌿",
                moodText = "Nature",
                moodPresetId = "mood_nature",
                avatarColorHex = "#34D399",
                isOnline = false,
                publicKeyBase64 = mayaKey.publicKeyBase64,
                privateKeyBase64 = mayaKey.privateKeyBase64,
                isFavoriteContact = false,
            ),
        )
        contacts.forEach { db.userDao().upsertUser(it) }

        val currentUser = db.userDao().getUser(currentUserId)
        val localPriv = currentUser?.privateKeyBase64.orEmpty()

        val convAria = ConversationEntity(
            id = "conv_aria",
            title = "Aria Chen",
            subtitle = "Dreamy • E2EE Active",
            isGroup = false,
            avatarColorHex = "#E879F9",
            isFavorite = true,
            lastMessagePreview = "Wait till you see the new Midnight Aurora theme!",
            lastMessageAt = now - 120_000,
            unreadCount = 2,
            participantIdsCsv = "$currentUserId,contact_aria",
            peerPresenceText = "Online now",
            peerPublicKeyBase64 = ariaKey.publicKeyBase64,
            isE2eeEnabled = true,
        )
        val convGroup = ConversationEntity(
            id = "conv_studio",
            title = "Design Collective",
            subtitle = "4 members • Group",
            isGroup = true,
            avatarColorHex = "#6366F1",
            isFavorite = true,
            lastMessagePreview = "Liam: Dropped the spatial chime audio pack",
            lastMessageAt = now - 900_000,
            unreadCount = 1,
            participantIdsCsv = "$currentUserId,contact_aria,contact_liam,contact_maya",
            groupAdminIdsCsv = "$currentUserId,contact_aria",
            groupInviteCode = "VIBE-DES-8421",
            peerPresenceText = "3 active",
            isE2eeEnabled = true,
        )
        val convLiam = ConversationEntity(
            id = "conv_liam",
            title = "Liam Patel",
            subtitle = "Focus • E2EE Active",
            isGroup = false,
            avatarColorHex = "#38BDF8",
            lastMessagePreview = "Ready for our WebRTC soundcheck tonight?",
            lastMessageAt = now - 3_600_000,
            unreadCount = 0,
            participantIdsCsv = "$currentUserId,contact_liam",
            peerPresenceText = "Active 4m ago",
            peerPublicKeyBase64 = liamKey.publicKeyBase64,
            isE2eeEnabled = true,
        )
        listOf(convAria, convGroup, convLiam).forEach { db.conversationDao().upsertConversation(it) }

        // Encrypt initial messages with real ECDH + AES-256-GCM
        val sharedAria = if (localPriv.isNotBlank()) {
            crypto.deriveSharedConversationKey(localPriv, ariaKey.publicKeyBase64, "conv_aria")
        } else {
            crypto.deriveLocalVaultKey("conv_aria", currentUserId)
        }
        val m1Text = "Hey! Welcome to ES ✨ Every message here is AES-256-GCM encrypted."
        val e1 = crypto.encryptAesGcm(m1Text, sharedAria, "conv_aria")
        val m2Text = "Wait till you see the new Midnight Aurora theme!"
        val e2 = crypto.encryptAesGcm(m2Text, sharedAria, "conv_aria")

        db.messageDao().upsertMessage(
            MessageEntity(
                id = "msg_seed_1",
                conversationId = "conv_aria",
                senderId = "contact_aria",
                senderName = "Aria Chen",
                ciphertextBase64 = e1.ciphertextBase64,
                ivBase64 = e1.ivBase64,
                isEncrypted = true,
                plainPreviewCache = m1Text,
                deliveryStatus = "READ",
                reactionsCsv = "❤️:1,✨:1",
                createdAt = now - 240_000,
            )
        )
        db.messageDao().upsertMessage(
            MessageEntity(
                id = "msg_seed_2",
                conversationId = "conv_aria",
                senderId = "contact_aria",
                senderName = "Aria Chen",
                ciphertextBase64 = e2.ciphertextBase64,
                ivBase64 = e2.ivBase64,
                isEncrypted = true,
                plainPreviewCache = m2Text,
                deliveryStatus = "DELIVERED",
                createdAt = now - 120_000,
            )
        )

        val groupKey = crypto.deriveLocalVaultKey("conv_studio", currentUserId)
        val gText = "Dropped the spatial chime audio pack — check the pinned brief!"
        val eg = crypto.encryptAesGcm(gText, groupKey, "conv_studio")
        db.messageDao().upsertMessage(
            MessageEntity(
                id = "msg_seed_3",
                conversationId = "conv_studio",
                senderId = "contact_liam",
                senderName = "Liam Patel",
                ciphertextBase64 = eg.ciphertextBase64,
                ivBase64 = eg.ivBase64,
                isEncrypted = true,
                plainPreviewCache = gText,
                isPinned = true,
                deliveryStatus = "READ",
                createdAt = now - 900_000,
            )
        )

        // Seed Stories
        db.storyDao().upsertStory(
            StoryEntity(
                id = "story_aria",
                authorId = "contact_aria",
                authorName = "Aria Chen",
                authorUsername = "aria_vibe",
                moodTag = "🌸 Dreamy",
                caption = "Sketching glassmorphism cards under lavender skies",
                backgroundHex = "#2E1065",
                gradientEndHex = "#EC4899",
                expiresAt = now + 86_400_000,
                createdAt = now - 1_800_000,
            )
        )
        db.storyDao().upsertStory(
            StoryEntity(
                id = "story_liam",
                authorId = "contact_liam",
                authorName = "Liam Patel",
                authorUsername = "liam_nova",
                moodTag = "🎧 Focus",
                caption = "Late night synth layering in the studio",
                backgroundHex = "#0F172A",
                gradientEndHex = "#06B6D4",
                expiresAt = now + 86_400_000,
                createdAt = now - 5_400_000,
            )
        )

        // Seed Call Logs
        db.callLogDao().upsertCallLog(
            CallLogEntity(
                id = "call_1",
                peerId = "contact_aria",
                peerName = "Aria Chen",
                callType = "VIDEO",
                direction = "INCOMING",
                status = "ENDED",
                durationSeconds = 412,
                startedAt = now - 7_200_000,
            )
        )
        db.callLogDao().upsertCallLog(
            CallLogEntity(
                id = "call_2",
                peerId = "contact_liam",
                peerName = "Liam Patel",
                callType = "AUDIO",
                direction = "OUTGOING",
                status = "ENDED",
                durationSeconds = 185,
                startedAt = now - 18_000_000,
            )
        )

        // Seed one sample community moderation report for Admin review
        db.reportDao().upsertReport(
            ReportEntity(
                id = "rep_seed_1",
                reporterId = "contact_aria",
                targetUserId = "spam_bot_09",
                targetUsername = "promo_links_99",
                reason = "Unsolicited spam links",
                details = "Posted repeated external invite links inside Discover channels.",
                status = "OPEN",
                createdAt = now - 3_000_000,
            )
        )
    }

    private suspend fun seedFeatureConfigs() {
        val defaults = listOf(
            FeatureConfigEntity("e2ee_default", "Default E2EE Encryption", true, "Encrypt new 1:1 chats with ECDH + AES-256-GCM"),
            FeatureConfigEntity("secret_bloom_enabled", "Secret Bloom Vault", true, "Allow authorized users to isolate hidden chats"),
            FeatureConfigEntity("webrtc_calls", "WebRTC Audio & Video Calls", true, "Enable live camera/audio calling & signaling"),
            FeatureConfigEntity("stories_24h", "24h Mood Stories", true, "Allow users to publish ephemeral mood stories"),
            FeatureConfigEntity("disappearing_msgs", "Disappearing Messages", true, "Auto-purge timed messages cleanly"),
        )
        defaults.forEach { db.featureConfigDao().upsertFeature(it) }
    }

    fun builtInMoodPresets(): List<ThemePresetEntity> = listOf(
        ThemePresetEntity("mood_happy_light", "system", "Happy Sunburst", "Happy", false, true, "#FFFBEB", "#FEF3C7", 135, "#F59E0B", "#FFFFFF", "#D97706", "#1F2937", "#6B7280", "#FFFDF5", "#F59E0B", "AURORA_MIST"),
        ThemePresetEntity("mood_romantic_dark", "system", "Romantic Velvet", "Romantic", true, true, "#1A0B16", "#3B0D2B", 135, "#E11D48", "#2B1424", "#FB7185", "#FFF1F2", "#FDA4AF", "#140811", "#E11D48", "SILK_WAVES"),
        ThemePresetEntity("mood_calm_dark", "system", "Calm Midnight", "Calm", true, true, "#0B1120", "#172554", 135, "#3B82F6", "#1E293B", "#60A5FA", "#F8FAFC", "#94A3B8", "#090E1A", "#3B82F6", "AURORA_MIST"),
        ThemePresetEntity("mood_chill_dark", "system", "Chill Ocean", "Chill", true, true, "#061A23", "#0E3A4D", 145, "#06B6D4", "#112B38", "#22D3EE", "#ECFEFF", "#A5F3FC", "#05141B", "#0891B2", "SILK_WAVES"),
        ThemePresetEntity("mood_dark_obsidian", "system", "Obsidian Pure", "Dark", true, true, "#09090B", "#18181B", 180, "#6366F1", "#1F1F23", "#818CF8", "#FAFAFA", "#A1A1AA", "#09090B", "#6366F1", "CONSTELLATION"),
        ThemePresetEntity("mood_dreamy_dark", "system", "Dreamy Nebula", "Dreamy", true, true, "#130926", "#2E1065", 135, "#A855F7", "#231542", "#E879F9", "#FAF5FF", "#D8B4FE", "#0F071E", "#9333EA", "CONSTELLATION"),
        ThemePresetEntity("mood_gaming_dark", "system", "Gaming Cyber", "Gaming", true, true, "#090D16", "#1B123A", 125, "#10B981", "#182032", "#34D399", "#F0FDF4", "#6EE7B7", "#070A12", "#059669", "CONSTELLATION"),
        ThemePresetEntity("mood_focus_light", "system", "Focus Slate", "Focus", false, true, "#F8FAFC", "#E2E8F0", 180, "#0F172A", "#FFFFFF", "#2563EB", "#0F172A", "#475569", "#FFFFFF", "#1E293B", "SOLID"),
        ThemePresetEntity("mood_nature_dark", "system", "Nature Canopy", "Nature", true, true, "#071A12", "#113826", 135, "#10B981", "#142E22", "#6EE7B7", "#ECFDF5", "#A7F3D0", "#05140E", "#059669", "BOTANICAL"),
        ThemePresetEntity("mood_neon_dark", "system", "Neon Pulse", "Neon", true, true, "#050510", "#1E0B36", 135, "#EC4899", "#141428", "#22D3EE", "#FFFFFF", "#F472B6", "#050510", "#EC4899", "AURORA_MIST"),
        ThemePresetEntity("mood_luxury_dark", "system", "Luxury Noir", "Luxury", true, true, "#0D0B08", "#1F1A11", 135, "#D4AF37", "#1C1810", "#FBBF24", "#FEF9C3", "#D6D3D1", "#090806", "#B45309", "SILK_WAVES"),
        ThemePresetEntity("mood_minimal_light", "system", "Minimal Cloud", "Minimal", false, true, "#FFFFFF", "#F3F4F6", 180, "#111827", "#F9FAFB", "#4F46E5", "#111827", "#6B7280", "#FFFFFF", "#111827", "SOLID"),
    )
}
