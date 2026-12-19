package com.example.auth

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

sealed interface SessionMode {
    data object Unauthenticated : SessionMode
    data object GuestLocal : SessionMode
    data class LocalAccount(
        val userId: String,
        val cloudUid: String? = null,
        val cloudEmail: String? = null,
        val cloudBackupEnabled: Boolean = false
    ) : SessionMode

    data class GoogleCloud(
        val uid: String,
        val email: String?,
        val cloudBackupEnabled: Boolean = false
    ) : SessionMode
}

sealed interface ActiveLocalSession {
    data object None : ActiveLocalSession
    data object Guest : ActiveLocalSession
    data class LocalUser(val userId: String) : ActiveLocalSession
}

sealed interface LocalAuthResult {
    data class Success(val userId: String) : LocalAuthResult
    data class Error(val message: String) : LocalAuthResult
}

interface LocalAuthStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
}

class SharedPreferencesLocalAuthStore(context: Context) : LocalAuthStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        "mas_billcraft_local_auth_v1",
        Context.MODE_PRIVATE
    )

    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
    override fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
}

/**
 * Pure RFC 2898 PBKDF2-HMAC-SHA256 implementation over standard Java/Android HmacSHA256.
 * Works identically on Android API 24+ and standard JVM unit tests without external dependencies.
 */
object LocalPasswordHasher {
    private const val HMAC_ALGORITHM = "HmacSHA256"
    private const val HASH_LEN_BYTES = 32
    const val DEFAULT_ITERATIONS = 100_000
    private val secureRandom = SecureRandom()

    fun generateSaltHex(sizeBytes: Int = 16): String {
        val bytes = ByteArray(sizeBytes)
        secureRandom.nextBytes(bytes)
        return bytes.toHexString()
    }

    fun hashPasswordHex(
        password: String,
        saltHex: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        val saltBytes = saltHex.hexToByteArray()
        val derived = pbkdf2HmacSha256(
            passwordBytes = password.toByteArray(Charsets.UTF_8),
            salt = saltBytes,
            iterations = iterations,
            keyLengthBytes = HASH_LEN_BYTES
        )
        return derived.toHexString()
    }

