package com.example.domain

import android.content.Context

data class CloudConsentRecord(
    val userId: String,
    val email: String?,
    val consentedAtMillis: Long,
    val policyVersion: Int
)

/**
 * Persists explicit user consent for Firebase Firestore cloud sync and backup.
 * Guarantees no cloud reads/writes start until the user explicitly agrees.
 */
class CloudSyncConsentManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun grantPreAuthConsent(nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putBoolean(KEY_PRE_AUTH_CONSENT, true)
            .putLong(KEY_PRE_AUTH_TIMESTAMP, nowMillis)
            .apply()
    }

    fun hasPendingPreAuthConsent(): Boolean = prefs.getBoolean(KEY_PRE_AUTH_CONSENT, false)

    fun clearPendingPreAuthConsent() {
        prefs.edit()
            .remove(KEY_PRE_AUTH_CONSENT)
            .remove(KEY_PRE_AUTH_TIMESTAMP)
            .apply()
    }

    fun bindConsentToUser(
        userId: String,
        email: String?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val safeUid = userId.trim()
        if (safeUid.isEmpty()) return
        val timestamp = prefs.getLong(KEY_PRE_AUTH_TIMESTAMP, nowMillis).takeIf { it > 0L } ?: nowMillis
        prefs.edit()
            .putBoolean(userKey(safeUid, "granted"), true)
            .putLong(userKey(safeUid, "timestamp"), timestamp)
            .putInt(userKey(safeUid, "version"), CURRENT_POLICY_VERSION)
            .putString(userKey(safeUid, "email"), email.orEmpty())
            .putBoolean(KEY_HAS_ANY_CONSENT, true)
            .remove(KEY_PRE_AUTH_CONSENT)
            .remove(KEY_PRE_AUTH_TIMESTAMP)
            .apply()
    }

    fun isConsentedForUser(userId: String): Boolean {
        val safeUid = userId.trim()
        if (safeUid.isEmpty()) return false
        val granted = prefs.getBoolean(userKey(safeUid, "granted"), false)
        val version = prefs.getInt(userKey(safeUid, "version"), 0)
        return granted && version >= CURRENT_POLICY_VERSION
    }

    fun hasAnyConsentedUser(): Boolean = prefs.getBoolean(KEY_HAS_ANY_CONSENT, false)

    fun getConsentRecord(userId: String): CloudConsentRecord? {
        if (!isConsentedForUser(userId)) return null
        val safeUid = userId.trim()
        return CloudConsentRecord(
            userId = safeUid,
            email = prefs.getString(userKey(safeUid, "email"), null)?.takeIf { it.isNotBlank() },
            consentedAtMillis = prefs.getLong(userKey(safeUid, "timestamp"), 0L),
            policyVersion = prefs.getInt(userKey(safeUid, "version"), CURRENT_POLICY_VERSION)
        )
    }

    fun revokeConsent(userId: String? = null) {
        val safeUid = userId?.trim().orEmpty()
        val editor = prefs.edit()
            .remove(KEY_PRE_AUTH_CONSENT)
            .remove(KEY_PRE_AUTH_TIMESTAMP)
        if (safeUid.isNotEmpty()) {
            editor
                .remove(userKey(safeUid, "granted"))
                .remove(userKey(safeUid, "timestamp"))
                .remove(userKey(safeUid, "version"))
                .remove(userKey(safeUid, "email"))
            // Recompute whether any other consented user remains
            val anyOther = prefs.all.keys.any { key ->
                key.startsWith("uid_") &&
                    key.endsWith("_granted") &&
                    key != userKey(safeUid, "granted") &&
                    prefs.getBoolean(key, false)
            }
            editor.putBoolean(KEY_HAS_ANY_CONSENT, anyOther)
        } else {
            editor.putBoolean(KEY_HAS_ANY_CONSENT, false)
        }
        editor.apply()
    }

    fun linkLocalAccountToCloud(
        localUserId: String,
        cloudUid: String,
        recoveryEmail: String? = null
    ) {
        val safeLocal = localUserId.trim().uppercase()
        val safeCloud = cloudUid.trim()
        if (safeLocal.isEmpty() || safeCloud.isEmpty()) return
        val editor = prefs.edit()
            .putString(localKey(safeLocal, "linked_uid"), safeCloud)
        if (!recoveryEmail.isNullOrBlank()) {
            editor.putString(localKey(safeLocal, "recovery_email"), recoveryEmail.trim().take(120))
        }
        editor.apply()
    }

    fun getLinkedCloudUid(localUserId: String): String? {
        val safeLocal = localUserId.trim().uppercase()
        if (safeLocal.isEmpty()) return null
        return prefs.getString(localKey(safeLocal, "linked_uid"), null)?.takeIf { it.isNotBlank() }
    }

    fun setLocalCloudBackupActive(localUserId: String, active: Boolean) {
        val safeLocal = localUserId.trim().uppercase()
        if (safeLocal.isEmpty()) return
        prefs.edit().putBoolean(localKey(safeLocal, "backup_active"), active).apply()
    }

    fun isLocalCloudBackupActive(localUserId: String): Boolean {
        val safeLocal = localUserId.trim().uppercase()
        if (safeLocal.isEmpty()) return false
        return prefs.getBoolean(localKey(safeLocal, "backup_active"), false)
    }

    fun unlinkLocalAccount(localUserId: String) {
        val safeLocal = localUserId.trim().uppercase()
        if (safeLocal.isEmpty()) return
        prefs.edit()
            .remove(localKey(safeLocal, "linked_uid"))
            .remove(localKey(safeLocal, "backup_active"))
            .apply()
    }

    fun saveBillingRecoveryEmail(accountKey: String, email: String) {
        val safeKey = sanitizeKey(accountKey)
        if (safeKey.isEmpty()) return
        prefs.edit().putString("recovery_email_$safeKey", email.trim().take(120)).apply()
    }

    fun getBillingRecoveryEmail(accountKey: String): String? {
        val safeKey = sanitizeKey(accountKey)
        if (safeKey.isEmpty()) return null
        return prefs.getString("recovery_email_$safeKey", null)?.takeIf { it.isNotBlank() }
    }

    fun setLastSyncMillis(accountKey: String, millis: Long = System.currentTimeMillis()) {
        val safeKey = sanitizeKey(accountKey)
        if (safeKey.isEmpty()) return
        prefs.edit().putLong("last_sync_$safeKey", millis).apply()
    }

    fun getLastSyncMillis(accountKey: String): Long {
        val safeKey = sanitizeKey(accountKey)
        if (safeKey.isEmpty()) return 0L
        return prefs.getLong("last_sync_$safeKey", 0L)
    }

    private fun userKey(uid: String, field: String): String = "uid_${uid}_$field"
    private fun localKey(localId: String, field: String): String = "local_${localId}_$field"
    private fun sanitizeKey(raw: String): String = raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")

    companion object {
        private const val PREFS_NAME = "mas_billcraft_cloud_consent"
        private const val KEY_PRE_AUTH_CONSENT = "pre_auth_consent_granted"
        private const val KEY_PRE_AUTH_TIMESTAMP = "pre_auth_consent_timestamp"
        private const val KEY_HAS_ANY_CONSENT = "has_any_consented_user"
        const val CURRENT_POLICY_VERSION = 1
    }
}
