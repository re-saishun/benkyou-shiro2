package ua.syt0r.kanji.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.logger.Logger
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidKeystoreSecureStorage(
    private val context: Context
) : SecureStorage {

    private val mutex = Mutex()

    private val cacheDir: File by lazy {
        File(context.filesDir, "secure_cache").apply { mkdirs() }
    }

    override suspend fun read(key: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileForKey(key)
            if (!file.exists()) return@withLock null
            runCatching {
                val payload = file.readBytes()
                if (payload.size < HEADER_SIZE || payload[0] != FORMAT_VERSION) {
                    file.delete()
                    return@runCatching null
                }
                val iv = payload.copyOfRange(1, 1 + IV_LENGTH_BYTES)
                val ciphertext = payload.copyOfRange(1 + IV_LENGTH_BYTES, payload.size)

                val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    getOrCreateSecretKey(),
                    GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
                )
                cipher.doFinal(ciphertext).decodeToString()
            }.onFailure {
                Logger.e("Failed to decrypt secure cache for key=$key: ${it.message}")
                runCatching { file.delete() }
            }.getOrNull()
        }
    }

    override suspend fun write(key: String, value: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileForKey(key)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(value.encodeToByteArray())

            val buffer = ByteBuffer.allocate(1 + iv.size + encrypted.size)
            buffer.put(FORMAT_VERSION)
            buffer.put(iv)
            buffer.put(encrypted)

            val tempFile = File(cacheDir, "${file.name}.tmp")
            tempFile.writeBytes(buffer.array())
            if (!tempFile.renameTo(file)) {
                file.writeBytes(buffer.array())
                tempFile.delete()
            }
        }
    }

    override suspend fun delete(key: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            fileForKey(key).delete()
        }
    }

    private fun fileForKey(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(cacheDir, "$digest.enc")
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "shiro_secure_cache_aes256_gcm"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 1
        private const val IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val HEADER_SIZE = 1 + IV_LENGTH_BYTES + 16
    }

}
