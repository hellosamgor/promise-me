package com.promiseme.core.datastore

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed Tink AEAD helper for encrypting sensitive preference values.
 * Falls back safely to plaintext encoding only if Android Keystore is unavailable on a device.
 */
@Singleton
class TinkCryptoManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val aead: Aead? by lazy {
        runCatching {
            AeadConfig.register()
            val keysetHandle = AndroidKeysetManager.Builder()
                .withSharedPref(context, KEYSET_NAME, PREF_FILE_NAME)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
            keysetHandle.getPrimitive(Aead::class.java)
        }.getOrNull()
    }

    fun encrypt(plaintext: String): String {
        val cipher = aead ?: return plaintext
        return runCatching {
            val bytes = cipher.encrypt(plaintext.toByteArray(StandardCharsets.UTF_8), ASSOCIATED_DATA)
            ENCRYPTED_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrDefault(plaintext)
    }

    fun decrypt(stored: String): String {
        if (!stored.startsWith(ENCRYPTED_PREFIX)) return stored
        val cipher = aead ?: return stored.removePrefix(ENCRYPTED_PREFIX)
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(ENCRYPTED_PREFIX), Base64.NO_WRAP)
            String(cipher.decrypt(raw, ASSOCIATED_DATA), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val KEYSET_NAME = "promise_me_master_keyset"
        private const val PREF_FILE_NAME = "promise_me_tink_prefs"
        private const val MASTER_KEY_URI = "android-keystore://promise_me_master_key"
        private const val ENCRYPTED_PREFIX = "enc:v1:"
        private val ASSOCIATED_DATA = "promise_me_prefs".toByteArray(StandardCharsets.UTF_8)
    }
}
