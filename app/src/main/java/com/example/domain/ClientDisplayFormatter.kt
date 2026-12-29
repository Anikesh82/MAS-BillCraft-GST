package com.example.domain

import com.example.data.Invoice
import java.util.Locale

data class FormattedClientBlock(
    val displayName: String,
    val registeredAddress: String,
    val distinctShippingAddress: String?,
    val pan: String,
    val gst: String,
    val phone: String,
    val email: String
)

/**
 * Normalizes and deduplicates client identity & address fields prior to PDF rendering
 * or preview display so client names, labels, and identical registered/shipping
 * addresses are never printed twice.
 */
object ClientDisplayFormatter {

    private val accountLabelRegex = Regex(
        "^(?:ref\\s*to|account\\s*name|client\\s*name|billed\\s*to|bill\\s*to|customer\\s*name)\\s*[:\\-–—]+\\s*",
        RegexOption.IGNORE_CASE
    )
    private val regLabelRegex = Regex(
        "^(?:registered\\s*address|reg\\.?\\s*address|billing\\s*address|address)\\s*[:\\-–—]+\\s*",
        RegexOption.IGNORE_CASE
    )
    private val shipLabelRegex = Regex(
        "^(?:shipping\\s*address|ship\\s*to|delivery\\s*address|address)\\s*[:\\-–—]+\\s*",
        RegexOption.IGNORE_CASE
    )
    private val panLabelRegex = Regex(
        "^(?:pan\\s*(?:no\\.?)?)\\s*[:\\-–—]+\\s*",
        RegexOption.IGNORE_CASE
    )
    private val gstLabelRegex = Regex(
        "^(?:g\\.?s\\.?t\\.?\\s*(?:in|no\\.?)?)\\s*[:\\-–—]+\\s*",
        RegexOption.IGNORE_CASE
    )

    fun format(invoice: Invoice): FormattedClientBlock = formatFields(
        customerName = invoice.customerName,
        customerRegisteredAddress = invoice.customerRegisteredAddress,
        customerShippingAddress = invoice.customerShippingAddress,
        customerPan = invoice.customerPan,
        customerGst = invoice.customerGst,
        customerPhone = invoice.customerPhone,
        customerEmail = invoice.customerEmail
    )

    fun format(quotation: com.example.data.Quotation): FormattedClientBlock = formatFields(
        customerName = quotation.customerName,
        customerRegisteredAddress = quotation.customerRegisteredAddress,
        customerShippingAddress = quotation.customerShippingAddress,
        customerPan = quotation.customerPan,
        customerGst = quotation.customerGst,
        customerPhone = quotation.customerPhone,
        customerEmail = quotation.customerEmail
    )

    private fun formatFields(
        customerName: String,
        customerRegisteredAddress: String,
        customerShippingAddress: String,
        customerPan: String,
        customerGst: String,
        customerPhone: String,
        customerEmail: String
    ): FormattedClientBlock {
        val displayName = cleanAccountName(customerName)
        val registered = cleanAddress(
            raw = customerRegisteredAddress,
            labelRegex = regLabelRegex,
            clientName = displayName
        )
        val distinctShipping = distinctShippingAddress(
            registeredRaw = registered,
            shippingRaw = customerShippingAddress,
            clientName = displayName
        )
        val pan = stripLeadingLabels(customerPan, panLabelRegex).uppercase(Locale.ENGLISH)
        val gst = stripLeadingLabels(customerGst, gstLabelRegex).uppercase(Locale.ENGLISH)
        return FormattedClientBlock(
            displayName = displayName,
            registeredAddress = registered,
            distinctShippingAddress = distinctShipping,
            pan = pan,
            gst = gst,
            phone = collapseSpaces(customerPhone),
            email = collapseSpaces(customerEmail)
        )
    }

    fun cleanAccountName(raw: String): String {
        val stripped = stripLeadingLabels(raw, accountLabelRegex)
        return collapseSpaces(stripped)
    }

