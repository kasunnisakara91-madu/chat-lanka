package com.example.encryption

import android.content.Context
import android.util.Base64
import com.example.security.KeystoreCryptoManager
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class E2eeCipherPayload(
    val ciphertext: String,
    val iv: String,
    val authTag: String,
    val senderPublicKey: String,
    val keyVersion: Int = 1,
    val algorithm: String = "ECDH-P256-HKDF-SHA256-AES256GCM",
)

/**
 * Genuine End-to-End Encryption manager using reviewed standard primitives:
 * - Key exchange: ECDH on NIST P-256 (secp256r1)
 * - Key derivation: HKDF-SHA256 (RFC 5869)
 * - Authenticated encryption: AES-256-GCM (12-byte random IV, 128-bit auth tag)
 *
 * Single-device limitation: Identity private key is generated on-device and sealed via
 * Android Keystore. Reinstalling or switching devices requires generating a new identity key;
 * server never receives private keys or plaintext private chat messages.
 */
class E2eeManager(context: Context) {
    private val keyFile = File(context.filesDir, "chat_lanka_e2ee_identity.sealed")
    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedKeyPair: KeyPair? = null

    @Synchronized
    fun getOrCreateIdentityKeyPair(): KeyPair {
        cachedKeyPair?.let { return it }

        if (keyFile.exists()) {
            try {
                val raw = KeystoreCryptoManager.unseal(keyFile.readText())
                val parts = String(raw, Charsets.UTF_8).split("|")
                if (parts.size == 2) {
                    val kf = KeyFactory.getInstance("EC")
                    val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(parts[0], Base64.NO_WRAP)))
                    val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(parts[1], Base64.NO_WRAP)))
                    return KeyPair(pub, priv).also { cachedKeyPair = it }
                }
            } catch (_: Exception) {
                // Regenerate cleanly if sealed file was invalidated by OS reinstall/restore
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        val privB64 = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP)
        keyFile.writeText(KeystoreCryptoManager.seal("$pubB64|$privB64".toByteArray(Charsets.UTF_8)))
        cachedKeyPair = kp
        return kp
    }

    fun getPublicKeyBase64(): String {
        return Base64.encodeToString(getOrCreateIdentityKeyPair().public.encoded, Base64.NO_WRAP)
    }

    fun getPublicKeyFingerprint(): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(getOrCreateIdentityKeyPair().public.encoded)
        return digest.take(8).joinToString(" ") { "%02X".format(it) }
    }

    fun encryptForRecipient(plaintext: String, recipientPublicKeyBase64: String): E2eeCipherPayload {
        val kp = getOrCreateIdentityKeyPair()
        val recipientPub = decodePublicKey(recipientPublicKeyBase64)
        val aesKey = deriveSharedAesKey(kp.private, recipientPub)

        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
        val sealedWithTag = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val splitIdx = sealedWithTag.size - 16
        val ciphertextBytes = sealedWithTag.copyOfRange(0, splitIdx)
        val tagBytes = sealedWithTag.copyOfRange(splitIdx, sealedWithTag.size)

        return E2eeCipherPayload(
            ciphertext = Base64.encodeToString(ciphertextBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            authTag = Base64.encodeToString(tagBytes, Base64.NO_WRAP),
            senderPublicKey = getPublicKeyBase64(),
        )
    }

    fun decryptPayload(payload: E2eeCipherPayload, peerPublicKeyBase64: String? = null): String {
        val kp = getOrCreateIdentityKeyPair()
        val keySource = peerPublicKeyBase64?.takeIf { it.isNotBlank() } ?: payload.senderPublicKey
        if (keySource.isBlank()) throw IllegalStateException("Missing peer E2EE public key")

        val peerPub = decodePublicKey(keySource)
        val aesKey = deriveSharedAesKey(kp.private, peerPub)

        val iv = Base64.decode(payload.iv, Base64.NO_WRAP)
        val ciphertextBytes = Base64.decode(payload.ciphertext, Base64.NO_WRAP)
        val tagBytes = if (payload.authTag.isNotBlank()) Base64.decode(payload.authTag, Base64.NO_WRAP) else ByteArray(0)
        val combined = ByteArray(ciphertextBytes.size + tagBytes.size).apply {
            System.arraycopy(ciphertextBytes, 0, this, 0, ciphertextBytes.size)
            if (tagBytes.isNotEmpty()) {
                System.arraycopy(tagBytes, 0, this, ciphertextBytes.size, tagBytes.size)
            }
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
        val plaintextBytes = cipher.doFinal(combined)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    private fun decodePublicKey(base64X509: String): PublicKey {
        val bytes = Base64.decode(base64X509, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    private fun deriveSharedAesKey(privateKey: PrivateKey, peerPublicKey: PublicKey): SecretKeySpec {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(peerPublicKey, true)
        val sharedSecret = agreement.generateSecret()

        // RFC 5869 HKDF-SHA256 Extract + Expand (32 bytes)
        val salt = ByteArray(32)
        val extractMac = Mac.getInstance("HmacSHA256")
        extractMac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = extractMac.doFinal(sharedSecret)

        val expandMac = Mac.getInstance("HmacSHA256")
        expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
        val info = "CHAT_LANKA_E2EE_V1".toByteArray(Charsets.UTF_8)
        expandMac.update(info)
        expandMac.update(0x01.toByte())
        val okm = expandMac.doFinal()
        return SecretKeySpec(okm.copyOfRange(0, 32), "AES")
    }
}
