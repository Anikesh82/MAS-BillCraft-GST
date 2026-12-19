package com.example

import com.example.domain.CloudSyncConsentManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudSyncConsentTest {

    @Test
    fun requiresExplicitConsentBeforeBindingAndSupportsRevocation() {
        val context = RuntimeEnvironment.getApplication()
        val manager = CloudSyncConsentManager(context)

        assertFalse(manager.hasAnyConsentedUser())
        assertFalse(manager.hasPendingPreAuthConsent())
        assertFalse(manager.isConsentedForUser("uid_alice"))
        assertNull(manager.getConsentRecord("uid_alice"))

        val t0 = 1_765_000_000_000L
        manager.grantPreAuthConsent(t0)
        assertTrue(manager.hasPendingPreAuthConsent())

        manager.bindConsentToUser("uid_alice", "alice@example.com", t0 + 500L)
        assertFalse(manager.hasPendingPreAuthConsent())
        assertTrue(manager.hasAnyConsentedUser())
        assertTrue(manager.isConsentedForUser("uid_alice"))
        assertFalse(manager.isConsentedForUser("uid_bob"))

        val record = manager.getConsentRecord("uid_alice")
        assertNotNull(record)
        assertEquals("alice@example.com", record!!.email)
        assertEquals(t0, record.consentedAtMillis)
        assertEquals(CloudSyncConsentManager.CURRENT_POLICY_VERSION, record.policyVersion)

        manager.revokeConsent("uid_alice")
        assertFalse(manager.isConsentedForUser("uid_alice"))
        assertFalse(manager.hasAnyConsentedUser())
        assertNull(manager.getConsentRecord("uid_alice"))
    }

    @Test
    fun supportsLocalAccountLinkingRecoveryEmailAndSelectiveRevocation() {
        val context = RuntimeEnvironment.getApplication()
        val manager = CloudSyncConsentManager(context)

        // Ensure default state is off for User ID accounts
        assertFalse(manager.isLocalCloudBackupActive("user_01"))
        assertNull(manager.getLinkedCloudUid("user_01"))
        assertNull(manager.getBillingRecoveryEmail("user_01"))

        manager.saveBillingRecoveryEmail("user_01", "accounts@mascraft.example")
        assertEquals("accounts@mascraft.example", manager.getBillingRecoveryEmail("user_01"))

        manager.linkLocalAccountToCloud("user_01", "uid_cloud_1", "accounts@mascraft.example")
        manager.setLocalCloudBackupActive("user_01", true)
        assertEquals("uid_cloud_1", manager.getLinkedCloudUid("user_01"))
        assertTrue(manager.isLocalCloudBackupActive("user_01"))

        // Multi-UID consent revocation preserves remaining consented user
        manager.bindConsentToUser("uid_cloud_1", "accounts@mascraft.example", 1_765_000_000_000L)
        manager.bindConsentToUser("uid_cloud_2", "second@mascraft.example", 1_765_000_100_000L)
        assertTrue(manager.hasAnyConsentedUser())

        manager.revokeConsent("uid_cloud_1")
        assertFalse(manager.isConsentedForUser("uid_cloud_1"))
        assertTrue(manager.isConsentedForUser("uid_cloud_2"))
        assertTrue(manager.hasAnyConsentedUser())

        manager.setLocalCloudBackupActive("user_01", false)
        assertFalse(manager.isLocalCloudBackupActive("user_01"))
        assertEquals("uid_cloud_1", manager.getLinkedCloudUid("user_01"))

        manager.unlinkLocalAccount("user_01")
        assertNull(manager.getLinkedCloudUid("user_01"))
    }
}

