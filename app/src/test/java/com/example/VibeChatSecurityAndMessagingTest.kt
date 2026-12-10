package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ThemePreferencesStore
import com.example.data.local.UserEntity
import com.example.data.remote.RealtimeSignalingClient
import com.example.data.repository.AdminRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.MessagingRepository
import com.example.data.repository.SecretBloomRepository
import com.example.data.repository.SeedDataManager
import com.example.data.repository.ThemeRepository
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VibeChatSecurityAndMessagingTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: ThemePreferencesStore
    private lateinit var crypto: CryptoManager
    private lateinit var seedManager: SeedDataManager
    private lateinit var authRepo: AuthRepository
    private lateinit var msgRepo: MessagingRepository
    private lateinit var themeRepo: ThemeRepository
    private lateinit var bloomRepo: SecretBloomRepository
    private lateinit var adminRepo: AdminRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = ThemePreferencesStore(context)
        crypto = CryptoManager()
        seedManager = SeedDataManager(db, crypto)
        authRepo = AuthRepository(db, prefs, crypto, seedManager)
        msgRepo = MessagingRepository(db, crypto, RealtimeSignalingClient())
        themeRepo = ThemeRepository(db, prefs)
        bloomRepo = SecretBloomRepository(db, prefs, crypto)
        adminRepo = AdminRepository(db, prefs, crypto)
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun registerViaOtp(username: String, displayName: String, email: String): UserEntity {
        val dispatch = authRepo.requestEmailOtp(email, isRegister = true, username = username, displayName = displayName).getOrThrow()
        val code = requireNotNull(dispatch.previewCode)
        return authRepo.verifyEmailOtp(email, code, isRegister = true, username = username, displayName = displayName).getOrThrow()
    }

    @Test
    fun `passwordless Gmail OTP registration, single-use check, and rate-limiting work securely`() = runTest {
        val badOtpReq = authRepo.requestEmailOtp("invalid-email", isRegister = true, username = "ab", displayName = "A")
        assertTrue(badOtpReq.isFailure)

        val regDispatch = authRepo.requestEmailOtp(
            email = "nova@gmail.com",
            isRegister = true,
            username = "nova_user",
            displayName = "Nova User",
        ).getOrThrow()
        val validRegCode = requireNotNull(regDispatch.previewCode)
        assertEquals(6, validRegCode.length)

        val reg = authRepo.verifyEmailOtp(
            email = "nova@gmail.com",
            code = validRegCode,
            isRegister = true,
            username = "nova_user",
            displayName = "Nova User",
        ).getOrThrow()
        assertEquals("MEMBER", reg.role)
        assertTrue(reg.publicKeyBase64.isNotBlank())

        // Single-use OTP: re-verifying the consumed code fails
        assertTrue(authRepo.verifyEmailOtp("nova@gmail.com", validRegCode, isRegister = true).isFailure)

        // Login OTP + wrong code rate-limiting on 5th attempt
        val loginDispatch = authRepo.requestEmailOtp("nova@gmail.com", isRegister = false).getOrThrow()
        val loginCode = requireNotNull(loginDispatch.previewCode)
        val wrongCode = if (loginCode == "000000") "999999" else "000000"
        repeat(5) {
            assertTrue(authRepo.verifyEmailOtp("nova@gmail.com", wrongCode, isRegister = false).isFailure)
        }
        val lockedVerify = authRepo.verifyEmailOtp("nova@gmail.com", loginCode, isRegister = false)
        assertTrue(lockedVerify.isFailure)
        assertTrue(lockedVerify.exceptionOrNull()?.message?.contains("locked") == true)
    }

    @Test
    fun `E2EE message encryption, decryption, group permissions, and search isolation`() = runTest {
        val alice = registerViaOtp("alice_dev", "Alice", "alice@gmail.com")
        val bob = registerViaOtp("bob_dev", "Bob", "bob@gmail.com")

        val conv = msgRepo.createOrOpenDirectChat(alice.uid, bob.uid).getOrThrow()
        val sent = msgRepo.sendMessage(conv.id, alice.uid, alice.displayName, "Top secret launch plan").getOrThrow()
        assertNotEquals("Top secret launch plan", sent.ciphertextBase64)

        val decryptedByAlice = msgRepo.decryptMessageBody(sent, alice.uid)
        val decryptedByBob = msgRepo.decryptMessageBody(sent, bob.uid)
        assertEquals("Top secret launch plan", decryptedByAlice)
        assertEquals("Top secret launch plan", decryptedByBob)

        // Group permission: non-admin Bob cannot delete Alice's group message
        val group = msgRepo.createGroupChat(alice.uid, "Core Team", listOf(bob.uid)).getOrThrow()
        val groupMsg = msgRepo.sendMessage(group.id, alice.uid, alice.displayName, "Group announcement").getOrThrow()
        assertTrue(msgRepo.deleteMessage(groupMsg.id, bob.uid).isFailure)
        assertTrue(msgRepo.deleteMessage(groupMsg.id, alice.uid).isSuccess)
    }

    @Test
    fun `Secret Bloom authorization, recovery codes, vault isolation, and privacy notification`() = runTest {
        val user = registerViaOtp("maya_sec", "Maya", "maya@gmail.com")
        val convs = msgRepo.observeNormalConversations(false).first()
        val targetConv = convs.first()

        // Cannot move to Secret Bloom before passcode is configured
        assertTrue(bloomRepo.moveConversationToBloom(user.uid, targetConv.id).isFailure)

        val recoveryCodes = bloomRepo.setupSecretBloom(user.uid, "9482", hideNotifications = true).getOrThrow()
        assertEquals(6, recoveryCodes.size)

        assertTrue(bloomRepo.verifyUnlock(user.uid, "0000").isFailure)
        assertTrue(bloomRepo.verifyUnlock(user.uid, "9482").isSuccess)

        // Move chat into Secret Bloom and verify isolation from normal inbox & normal search
        assertTrue(bloomRepo.moveConversationToBloom(user.uid, targetConv.id).isSuccess)
        val normalAfterHide = msgRepo.observeNormalConversations(false).first()
        assertFalse(normalAfterHide.any { it.id == targetConv.id })

        msgRepo.sendMessage(targetConv.id, user.uid, user.displayName, "orchid_hidden_phrase")
        assertTrue(msgRepo.searchNormalMessages("orchid_hidden_phrase").isEmpty())
        assertEquals(1, bloomRepo.searchHiddenMessages("orchid_hidden_phrase").size)

        // Recovery code flow
        assertTrue(bloomRepo.recoverWithCode(user.uid, recoveryCodes.first(), "7744").isSuccess)
        assertTrue(bloomRepo.verifyUnlock(user.uid, "7744").isSuccess)

        // Privacy-preserving notification preview
        val preview = bloomRepo.formatNotificationPreview(true, "Aria", "Sensitive text")
        assertFalse(preview.contains("Aria"))
        assertFalse(preview.contains("Sensitive"))
    }

    @Test
    fun `custom theme persistence, rename, and share code import`() = runTest {
        val user = registerViaOtp("theme_artist", "Artist", "art@gmail.com")
        val saved = themeRepo.saveCustomTheme(
            userId = user.uid,
            existingId = null,
            name = "Cyber Lotus",
            moodKey = "Neon",
            isDark = true,
            backgroundHex = "#090418",
            gradientEndHex = "#2E1065",
            gradientAngleDeg = 140,
            bubbleSentHex = "#EC4899",
            bubbleReceivedHex = "#1E1B4B",
            accentHex = "#22D3EE",
            textPrimaryHex = "#FFFFFF",
            textSecondaryHex = "#CBD5E1",
            navBarHex = "#05020E",
            buttonHex = "#EC4899",
            wallpaperPattern = "CONSTELLATION",
        ).getOrThrow()

        assertTrue(themeRepo.renameCustomTheme(saved.id, "Cyber Lotus Pro").isSuccess)
        val shareCode = themeRepo.exportPresetShareCode(saved)
        val imported = themeRepo.importPresetShareCode(user.uid, shareCode).getOrThrow()
        assertEquals("#EC4899", imported.bubbleSentHex)
    }

    @Test
    fun `Admin authorization blocks ordinary members and enforces Gmail OTP plus TOTP MFA`() = runTest {
        val adminCandidate = registerViaOtp("root_ops", "Operator", "ops@gmail.com")
        val member = registerViaOtp("ordinary_usr", "Ordinary", "ord@gmail.com")

        // First-run operator claim via Gmail OTP
        val claimOtp = requireNotNull(adminRepo.requestAdminEmailOtp(adminCandidate.uid).getOrThrow().previewCode)
        val mfaSecret = adminRepo.claimInitialAdmin(adminCandidate.uid, claimOtp).getOrThrow()

        // Ordinary member cannot request admin OTP or authenticate admin
        assertTrue(adminRepo.requestAdminEmailOtp(member.uid).isFailure)
        assertTrue(adminRepo.claimInitialAdmin(member.uid, claimOtp).isFailure)
        assertTrue(adminRepo.authenticateAdmin(member.uid, "000000", "000000").isFailure)

        // Valid admin Gmail OTP + valid TOTP succeeds
        val adminOtp = requireNotNull(adminRepo.requestAdminEmailOtp(adminCandidate.uid).getOrThrow().previewCode)
        val validTotp = crypto.computeTotpCode(mfaSecret)
        assertTrue(adminRepo.authenticateAdmin(adminCandidate.uid, adminOtp, validTotp).isSuccess)

        // Admin can suspend and restore ordinary user; suspended user cannot get login OTP
        assertTrue(adminRepo.setUserSuspended(adminCandidate.uid, member.uid, true).isSuccess)
        assertTrue(authRepo.requestEmailOtp("ord@gmail.com", isRegister = false).isFailure)
        assertTrue(adminRepo.setUserSuspended(adminCandidate.uid, member.uid, false).isSuccess)
        val restoredCode = requireNotNull(authRepo.requestEmailOtp("ord@gmail.com", isRegister = false).getOrThrow().previewCode)
        assertTrue(authRepo.verifyEmailOtp("ord@gmail.com", restoredCode, isRegister = false).isSuccess)

        // Audit logs recorded unauthorized access attempt
        val logs = adminRepo.observeAuditLogs().first()
        assertTrue(logs.any { it.action == "UNAUTHORIZED_ADMIN_ACCESS" && it.outcome == "DENIED" })
    }

    @Test
    fun `account export and permanent deletion wipe user data`() = runTest {
        val user = registerViaOtp("del_user", "Delete Me", "del@gmail.com")
        val json = authRepo.exportAccountJson(user.uid)
        assertTrue(json.contains("del_user"))

        assertTrue(authRepo.deleteAccount(user.uid).isSuccess)
        assertEquals(null, db.userDao().getUser(user.uid))
        assertEquals(null, authRepo.activeUserIdFlow.first())
    }
}
