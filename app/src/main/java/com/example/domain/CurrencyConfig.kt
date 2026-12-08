package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val displayName: String,
    val majorUnitSingular: String,
    val majorUnitPlural: String,
    val minorUnitSingular: String,
    val minorUnitPlural: String,
    val usesIndianGrouping: Boolean
)

object CurrencyCatalog {
    val supportedCurrencies: List<CurrencyInfo> = listOf(
        CurrencyInfo("INR", "₹", "Indian Rupee (INR)", "Rupee", "Rupees", "Paisa", "Paise", true),
        CurrencyInfo("USD", "$", "US Dollar (USD)", "Dollar", "Dollars", "Cent", "Cents", false),
        CurrencyInfo("EUR", "€", "Euro (EUR)", "Euro", "Euros", "Cent", "Cents", false),
        CurrencyInfo("GBP", "£", "British Pound (GBP)", "Pound", "Pounds", "Penny", "Pence", false),
        CurrencyInfo("AED", "AED ", "UAE Dirham (AED)", "Dirham", "Dirhams", "Fils", "Fils", false),
        CurrencyInfo("CAD", "C$", "Canadian Dollar (CAD)", "Dollar", "Dollars", "Cent", "Cents", false),
        CurrencyInfo("AUD", "A$", "Australian Dollar (AUD)", "Dollar", "Dollars", "Cent", "Cents", false),
        CurrencyInfo("SGD", "S$", "Singapore Dollar (SGD)", "Dollar", "Dollars", "Cent", "Cents", false)
    )

    fun byCode(code: String): CurrencyInfo =
        supportedCurrencies.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: supportedCurrencies.first()
}

object MoneyFormatter {

    fun round2(value: Double): Double =
        BigDecimal.valueOf(if (value.isFinite()) value else 0.0)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()

    /**
     * Formats numeric value without symbol (e.g., 27,494.00 or 1,25,000.00 for INR).
     */
    fun formatNumber(amount: Double, currencyCode: String = "INR", alwaysDecimals: Boolean = true): String {
        val info = CurrencyCatalog.byCode(currencyCode)
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val rounded = BigDecimal.valueOf(safeAmount).setScale(2, RoundingMode.HALF_UP)
        val negative = rounded.signum() < 0
        val absVal = rounded.abs()
        val whole = absVal.toLong()
        val frac = absVal.remainder(BigDecimal.ONE).movePointRight(2).toInt()

        val formattedWhole = if (info.usesIndianGrouping) {
            formatIndianWhole(whole)
        } else {
            val symbols = DecimalFormatSymbols(Locale.US)
            DecimalFormat("#,##0", symbols).format(whole)
        }

        val sign = if (negative) "-" else ""
        return if (alwaysDecimals || frac != 0) {
            "$sign$formattedWhole.${frac.toString().padStart(2, '0')}"
        } else {
            "$sign$formattedWhole"
        }
    }

    /**
     * Formats numeric value with currency symbol (e.g., ₹ 27,494.00).
     */
    fun formatCurrency(amount: Double, currencyCode: String = "INR"): String {
        val info = CurrencyCatalog.byCode(currencyCode)
        val formatted = formatNumber(amount, currencyCode, alwaysDecimals = true)
        return if (info.symbol.endsWith(" ")) {
            "${info.symbol}$formatted"
        } else {
            "${info.symbol} $formatted"
        }
    }

    /**
     * Compact table number formatting (matching sample PDF: 8000 or 8000.50).
     */
    fun formatTableValue(amount: Double): String {
        val rounded = round2(amount)
        return if (abs(rounded - rounded.toLong().toDouble()) < 0.001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }

    fun formatRate(rate: Double): String {
        val rounded = round2(rate)
        return if (abs(rounded - rounded.toLong().toDouble()) < 0.001) {
            "${rounded.toLong()}%"
        } else {
            "${String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')}%"
        }
    }

    private fun formatIndianWhole(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val remaining = str.substring(0, str.length - 3)
        val sb = StringBuilder()
        var rem = remaining
        while (rem.length > 2) {
            sb.insert(0, "," + rem.substring(rem.length - 2))
            rem = rem.substring(0, rem.length - 2)
        }
        sb.insert(0, rem)
        sb.append(",").append(lastThree)
        return sb.toString()
    }
}

/**
 * Deterministic Amount-to-Words converter supporting Indian numbering (Lakhs/Crores)
 * for INR and International numbering (Millions/Billions) for global currencies.
 */
object AmountInWordsConverter {

    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )

    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    fun toWords(amount: Double, currencyCode: String = "INR"): String {
        val info = CurrencyCatalog.byCode(currencyCode)
        val safeAmount = if (amount.isFinite() && amount >= 0.0) amount else 0.0
        val rounded = BigDecimal.valueOf(safeAmount).setScale(2, RoundingMode.HALF_UP)
        val whole = rounded.toLong()
        val fraction = rounded.remainder(BigDecimal.ONE).movePointRight(2).toInt()

        if (whole == 0L && fraction == 0) {
            return "${info.majorUnitPlural} Zero Only"
        }

        val majorWords = if (whole > 0L) {
            val numberWords = if (info.usesIndianGrouping) {
                convertIndian(whole)
            } else {
                convertInternational(whole)
            }
            val unit = if (whole == 1L) info.majorUnitSingular else info.majorUnitPlural
            if (info.code == "INR") "$unit $numberWords" else "$numberWords $unit"
        } else {
            ""
        }

        val minorWords = if (fraction > 0) {
            val fracWords = convertBelowThousand(fraction)
            val unit = if (fraction == 1) info.minorUnitSingular else info.minorUnitPlural
            "$fracWords $unit"
        } else {
            ""
        }

        return when {
            majorWords.isNotEmpty() && minorWords.isNotEmpty() -> "$majorWords and $minorWords Only"
            majorWords.isNotEmpty() -> "$majorWords Only"
            else -> "$minorWords Only"
        }
    }

