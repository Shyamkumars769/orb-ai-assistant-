package com.orb.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * One Keystore-backed encrypted preferences file for everything sensitive:
 * feature flags, app policies, memory, endpoints and API keys.
 *
 * There is intentionally NO plaintext fallback: if the Keystore is unusable we fail loudly
 * instead of silently storing secrets in the clear.
 */
object SecureStorage {
    const val FILE_NAME = "orb_secure"

    fun open(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
