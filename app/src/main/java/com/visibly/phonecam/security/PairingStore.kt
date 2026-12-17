package com.visibly.phonecam.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

/**
 * Phase 1: one shared pairing code (typed once into the desktop app) instead of real QR + key
 * pinning — enough to validate the WebRTC path without building the crypto/QR UI yet. Swap this
 * for the Ed25519 scheme in docs/PAIRING_AND_SECURITY.md for Phase 3; the call sites
 * (SignalingServer's `pairingCode` check) are already isolated to this class so that's a
 * backend swap, not a rewrite.
 */
class PairingStore(context: Context) {

    private val prefs = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "phonecam_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getOrCreatePairingCode(): String =
        prefs.getString("pairing_code", null) ?: UUID.randomUUID().toString().take(8).also {
            prefs.edit().putString("pairing_code", it).apply()
        }

    fun getAllowLaptopAccess(): Boolean = prefs.getBoolean("allow_laptop_access", false)

    fun setAllowLaptopAccess(value: Boolean) {
        prefs.edit().putBoolean("allow_laptop_access", value).apply()
    }
}
