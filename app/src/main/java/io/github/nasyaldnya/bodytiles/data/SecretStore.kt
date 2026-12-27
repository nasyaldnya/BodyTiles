package io.github.nasyaldnya.bodytiles.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Garmin credentials. toString is redacted so a stray log line cannot leak them. */
@Serializable
data class Credentials(
    val apiKey: String,
    /** Changes on every connect, so late responses for an old account can be rejected. */
    val session: String,
    val token: String? = null,
    val tokenExpiresAt: Long = 0,
) {
    override fun toString() = "Credentials(redacted)"
}

interface CredentialStore {
    fun read(): Credentials?
    fun write(value: Credentials)
    /** Writes only while [value]'s session is still the stored one. Atomic, so an old key can never come back. */
    fun update(value: Credentials): Boolean
    fun clear()
}

/** Encrypts credentials with a key that never leaves the Android Keystore. */
class KeystoreCredentialStore(context: Context) : CredentialStore {
    private val file = File(context.noBackupFilesDir, "credentials.bin")

    @Synchronized
    override fun read(): Credentials? {
        if (!file.exists()) return null
        // A restored or damaged file cannot be decrypted; the user reconnects instead of crashing.
        return runCatching {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            Json.decodeFromString<Credentials>(String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)))
        }.getOrNull()
    }

    @Synchronized
    override fun update(value: Credentials): Boolean {
        if (read()?.session != value.session) return false
        write(value)
        return true
    }

    @Synchronized
    override fun write(value: Credentials) {
        val plain = Json.encodeToString(Credentials.serializer(), value).toByteArray()
        // Some phones invalidate Keystore entries. A fresh entry lets the user reconnect.
        val sealed = try { seal(plain) } catch (_: GeneralSecurityException) { clear(); seal(plain) }
        val temp = File(file.parentFile, "credentials.tmp")
        temp.writeBytes(sealed)
        if (!temp.renameTo(file)) {
            file.delete()
            check(temp.renameTo(file)) { "Could not save credentials" }
        }
    }

    @Synchronized
    override fun clear() {
        file.delete()
        runCatching { KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "bodytiles.credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