    fun verifyPassword(
        password: String,
        saltHex: String,
        expectedHashHex: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): Boolean {
        val actual = runCatching {
            hashPasswordHex(password, saltHex, iterations).hexToByteArray()
        }.getOrNull() ?: return false
        val expected = runCatching { expectedHashHex.hexToByteArray() }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    internal fun pbkdf2HmacSha256(
        passwordBytes: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(passwordBytes, HMAC_ALGORITHM))
        val hLen = mac.macLength
        val blockCount = (keyLengthBytes + hLen - 1) / hLen
        val output = ByteArray(keyLengthBytes)
        var offset = 0

        for (blockIndex in 1..blockCount) {
            val blockInput = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, blockInput, 0, salt.size)
            blockInput[salt.size] = (blockIndex ushr 24).toByte()
            blockInput[salt.size + 1] = (blockIndex ushr 16).toByte()
            blockInput[salt.size + 2] = (blockIndex ushr 8).toByte()
            blockInput[salt.size + 3] = blockIndex.toByte()

            var u = mac.doFinal(blockInput)
            val t = u.copyOf()
            for (iter in 2..iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }

            val copyLen = minOf(hLen, keyLengthBytes - offset)
            System.arraycopy(t, 0, output, offset, copyLen)
            offset += copyLen
        }
        return output
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToByteArray(): ByteArray {
        require(length % 2 == 0) { "Invalid hex length" }
        return ByteArray(length / 2) { idx ->
            substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }
}

private data class LocalCredentialRecord(
    val userId: String,
    val saltHex: String,
    val hashHex: String,
    val isDefaultSeed: Boolean
)

class LocalCredentialManager(
    private val store: LocalAuthStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(SharedPreferencesLocalAuthStore(context))

    init {
        ensureSeedAccountInitialized()
    }

    private fun ensureSeedAccountInitialized() {
        val existing = loadAccounts().toMutableMap()
        if (!existing.containsKey(DEMO_USER_ID) && store.getString(KEY_SEED_INITIALIZED) != "true") {
            existing[DEMO_USER_ID] = LocalCredentialRecord(
                userId = DEMO_USER_ID,
                saltHex = DEMO_SALT_HEX,
                hashHex = DEMO_HASH_HEX,
                isDefaultSeed = true
            )
            saveAccounts(existing)
            store.putString(KEY_SEED_INITIALIZED, "true")
        }
    }

    fun normalizeUserId(raw: String): String = raw.trim().uppercase()

    fun validateUserId(raw: String): String? {
        val normalized = normalizeUserId(raw)
        if (normalized.isEmpty()) return "User ID is required"
        if (!USER_ID_REGEX.matches(normalized)) {
            return "User ID must be 4–24 characters (letters, numbers, _, ., or -)"
        }
        if (normalized == "GUEST") {
            return "Please choose a different User ID"
        }
        return null
    }

    fun validatePasswordStrength(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters"
        if (password.length > 72) return "Password must be 72 characters or fewer"
        val hasLetter = password.any { it.isLetter() }
        val hasDigitOrSymbol = password.any { it.isDigit() || !it.isLetterOrDigit() }
        if (!hasLetter || !hasDigitOrSymbol) {
            return "Password must include letters and at least one number or symbol"
        }
        return null
    }

    fun signIn(rawUserId: String, password: String): LocalAuthResult {
        val now = clockMillis()
        val lockoutUntil = store.getLong(KEY_LOCKOUT_UNTIL, 0L)
        if (now < lockoutUntil) {
            val remainingSec = ((lockoutUntil - now) / 1000L).coerceAtLeast(1L)
            return LocalAuthResult.Error("Too many failed attempts. Please wait ${remainingSec}s and try again.")
        }

        val idError = validateUserId(rawUserId)
        if (idError != null) return LocalAuthResult.Error(idError)
        if (password.isBlank()) return LocalAuthResult.Error("Password is required")

        val normalizedId = normalizeUserId(rawUserId)
        val record = loadAccounts()[normalizedId]
        val verified = record != null && LocalPasswordHasher.verifyPassword(
            password = password,
            saltHex = record.saltHex,
            expectedHashHex = record.hashHex
        )

        if (!verified) {
            val attempts = store.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                store.putInt(KEY_FAILED_ATTEMPTS, 0)
                store.putLong(KEY_LOCKOUT_UNTIL, now + LOCKOUT_DURATION_MS)
                return LocalAuthResult.Error("Too many failed attempts. Please wait 30 seconds before trying again.")
            } else {
                store.putInt(KEY_FAILED_ATTEMPTS, attempts)
            }
            return LocalAuthResult.Error("Invalid User ID or Password.")
        }

        store.putInt(KEY_FAILED_ATTEMPTS, 0)
        store.putLong(KEY_LOCKOUT_UNTIL, 0L)
        saveActiveSession(ActiveLocalSession.LocalUser(normalizedId))
        return LocalAuthResult.Success(normalizedId)
    }

    fun register(rawUserId: String, password: String): LocalAuthResult {
        val idError = validateUserId(rawUserId)
        if (idError != null) return LocalAuthResult.Error(idError)

        val pwError = validatePasswordStrength(password)
        if (pwError != null) return LocalAuthResult.Error(pwError)

        val normalizedId = normalizeUserId(rawUserId)
        val accounts = loadAccounts().toMutableMap()
        if (accounts.containsKey(normalizedId)) {
            return LocalAuthResult.Error("User ID $normalizedId already exists on this device. Please sign in instead.")
        }

        val saltHex = LocalPasswordHasher.generateSaltHex()
        val hashHex = LocalPasswordHasher.hashPasswordHex(password, saltHex)
        accounts[normalizedId] = LocalCredentialRecord(
            userId = normalizedId,
            saltHex = saltHex,
            hashHex = hashHex,
            isDefaultSeed = false
        )
        saveAccounts(accounts)
        store.putInt(KEY_FAILED_ATTEMPTS, 0)
        store.putLong(KEY_LOCKOUT_UNTIL, 0L)
        saveActiveSession(ActiveLocalSession.LocalUser(normalizedId))
        return LocalAuthResult.Success(normalizedId)
    }

