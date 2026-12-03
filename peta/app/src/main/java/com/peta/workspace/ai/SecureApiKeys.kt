package com.peta.workspace.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypt API keys with an Android Keystore key. No plaintext fallback. */
object SecureApiKeys {
    private const val ALIAS = "tsrk_provider_key_v1"
    private const val PREFS = "provider_keys_encrypted"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    @Synchronized fun get(context: Context, provider: String): String? {
        val data = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(provider, null) ?: return null
        val parts = data.split(':')
        require(parts.size == 2) { "Encrypted provider key is invalid" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        cipher.updateAAD(provider.toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }
    @Synchronized fun put(context: Context, provider: String, value: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (value.isEmpty()) { check(prefs.edit().remove(provider).commit()); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(provider.toByteArray(Charsets.UTF_8))
        val encrypted = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        check(prefs.edit().putString(provider, encrypted).commit()) { "Could not save encrypted provider key" }
    }
    @Synchronized fun migrate(context: Context, provider: String): String {
        val legacy = context.getSharedPreferences("peta_ai_settings", Context.MODE_PRIVATE)
        val stored = get(context, provider)
        if (stored != null) {
            if (legacy.contains("key_$provider")) check(legacy.edit().remove("key_$provider").commit())
            return stored
        }
        val old = legacy.getString("key_$provider", "").orEmpty()
        if (old.isNotEmpty()) {
            put(context, provider, old)
            check(legacy.edit().remove("key_$provider").commit()) { "Could not remove old provider key" }
        }
        return old
    }
}
