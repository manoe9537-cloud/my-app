package com.example.security

import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/**
 * Cryptographic engine for VibeChat using standard, reviewed JCA primitives:
 * - ECDH (secp256r1 / P-256) + domain-separated SHA-256 key derivation for E2EE session keys
 * - AES-256-GCM (96-bit random IV, 128-bit auth tag) for authenticated message & vault encryption
 * - PBKDF2-HMAC-SHA256 (120,000 iterations, 16-byte random salt) for passwords & Secret Bloom PINs
 * - RFC 6238 TOTP (HMAC-SHA1, 30s period, 6 digits) for Admin Multi-Factor Authentication
 */
class CryptoManager {

    private val secureRandom = SecureRandom()

    data class EncryptedPayload(
        val ciphertextBase64: String,
        val ivBase64: String,
    )

    data class KeyPairMaterial(
        val publicKeyBase64: String,
        val privateKeyBase64: String,
    )

    fun generateIdentityKeyPair(): KeyPairMaterial {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair: KeyPair = generator.generateKeyPair()
        return KeyPairMaterial(
            publicKeyBase64 = encodeB64(pair.public.encoded),
            privateKeyBase64 = encodeB64(pair.private.encoded),
        )
    }

    fun deriveSharedConversationKey(
        localPrivateKeyBase64: String,
        remotePublicKeyBase64: String,
        conversationSalt: String,
    ): SecretKey {
        val keyFactory = KeyFactory.getInstance("EC")
        val privateKey: PrivateKey = keyFactory.generatePrivate(
            PKCS8EncodedKeySpec(decodeB64(localPrivateKeyBase64))
        )
        val publicKey: PublicKey = keyFactory.generatePublic(
            X509EncodedKeySpec(decodeB64(remotePublicKeyBase64))
        )

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(publicKey, true)
        val sharedSecret = agreement.generateSecret()

        // Domain-separated key derivation (HMAC-SHA256 extract-and-expand)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("VibeChat-E2EE-v1:$conversationSalt".toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val derivedKey = mac.doFinal(sharedSecret)
        return SecretKeySpec(derivedKey, 0, 32, "AES")
    }

    fun deriveLocalVaultKey(credentialSeed: String, userId: String): SecretKey {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("VibeChat-Vault-v1:$userId:$credentialSeed".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(bytes, 0, 32, "AES")
    }

    fun encryptAesGcm(plaintext: String, key: SecretKey, associatedData: String = ""): EncryptedPayload {
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = encodeB64(ciphertext),
            ivBase64 = encodeB64(iv),
        )
    }

    fun decryptAesGcm(
        ciphertextBase64: String,
        ivBase64: String,
        key: SecretKey,
        associatedData: String = "",
    ): String {
        val iv = decodeB64(ivBase64)
        val ciphertext = decodeB64(ciphertextBase64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        }
        val plaintext = cipher.doFinal(ciphertext)
        return String(plaintext, Charsets.UTF_8)
    }

    fun computeSafetyNumber(localPublicKeyBase64: String, remotePublicKeyBase64: String): String {
        val sorted = listOf(localPublicKeyBase64, remotePublicKeyBase64).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(sorted.joinToString("|").toByteArray(Charsets.UTF_8))
        val blocks = (0 until 12).map { idx ->
            val a = hash[idx * 2].toInt() and 0xFF
            val b = hash[idx * 2 + 1].toInt() and 0xFF
            val num = ((a shl 8) or b) % 100000
            num.toString().padStart(5, '0')
        }
        return blocks.chunked(4).joinToString("\n") { it.joinToString(" ") }
    }

    fun hashSecret(secret: String, iterations: Int = 120_000): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val derived = pbkdf2(secret.toCharArray(), salt, iterations)
        return "pbkdf2_sha256\$$iterations\$${encodeB64(salt)}\$${encodeB64(derived)}"
    }

    fun verifySecret(secret: String, encodedHash: String): Boolean {
        val parts = encodedHash.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2_sha256") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { decodeB64(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { decodeB64(parts[3]) }.getOrNull() ?: return false
        val actual = pbkdf2(secret.toCharArray(), salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateNumericOtp(digits: Int = 6): String {
        return (1..digits).map { secureRandom.nextInt(10) }.joinToString("")
    }

    fun generateRecoveryCodes(count: Int = 6): List<String> {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return List(count) {
            val partA = (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
            val partB = (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
            "$partA-$partB"
        }
    }

    fun generateTotpSecretBase32(): String {
        val bytes = ByteArray(20).also { secureRandom.nextBytes(it) }
        return encodeBase32(bytes)
    }

    fun computeTotpCode(secretBase32: String, timeMillis: Long = System.currentTimeMillis()): String {
        val keyBytes = decodeBase32(secretBase32)
        val timeStep = (timeMillis / 1000L) / 30L
        val data = ByteBuffer.allocate(8).putLong(timeStep).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hmac = mac.doFinal(data)
        val offset = hmac.last().toInt() and 0x0F
        val binary = ((hmac[offset].toInt() and 0x7F) shl 24) or
            ((hmac[offset + 1].toInt() and 0xFF) shl 16) or
            ((hmac[offset + 2].toInt() and 0xFF) shl 8) or
            (hmac[offset + 3].toInt() and 0xFF)
        val otp = binary % 10.0.pow(6).toInt()
        return otp.toString().padStart(6, '0')
    }

    fun verifyTotpCode(
        secretBase32: String,
        candidateCode: String,
        timeMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val cleaned = candidateCode.trim()
        if (cleaned.length != 6 || !cleaned.all { it.isDigit() }) return false
        for (window in -1..1) {
            val expected = computeTotpCode(secretBase32, timeMillis + window * 30_000L)
            if (MessageDigest.isEqual(expected.toByteArray(), cleaned.toByteArray())) {
                return true
            }
        }
        return false
    }

    private fun encodeB64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decodeB64(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

    private fun encodeBase32(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val result = StringBuilder()
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer shr (bitsLeft - 5)) and 0x1F
                result.append(alphabet[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            result.append(alphabet[index])
        }
        return result.toString()
    }

    private fun decodeBase32(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = input.uppercase().filter { it in alphabet }
        val out = ArrayList<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (c in clean) {
            val valIdx = alphabet.indexOf(c)
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }
}
