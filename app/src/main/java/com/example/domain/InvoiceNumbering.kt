package com.example.domain

import com.example.data.BusinessProfile
import com.example.data.Invoice
import java.util.Calendar

/**
 * Dual-series sequential invoice numbering helper.
 *
 * Regular GST invoices use `<GST_PREFIX>-<YEAR>-<0001>` (e.g., `INV-2026-0001`).
 * Non-GST (tax-free) bills use an independent counter and pattern `<NONGST_PREFIX>-<0001>`
 * (e.g., `BILL-0001`) so tax-free bills never disrupt official GST numbering.
 */
object InvoiceNumbering {

    fun formatGstNumber(prefix: String, sequence: Long, year: Int = currentYear()): String {
        val cleanPrefix = prefix.trim().ifBlank { "INV" }.uppercase()
        val padded = sequence.coerceAtLeast(1L).toString().padStart(4, '0')
        return "$cleanPrefix-$year-$padded"
    }

    fun formatNonGstNumber(prefix: String, sequence: Long): String {
        val cleanPrefix = prefix.trim().ifBlank { "BILL" }.uppercase()
        val padded = sequence.coerceAtLeast(1L).toString().padStart(4, '0')
        return "$cleanPrefix-$padded"
    }

    fun nextFormattedNumber(
        profile: BusinessProfile,
        isNonGst: Boolean,
        year: Int = currentYear()
    ): String = if (isNonGst) {
        formatNonGstNumber(profile.nonGstPrefix, profile.nextNonGstInvoiceNumber)
    } else {
        formatGstNumber(profile.invoicePrefix, profile.nextInvoiceNumber, year)
    }

    /**
     * Returns true only when [invoice] matches the exact last-issued number in its
     * respective series (`currentNext - 1`). Older bills return false so rolling back
     * cannot create duplicate numbers.
     */
    fun isLatestInSeries(
        invoice: Invoice,
        profile: BusinessProfile,
        nowYear: Int = currentYear()
    ): Boolean {
        val currentNext = if (invoice.isNonGst) {
            profile.nextNonGstInvoiceNumber
        } else {
            profile.nextInvoiceNumber
        }
        if (currentNext <= 1L) return false
        val previousSeq = currentNext - 1L
        val trimmedNumber = invoice.invoiceNumber.trim()
        return if (invoice.isNonGst) {
            trimmedNumber.equals(formatNonGstNumber(profile.nonGstPrefix, previousSeq), ignoreCase = true)
        } else {
            val issueYear = yearFromMillis(invoice.issueDateMillis)
            trimmedNumber.equals(formatGstNumber(profile.invoicePrefix, previousSeq, issueYear), ignoreCase = true) ||
                trimmedNumber.equals(formatGstNumber(profile.invoicePrefix, previousSeq, nowYear), ignoreCase = true)
        }
    }

    fun formatQuotationNumber(prefix: String, sequence: Long, year: Int = currentYear()): String {
        val cleanPrefix = prefix.trim().ifBlank { "QTN" }.uppercase()
        val padded = sequence.coerceAtLeast(1L).toString().padStart(4, '0')
        return "$cleanPrefix-$year-$padded"
    }

    fun nextFormattedQuotationNumber(
        profile: BusinessProfile,
        year: Int = currentYear()
    ): String = formatQuotationNumber(profile.quotationPrefix, profile.nextQuotationNumber, year)

    fun isLatestQuotationInSeries(
        quotationNumber: String,
        issueDateMillis: Long,
        profile: BusinessProfile,
        nowYear: Int = currentYear()
    ): Boolean {
        val currentNext = profile.nextQuotationNumber
        if (currentNext <= 1L) return false
        val previousSeq = currentNext - 1L
        val trimmedNumber = quotationNumber.trim()
        val issueYear = yearFromMillis(issueDateMillis)
        return trimmedNumber.equals(formatQuotationNumber(profile.quotationPrefix, previousSeq, issueYear), ignoreCase = true) ||
            trimmedNumber.equals(formatQuotationNumber(profile.quotationPrefix, previousSeq, nowYear), ignoreCase = true)
    }

    fun rolledBackSequence(currentNext: Long): Long = (currentNext - 1L).coerceAtLeast(1L)

    private fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    private fun yearFromMillis(millis: Long): Int {
        if (millis <= 0L) return currentYear()
        return Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
    }
}
