package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.BusinessProfile
import com.example.data.Invoice
import com.example.data.InvoiceLineItem
import com.example.data.InvoiceStatus
import com.example.data.LocalBillingStore
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.data.WorkspaceAccessPolicy
import com.example.domain.InvoiceNumbering
import com.example.domain.PdfBillDocument
import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import com.example.viewmodel.BillingViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuotationFeatureTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUpDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDownDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun quotationNumberingIsIndependentFromGstAndNonGstInvoiceSeries() {
        val profile = BusinessProfile(
            invoicePrefix = "INV",
            nextInvoiceNumber = 12L,
            nonGstPrefix = "BILL",
            nextNonGstInvoiceNumber = 5L,
            quotationPrefix = "QTN",
            nextQuotationNumber = 3L
        )

        val nextQuote = InvoiceNumbering.formatQuotationNumber(
            prefix = profile.quotationPrefix,
            sequence = profile.nextQuotationNumber,
            year = 2026
        )
        assertEquals("QTN-2026-0003", nextQuote)
        assertEquals("INV-2026-0012", InvoiceNumbering.formatGstNumber(profile.invoicePrefix, profile.nextInvoiceNumber, year = 2026))
        assertEquals("BILL-0005", InvoiceNumbering.formatNonGstNumber(profile.nonGstPrefix, profile.nextNonGstInvoiceNumber))

        val issueCal = java.util.Calendar.getInstance().apply { set(2026, 5, 15) }
        assertTrue(
            InvoiceNumbering.isLatestQuotationInSeries(
                quotationNumber = "QTN-2026-0002",
                issueDateMillis = issueCal.timeInMillis,
                profile = profile
            )
        )
        assertFalse(
            InvoiceNumbering.isLatestQuotationInSeries(
                quotationNumber = "QTN-2026-0001",
                issueDateMillis = issueCal.timeInMillis,
                profile = profile
            )
        )
        assertEquals(2L, InvoiceNumbering.rolledBackSequence(profile.nextQuotationNumber))
    }

    @Test
    fun effectiveStatusMarksExpiredOnlyForOpenQuotesPastValidity() {
        val now = 2_000_000_000_000L
        val pastValidity = now - 86_400_000L
        val futureValidity = now + 86_400_000L

        assertEquals(
            QuotationStatus.EXPIRED,
            Quotation(status = QuotationStatus.DRAFT.name, validUntilMillis = pastValidity).effectiveStatus(now)
        )
        assertEquals(
            QuotationStatus.EXPIRED,
            Quotation(status = QuotationStatus.SENT.name, validUntilMillis = pastValidity).effectiveStatus(now)
        )
        assertEquals(
            QuotationStatus.SENT,
            Quotation(status = QuotationStatus.SENT.name, validUntilMillis = futureValidity).effectiveStatus(now)
        )
        assertEquals(
            QuotationStatus.ACCEPTED,
            Quotation(status = QuotationStatus.ACCEPTED.name, validUntilMillis = pastValidity).effectiveStatus(now)
        )
        assertEquals(
            QuotationStatus.DECLINED,
            Quotation(status = QuotationStatus.DECLINED.name, validUntilMillis = pastValidity).effectiveStatus(now)
        )
        assertEquals(
            QuotationStatus.CONVERTED,
            Quotation(status = QuotationStatus.CONVERTED.name, validUntilMillis = pastValidity).effectiveStatus(now)
        )
    }

    @Test
    fun localBillingStoreKeepsQuotationsSeparatedFromInvoicesAndSupportsConversion() = runBlocking {
        val tempDir = Files.createTempDirectory("quote_store_test").toFile()
        try {
            val wsId = "local_QUOTE_TEST"
            val store = LocalBillingStore(tempDir, wsId)

            val savedQuoteId = store.saveQuotation(
                wsId,
                Quotation(
                    quotationNumber = "QTN-2026-0001",
                    nonGst = false,
                    customerName = "Apex Interiors",
                    businessName = "MAS Craft",
                    items = listOf(InvoiceLineItem("Modular Desk", 2.0, 12000.0, 24000.0)),
                    subtotal = 24000.0,
                    tax1Label = "CGST",
                    tax1Rate = 9.0,
                    tax1Amount = 2160.0,
                    tax2Label = "SGST",
                    tax2Rate = 9.0,
                    tax2Amount = 2160.0,
                    useDualTax = true,
                    grandTotal = 28320.0,
                    notes = "Valid for 15 days"
                )
            ).getOrThrow()

            val snapBefore = store.getSnapshot()
            assertEquals(1, snapBefore.quotations.size)
            assertEquals(0, snapBefore.invoices.size)
            assertEquals("QTN-2026-0001", snapBefore.quotations.first().quotationNumber)

            store.markQuotationConverted(
                userId = wsId,
                quotationId = savedQuoteId,
                invoiceId = "inv_99",
                invoiceNumber = "INV-2026-0001"
            ).getOrThrow()

            val converted = store.getSnapshot().quotations.first()
            assertEquals(QuotationStatus.CONVERTED, converted.parsedStatus())
            assertEquals("inv_99", converted.convertedInvoiceId)
            assertEquals("INV-2026-0001", converted.convertedInvoiceNumber)

            store.deleteQuotation(wsId, savedQuoteId).getOrThrow()
            assertTrue(store.getSnapshot().quotations.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun portableBackupV2PreservesQuotationsAndDecodesLegacyV1WithoutQuotationsKey() {
        val bundle = PortableBackupBundle(
            exportedAtMillis = 1_765_000_000_000L,
            billingEmail = "quotes@acmecraft.example",
            profile = BusinessProfile(
                businessName = "Acme Craft Studio",
                quotationPrefix = "QTN",
                nextQuotationNumber = 7L
            ),
            quotations = listOf(
                Quotation(
                    id = "qtn_1",
                    quotationNumber = "QTN-2026-0006",
                    nonGst = true,
                    status = QuotationStatus.SENT.name,
                    customerName = "Metro Cafe",
                    businessName = "Acme Craft Studio",
                    items = listOf(InvoiceLineItem("Wood Counter", 1.0, 15000.0, 15000.0)),
                    subtotal = 15000.0,
                    grandTotal = 15000.0,
                    amountInWords = "Rupees Fifteen Thousand Only",
                    notes = "Delivery within 10 working days"
                )
            )
        )

        val encoded = PortableBackupManager.encodeBackupJson(bundle)
        val decoded = PortableBackupManager.decodeBackupJson(encoded).getOrThrow()
        assertEquals(PortableBackupBundle.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(7L, decoded.profile?.nextQuotationNumber)
        assertEquals(1, decoded.quotations.size)
        assertEquals("QTN-2026-0006", decoded.quotations.first().quotationNumber)
        assertTrue(decoded.quotations.first().nonGst)
        assertEquals("Delivery within 10 working days", decoded.quotations.first().notes)

        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "appName": "MAS BillCraft GST",
              "exportedAtMillis": 1765000000000,
              "customers": [],
              "invoices": [
                {
                  "id": "inv_v1",
                  "invoiceNumber": "INV-2025-0001",
                  "customerName": "Legacy Client",
                  "items": [{"description": "Design", "quantity": 1, "unitPrice": 1000, "amount": 1000}],
                  "subtotal": 1000,
                  "grandTotal": 1180
                }
              ],
              "taxPresets": [],
              "recurringSchedules": []
            }
        """.trimIndent()
        val legacyDecoded = PortableBackupManager.decodeBackupJson(legacyV1Json).getOrThrow()
        assertEquals(1, legacyDecoded.invoices.size)
        assertTrue(legacyDecoded.quotations.isEmpty())
    }

    @Test
    fun dashboardMetricsExcludeQuotationsAndConversionMarksSourceQuoteConverted() = runBlocking {
        val tempDir = Files.createTempDirectory("vm_quote_test").toFile()
        try {
            val wsId = "local_VM_TEST"
            val store = LocalBillingStore(tempDir, wsId)
            store.saveBusinessProfile(
                wsId,
                BusinessProfile(
                    businessName = "MAS Studio",
                    invoicePrefix = "INV",
                    nextInvoiceNumber = 1L,
                    quotationPrefix = "QTN",
                    nextQuotationNumber = 1L
                ),
                existsInCloud = false
            ).getOrThrow()

            val vm = BillingViewModel(store, wsId, WorkspaceAccessPolicy.localAccount("VM_TEST"))
            val collectorJob = launch { vm.workspaceState.collect {} }

            try {
                // Wait until workspaceState emits Success
                val initialState = (vm.workspaceState.first { it is UiState.Success } as UiState.Success).data
                assertEquals("QTN-${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}-0001", initialState.nextFormattedQuotationNumber())

                val quoteNum = initialState.nextFormattedQuotationNumber()
                val savedQuoteDeferred = CompletableDeferred<String>()
                vm.saveQuotation(
                    Quotation(
                        quotationNumber = quoteNum,
                        nonGst = false,
                        status = QuotationStatus.ACCEPTED.name,
                        customerName = "Skyline Developers",
                        businessName = "MAS Studio",
                        items = listOf(InvoiceLineItem("Office Chairs", 10.0, 5000.0, 50000.0)),
                        subtotal = 50000.0,
                        tax1Label = "CGST",
                        tax1Rate = 9.0,
                        tax1Amount = 4500.0,
                        tax2Label = "SGST",
                        tax2Rate = 9.0,
                        tax2Amount = 4500.0,
                        useDualTax = true,
                        grandTotal = 59000.0,
                        amountInWords = "Rupees Fifty-Nine Thousand Only"
                    )
                ) { savedQuoteDeferred.complete(it) }

                val savedQuoteId = savedQuoteDeferred.await()
                assertTrue(savedQuoteId.isNotBlank())
                val afterQuoteState = (vm.workspaceState.first {
                    it is UiState.Success && it.data.quotations.isNotEmpty() && it.data.profile.nextQuotationNumber == 2L
                } as UiState.Success).data

                // Critical separation invariant: Dashboard must show 0 invoices & 0 revenue from quotations alone
                val metricsBeforeConvert = vm.computeDashboardMetrics(afterQuoteState, "INR", 6)
                assertEquals(0, metricsBeforeConvert.totalInvoices)
                assertEquals(0.0, metricsBeforeConvert.totalRevenue, 0.001)
                assertEquals(0.0, metricsBeforeConvert.pendingAmount, 0.001)
                assertEquals(1L, afterQuoteState.profile.nextInvoiceNumber)
                assertEquals(2L, afterQuoteState.profile.nextQuotationNumber)

                // Convert quotation into an invoice via saveInvoice(..., sourceQuotationId)
                val nextInvNum = afterQuoteState.nextFormattedInvoiceNumber(isNonGst = false)
                val savedInvDeferred = CompletableDeferred<String>()
                vm.saveInvoice(
                    invoice = Invoice(
                        invoiceNumber = nextInvNum,
                        isNonGst = false,
                        status = InvoiceStatus.PENDING.name,
                        customerName = "Skyline Developers",
                        businessName = "MAS Studio",
                        items = listOf(InvoiceLineItem("Office Chairs", 10.0, 5000.0, 50000.0)),
                        subtotal = 50000.0,
                        tax1Label = "CGST",
                        tax1Rate = 9.0,
                        tax1Amount = 4500.0,
                        tax2Label = "SGST",
                        tax2Rate = 9.0,
                        tax2Amount = 4500.0,
                        useDualTax = true,
                        grandTotal = 59000.0,
                        amountInWords = "Rupees Fifty-Nine Thousand Only"
                    ),
                    sourceQuotationId = savedQuoteId
                ) { savedInvDeferred.complete(it) }

                val savedInvId = savedInvDeferred.await()
                assertTrue(savedInvId.isNotBlank())
                val finalState = (vm.workspaceState.first {
                    it is UiState.Success &&
                        it.data.invoices.size == 1 &&
                        it.data.quotations.firstOrNull()?.parsedStatus() == QuotationStatus.CONVERTED
                } as UiState.Success).data

                assertEquals(1, finalState.invoices.size)
                assertEquals(1, finalState.quotations.size)
                assertEquals(nextInvNum, finalState.quotations.first().convertedInvoiceNumber)
                assertEquals(savedInvId, finalState.quotations.first().convertedInvoiceId)

                val metricsAfterConvert = vm.computeDashboardMetrics(finalState, "INR", 6)
                assertEquals(1, metricsAfterConvert.totalInvoices)
                assertEquals(59000.0, metricsAfterConvert.totalRevenue, 0.001)
            } finally {
                collectorJob.cancel()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun quotationPdfDocumentMappingDifferentiatesGstNonGstAndInvoiceHeaders() {
        val gstQuote = Quotation(
            id = "q_gst_pdf",
            quotationNumber = "QTN-2026-0001",
            nonGst = false,
            issueDateMillis = 1_765_000_000_000L,
            validUntilMillis = 1_766_296_000_000L,
            customerName = "Bharat Logistics Pvt Ltd",
            customerRegisteredAddress = "Plot 12, Industrial Estate, Pune",
            customerGst = "27AABCB1234D1Z5",
            businessName = "MAS Craft Works",
            businessGst = "27AAAAA0000A1Z5",
            businessAddress = "Main Road, Mumbai",
            items = listOf(InvoiceLineItem("Heavy Steel Rack", 4.0, 4500.0, 18000.0)),
            subtotal = 18000.0,
            tax1Label = "CGST",
            tax1Rate = 9.0,
            tax1Amount = 1620.0,
            tax2Label = "SGST",
            tax2Rate = 9.0,
            tax2Amount = 1620.0,
            useDualTax = true,
            grandTotal = 21240.0,
            amountInWords = "Rupees Twenty-One Thousand Two Hundred Forty Only",
            notes = "Installation included"
        )
        val nonGstQuote = gstQuote.copy(
            id = "q_nongst_pdf",
            quotationNumber = "QTN-2026-0002",
            nonGst = true,
            tax1Rate = 0.0,
            tax1Amount = 0.0,
            tax2Rate = 0.0,
            tax2Amount = 0.0,
            useDualTax = false,
            grandTotal = 18000.0,
            amountInWords = "Rupees Eighteen Thousand Only"
        )

        val gstDoc = PdfBillDocument.fromQuotation(gstQuote)
        assertTrue(gstDoc.isQuotation)
        assertFalse(gstDoc.isNonGst)
        assertEquals("VALID UNTIL", gstDoc.secondaryDateLabel)
        assertEquals("QTN-2026-0001", gstDoc.documentNumber)
        assertEquals("Installation included", gstDoc.notes)
        assertEquals("Bharat Logistics Pvt Ltd", gstDoc.clientBlock.displayName)
        assertEquals(21240.0, gstDoc.grandTotal, 0.001)

        val nonGstDoc = PdfBillDocument.fromQuotation(nonGstQuote)
        assertTrue(nonGstDoc.isQuotation)
        assertTrue(nonGstDoc.isNonGst)
        assertEquals("VALID UNTIL", nonGstDoc.secondaryDateLabel)
        assertEquals("QTN-2026-0002", nonGstDoc.documentNumber)
        assertEquals(18000.0, nonGstDoc.grandTotal, 0.001)

        val invDoc = PdfBillDocument.fromInvoice(
            Invoice(
                invoiceNumber = "INV-2026-0001",
                customerName = "Bharat Logistics Pvt Ltd",
                grandTotal = 21240.0
            )
        )
        assertFalse(invDoc.isQuotation)
        assertEquals("DUE DATE", invDoc.secondaryDateLabel)
    }
}
