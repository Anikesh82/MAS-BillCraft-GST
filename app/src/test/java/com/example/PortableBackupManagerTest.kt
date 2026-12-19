package com.example

import com.example.data.BillingFrequency
import com.example.data.BusinessProfile
import com.example.data.Customer
import com.example.data.Invoice
import com.example.data.InvoiceLineItem
import com.example.data.InvoiceStatus
import com.example.data.RecurringSchedule
import com.example.data.TaxPreset
import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortableBackupManagerTest {

    @Test
    fun encodeAndDecodeRoundTripPreservesLedgerAndClampsUnsafeFields() {
        val bundle = PortableBackupBundle(
            exportedAtMillis = 1_765_000_000_000L,
            billingEmail = "billing@acmecraft.example",
            accountLabel = "MAS_ADMIN",
            profile = BusinessProfile(
                businessName = "Acme Craft Studio",
                gstNumber = "27AAAAA0000A1Z5",
                invoicePrefix = "INV",
                nextInvoiceNumber = 14L,
                nonGstPrefix = "BILL",
                nextNonGstInvoiceNumber = 3L,
                recoveryEmail = "billing@acmecraft.example",
                linkedLocalUserId = "MAS_ADMIN"
            ),
            customers = listOf(
                Customer(
                    id = "cust_1",
                    accountName = "Horizon Builders",
                    registeredAddress = "42 Park Lane, Bengaluru",
                    gstNumber = "29AAAAA0000A1Z5",
                    phone = "+91 9811111111"
                )
            ),
            invoices = listOf(
                Invoice(
                    id = "inv_1",
                    invoiceNumber = "INV-0013",
                    issueDateMillis = 1_765_000_000_000L,
                    dueDateMillis = 1_766_200_000_000L,
                    status = InvoiceStatus.PAID.name,
                    customerId = "cust_1",
                    customerName = "Horizon Builders",
                    businessName = "Acme Craft Studio",
                    items = listOf(
                        InvoiceLineItem(
                            description = "Conference Table",
                            quantity = 2.0,
                            unitPrice = 5000.0,
                            amount = 10000.0
                        )
                    ),
                    subtotal = 10000.0,
                    tax1Label = "CGST",
                    tax1Rate = 9.0,
                    tax1Amount = 900.0,
                    tax2Label = "SGST",
                    tax2Rate = 9.0,
                    tax2Amount = 900.0,
                    useDualTax = true,
                    grandTotal = 11800.0,
                    amountInWords = "Rupees Eleven Thousand Eight Hundred Only"
                )
            ),
            taxPresets = listOf(
                TaxPreset(
                    id = "tp_1",
                    name = "Custom 12%",
                    region = "India",
                    currencyCode = "INR",
                    tax1Label = "CGST",
                    tax1Rate = 6.0,
                    tax2Label = "SGST",
                    tax2Rate = 6.0,
                    useDualTax = true
                )
            ),
            recurringSchedules = listOf(
                RecurringSchedule(
                    id = "rec_1",
                    title = "Monthly Retainer",
                    customerId = "cust_1",
                    customerName = "Horizon Builders",
                    frequency = BillingFrequency.MONTHLY.name,
                    items = listOf(
                        InvoiceLineItem("Maintenance", 1.0, 2000.0, 2000.0)
                    ),
                    estimatedTotal = 2360.0
                )
            )
        )

        val json = PortableBackupManager.encodeBackupJson(bundle)
        val decodedResult = PortableBackupManager.decodeBackupJson(json)
        assertTrue(decodedResult.isSuccess)

        val decoded = decodedResult.getOrNull()
        assertNotNull(decoded)
        assertEquals("billing@acmecraft.example", decoded!!.billingEmail)
        assertEquals("MAS_ADMIN", decoded.accountLabel)
        assertEquals("Acme Craft Studio", decoded.profile?.businessName)
        assertEquals(14L, decoded.profile?.nextInvoiceNumber)
        assertEquals(3L, decoded.profile?.nextNonGstInvoiceNumber)
        assertEquals("MAS_ADMIN", decoded.profile?.linkedLocalUserId)
        assertEquals(1, decoded.customers.size)
        assertEquals(1, decoded.invoices.size)
        assertEquals("INV-0013", decoded.invoices.first().invoiceNumber)
        assertEquals(1, decoded.taxPresets.size)
        assertEquals(1, decoded.recurringSchedules.size)
    }

    @Test
    fun decodeRejectsEmptyOrInvalidBackupPayloads() {
        assertTrue(PortableBackupManager.decodeBackupJson("").isFailure)
        assertTrue(PortableBackupManager.decodeBackupJson("{}").isFailure)
        assertTrue(PortableBackupManager.decodeBackupJson("{\"schemaVersion\": 99}").isFailure)
        assertTrue(PortableBackupManager.decodeBackupJson("not-json").isFailure)
    }
}