    fun changePassword(
        userId: String,
        currentPassword: String,
        newPassword: String
    ): LocalAuthResult {
        val normalizedId = normalizeUserId(userId)
        val accounts = loadAccounts().toMutableMap()
        val existing = accounts[normalizedId]
            ?: return LocalAuthResult.Error("Local account not found on this device.")

        if (!LocalPasswordHasher.verifyPassword(currentPassword, existing.saltHex, existing.hashHex)) {
            return LocalAuthResult.Error("Current password is incorrect.")
        }

        val pwError = validatePasswordStrength(newPassword)
        if (pwError != null) return LocalAuthResult.Error(pwError)

        val newSalt = LocalPasswordHasher.generateSaltHex()
        val newHash = LocalPasswordHasher.hashPasswordHex(newPassword, newSalt)
        accounts[normalizedId] = LocalCredentialRecord(
            userId = normalizedId,
            saltHex = newSalt,
            hashHex = newHash,
            isDefaultSeed = false
        )
        saveAccounts(accounts)
        return LocalAuthResult.Success(normalizedId)
    }

    fun isUsingDefaultSeedPassword(userId: String): Boolean {
        val normalizedId = normalizeUserId(userId)
        return loadAccounts()[normalizedId]?.isDefaultSeed == true
    }

    fun saveActiveSession(session: ActiveLocalSession) {
        when (session) {
            ActiveLocalSession.None -> {
                store.putString(KEY_ACTIVE_MODE, MODE_NONE)
                store.putString(KEY_ACTIVE_USER_ID, "")
            }
            ActiveLocalSession.Guest -> {
                store.putString(KEY_ACTIVE_MODE, MODE_GUEST)
                store.putString(KEY_ACTIVE_USER_ID, "")
            }
            is ActiveLocalSession.LocalUser -> {
                store.putString(KEY_ACTIVE_MODE, MODE_LOCAL)
                store.putString(KEY_ACTIVE_USER_ID, normalizeUserId(session.userId))
            }
        }
    }

    fun loadActiveSession(): ActiveLocalSession {
        return when (store.getString(KEY_ACTIVE_MODE)) {
            MODE_GUEST -> ActiveLocalSession.Guest
            MODE_LOCAL -> {
                val id = store.getString(KEY_ACTIVE_USER_ID).orEmpty().trim()
                if (id.isNotEmpty() && loadAccounts().containsKey(id)) {
                    ActiveLocalSession.LocalUser(id)
                } else {
                    ActiveLocalSession.None
                }
            }
            else -> ActiveLocalSession.None
        }
    }

    fun clearActiveSession() {
        saveActiveSession(ActiveLocalSession.None)
    }

    private fun loadAccounts(): Map<String, LocalCredentialRecord> {
        val raw = store.getString(KEY_ACCOUNTS).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, LocalCredentialRecord>()
        raw.lines().forEach { line ->
            val parts = line.split("|")
            if (parts.size >= 4) {
                val uid = parts[0].trim()
                val salt = parts[1].trim()
                val hash = parts[2].trim()
                val isSeed = parts[3].trim() == "1"
                if (uid.isNotEmpty() && salt.isNotEmpty() && hash.isNotEmpty()) {
                    map[uid] = LocalCredentialRecord(uid, salt, hash, isSeed)
                }
            }
        }
        return map
    }

    private fun saveAccounts(accounts: Map<String, LocalCredentialRecord>) {
        val serialized = accounts.values.joinToString("\n") { rec ->
            "${rec.userId}|${rec.saltHex}|${rec.hashHex}|${if (rec.isDefaultSeed) "1" else "0"}"
        }
        store.putString(KEY_ACCOUNTS, serialized)
    }

    companion object {
        const val DEMO_USER_ID = "MASIN9871"
        private const val DEMO_SALT_HEX = "d22e9b827c8e4151bcbf8a0839812b4f"
        private const val DEMO_HASH_HEX = "c0ce6cf770444b3b65c6993543f1d93f8d3b97dfab9a37f92b11f6221f41e0fc"

        private val USER_ID_REGEX = Regex("^[A-Z0-9_.-]{4,24}$")
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L

        private const val KEY_ACCOUNTS = "accounts_v1"
        private const val KEY_SEED_INITIALIZED = "seed_init_v1"
        private const val KEY_ACTIVE_MODE = "active_mode"
        private const val KEY_ACTIVE_USER_ID = "active_user_id"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_ms"

        private const val MODE_NONE = "NONE"
        private const val MODE_GUEST = "GUEST"
        private const val MODE_LOCAL = "LOCAL"
    }
}
