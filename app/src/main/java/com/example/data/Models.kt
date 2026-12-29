package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class InvoiceStatus {
    PENDING,
    PAID,
    OVERDUE,
    VOID;

    companion object {
        fun fromRaw(raw: String?): InvoiceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class QuotationStatus {
    DRAFT,
    SENT,
    ACCEPTED,
    DECLINED,
    CONVERTED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): QuotationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class BillingFrequency(val displayName: String, val daysApprox: Int) {
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30),
    QUARTERLY("Quarterly", 90),
    YEARLY("Yearly", 365);

    companion object {
        fun fromRaw(raw: String?): BillingFrequency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MONTHLY
    }
}

object DefaultBillingConfig {
    val defaultTerms: List<String> = listOf(
        "All goods and services are non-returnable and non-refundable.",
        "Payment must be made within 15 days from the invoice date; delay may attract interest as per agreement.",
        "Ownership of materials remains with the company until full payment is received.",
        "Any change or additional work beyond the agreed scope will be charged separately.",
        "All disputes are subject to the exclusive jurisdiction of local courts."
    )

    val defaultQuotationTerms: List<String> = listOf(
        "This quotation is valid up to the Valid Until date mentioned above.",
        "GST / taxes are charged as applicable and shown in the tax breakdown.",
        "Delivery timeline and execution begin upon formal confirmation or advance payment.",
        "Any additional work or specification changes beyond this quote will be billed separately.",
        "Prices are subject to revision if order quantities change materially."
    )

    val builtInTaxPresets: List<TaxPreset> = listOf(
        TaxPreset(
            id = "builtin_in_18",
            name = "India Standard GST (18%)",
            region = "India — Local",
            currencyCode = "INR",
            tax1Label = "CGST",
            tax1Rate = 9.0,
            tax2Label = "SGST",
            tax2Rate = 9.0,
            useDualTax = true
        ),
        TaxPreset(
            id = "builtin_in_12",
            name = "India Mid-Tier GST (12%)",
            region = "India — Local",
            currencyCode = "INR",
            tax1Label = "CGST",
            tax1Rate = 6.0,
            tax2Label = "SGST",
            tax2Rate = 6.0,
            useDualTax = true
        ),
        TaxPreset(
            id = "builtin_in_5",
            name = "India Essential GST (5%)",
            region = "India — Local",
            currencyCode = "INR",
            tax1Label = "CGST",
            tax1Rate = 2.5,
            tax2Label = "SGST",
            tax2Rate = 2.5,
            useDualTax = true
        ),
        TaxPreset(
            id = "builtin_in_28",
            name = "India Luxury GST (28%)",
            region = "India — Local",
            currencyCode = "INR",
            tax1Label = "CGST",
            tax1Rate = 14.0,
            tax2Label = "SGST",
            tax2Rate = 14.0,
            useDualTax = true
        ),
        TaxPreset(
            id = "builtin_in_igst_18",
            name = "India Interstate IGST (18%)",
            region = "India — Interstate",
            currencyCode = "INR",
            tax1Label = "IGST",
            tax1Rate = 18.0,
            tax2Label = "",
            tax2Rate = 0.0,
            useDualTax = false
        ),
        TaxPreset(
            id = "builtin_uae_vat_5",
            name = "UAE Standard VAT (5%)",
            region = "United Arab Emirates",
            currencyCode = "AED",
            tax1Label = "VAT",
            tax1Rate = 5.0,
            tax2Label = "",
            tax2Rate = 0.0,
            useDualTax = false
        ),
        TaxPreset(
            id = "builtin_uk_vat_20",
            name = "UK Standard VAT (20%)",
            region = "United Kingdom",
            currencyCode = "GBP",
            tax1Label = "VAT",
            tax1Rate = 20.0,
            tax2Label = "",
            tax2Rate = 0.0,
            useDualTax = false
        ),
        TaxPreset(
            id = "builtin_zero_export",
            name = "Export / Zero-Rated (0%)",
            region = "International",
            currencyCode = "USD",
            tax1Label = "Tax",
            tax1Rate = 0.0,
            tax2Label = "",
            tax2Rate = 0.0,
            useDualTax = false
        )
    )
}

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "business",
    val userId: String = "",
    val businessName: String = "",
    val gstNumber: String = "",
    val address: String = "",
    val email: String = "",
    val phonePrimary: String = "",
    val phoneSecondary: String = "",
    val supportPhone: String = "",
    val supportEmail: String = "",
    val invoicePrefix: String = "INV",
    val nextInvoiceNumber: Long = 1L,
    val nonGstPrefix: String = "BILL",
    val nextNonGstInvoiceNumber: Long = 1L,
    val quotationPrefix: String = "QTN",
    val nextQuotationNumber: Long = 1L,
    val defaultCurrency: String = "INR",
    val defaultTax1Label: String = "CGST",
    val defaultTax1Rate: Double = 9.0,
    val defaultTax2Label: String = "SGST",
    val defaultTax2Rate: Double = 9.0,
    val useDualTax: Boolean = true,
    val terms: List<String> = DefaultBillingConfig.defaultTerms,
    val signatoryLabel: String = "Authorised Signature",
    val logoBase64: String = "",
    val watermarkEnabled: Boolean = true,
    val recurringRemindersEnabled: Boolean = true,
    val recoveryEmail: String = "",
    val linkedLocalUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formattedPhones(): String =
        listOf(phonePrimary.trim(), phoneSecondary.trim())
            .filter { it.isNotEmpty() }
            .joinToString(", ")

    fun configured(): Boolean = businessName.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountName: String = "",
    val registeredAddress: String = "",
    val shippingAddress: String = "",
    val panNumber: String = "",
    val gstNumber: String = "",
    val phone: String = "",
    val email: String = "",
    val preferredCurrency: String = "INR",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InvoiceLineItem(
    val description: String = "",
    val quantity: Double = 1.0,
    val unitPrice: Double = 0.0,
    val amount: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "description" to description.trim().take(200),
        "quantity" to quantity,
        "unitPrice" to unitPrice,
        "amount" to amount
    )

    companion object {
        fun fromMap(map: Map<*, *>): InvoiceLineItem {
            val desc = (map["description"] as? String).orEmpty()
            val qty = (map["quantity"] as? Number)?.toDouble() ?: 1.0
            val price = (map["unitPrice"] as? Number)?.toDouble() ?: 0.0
            val amt = (map["amount"] as? Number)?.toDouble() ?: (qty * price)
            return InvoiceLineItem(desc, qty, price, amt)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNumber: String = "",
    val issueDateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long = System.currentTimeMillis() + 15L * 24 * 60 * 60 * 1000,
    val status: String = InvoiceStatus.PENDING.name,
    val currencyCode: String = "INR",
    val customerId: String = "",
    val customerName: String = "",
    val customerRegisteredAddress: String = "",
    val customerShippingAddress: String = "",
    val customerPan: String = "",
    val customerGst: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val businessName: String = "",
    val businessGst: String = "",
    val businessAddress: String = "",
    val businessEmail: String = "",
    val businessPhones: String = "",
    val supportPhone: String = "",
    val supportEmail: String = "",
    val signatoryLabel: String = "Authorised Signature",
    val items: List<InvoiceLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val tax1Label: String = "CGST",
    val tax1Rate: Double = 9.0,
    val tax1Amount: Double = 0.0,
    val tax2Label: String = "SGST",
    val tax2Rate: Double = 9.0,
    val tax2Amount: Double = 0.0,
    val useDualTax: Boolean = true,
    val isNonGst: Boolean = false,
    val grandTotal: Double = 0.0,
    val amountInWords: String = "",
    val terms: List<String> = DefaultBillingConfig.defaultTerms,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): InvoiceStatus = InvoiceStatus.fromRaw(status)

    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): InvoiceStatus {
        val raw = parsedStatus()
        if (raw == InvoiceStatus.PAID || raw == InvoiceStatus.VOID) return raw
        return if (dueDateMillis in 1 until nowMillis) InvoiceStatus.OVERDUE else raw
    }
}

