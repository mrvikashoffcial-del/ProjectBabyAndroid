package com.projectbaby.ai.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Zero-Trust Secret Vault using Android Keystore (StrongBox / TEE AES-256-GCM).
 * Stores all API keys, OAuth tokens, DB passphrases, and provides AES-256-GCM file encryption.
 */
class ZeroTrustVault(context: Context) {

    companion object {
        private const val VAULT_PREFS_NAME = "baby_zero_trust_vault"
        private const val FILE_KEY_ALIAS = "baby_file_aes256_gcm_v1"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_BYTES = 12

        const val KEY_DB_PASSPHRASE = "db_sqlcipher_passphrase"
        const val KEY_GEMINI_KEYS = "provider_gemini_keys"
        const val KEY_DEEPSEEK_KEYS = "provider_deepseek_keys"
        const val KEY_CLAUDE_KEYS = "provider_claude_keys"
        const val KEY_OPENAI_KEYS = "provider_openai_keys"
        const val KEY_GROQ_KEYS = "provider_groq_keys"
        const val KEY_OPENROUTER_KEYS = "provider_openrouter_keys"
        const val KEY_ELEVENLABS_KEY = "tts_elevenlabs_key"
        const val KEY_CARTESIA_KEY = "tts_cartesia_key"
        const val KEY_GMAIL_OAUTH_TOKEN = "email_gmail_oauth"
        const val KEY_SMTP_HOST = "email_smtp_host"
        const val KEY_SMTP_USER = "email_smtp_user"
        const val KEY_SMTP_PASS = "email_smtp_pass"
        const val KEY_YOUTUBE_TOKEN = "social_youtube_token"
        const val KEY_META_TOKEN = "social_meta_token"
        const val KEY_META_IG_USER_ID = "social_meta_ig_user_id"
        const val KEY_PC_BRIDGE_URL = "pc_bridge_url"
        const val KEY_PC_BRIDGE_PIN = "pc_bridge_pin"
        const val KEY_VOIP_WEBHOOK_URL = "call_voip_webhook_url"
        const val KEY_GITHUB_PAT = "github_personal_token"
    }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = createEncryptedPrefs()

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = try {
            MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .setRequestStrongBoxBacked(true)
                .build()
        } catch (_: Exception) {
            MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
        }

        return EncryptedSharedPreferences.create(
            appContext,
            VAULT_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun putSecret(key: String, value: String) {
        prefs.edit().putString(key, value.trim()).apply()
    }

    fun getSecret(key: String): String {
        return prefs.getString(key, "") ?: ""
    }

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun hasSecret(key: String): Boolean = getSecret(key).isNotBlank()

    /**
     * Multi-key storage for automatic HTTP 429 key rotation across AI providers.
     */
    fun putApiKeys(providerKey: String, keys: List<String>) {
        val cleaned = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        prefs.edit().putString(providerKey, cleaned.joinToString("\n")).apply()
    }

    fun getApiKeys(providerKey: String): List<String> {
        val raw = prefs.getString(providerKey, "") ?: ""
        return raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Auto-generates and securely persists a 256-bit cryptographically random SQLCipher key.
     */
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val existing = getSecret(KEY_DB_PASSPHRASE)
        if (existing.isNotBlank()) {
            return Base64.getDecoder().decode(existing)
        }
        val randomBytes = ByteArray(32)
        SecureRandom().nextBytes(randomBytes)
        val encoded = Base64.getEncoder().encodeToString(randomBytes)
        putSecret(KEY_DB_PASSPHRASE, encoded)
        return randomBytes
    }

    private fun getOrCreateFileAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(FILE_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            FILE_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encryptBytes(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateFileAesKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        return ByteArray(iv.size + cipherText.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(cipherText, 0, this, iv.size, cipherText.size)
        }
    }

    fun decryptBytes(encryptedPayload: ByteArray): ByteArray {
        require(encryptedPayload.size > GCM_IV_BYTES) { "Corrupted encrypted payload" }
        val iv = encryptedPayload.copyOfRange(0, GCM_IV_BYTES)
        val cipherText = encryptedPayload.copyOfRange(GCM_IV_BYTES, encryptedPayload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateFileAesKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    fun writeEncryptedFile(targetFile: File, plainBytes: ByteArray) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        tempFile.writeBytes(encryptBytes(plainBytes))
        if (targetFile.exists()) targetFile.delete()
        tempFile.renameTo(targetFile)
    }

    fun readEncryptedFile(sourceFile: File): ByteArray? {
        if (!sourceFile.exists() || sourceFile.length() <= GCM_IV_BYTES) return null
        return runCatching { decryptBytes(sourceFile.readBytes()) }.getOrNull()
    }

    fun getConfiguredProviderCount(): Int {
        val keys = listOf(
            KEY_GEMINI_KEYS,
            KEY_DEEPSEEK_KEYS,
            KEY_CLAUDE_KEYS,
            KEY_OPENAI_KEYS,
            KEY_GROQ_KEYS,
            KEY_OPENROUTER_KEYS
        )
        return keys.count { getApiKeys(it).isNotEmpty() }
    }
}