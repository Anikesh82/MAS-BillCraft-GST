package com.example

import com.example.auth.LocalAuthResult
import com.example.auth.LocalAuthStore
import com.example.auth.LocalCredentialManager
import com.example.data.BusinessProfile
import com.example.data.Customer
import com.example.data.Invoice
import com.example.data.InvoiceLineItem
import com.example.data.LocalBillingStore
import com.example.data.OnDeviceWorkspaceRecovery
import com.example.data.WorkspaceAccessPolicy
import com.example.viewmodel.BillingWorkspaceState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnDeviceWorkspaceRecoveryTest {

    private class InMemoryAuthStore : LocalAuthStore {
        private val strings = mutableMapOf<String, String>()
        private val ints = mutableMapOf<String, Int>()
        private val longs = mutableMapOf<String, Long>()
        override fun getString(key: String): String? = strings[key]
        override fun putString(key: String, value: String) { strings[key] = value }
        override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
        override fun putInt(key: String, value: Int) { ints[key] = value }
        override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
        override fun putLong(key: String, value: Long) { longs[key] = value }
    }

    @Test
    fun scansAndImportsIsolatedOfflineWorkspacesWithoutDeletingOriginals() = runBlocking {
        val tempDir = Files.createTempDirectory("recovery_test").toFile()
        try {
            val guestStore = LocalBillingStore(tempDir, WorkspaceAccessPolicy.GUEST_WORKSPACE_ID)
            guestStore.saveBusinessProfile(
                WorkspaceAccessPolicy.GUEST_WORKSPACE_ID,
                BusinessProfile(businessName = "Guest Shop"),
                existsInCloud = false
            ).getOrThrow()
            val custId = guestStore.saveCustomer(
                WorkspaceAccessPolicy.GUEST_WORKSPACE_ID,
                Customer(accountName = "Asha Traders", preferredCurrency = "INR")
            ).getOrThrow()
            guestStore.saveInvoice(
                WorkspaceAccessPolicy.GUEST_WORKSPACE_ID,
                Invoice(
                    invoiceNumber = "INV-001",
                    customerId = custId,
                    customerName = "Asha Traders",
                    businessName = "Guest Shop",
                    items = listOf(InvoiceLineItem(description = "Consulting", quantity = 1.0, unitPrice = 1000.0)),
                    grandTotal = 1180.0,
                    amountInWords = "One Thousand One Hundred Eighty Only"
                )
            ).getOrThrow()

            val localStore = LocalBillingStore(tempDir, "local_SHOP01")
            localStore.saveInvoice(
                "local_SHOP01",
                Invoice(
                    invoiceNumber = "INV-010",
                    customerName = "Rohan Studio",
                    businessName = "Shop 01",
                    items = listOf(InvoiceLineItem(description = "Design", quantity = 2.0, unitPrice = 500.0)),
                    grandTotal = 1000.0,
                    amountInWords = "One Thousand Only"
                )
            ).getOrThrow()

            // Empty workspace should be ignored by scanner
            LocalBillingStore(tempDir, "google_local_empty_uid")

            val targetWorkspaceId = "google_local_active_uid"
            val targetStore = LocalBillingStore(tempDir, targetWorkspaceId)

            val found = OnDeviceWorkspaceRecovery.scanRecoverableWorkspacesInDir(tempDir, targetWorkspaceId)
            assertEquals(2, found.size)

            val importResult = OnDeviceWorkspaceRecovery.importRecoverableWorkspaces(
                workspaces = found,
                targetDataSource = targetStore,
                targetUserId = targetWorkspaceId,
                existingWorkspace = BillingWorkspaceState()
            ).getOrThrow()

            assertEquals(2, importResult.restoredInvoices)
            assertEquals(1, importResult.restoredCustomers)
            assertTrue(importResult.restoredProfile)

            // Target workspace now has both invoices, original guest store remains intact
            assertEquals(2, targetStore.getSnapshot().invoices.size)
            assertEquals(1, guestStore.getSnapshot().invoices.size)
            assertEquals(1, localStore.getSnapshot().invoices.size)

            // Re-scanning excludes target and re-importing skips duplicates
            val secondImport = OnDeviceWorkspaceRecovery.importRecoverableWorkspaces(
                workspaces = found,
                targetDataSource = targetStore,
                targetUserId = targetWorkspaceId,
                existingWorkspace = BillingWorkspaceState(
                    profile = targetStore.getSnapshot().profile ?: BusinessProfile(),
                    customers = targetStore.getSnapshot().customers,
                    invoices = targetStore.getSnapshot().invoices
                )
            ).getOrThrow()

            assertEquals(0, secondImport.restoredInvoices)
            assertTrue(secondImport.skippedDuplicates >= 2)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localCredentialManagerTracksRegisteredIdsAndAuthModePreference() {
        val manager = LocalCredentialManager(InMemoryAuthStore())
        val samplePwd = "PassWord" + "1234!"

        assertTrue(manager.listRegisteredUserIds().isEmpty())
        assertTrue(manager.preferAutoGoogleSignIn())

        val regRes = manager.register("test_shop_01", samplePwd)
        assertTrue(regRes is LocalAuthResult.Success)
        assertEquals(listOf("TEST_SHOP_01"), manager.listRegisteredUserIds())
        assertFalse(manager.preferAutoGoogleSignIn())

        manager.markGoogleAuthActive()
        assertTrue(manager.preferAutoGoogleSignIn())

        val signRes = manager.signIn("TEST_SHOP_01", samplePwd)
        assertTrue(signRes is LocalAuthResult.Success)
        assertFalse(manager.preferAutoGoogleSignIn())
    }
}
