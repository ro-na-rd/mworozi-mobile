package rw.mworozi.mobile.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The email and password of the account last signed in on this phone, encrypted with a key held by the Android
 * Keystore. It lets the app sign the person in while the phone has no connection, and renew the server session
 * when it has expired. Sign-out clears it.
 */
class CredentialVault(context: Context) {

    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    fun hasCredentials(): Boolean = prefs.contains(KEY_DATA)

    /** The saved email (or phone) exactly as it was typed when signing in, or null. */
    fun identifier(): String? = load()?.first

    /** The saved password, or null. Used only to renew the session with the server. */
    fun password(): String? = load()?.second

    /** True when the typed details are the saved ones (email compared without case). */
    fun matches(identifier: String, password: String): Boolean {
        val saved = load() ?: return false
        return saved.first.trim().equals(identifier.trim(), ignoreCase = true) && saved.second == password
    }

    fun save(identifier: String, password: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val plain = "${identifier.trim()}\n$password".toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(plain)
        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_IV).remove(KEY_DATA).apply()
    }

    private fun load(): Pair<String, String>? {
        val iv = prefs.getString(KEY_IV, null) ?: return null
        val data = prefs.getString(KEY_DATA, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            val text = String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
            val separator = text.indexOf('\n')
            if (separator < 0) null else text.substring(0, separator) to text.substring(separator + 1)
        } catch (e: Exception) {
            // The key was lost (for example after a restore): the saved details are unusable, so drop them.
            clear()
            null
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "mworozi_account_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_IV = "iv"
        const val KEY_DATA = "data"
    }
}
