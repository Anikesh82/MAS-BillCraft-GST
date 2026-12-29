package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.BillingDataSource
import com.example.data.BillingFrequency
import com.example.data.BusinessProfile
import com.example.data.Customer
import com.example.data.DefaultBillingConfig
import com.example.data.Invoice
import com.example.data.InvoiceLineItem
import com.example.data.InvoiceStatus
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.data.RecurringSchedule
import com.example.data.TaxPreset
import com.example.viewmodel.BillingWorkspaceState
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PortableBackupBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val billingEmail: String = "",
    val accountLabel: String = "",
    val profile: BusinessProfile? = null,
    val customers: List<Customer> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val quotations: List<Quotation> = emptyList(),
    val taxPresets: List<TaxPreset> = emptyList(),
    val recurringSchedules: List<RecurringSchedule> = emptyList()
) {
    val totalRecords: Int
        get() = (if (profile?.configured() == true) 1 else 0) +
            customers.size + invoices.size + quotations.size + taxPresets.size + recurringSchedules.size

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

data class PortableRestoreResult(
    val restoredProfile: Boolean,
    val restoredCustomers: Int,
    val restoredInvoices: Int,
    val restoredQuotations: Int = 0,
    val restoredPresets: Int,
    val restoredSchedules: Int,
    val skippedDuplicates: Int
)

/**
 * Creates sanitized portable JSON snapshots for Billing Email backup exports and
 * restores JSON backups selected via Android's zero-permission document picker.
 */
object PortableBackupManager {

    private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
    private const val MAX_RECORDS_PER_LIST = 5_000

    fun buildBundleFromWorkspace(
        workspace: BillingWorkspaceState,
        billingEmail: String,
        accountLabel: String
    ): PortableBackupBundle = PortableBackupBundle(
        schemaVersion = PortableBackupBundle.CURRENT_SCHEMA_VERSION,
        exportedAtMillis = System.currentTimeMillis(),
        billingEmail = billingEmail.trim().take(120),
        accountLabel = accountLabel.trim().take(120),
        profile = workspace.profile,
        customers = workspace.customers,
        invoices = workspace.invoices,
        quotations = workspace.quotations,
        taxPresets = workspace.customTaxPresets,
        recurringSchedules = workspace.recurringSchedules
    )

    fun encodeBackupJson(bundle: PortableBackupBundle): String {
        val root = JSONObject().apply {
            put("app", "MAS BillCraft GST")
            put("schemaVersion", bundle.schemaVersion)
            put("exportedAtMillis", bundle.exportedAtMillis)
            put("billingEmail", bundle.billingEmail)
            put("accountLabel", bundle.accountLabel)
            bundle.profile?.let { put("profile", encodeProfile(it)) }
            put("customers", JSONArray().apply { bundle.customers.forEach { put(encodeCustomer(it)) } })
            put("invoices", JSONArray().apply { bundle.invoices.forEach { put(encodeInvoice(it)) } })
            put("quotations", JSONArray().apply { bundle.quotations.forEach { put(encodeQuotation(it)) } })
            put("taxPresets", JSONArray().apply { bundle.taxPresets.forEach { put(encodeTaxPreset(it)) } })
            put("recurringSchedules", JSONArray().apply { bundle.recurringSchedules.forEach { put(encodeRecurring(it)) } })
        }
        return root.toString(2)
    }

    fun decodeBackupJson(rawJson: String): Result<PortableBackupBundle> = runCatching {
        require(rawJson.isNotBlank()) { "Selected backup file is empty." }
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_IMPORT_BYTES) {
            "Backup file exceeds the 10 MB safety limit."
        }
        val root = JSONObject(rawJson)
        val version = root.optInt("schemaVersion", 1)
        require(version in 1..PortableBackupBundle.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup format version ($version)."
        }

        val profileObj = root.optJSONObject("profile")
        val profile = profileObj?.let(::decodeProfile)
        val customers = decodeBoundedArray(root.optJSONArray("customers"), ::decodeCustomer)
        val invoices = decodeBoundedArray(root.optJSONArray("invoices"), ::decodeInvoice)
            .filter { it.items.isNotEmpty() && it.invoiceNumber.isNotBlank() && it.customerName.isNotBlank() }
        val quotations = decodeBoundedArray(root.optJSONArray("quotations"), ::decodeQuotation)
            .filter { it.items.isNotEmpty() && it.quotationNumber.isNotBlank() && it.customerName.isNotBlank() }
        val presets = decodeBoundedArray(root.optJSONArray("taxPresets"), ::decodeTaxPreset)
            .filter { it.name.isNotBlank() }
        val schedules = decodeBoundedArray(root.optJSONArray("recurringSchedules"), ::decodeRecurring)
            .filter { it.title.isNotBlank() && it.items.isNotEmpty() }

        require(
            profile != null ||
                customers.isNotEmpty() ||
                invoices.isNotEmpty() ||
                quotations.isNotEmpty() ||
                presets.isNotEmpty() ||
                schedules.isNotEmpty()
        ) {
            "No valid MAS BillCraft GST records found in this file."
        }

        PortableBackupBundle(
            schemaVersion = version,
            exportedAtMillis = root.optLong("exportedAtMillis", 0L).coerceAtLeast(0L),
            billingEmail = root.optString("billingEmail", "").trim().take(120),
            accountLabel = root.optString("accountLabel", "").trim().take(120),
            profile = profile,
            customers = customers,
            invoices = invoices,
            quotations = quotations,
            taxPresets = presets,
            recurringSchedules = schedules
        )
    }

    suspend fun writeBackupToShareFile(
        context: Context,
        bundle: PortableBackupBundle
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val backupDir = File(context.cacheDir, "backups").apply { mkdirs() }
            val dateSlug = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date(bundle.exportedAtMillis))
            val outFile = File(backupDir, "MAS_BillCraft_Backup_$dateSlug.json")
            outFile.writeText(encodeBackupJson(bundle), Charsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    suspend fun readBackupFromUri(context: Context, uri: Uri): Result<PortableBackupBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= MAX_IMPORT_BYTES) { "Backup file exceeds 10 MB limit." }
                    String(bytes, Charsets.UTF_8)
                } ?: throw IllegalStateException("Could not read the selected backup file.")
                decodeBackupJson(content).getOrThrow()
            }
        }

    fun launchEmailBackupIntent(
        context: Context,
        recipientEmail: String,
        backupUri: Uri,
        bundle: PortableBackupBundle
    ): Boolean {
        val cleanRecipient = recipientEmail.trim()
        val summary = buildString {
            appendLine("MAS BillCraft GST — Portable Ledger Backup")
            appendLine("Invoices: ${bundle.invoices.size}")
            appendLine("Quotations: ${bundle.quotations.size}")
            appendLine("Customers: ${bundle.customers.size}")
            appendLine("Tax Presets: ${bundle.taxPresets.size}")
            appendLine("Recurring Schedules: ${bundle.recurringSchedules.size}")
            appendLine()
            append("Keep this .json file safe. To restore after reinstalling MAS BillCraft GST, open Settings -> Cloud Backup & Data Recovery -> Restore from Backup File and pick this attachment.")
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            if (cleanRecipient.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanRecipient))
            }
            putExtra(Intent.EXTRA_SUBJECT, "MAS BillCraft GST Backup (${bundle.invoices.size} Bills)")
            putExtra(Intent.EXTRA_TEXT, summary)
            putExtra(Intent.EXTRA_STREAM, backupUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            val chooser = Intent.createChooser(sendIntent, "Send Backup to Email")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    suspend fun importBundleIntoDataSource(
        bundle: PortableBackupBundle,
        dataSource: BillingDataSource,
        targetUserId: String,
        existingWorkspace: BillingWorkspaceState
    ): Result<PortableRestoreResult> = runCatching {
        var restoredProfile = false
        val incomingProfile = bundle.profile
        if (incomingProfile != null && incomingProfile.configured()) {
            val existingConfigured = existingWorkspace.profile.configured()
            if (!existingConfigured) {
                dataSource.saveBusinessProfile(
                    userId = targetUserId,
                    profile = incomingProfile.copy(id = "business", userId = targetUserId),
                    existsInCloud = existingWorkspace.profileExistsInCloud
                ).getOrThrow()
                restoredProfile = true
            } else {
                val merged = existingWorkspace.profile.copy(
                    nextInvoiceNumber = maxOf(existingWorkspace.profile.nextInvoiceNumber, incomingProfile.nextInvoiceNumber),
                    nextNonGstInvoiceNumber = maxOf(existingWorkspace.profile.nextNonGstInvoiceNumber, incomingProfile.nextNonGstInvoiceNumber),
                    nextQuotationNumber = maxOf(existingWorkspace.profile.nextQuotationNumber, incomingProfile.nextQuotationNumber),
                    recoveryEmail = existingWorkspace.profile.recoveryEmail.ifBlank {
                        incomingProfile.recoveryEmail.ifBlank { bundle.billingEmail }
                    }
                )
                if (merged != existingWorkspace.profile) {
                    dataSource.saveBusinessProfile(
                        userId = targetUserId,
                        profile = merged,
                        existsInCloud = existingWorkspace.profileExistsInCloud
                    ).getOrThrow()
                }
            }
        }

        val custMap = mutableMapOf<String, String>()
        var restoredCustomers = 0
        var skipped = 0

        bundle.customers.forEach { incoming ->
            val maxAllowed = existingWorkspace.accessPolicy.maxCustomers
            if (maxAllowed != null && existingWorkspace.customers.size + restoredCustomers >= maxAllowed) {
                skipped++
                return@forEach
            }
            val match = existingWorkspace.customers.firstOrNull { existing ->
                existing.accountName.trim().equals(incoming.accountName.trim(), ignoreCase = true) &&
                    existing.gstNumber.trim().equals(incoming.gstNumber.trim(), ignoreCase = true) &&
                    existing.phone.trim() == incoming.phone.trim()
            }
            if (match != null) {
                if (incoming.id.isNotBlank()) custMap[incoming.id] = match.id
                skipped++
            } else {
                val newId = dataSource.saveCustomer(
                    targetUserId,
                    incoming.copy(id = "", userId = targetUserId)
                ).getOrThrow()
                if (incoming.id.isNotBlank()) custMap[incoming.id] = newId
                restoredCustomers++
            }
        }

        var restoredInvoices = 0
        bundle.invoices.forEach { incoming ->
            val maxAllowed = existingWorkspace.accessPolicy.maxInvoices
            if (maxAllowed != null && existingWorkspace.invoices.size + restoredInvoices >= maxAllowed) {
                skipped++
                return@forEach
            }
            val duplicate = existingWorkspace.invoices.any { existing ->
                existing.invoiceNumber.trim().equals(incoming.invoiceNumber.trim(), ignoreCase = true) &&
                    kotlin.math.abs(existing.grandTotal - incoming.grandTotal) < 0.01 &&
                    existing.customerName.trim().equals(incoming.customerName.trim(), ignoreCase = true)
            }
            if (duplicate) {
                skipped++
            } else {
                val mappedCustId = custMap[incoming.customerId] ?: incoming.customerId
                dataSource.saveInvoice(
                    targetUserId,
                    incoming.copy(id = "", userId = targetUserId, customerId = mappedCustId)
                ).getOrThrow()
                restoredInvoices++
            }
        }

        var restoredQuotations = 0
        bundle.quotations.forEach { incoming ->
            val maxAllowed = existingWorkspace.accessPolicy.maxQuotations
            if (maxAllowed != null && existingWorkspace.quotations.size + restoredQuotations >= maxAllowed) {
                skipped++
                return@forEach
            }
            val duplicate = existingWorkspace.quotations.any { existing ->
                existing.quotationNumber.trim().equals(incoming.quotationNumber.trim(), ignoreCase = true) &&
                    kotlin.math.abs(existing.grandTotal - incoming.grandTotal) < 0.01 &&
                    existing.customerName.trim().equals(incoming.customerName.trim(), ignoreCase = true)
            }
            if (duplicate) {
                skipped++
            } else {
                val mappedCustId = custMap[incoming.customerId] ?: incoming.customerId
                dataSource.saveQuotation(
                    targetUserId,
                    incoming.copy(id = "", userId = targetUserId, customerId = mappedCustId)
                ).getOrThrow()
                restoredQuotations++
            }
        }

        var restoredPresets = 0
        bundle.taxPresets.forEach { incoming ->
            val duplicate = existingWorkspace.customTaxPresets.any { existing ->
                existing.name.trim().equals(incoming.name.trim(), ignoreCase = true) &&
                    existing.tax1Rate == incoming.tax1Rate &&
                    existing.tax2Rate == incoming.tax2Rate
            }
            if (duplicate) {
                skipped++
            } else {
                dataSource.saveTaxPreset(
                    targetUserId,
                    incoming.copy(id = "", userId = targetUserId)
                ).getOrThrow()
                restoredPresets++
            }
        }

        var restoredSchedules = 0
        if (existingWorkspace.accessPolicy.allowRecurring) {
            bundle.recurringSchedules.forEach { incoming ->
                val duplicate = existingWorkspace.recurringSchedules.any { existing ->
                    existing.title.trim().equals(incoming.title.trim(), ignoreCase = true) &&
                        existing.customerName.trim().equals(incoming.customerName.trim(), ignoreCase = true) &&
                        existing.parsedFrequency() == incoming.parsedFrequency()
                }
                if (duplicate) {
                    skipped++
                } else {
                    val mappedCustId = custMap[incoming.customerId] ?: incoming.customerId
                    dataSource.saveRecurringSchedule(
                        targetUserId,
                        incoming.copy(id = "", userId = targetUserId, customerId = mappedCustId)
                    ).getOrThrow()
                    restoredSchedules++
                }
            }
        }

        PortableRestoreResult(
            restoredProfile = restoredProfile,
            restoredCustomers = restoredCustomers,
            restoredInvoices = restoredInvoices,
            restoredQuotations = restoredQuotations,
            restoredPresets = restoredPresets,
            restoredSchedules = restoredSchedules,
            skippedDuplicates = skipped
        )
    }

    private fun <T> decodeBoundedArray(array: JSONArray?, mapper: (JSONObject) -> T): List<T> {
        if (array == null) return emptyList()
        val limit = minOf(array.length(), MAX_RECORDS_PER_LIST)
        return buildList(limit) {
            for (i in 0 until limit) {
                array.optJSONObject(i)?.let { add(mapper(it)) }
            }
        }
    }

    private fun decodeStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val limit = minOf(array.length(), 15)
        return buildList(limit) {
            for (i in 0 until limit) {
                val item = array.optString(i, "").trim().take(240)
                if (item.isNotBlank()) add(item)
            }
        }
    }

    private fun encodeStringList(list: List<String>): JSONArray =
        JSONArray().apply { list.take(15).forEach { put(it) } }

    private fun encodeLineItems(items: List<InvoiceLineItem>): JSONArray = JSONArray().apply {
        items.take(50).forEach { item ->
            put(
                JSONObject().apply {
                    put("description", item.description)
                    put("quantity", item.quantity)
                    put("unitPrice", item.unitPrice)
                    put("amount", item.amount)
                }
            )
        }
    }

    private fun decodeLineItems(array: JSONArray?): List<InvoiceLineItem> =
        decodeBoundedArray(array) { obj ->
            val qty = obj.optDouble("quantity", 1.0).coerceAtLeast(0.0)
            val price = obj.optDouble("unitPrice", 0.0).coerceAtLeast(0.0)
            val rawAmount = obj.optDouble("amount", qty * price)
            InvoiceLineItem(
                description = obj.optString("description", "").trim().take(200),
                quantity = qty,
                unitPrice = price,
                amount = if (rawAmount.isFinite()) rawAmount.coerceAtLeast(0.0) else qty * price
            )
        }.filter { it.description.isNotBlank() }.take(50)

    private fun encodeProfile(p: BusinessProfile): JSONObject = JSONObject().apply {
        put("businessName", p.businessName)
        put("gstNumber", p.gstNumber)
        put("address", p.address)
        put("email", p.email)
        put("phonePrimary", p.phonePrimary)
        put("phoneSecondary", p.phoneSecondary)
        put("supportPhone", p.supportPhone)
        put("supportEmail", p.supportEmail)
        put("invoicePrefix", p.invoicePrefix)
        put("nextInvoiceNumber", p.nextInvoiceNumber)
        put("nonGstPrefix", p.nonGstPrefix)
        put("nextNonGstInvoiceNumber", p.nextNonGstInvoiceNumber)
        put("quotationPrefix", p.quotationPrefix)
        put("nextQuotationNumber", p.nextQuotationNumber)
        put("defaultCurrency", p.defaultCurrency)
        put("defaultTax1Label", p.defaultTax1Label)
        put("defaultTax1Rate", p.defaultTax1Rate)
        put("defaultTax2Label", p.defaultTax2Label)
        put("defaultTax2Rate", p.defaultTax2Rate)
        put("useDualTax", p.useDualTax)
        put("terms", encodeStringList(p.terms))
        put("signatoryLabel", p.signatoryLabel)
        put("logoBase64", p.logoBase64)
        put("watermarkEnabled", p.watermarkEnabled)
        put("recurringRemindersEnabled", p.recurringRemindersEnabled)
        put("recoveryEmail", p.recoveryEmail)
        put("linkedLocalUserId", p.linkedLocalUserId)
    }

    private fun decodeProfile(o: JSONObject): BusinessProfile = BusinessProfile(
        id = "business",
        businessName = o.optString("businessName", "").trim().take(120),
        gstNumber = o.optString("gstNumber", "").trim().uppercase().take(30),
        address = o.optString("address", "").trim().take(350),
        email = o.optString("email", "").trim().take(120),
        phonePrimary = o.optString("phonePrimary", "").trim().take(30),
        phoneSecondary = o.optString("phoneSecondary", "").trim().take(30),
        supportPhone = o.optString("supportPhone", "").trim().take(30),
        supportEmail = o.optString("supportEmail", "").trim().take(120),
        invoicePrefix = o.optString("invoicePrefix", "INV").trim().uppercase().ifBlank { "INV" }.take(16),
        nextInvoiceNumber = o.optLong("nextInvoiceNumber", 1L).coerceIn(1L, 9_999_999L),
        nonGstPrefix = o.optString("nonGstPrefix", "BILL").trim().uppercase().ifBlank { "BILL" }.take(16),
        nextNonGstInvoiceNumber = o.optLong("nextNonGstInvoiceNumber", 1L).coerceIn(1L, 9_999_999L),
        quotationPrefix = o.optString("quotationPrefix", "QTN").trim().uppercase().ifBlank { "QTN" }.take(16),
        nextQuotationNumber = o.optLong("nextQuotationNumber", 1L).coerceIn(1L, 9_999_999L),
        defaultCurrency = o.optString("defaultCurrency", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
        defaultTax1Label = o.optString("defaultTax1Label", "CGST").trim().ifBlank { "CGST" }.take(24),
        defaultTax1Rate = o.optDouble("defaultTax1Rate", 9.0).coerceIn(0.0, 100.0),
        defaultTax2Label = o.optString("defaultTax2Label", "SGST").trim().take(24),
        defaultTax2Rate = o.optDouble("defaultTax2Rate", 9.0).coerceIn(0.0, 100.0),
        useDualTax = o.optBoolean("useDualTax", true),
        terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultTerms },
        signatoryLabel = o.optString("signatoryLabel", "Authorised Signature").trim().ifBlank { "Authorised Signature" }.take(80),
        logoBase64 = o.optString("logoBase64", "").take(250_000),
        watermarkEnabled = o.optBoolean("watermarkEnabled", true),
        recurringRemindersEnabled = o.optBoolean("recurringRemindersEnabled", true),
        recoveryEmail = o.optString("recoveryEmail", "").trim().take(120),
        linkedLocalUserId = o.optString("linkedLocalUserId", "").trim().uppercase().take(24)
    )

    private fun encodeCustomer(c: Customer): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("accountName", c.accountName)
        put("registeredAddress", c.registeredAddress)
        put("shippingAddress", c.shippingAddress)
        put("panNumber", c.panNumber)
        put("gstNumber", c.gstNumber)
        put("phone", c.phone)
        put("email", c.email)
        put("preferredCurrency", c.preferredCurrency)
        put("notes", c.notes)
    }

    private fun decodeCustomer(o: JSONObject): Customer = Customer(
        id = o.optString("id", "").trim().take(128),
        accountName = o.optString("accountName", "").trim().take(140),
        registeredAddress = o.optString("registeredAddress", "").trim().take(350),
        shippingAddress = o.optString("shippingAddress", "").trim().take(350),
        panNumber = o.optString("panNumber", "").trim().uppercase().take(20),
        gstNumber = o.optString("gstNumber", "").trim().uppercase().take(30),
        phone = o.optString("phone", "").trim().take(30),
        email = o.optString("email", "").trim().take(120),
        preferredCurrency = o.optString("preferredCurrency", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
        notes = o.optString("notes", "").trim().take(400)
    )

    private fun encodeInvoice(inv: Invoice): JSONObject = JSONObject().apply {
        put("id", inv.id)
        put("invoiceNumber", inv.invoiceNumber)
        put("issueDateMillis", inv.issueDateMillis)
        put("dueDateMillis", inv.dueDateMillis)
        put("status", inv.status)
        put("currencyCode", inv.currencyCode)
        put("customerId", inv.customerId)
        put("customerName", inv.customerName)
        put("customerRegisteredAddress", inv.customerRegisteredAddress)
        put("customerShippingAddress", inv.customerShippingAddress)
        put("customerPan", inv.customerPan)
        put("customerGst", inv.customerGst)
        put("customerPhone", inv.customerPhone)
        put("customerEmail", inv.customerEmail)
        put("businessName", inv.businessName)
        put("businessGst", inv.businessGst)
        put("businessAddress", inv.businessAddress)
        put("businessEmail", inv.businessEmail)
        put("businessPhones", inv.businessPhones)
        put("supportPhone", inv.supportPhone)
        put("supportEmail", inv.supportEmail)
        put("signatoryLabel", inv.signatoryLabel)
        put("items", encodeLineItems(inv.items))
        put("subtotal", inv.subtotal)
        put("tax1Label", inv.tax1Label)
        put("tax1Rate", inv.tax1Rate)
        put("tax1Amount", inv.tax1Amount)
        put("tax2Label", inv.tax2Label)
        put("tax2Rate", inv.tax2Rate)
        put("tax2Amount", inv.tax2Amount)
        put("useDualTax", inv.useDualTax)
        put("isNonGst", inv.isNonGst)
        put("grandTotal", inv.grandTotal)
        put("amountInWords", inv.amountInWords)
        put("terms", encodeStringList(inv.terms))
        put("createdAtMillis", inv.createdAt?.toDate()?.time ?: System.currentTimeMillis())
    }

    private fun decodeInvoice(o: JSONObject): Invoice {
        val createdMillis = o.optLong("createdAtMillis", 0L).coerceAtLeast(0L)
        return Invoice(
            id = o.optString("id", "").trim().take(128),
            invoiceNumber = o.optString("invoiceNumber", "").trim().take(40),
            issueDateMillis = o.optLong("issueDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
            dueDateMillis = o.optLong("dueDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
            status = InvoiceStatus.fromRaw(o.optString("status", InvoiceStatus.PENDING.name)).name,
            currencyCode = o.optString("currencyCode", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
            customerId = o.optString("customerId", "").trim().take(128),
            customerName = o.optString("customerName", "").trim().take(140),
            customerRegisteredAddress = o.optString("customerRegisteredAddress", "").trim().take(350),
            customerShippingAddress = o.optString("customerShippingAddress", "").trim().take(350),
            customerPan = o.optString("customerPan", "").trim().uppercase().take(20),
            customerGst = o.optString("customerGst", "").trim().uppercase().take(30),
            customerPhone = o.optString("customerPhone", "").trim().take(30),
            customerEmail = o.optString("customerEmail", "").trim().take(120),
            businessName = o.optString("businessName", "").trim().ifBlank { "My Business" }.take(140),
            businessGst = o.optString("businessGst", "").trim().uppercase().take(30),
            businessAddress = o.optString("businessAddress", "").trim().take(350),
            businessEmail = o.optString("businessEmail", "").trim().take(120),
            businessPhones = o.optString("businessPhones", "").trim().take(80),
            supportPhone = o.optString("supportPhone", "").trim().take(30),
            supportEmail = o.optString("supportEmail", "").trim().take(120),
            signatoryLabel = o.optString("signatoryLabel", "Authorised Signature").trim().ifBlank { "Authorised Signature" }.take(80),
            items = decodeLineItems(o.optJSONArray("items")),
            subtotal = o.optDouble("subtotal", 0.0).coerceAtLeast(0.0),
            tax1Label = o.optString("tax1Label", "CGST").trim().take(24),
            tax1Rate = o.optDouble("tax1Rate", 9.0).coerceIn(0.0, 100.0),
            tax1Amount = o.optDouble("tax1Amount", 0.0).coerceAtLeast(0.0),
            tax2Label = o.optString("tax2Label", "SGST").trim().take(24),
            tax2Rate = o.optDouble("tax2Rate", 9.0).coerceIn(0.0, 100.0),
            tax2Amount = o.optDouble("tax2Amount", 0.0).coerceAtLeast(0.0),
            useDualTax = o.optBoolean("useDualTax", true),
            isNonGst = o.optBoolean("isNonGst", false),
            grandTotal = o.optDouble("grandTotal", 0.0).coerceAtLeast(0.0),
            amountInWords = o.optString("amountInWords", "").trim().ifBlank { "Zero Only" }.take(400),
            terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultTerms },
            createdAt = if (createdMillis > 0L) Timestamp(Date(createdMillis)) else null
        )
    }

    private fun encodeQuotation(q: Quotation): JSONObject = JSONObject().apply {
        put("id", q.id)
        put("quotationNumber", q.quotationNumber)
        put("issueDateMillis", q.issueDateMillis)
        put("validUntilMillis", q.validUntilMillis)
        put("status", q.status)
        put("currencyCode", q.currencyCode)
        put("customerId", q.customerId)
        put("customerName", q.customerName)
        put("customerRegisteredAddress", q.customerRegisteredAddress)
        put("customerShippingAddress", q.customerShippingAddress)
        put("customerPan", q.customerPan)
        put("customerGst", q.customerGst)
        put("customerPhone", q.customerPhone)
        put("customerEmail", q.customerEmail)
        put("businessName", q.businessName)
        put("businessGst", q.businessGst)
        put("businessAddress", q.businessAddress)
        put("businessEmail", q.businessEmail)
        put("businessPhones", q.businessPhones)
        put("supportPhone", q.supportPhone)
        put("supportEmail", q.supportEmail)
        put("signatoryLabel", q.signatoryLabel)
        put("items", encodeLineItems(q.items))
        put("subtotal", q.subtotal)
        put("tax1Label", q.tax1Label)
        put("tax1Rate", q.tax1Rate)
        put("tax1Amount", q.tax1Amount)
        put("tax2Label", q.tax2Label)
        put("tax2Rate", q.tax2Rate)
        put("tax2Amount", q.tax2Amount)
        put("useDualTax", q.useDualTax)
        put("nonGst", q.nonGst)
        put("grandTotal", q.grandTotal)
        put("amountInWords", q.amountInWords)
        put("terms", encodeStringList(q.terms))
        put("notes", q.notes)
        put("convertedInvoiceId", q.convertedInvoiceId)
        put("convertedInvoiceNumber", q.convertedInvoiceNumber)
        put("createdAtMillis", q.createdAt?.toDate()?.time ?: System.currentTimeMillis())
    }

    private fun decodeQuotation(o: JSONObject): Quotation {
        val createdMillis = o.optLong("createdAtMillis", 0L).coerceAtLeast(0L)
        return Quotation(
            id = o.optString("id", "").trim().take(128),
            quotationNumber = o.optString("quotationNumber", "").trim().take(40),
            issueDateMillis = o.optLong("issueDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
            validUntilMillis = o.optLong("validUntilMillis", System.currentTimeMillis()).coerceAtLeast(0L),
            status = QuotationStatus.fromRaw(o.optString("status", QuotationStatus.DRAFT.name)).name,
            currencyCode = o.optString("currencyCode", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
            customerId = o.optString("customerId", "").trim().take(128),
            customerName = o.optString("customerName", "").trim().take(140),
            customerRegisteredAddress = o.optString("customerRegisteredAddress", "").trim().take(350),
            customerShippingAddress = o.optString("customerShippingAddress", "").trim().take(350),
            customerPan = o.optString("customerPan", "").trim().uppercase().take(20),
            customerGst = o.optString("customerGst", "").trim().uppercase().take(30),
            customerPhone = o.optString("customerPhone", "").trim().take(30),
            customerEmail = o.optString("customerEmail", "").trim().take(120),
            businessName = o.optString("businessName", "").trim().ifBlank { "My Business" }.take(140),
            businessGst = o.optString("businessGst", "").trim().uppercase().take(30),
            businessAddress = o.optString("businessAddress", "").trim().take(350),
            businessEmail = o.optString("businessEmail", "").trim().take(120),
            businessPhones = o.optString("businessPhones", "").trim().take(80),
            supportPhone = o.optString("supportPhone", "").trim().take(30),
            supportEmail = o.optString("supportEmail", "").trim().take(120),
            signatoryLabel = o.optString("signatoryLabel", "Authorised Signature").trim().ifBlank { "Authorised Signature" }.take(80),
            items = decodeLineItems(o.optJSONArray("items")),
            subtotal = o.optDouble("subtotal", 0.0).coerceAtLeast(0.0),
            tax1Label = o.optString("tax1Label", "CGST").trim().take(24),
            tax1Rate = o.optDouble("tax1Rate", 9.0).coerceIn(0.0, 100.0),
            tax1Amount = o.optDouble("tax1Amount", 0.0).coerceAtLeast(0.0),
            tax2Label = o.optString("tax2Label", "SGST").trim().take(24),
            tax2Rate = o.optDouble("tax2Rate", 9.0).coerceIn(0.0, 100.0),
            tax2Amount = o.optDouble("tax2Amount", 0.0).coerceAtLeast(0.0),
            useDualTax = o.optBoolean("useDualTax", true),
            nonGst = o.optBoolean("nonGst", false),
            grandTotal = o.optDouble("grandTotal", 0.0).coerceAtLeast(0.0),
            amountInWords = o.optString("amountInWords", "").trim().ifBlank { "Zero Only" }.take(400),
            terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultQuotationTerms },
            notes = o.optString("notes", "").trim().take(400),
            convertedInvoiceId = o.optString("convertedInvoiceId", "").trim().take(128),
            convertedInvoiceNumber = o.optString("convertedInvoiceNumber", "").trim().take(40),
            createdAt = if (createdMillis > 0L) Timestamp(Date(createdMillis)) else null
        )
    }

    private fun encodeTaxPreset(t: TaxPreset): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("region", t.region)
        put("currencyCode", t.currencyCode)
        put("tax1Label", t.tax1Label)
        put("tax1Rate", t.tax1Rate)
        put("tax2Label", t.tax2Label)
        put("tax2Rate", t.tax2Rate)
        put("useDualTax", t.useDualTax)
    }

    private fun decodeTaxPreset(o: JSONObject): TaxPreset = TaxPreset(
        id = o.optString("id", "").trim().take(128),
        name = o.optString("name", "").trim().take(80),
        region = o.optString("region", "").trim().take(60),
        currencyCode = o.optString("currencyCode", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
        tax1Label = o.optString("tax1Label", "CGST").trim().ifBlank { "Tax" }.take(24),
        tax1Rate = o.optDouble("tax1Rate", 9.0).coerceIn(0.0, 100.0),
        tax2Label = o.optString("tax2Label", "SGST").trim().take(24),
        tax2Rate = o.optDouble("tax2Rate", 9.0).coerceIn(0.0, 100.0),
        useDualTax = o.optBoolean("useDualTax", true)
    )

    private fun encodeRecurring(r: RecurringSchedule): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("title", r.title)
        put("customerId", r.customerId)
        put("customerName", r.customerName)
        put("currencyCode", r.currencyCode)
        put("frequency", r.frequency)
        put("nextDueDateMillis", r.nextDueDateMillis)
        put("lastGeneratedDateMillis", r.lastGeneratedDateMillis)
        put("active", r.active)
        put("items", encodeLineItems(r.items))
        put("tax1Label", r.tax1Label)
        put("tax1Rate", r.tax1Rate)
        put("tax2Label", r.tax2Label)
        put("tax2Rate", r.tax2Rate)
        put("useDualTax", r.useDualTax)
        put("estimatedTotal", r.estimatedTotal)
    }

    private fun decodeRecurring(o: JSONObject): RecurringSchedule = RecurringSchedule(
        id = o.optString("id", "").trim().take(128),
        title = o.optString("title", "").trim().take(120),
        customerId = o.optString("customerId", "").trim().take(128),
        customerName = o.optString("customerName", "").trim().take(140),
        currencyCode = o.optString("currencyCode", "INR").trim().uppercase().ifBlank { "INR" }.take(6),
        frequency = BillingFrequency.fromRaw(o.optString("frequency", BillingFrequency.MONTHLY.name)).name,
        nextDueDateMillis = o.optLong("nextDueDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
        lastGeneratedDateMillis = o.optLong("lastGeneratedDateMillis", 0L).coerceAtLeast(0L),
        active = o.optBoolean("active", true),
        items = decodeLineItems(o.optJSONArray("items")),
        tax1Label = o.optString("tax1Label", "CGST").trim().take(24),
        tax1Rate = o.optDouble("tax1Rate", 9.0).coerceIn(0.0, 100.0),
        tax2Label = o.optString("tax2Label", "SGST").trim().take(24),
        tax2Rate = o.optDouble("tax2Rate", 9.0).coerceIn(0.0, 100.0),
        useDualTax = o.optBoolean("useDualTax", true),
        estimatedTotal = o.optDouble("estimatedTotal", 0.0).coerceAtLeast(0.0)
    )
}
