package com.example.data.security

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val Context.securityPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "yemen_security_preferences"
)

sealed interface PasswordActionResult {
    data object Success : PasswordActionResult
    data class Error(val messageAr: String) : PasswordActionResult
}

interface BookDeletionSecurityRepository {
    val isPasswordConfiguredFlow: Flow<Boolean>
    suspend fun isPasswordConfigured(): Boolean
    suspend fun createPassword(password: String, confirmPassword: String): PasswordActionResult
    suspend fun verifyPassword(password: String): Boolean
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ): PasswordActionResult
}

object PasswordCrypto {
    private const val SALT_BYTES = 16
    private const val HASH_BYTES = 32
    const val DEFAULT_ITERATIONS = 50_000

    fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return salt
    }

    fun hashPassword(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): ByteArray {
        val passwordBytes = String(password).toByteArray(Charsets.UTF_8)
        return pbkdf2HmacSha256(passwordBytes, salt, iterations, HASH_BYTES)
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        return MessageDigest.isEqual(a, b)
    }

    /**
     * Standard PBKDF2-HMAC-SHA256 (RFC 2898 / RFC 8018) implemented over javax.crypto.Mac("HmacSHA256")
     * so it works identically across Android API 24+ and JVM tests without algorithm availability gaps.
     */
    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hLen = mac.macLength
        val blocks = (dkLen + hLen - 1) / hLen
        val output = ByteArray(dkLen)
        var offset = 0

        for (blockIndex in 1..blocks) {
            val intBytes = byteArrayOf(
                ((blockIndex ushr 24) and 0xFF).toByte(),
                ((blockIndex ushr 16) and 0xFF).toByte(),
                ((blockIndex ushr 8) and 0xFF).toByte(),
                (blockIndex and 0xFF).toByte()
            )
            mac.reset()
            mac.update(salt)
            var u = mac.doFinal(intBytes)
            val t = u.copyOf()

            for (iter in 2..iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }

            val toCopy = minOf(hLen, dkLen - offset)
            System.arraycopy(t, 0, output, offset, toCopy)
            offset += toCopy
        }
        return output
    }
}

class DataStoreBookDeletionSecurityRepository(
    private val context: Context,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : BookDeletionSecurityRepository {

    private object Keys {
        val HASH_B64 = stringPreferencesKey("delete_password_hash_b64")
        val SALT_B64 = stringPreferencesKey("delete_password_salt_b64")
        val ITERATIONS = intPreferencesKey("delete_password_iterations")
    }

    private val prefsFlow: Flow<Preferences> = context.securityPrefsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    override val isPasswordConfiguredFlow: Flow<Boolean> = prefsFlow.map { prefs ->
        !prefs[Keys.HASH_B64].isNullOrBlank() && !prefs[Keys.SALT_B64].isNullOrBlank()
    }

    override suspend fun isPasswordConfigured(): Boolean {
        return isPasswordConfiguredFlow.first()
    }

    override suspend fun createPassword(
        password: String,
        confirmPassword: String
    ): PasswordActionResult {
        val validationError = validateNewPassword(password, confirmPassword)
        if (validationError != null) {
            return PasswordActionResult.Error(validationError)
        }
        if (isPasswordConfigured()) {
            return PasswordActionResult.Error("كلمة المرور محددة بالفعل، استخدم خيار تغيير كلمة المرور")
        }
        saveHashedPassword(password)
        return PasswordActionResult.Success
    }

    override suspend fun verifyPassword(password: String): Boolean {
        if (password.isEmpty()) return false
        val prefs = prefsFlow.first()
        val storedHashB64 = prefs[Keys.HASH_B64] ?: return false
        val storedSaltB64 = prefs[Keys.SALT_B64] ?: return false
        val iterations = (prefs[Keys.ITERATIONS] ?: PasswordCrypto.DEFAULT_ITERATIONS)
            .coerceAtLeast(10_000)

        return withContext(defaultDispatcher) {
            val storedHash = Base64.decode(storedHashB64, Base64.NO_WRAP)
            val salt = Base64.decode(storedSaltB64, Base64.NO_WRAP)
            val candidateHash = PasswordCrypto.hashPassword(
                password = password.toCharArray(),
                salt = salt,
                iterations = iterations
            )
            PasswordCrypto.constantTimeEquals(candidateHash, storedHash)
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ): PasswordActionResult {
        if (!isPasswordConfigured()) {
            return PasswordActionResult.Error("لم يتم إنشاء كلمة مرور بعد")
        }
        if (!verifyPassword(currentPassword)) {
            return PasswordActionResult.Error("كلمة المرور الحالية غير صحيحة")
        }
        val validationError = validateNewPassword(newPassword, confirmNewPassword)
        if (validationError != null) {
            return PasswordActionResult.Error(validationError)
        }
        saveHashedPassword(newPassword)
        return PasswordActionResult.Success
    }

    private suspend fun saveHashedPassword(password: String) {
        val (hashB64, saltB64) = withContext(defaultDispatcher) {
            val salt = PasswordCrypto.generateSalt()
            val hash = PasswordCrypto.hashPassword(
                password = password.toCharArray(),
                salt = salt,
                iterations = PasswordCrypto.DEFAULT_ITERATIONS
            )
            Base64.encodeToString(hash, Base64.NO_WRAP) to
                Base64.encodeToString(salt, Base64.NO_WRAP)
        }

        context.securityPrefsDataStore.edit { prefs ->
            prefs[Keys.HASH_B64] = hashB64
            prefs[Keys.SALT_B64] = saltB64
            prefs[Keys.ITERATIONS] = PasswordCrypto.DEFAULT_ITERATIONS
        }
    }

    private fun validateNewPassword(password: String, confirmPassword: String): String? {
        if (password.isBlank()) {
            return "يرجى إدخال كلمة مرور صالحة"
        }
        if (password.length < 4) {
            return "يجب أن تتكون كلمة المرور من ٤ أحرف أو أرقام على الأقل"
        }
        if (password != confirmPassword) {
            return "كلمتا المرور غير متطابقتين"
        }
        return null
    }
}
