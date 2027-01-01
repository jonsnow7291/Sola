package com.sola.lights.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Las claves de Wi-Fi ya usadas, para no volver a pedirlas. Van cifradas con una
 * llave que no sale del teléfono, en un archivo aparte que no entra en copias.
 */
class WifiPasswords(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun has(ssid: String) = prefs.contains(ssid)

    fun save(ssid: String, password: String) {
        try {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val data = cipher.iv + cipher.doFinal(password.toByteArray())
            prefs.edit().putString(ssid, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        } catch (_: GeneralSecurityException) {
            // Sin almacén de claves no se guarda: se volverá a pedir.
        }
    }

    /** null si no está o ya no se puede descifrar. */
    fun get(ssid: String): String? {
        val data = prefs.getString(ssid, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES))
            String(cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES))
        } catch (_: GeneralSecurityException) {
            forget(ssid)
            null
        }
    }

    fun forget(ssid: String) = prefs.edit().remove(ssid).apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val FILE = "wifi_claves"
        const val ALIAS = "sola.wifi"
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