@Keep
@IgnoreExtraProperties
data class Quotation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val quotationNumber: String = "",
    val issueDateMillis: Long = System.currentTimeMillis(),
    val validUntilMillis: Long = System.currentTimeMillis() + 15L * 24 * 60 * 60 * 1000,
    val status: String = QuotationStatus.DRAFT.name,
    val currencyCode: String = "INR",
    val customerId: String = "",
    val customerName: String = "",
    val customerRegisteredAddress: String = "",
    val customerShippingAddress: String = "",
    val customerPan: String = "",
    val customerGst: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val businessName: String = "",
    val businessGst: String = "",
    val businessAddress: String = "",
    val businessEmail: String = "",
    val businessPhones: String = "",
    val supportPhone: String = "",
    val supportEmail: String = "",
    val signatoryLabel: String = "Authorised Signature",
    val items: List<InvoiceLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val tax1Label: String = "CGST",
    val tax1Rate: Double = 9.0,
    val tax1Amount: Double = 0.0,
    val tax2Label: String = "SGST",
    val tax2Rate: Double = 9.0,
    val tax2Amount: Double = 0.0,
    val useDualTax: Boolean = true,
    val nonGst: Boolean = false,
    val grandTotal: Double = 0.0,
    val amountInWords: String = "",
    val terms: List<String> = DefaultBillingConfig.defaultQuotationTerms,
    val notes: String = "",
    val convertedInvoiceId: String = "",
    val convertedInvoiceNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): QuotationStatus = QuotationStatus.fromRaw(status)

    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): QuotationStatus {
        val raw = parsedStatus()
        if (raw == QuotationStatus.ACCEPTED || raw == QuotationStatus.DECLINED || raw == QuotationStatus.CONVERTED) {
            return raw
        }
        return if (validUntilMillis in 1 until nowMillis) QuotationStatus.EXPIRED else raw
    }
}

@Keep
@IgnoreExtraProperties
data class TaxPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val region: String = "",
    val currencyCode: String = "INR",
    val tax1Label: String = "CGST",
    val tax1Rate: Double = 9.0,
    val tax2Label: String = "SGST",
    val tax2Rate: Double = 9.0,
    val useDualTax: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RecurringSchedule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val currencyCode: String = "INR",
    val frequency: String = BillingFrequency.MONTHLY.name,
    val nextDueDateMillis: Long = System.currentTimeMillis(),
    val lastGeneratedDateMillis: Long = 0L,
    val active: Boolean = true,
    val items: List<InvoiceLineItem> = emptyList(),
    val tax1Label: String = "CGST",
    val tax1Rate: Double = 9.0,
    val tax2Label: String = "SGST",
    val tax2Rate: Double = 9.0,
    val useDualTax: Boolean = true,
    val estimatedTotal: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedFrequency(): BillingFrequency = BillingFrequency.fromRaw(frequency)
}

data class SyncMetadata(
    val fromCache: Boolean = false,
    val pendingWrites: Boolean = false,
    val isLocalOnly: Boolean = false
)