    private fun convertIndian(number: Long): String {
        if (number == 0L) return "Zero"
        val parts = mutableListOf<String>()
        var n = number

        val crores = n / 10_000_000L
        n %= 10_000_000L
        if (crores > 0) {
            parts.add("${convertIndian(crores)} Crore")
        }

        val lakhs = (n / 100_000L).toInt()
        n %= 100_000L
        if (lakhs > 0) {
            parts.add("${convertBelowThousand(lakhs)} Lakh")
        }

        val thousands = (n / 1_000L).toInt()
        n %= 1_000L
        if (thousands > 0) {
            parts.add("${convertBelowThousand(thousands)} Thousand")
        }

        val remainder = n.toInt()
        if (remainder > 0) {
            parts.add(convertBelowThousand(remainder))
        }

        return parts.joinToString(" ")
    }

    private fun convertInternational(number: Long): String {
        if (number == 0L) return "Zero"
        val parts = mutableListOf<String>()
        var n = number

        val billions = (n / 1_000_000_000L).toInt()
        n %= 1_000_000_000L
        if (billions > 0) {
            parts.add("${convertBelowThousand(billions)} Billion")
        }

        val millions = (n / 1_000_000L).toInt()
        n %= 1_000_000L
        if (millions > 0) {
            parts.add("${convertBelowThousand(millions)} Million")
        }

        val thousands = (n / 1_000L).toInt()
        n %= 1_000L
        if (thousands > 0) {
            parts.add("${convertBelowThousand(thousands)} Thousand")
        }

        val remainder = n.toInt()
        if (remainder > 0) {
            parts.add(convertBelowThousand(remainder))
        }

        return parts.joinToString(" ")
    }

    private fun convertBelowThousand(number: Int): String {
        val parts = mutableListOf<String>()
        val hundreds = number / 100
        val rem = number % 100

        if (hundreds > 0) {
            parts.add("${ones[hundreds]} Hundred")
        }

        if (rem > 0) {
            if (rem < 20) {
                parts.add(ones[rem])
            } else {
                val tenWord = tens[rem / 10]
                val oneWord = ones[rem % 10]
                if (oneWord.isNotEmpty()) {
                    parts.add("$tenWord-$oneWord")
                } else {
                    parts.add(tenWord)
                }
            }
        }
        return parts.joinToString(" ")
    }
}

data class TaxCalculationResult(
    val subtotal: Double,
    val tax1Amount: Double,
    val tax2Amount: Double,
    val totalTax: Double,
    val grandTotal: Double,
    val amountInWords: String
)

object GstTaxCalculator {
    fun calculate(
        lineAmounts: List<Double>,
        tax1Rate: Double,
        tax2Rate: Double,
        useDualTax: Boolean,
        currencyCode: String
    ): TaxCalculationResult {
        val subtotal = MoneyFormatter.round2(lineAmounts.sum())
        val safeTax1Rate = tax1Rate.coerceIn(0.0, 100.0)
        val safeTax2Rate = if (useDualTax) tax2Rate.coerceIn(0.0, 100.0) else 0.0
        val tax1Amount = MoneyFormatter.round2(subtotal * (safeTax1Rate / 100.0))
        val tax2Amount = if (useDualTax) MoneyFormatter.round2(subtotal * (safeTax2Rate / 100.0)) else 0.0
        val totalTax = MoneyFormatter.round2(tax1Amount + tax2Amount)
        val grandTotal = MoneyFormatter.round2(subtotal + totalTax)
        val words = AmountInWordsConverter.toWords(grandTotal, currencyCode)
        return TaxCalculationResult(
            subtotal = subtotal,
            tax1Amount = tax1Amount,
            tax2Amount = tax2Amount,
            totalTax = totalTax,
            grandTotal = grandTotal,
            amountInWords = words
        )
    }
}
