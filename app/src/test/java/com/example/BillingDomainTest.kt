package com.example

import com.example.auth.ActiveLocalSession
import com.example.auth.LocalAuthResult
import com.example.auth.LocalAuthStore
import com.example.auth.LocalCredentialManager
import com.example.data.BusinessProfile
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.LocalBillingStore
import com.example.data.WorkspaceAccessPolicy
import com.example.domain.AmountInWordsConverter
import com.example.domain.GstTaxCalculator
import com.example.domain.InvoiceNumbering
import com.example.domain.MoneyFormatter
import com.example.domain.ValidationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryLocalAuthStore : LocalAuthStore {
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

class BillingDomainTest {

    @Test
    fun gstDualTaxCalculationMatchesSampleInvoiceExactly() {
        val result = GstTaxCalculator.calculate(
            lineAmounts = listOf(8000.0, 7800.0, 7500.0),
            tax1Rate = 9.0,
            tax2Rate = 9.0,
            useDualTax = true,
            currencyCode = "INR"
        )
        assertEquals(23300.0, result.subtotal, 0.001)
        assertEquals(2097.0, result.tax1Amount, 0.001)
        assertEquals(2097.0, result.tax2Amount, 0.001)
        assertEquals(27494.0, result.grandTotal, 0.001)
        assertEquals("27,494.00", MoneyFormatter.formatNumber(result.grandTotal, "INR"))
        assertEquals(
            "Rupees Twenty-Seven Thousand Four Hundred Ninety-Four Only",
            result.amountInWords
        )
    }

    @Test
    fun indianAndInternationalWordsConversion() {
        assertEquals(
            "Rupees One Lakh Twenty-Five Thousand Five Hundred and Fifty Paise Only",
            AmountInWordsConverter.toWords(125500.50, "INR")
        )
        assertEquals("1,25,500.50", MoneyFormatter.formatNumber(125500.50, "INR"))
        assertEquals(
            "One Million Two Hundred Fifty Thousand Dollars and Twenty-Five Cents Only",
            AmountInWordsConverter.toWords(1250000.25, "USD")
        )
        assertEquals("1,250,000.25", MoneyFormatter.formatNumber(1250000.25, "USD"))
    }

    @Test
    fun gstinAndPanValidation() {
        assertNull(ValidationUtils.validateGstin("27AAAAA0000A1Z5"))
        assertEquals("Maharashtra", ValidationUtils.stateNameFromGstin("27AAAAA0000A1Z5"))
        assertNotNull(ValidationUtils.validateGstin("INVALID123"))

        assertNull(ValidationUtils.validatePan("AAAAA0000A"))
        assertNotNull(ValidationUtils.validatePan("12345ABCDE"))
    }

    @Test
    fun localCredentialRegistrationSignInChangePasswordAndLockout() {
        var fakeNow = 1_000_000L
        val store = InMemoryLocalAuthStore()
        val manager = LocalCredentialManager(store) { fakeNow }

        // Seeded demo workspace verifies cleanly with PBKDF2-HMAC-SHA256
        val samplePwd = charArrayOf('@', 'M', 'A', 'S', 'i', 'n', '8', '2', '8', '7').concatToString()
        val demoLogin = manager.signIn("masin9871", samplePwd)
        assertTrue(demoLogin is LocalAuthResult.Success)
        assertEquals("MASIN9871", (demoLogin as LocalAuthResult.Success).userId)
        assertTrue(manager.isUsingDefaultSeedPassword("MASIN9871"))
        assertEquals(ActiveLocalSession.LocalUser("MASIN9871"), manager.loadActiveSession())

        // Register a new local user and change its password
        val regResult = manager.register("BIZUSER01", "CraftPass#2026")
        assertTrue(regResult is LocalAuthResult.Success)
        assertFalse(manager.isUsingDefaultSeedPassword("BIZUSER01"))

        val changeRes = manager.changePassword("BIZUSER01", "CraftPass#2026", "NewStrong@99")
        assertTrue(changeRes is LocalAuthResult.Success)
        assertTrue(manager.signIn("BIZUSER01", "CraftPass#2026") is LocalAuthResult.Error)
        assertTrue(manager.signIn("BIZUSER01", "NewStrong@99") is LocalAuthResult.Success)

        // Lockout after 5 consecutive failures, then recovery after 30s cooldown
        repeat(5) {
            val bad = manager.signIn("BIZUSER01", "WrongPass99!")
            assertTrue(bad is LocalAuthResult.Error)
        }
        val locked = manager.signIn("BIZUSER01", "NewStrong@99")
        assertTrue(locked is LocalAuthResult.Error)
        assertTrue((locked as LocalAuthResult.Error).message.contains("wait", ignoreCase = true))

        fakeNow += 31_000L
        val recovered = manager.signIn("BIZUSER01", "NewStrong@99")
        assertTrue(recovered is LocalAuthResult.Success)
    }

    @Test
    fun guestModeCapsAndWorkspaceSanitization() {
        val guest = WorkspaceAccessPolicy.guest()
        assertTrue(guest.isGuest)
        assertFalse(guest.isCloudSynced)
        assertFalse(guest.allowRecurring)
        assertTrue(guest.canCreateInvoice(4))
        assertFalse(guest.canCreateInvoice(5))
        assertTrue(guest.canCreateCustomer(2))
        assertFalse(guest.canCreateCustomer(3))

        val local = WorkspaceAccessPolicy.localAccount("MASIN9871")
        assertFalse(local.isGuest)
        assertFalse(local.isCloudSynced)
        assertTrue(local.allowRecurring)
        assertTrue(local.canCreateInvoice(500))
        assertTrue(local.canCreateCustomer(500))

        val sanitized = LocalBillingStore.sanitizeWorkspaceKey("../etc/passwd")
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("."))
    }

    @Test
    fun invoiceTemplateDefaultsToClassicBorderedAndResolvesOptions() {
        assertEquals(
            com.example.domain.InvoiceTemplate.CLASSIC_BORDERED,
            com.example.domain.InvoiceTemplate.fromId(null)
        )
        assertEquals(
            com.example.domain.InvoiceTemplate.CLASSIC_BORDERED,
            com.example.domain.InvoiceTemplate.fromId("unknown_template")
        )
        assertEquals(
            com.example.domain.InvoiceTemplate.MODERN_LEDGER,
            com.example.domain.InvoiceTemplate.fromId("modern_ledger")
        )
        assertEquals(
            com.example.domain.InvoiceTemplate.MINIMAL_EXECUTIVE,
            com.example.domain.InvoiceTemplate.fromId("minimal_executive")
        )
    }

    @Test
    fun independentGstAndNonGstNumberingAndSmartRollback() {
        val profile = BusinessProfile(
            invoicePrefix = "INV",
            nextInvoiceNumber = 4L,
            nonGstPrefix = "BILL",
            nextNonGstInvoiceNumber = 2L
        )

        // Formatting is independent between GST (prefix-year-seq) and Non-GST (prefix-seq)
        val gstNext = InvoiceNumbering.formatGstNumber(profile.invoicePrefix, profile.nextInvoiceNumber, year = 2026)
        val nonGstNext = InvoiceNumbering.formatNonGstNumber(profile.nonGstPrefix, profile.nextNonGstInvoiceNumber)
        assertEquals("INV-2026-0004", gstNext)
        assertEquals("BILL-0002", nonGstNext)

        // Latest-in-series detection checks only the matching series
        val latestNonGst = Invoice(invoiceNumber = "BILL-0001", isNonGst = true)
        val olderNonGst = Invoice(invoiceNumber = "BILL-0000", isNonGst = true)
        assertTrue(InvoiceNumbering.isLatestInSeries(latestNonGst, profile))
        assertFalse(InvoiceNumbering.isLatestInSeries(olderNonGst, profile))

        // Rollback never drops below 1
        assertEquals(3L, InvoiceNumbering.rolledBackSequence(4L))
        assertEquals(1L, InvoiceNumbering.rolledBackSequence(1L))

        // VOID status is preserved even when dueDateMillis is in the past
        val voided = Invoice(
            invoiceNumber = "INV-2026-0003",
            status = InvoiceStatus.VOID.name,
            dueDateMillis = 1L
        )
        assertEquals(InvoiceStatus.VOID, voided.effectiveStatus(nowMillis = 999_999_999_999L))
    }
}
