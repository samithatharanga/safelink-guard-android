package com.example.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface InstallTokenStore {
    fun getOrCreateInstallToken(): String
}

/**
 * Generates and persists a random anonymous installation UUID in app-private storage,
 * encrypted at rest with an Android Keystore AES-256-GCM key when hardware/software keystore is available.
 * Never uses IMEI, MAC address, SSAID, or hardware identifiers.
 */
class EncryptedInstallTokenStore(context: Context) : InstallTokenStore {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun getOrCreateInstallToken(): String {
        val stored = prefs.getString(KEY_TOKEN_PAYLOAD, null)
        if (!stored.isNullOrBlank()) {
            val decoded = decryptOrDecode(stored)
            if (isValidUuid(decoded)) {
                return decoded!!
            }
        }

        val freshToken = UUID.randomUUID().toString()
        val encoded = encryptOrEncode(freshToken)
        prefs.edit().putString(KEY_TOKEN_PAYLOAD, encoded).apply()
        return freshToken
    }

    private fun encryptOrEncode(plainToken: String): String {
        return runCatching {
            val secretKey = getOrCreateAesKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainToken.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$PREFIX_ENCRYPTED$ivB64:$cipherB64"
        }.getOrElse {
            val rawB64 = Base64.encodeToString(plainToken.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            "$PREFIX_PRIVATE$rawB64"
        }
    }

    private fun decryptOrDecode(stored: String): String? {
        return when {
            stored.startsWith(PREFIX_ENCRYPTED) -> runCatching {
                val payload = stored.removePrefix(PREFIX_ENCRYPTED)
                val parts = payload.split(':')
                if (parts.size != 2) return@runCatching null
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
                val secretKey = getOrCreateAesKey()
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            }.getOrNull()

            stored.startsWith(PREFIX_PRIVATE) -> runCatching {
                val rawB64 = stored.removePrefix(PREFIX_PRIVATE)
                String(Base64.decode(rawB64, Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull()

            else -> null
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun isValidUuid(candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        return runCatching { UUID.fromString(candidate) }.isSuccess
    }

    private companion object {
        const val PREFS_NAME = "safelink_secure_install"
        const val KEY_TOKEN_PAYLOAD = "install_token_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "safelink_install_token_aes"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX_ENCRYPTED = "enc:"
        const val PREFIX_PRIVATE = "prv:"
    }
}