    fun cleanRegisteredAddress(raw: String, clientName: String = ""): String =
        cleanAddress(raw, regLabelRegex, cleanAccountName(clientName))

    fun cleanShippingAddress(raw: String, clientName: String = ""): String =
        cleanAddress(raw, shipLabelRegex, cleanAccountName(clientName))

    fun distinctShippingAddress(
        registeredRaw: String,
        shippingRaw: String,
        clientName: String = ""
    ): String? {
        val cleanedName = cleanAccountName(clientName)
        val reg = cleanAddress(registeredRaw, regLabelRegex, cleanedName)
        val ship = cleanAddress(shippingRaw, shipLabelRegex, cleanedName)
        if (ship.isBlank()) return null
        if (reg.isNotBlank() && addressesMatch(reg, ship)) return null
        return ship
    }

    fun addressesMatch(first: String, second: String): Boolean {
        val n1 = normalizeForComparison(cleanAddress(first, regLabelRegex, ""))
        val n2 = normalizeForComparison(cleanAddress(second, shipLabelRegex, ""))
        return n1.isNotEmpty() && n1 == n2
    }

    private fun cleanAddress(raw: String, labelRegex: Regex, clientName: String): String {
        if (raw.isBlank()) return ""
        val normalizedNewlines = raw.replace("\r\n", "\n").replace('\r', '\n')
        var lines = normalizedNewlines
            .split('\n')
            .map { collapseSpaces(it) }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) return ""

        // Strip accidental label prefixes on the first line (and re-split if needed)
        val firstCleaned = stripLeadingLabels(lines.first(), labelRegex)
        lines = if (firstCleaned.isEmpty()) {
            lines.drop(1)
        } else {
            listOf(firstCleaned) + lines.drop(1)
        }
        if (lines.isEmpty()) return ""

        // Strip duplicate leading client name line or delimited prefix
        if (clientName.isNotBlank()) {
            val normClient = normalizeForComparison(clientName)
            val firstLineBare = lines.first().trimEnd(',', ';', '-', '–', '—', ':').trim()
            if (normalizeForComparison(firstLineBare) == normClient) {
                lines = lines.drop(1)
            } else {
                val escapedName = Regex.escape(clientName)
                val prefixPattern = Regex(
                    "^$escapedName\\s*[,;:\\-–—]+\\s*",
                    RegexOption.IGNORE_CASE
                )
                val strippedPrefix = lines.first().replaceFirst(prefixPattern, "").trim()
                if (strippedPrefix != lines.first()) {
                    lines = if (strippedPrefix.isEmpty()) {
                        lines.drop(1)
                    } else {
                        listOf(strippedPrefix) + lines.drop(1)
                    }
                }
            }
        }

        if (lines.isEmpty()) return ""

        // Re-apply label stripping in case a label followed the client name line
        val afterNameFirst = stripLeadingLabels(lines.first(), labelRegex)
        lines = if (afterNameFirst.isEmpty()) {
            lines.drop(1)
        } else {
            listOf(afterNameFirst) + lines.drop(1)
        }
        if (lines.isEmpty()) return ""

        val cleanedLines = lines.mapIndexed { idx, line ->
            if (idx < lines.lastIndex) line.trimEnd(',').trim() else line.trim()
        }.filter { it.isNotEmpty() }

        return collapseSpaces(cleanedLines.joinToString(", "))
    }

    private fun stripLeadingLabels(raw: String, regex: Regex): String {
        var current = collapseSpaces(raw)
        repeat(2) {
            val next = current.replaceFirst(regex, "").trim()
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun collapseSpaces(input: String): String =
        input.trim().replace(Regex("[ \\t\\u00A0]+"), " ")

    private fun normalizeForComparison(input: String): String =
        input.lowercase(Locale.ENGLISH)
            .replace(Regex("[\\p{P}\\p{Z}\\s\\r\\n]+"), "")
}
