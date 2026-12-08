package com.example.domain

/**
 * Strict input validators and privacy-safe placeholder hints for Indian GSTIN, PAN,
 * email, phone, and billing numeric bounds.
 */
object ValidationUtils {

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")
    private val PAN_REGEX = Regex("^[A-Z]{5}[0-9]{4}[A-Z]{1}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE_REGEX = Regex("^[+]?[0-9\\s\\-()]{7,18}$")

    object Placeholders {
        const val BUSINESS_NAME = "e.g., Your Studio Interiors Pvt. Ltd."
        const val GSTIN = "e.g., 27AAAAA0000A1Z5 (15-char GSTIN)"
        const val PAN = "e.g., AAAAA0000A (10-char PAN)"
        const val ADDRESS = "e.g., 100 Business Park, New Delhi - 110001"
        const val SHIPPING_ADDRESS = "e.g., Project Site / Delivery Address"
        const val EMAIL = "e.g., billing@yourbusiness.com"
        const val PHONE = "e.g., +91 98XXXXXXXX"
        const val INVOICE_PREFIX = "e.g., INV or MAS"
        const val CLIENT_NAME = "e.g., Apex Constructions Pvt. Ltd."
    }

    private val indianStateCodes = mapOf(
        "01" to "Jammu & Kashmir", "02" to "Himachal Pradesh", "03" to "Punjab",
        "04" to "Chandigarh", "05" to "Uttarakhand", "06" to "Haryana",
        "07" to "Delhi", "08" to "Rajasthan", "09" to "Uttar Pradesh",
        "10" to "Bihar", "11" to "Sikkim", "12" to "Arunachal Pradesh",
        "13" to "Nagaland", "14" to "Manipur", "15" to "Mizoram",
        "16" to "Tripura", "17" to "Meghalaya", "18" to "Assam",
        "19" to "West Bengal", "20" to "Jharkhand", "21" to "Odisha",
        "22" to "Chhattisgarh", "23" to "Madhya Pradesh", "24" to "Gujarat",
        "27" to "Maharashtra", "29" to "Karnataka", "30" to "Goa",
        "32" to "Kerala", "33" to "Tamil Nadu", "36" to "Telangana",
        "37" to "Andhra Pradesh"
    )

    fun validateGstin(value: String, required: Boolean = false): String? {
        val trimmed = value.trim().uppercase()
        if (trimmed.isEmpty()) {
            return if (required) "GSTIN is required" else null
        }
        if (trimmed.length != 15) {
            return "GSTIN must be 15 characters (e.g., 27AAAAA0000A1Z5)"
        }
        if (!GSTIN_REGEX.matches(trimmed)) {
            return "Invalid GSTIN format (2-digit state + 10-char PAN + 1Z + check digit)"
        }
        return null
    }

    fun stateNameFromGstin(gstin: String): String? {
        val trimmed = gstin.trim()
        if (trimmed.length < 2) return null
        return indianStateCodes[trimmed.substring(0, 2)]
    }

    fun validatePan(value: String, required: Boolean = false): String? {
        val trimmed = value.trim().uppercase()
        if (trimmed.isEmpty()) {
            return if (required) "PAN is required" else null
        }
        if (!PAN_REGEX.matches(trimmed)) {
            return "PAN must be 10 characters (e.g., AAAAA0000A)"
        }
        return null
    }

    fun validateEmail(value: String, required: Boolean = false): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return if (required) "Email address is required" else null
        }
        if (trimmed.length > 120 || !EMAIL_REGEX.matches(trimmed)) {
            return "Enter a valid email address"
        }
        return null
    }

    fun validatePhone(value: String, required: Boolean = false): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return if (required) "Phone number is required" else null
        }
        val digits = trimmed.count { it.isDigit() }
        if (digits < 7 || digits > 15 || !PHONE_REGEX.matches(trimmed)) {
            return "Enter a valid phone number (7–15 digits)"
        }
        return null
    }

    fun validateRequiredText(value: String, label: String, maxLen: Int = 140): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return "$label is required"
        if (trimmed.length > maxLen) return "$label must be at most $maxLen characters"
        return null
    }

    fun validateTaxRate(raw: String): String? {
        val parsed = raw.trim().toDoubleOrNull()
            ?: return "Enter a valid percentage (0–100)"
        if (parsed < 0.0 || parsed > 100.0) return "Rate must be between 0% and 100%"
        return null
    }
}
