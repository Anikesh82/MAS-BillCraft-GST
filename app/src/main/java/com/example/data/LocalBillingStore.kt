package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

data class LocalWorkspaceSnapshot(
    val profile: BusinessProfile? = null,
    val customers: List<Customer> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val quotations: List<Quotation> = emptyList(),
    val taxPresets: List<TaxPreset> = emptyList(),
    val recurringSchedules: List<RecurringSchedule> = emptyList()
)

/**
 * Isolated on-device JSON store backing Guest Mode and Offline Local User ID workspaces.
 * Never touches Firebase Firestore so cloud access stays strictly gated behind Google Sign-In.
 */
class LocalBillingStore(
    private val workspaceRootDir: File,
    private val workspaceId: String
) : BillingDataSource {

    constructor(context: Context, workspaceId: String) : this(
        workspaceRootDir = File(context.applicationContext.filesDir, "mas_billcraft_workspaces"),
        workspaceId = workspaceId
    )

    private val mutex = Mutex()
    private val safeKey = sanitizeWorkspaceKey(workspaceId)
    private val storageFile: File
        get() {
            if (!workspaceRootDir.exists()) {
                workspaceRootDir.mkdirs()
            }
            return File(workspaceRootDir, "ws_$safeKey.json")
        }

    private val stateFlow = MutableStateFlow(readSnapshotFromDisk())

    override fun observeBusinessProfile(userId: String): Flow<BusinessProfile?> =
        stateFlow.map { it.profile }

    override suspend fun saveBusinessProfile(
        userId: String,
        profile: BusinessProfile,
        existsInCloud: Boolean
    ): Result<Unit> = updateSnapshot { current ->
        val now = Timestamp(Date())
        val sanitizedTerms = profile.terms
            .map { it.trim().take(240) }
            .filter { it.isNotEmpty() }
            .take(15)
        val cleaned = profile.copy(
            id = "business",
            userId = workspaceId,
            businessName = profile.businessName.trim().take(120),
            gstNumber = profile.gstNumber.trim().uppercase().take(30),
            address = profile.address.trim().take(350),
            email = profile.email.trim().take(120),
            phonePrimary = profile.phonePrimary.trim().take(30),
            phoneSecondary = profile.phoneSecondary.trim().take(30),
            supportPhone = profile.supportPhone.trim().take(30),
            supportEmail = profile.supportEmail.trim().take(120),
            invoicePrefix = profile.invoicePrefix.trim().uppercase().ifEmpty { "INV" }.take(16),
            nextInvoiceNumber = profile.nextInvoiceNumber.coerceIn(1L, 9_999_999L),
            nonGstPrefix = profile.nonGstPrefix.trim().uppercase().ifEmpty { "BILL" }.take(16),
            nextNonGstInvoiceNumber = profile.nextNonGstInvoiceNumber.coerceIn(1L, 9_999_999L),
            quotationPrefix = profile.quotationPrefix.trim().uppercase().ifEmpty { "QTN" }.take(16),
            nextQuotationNumber = profile.nextQuotationNumber.coerceIn(1L, 9_999_999L),
            defaultCurrency = profile.defaultCurrency.trim().uppercase().ifEmpty { "INR" }.take(6),
            defaultTax1Label = profile.defaultTax1Label.trim().ifEmpty { "CGST" }.take(24),
            defaultTax1Rate = profile.defaultTax1Rate.coerceIn(0.0, 100.0),
            defaultTax2Label = profile.defaultTax2Label.trim().take(24),
            defaultTax2Rate = profile.defaultTax2Rate.coerceIn(0.0, 100.0),
            terms = sanitizedTerms,
            signatoryLabel = profile.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
            logoBase64 = profile.logoBase64.take(250_000),
            recoveryEmail = profile.recoveryEmail.trim().take(120),
            linkedLocalUserId = profile.linkedLocalUserId.trim().uppercase().take(24),
            createdAt = current.profile?.createdAt ?: now,
            updatedAt = now
        )
        current.copy(profile = cleaned) to Unit
    }

    override suspend fun incrementInvoiceSequence(userId: String, nextNumber: Long): Result<Unit> =
        updateInvoiceSequence(userId, nextNumber, isNonGst = false)

    override suspend fun updateInvoiceSequence(
        userId: String,
        nextNumber: Long,
        isNonGst: Boolean
    ): Result<Unit> = updateSnapshot { current ->
        val base = current.profile ?: BusinessProfile(userId = workspaceId)
        val clamped = nextNumber.coerceIn(1L, 9_999_999L)
        val updated = if (isNonGst) {
            base.copy(nextNonGstInvoiceNumber = clamped, updatedAt = Timestamp(Date()))
        } else {
            base.copy(nextInvoiceNumber = clamped, updatedAt = Timestamp(Date()))
        }
        current.copy(profile = updated) to Unit
    }

    override suspend fun updateQuotationSequence(userId: String, nextNumber: Long): Result<Unit> =
        updateSnapshot { current ->
            val base = current.profile ?: BusinessProfile(userId = workspaceId)
            val clamped = nextNumber.coerceIn(1L, 9_999_999L)
            val updated = base.copy(nextQuotationNumber = clamped, updatedAt = Timestamp(Date()))
            current.copy(profile = updated) to Unit
        }

    override fun observeCustomers(userId: String): Flow<List<Customer>> =
        stateFlow.map { snap -> snap.customers.sortedBy { it.accountName.lowercase() } }

    override suspend fun saveCustomer(userId: String, customer: Customer): Result<String> =
        updateSnapshot { current ->
            val now = Timestamp(Date())
            val id = customer.id.ifBlank { "cust_${UUID.randomUUID().toString().take(12)}" }
            val existing = current.customers.firstOrNull { it.id == id }
            val cleaned = customer.copy(
                id = id,
                userId = workspaceId,
                accountName = customer.accountName.trim().take(140),
                registeredAddress = customer.registeredAddress.trim().take(350),
                shippingAddress = customer.shippingAddress.trim().take(350),
                panNumber = customer.panNumber.trim().uppercase().take(20),
                gstNumber = customer.gstNumber.trim().uppercase().take(30),
                phone = customer.phone.trim().take(30),
                email = customer.email.trim().take(120),
                preferredCurrency = customer.preferredCurrency.trim().uppercase().ifEmpty { "INR" }.take(6),
                notes = customer.notes.trim().take(400),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            val updatedList = current.customers.filterNot { it.id == id } + cleaned
            current.copy(customers = updatedList) to id
        }

    override suspend fun deleteCustomer(userId: String, customerId: String): Result<Unit> =
        updateSnapshot { current ->
            current.copy(customers = current.customers.filterNot { it.id == customerId }) to Unit
        }

    override fun observeInvoices(userId: String): Flow<ObservedInvoices> =
        stateFlow.map { snap ->
            val sorted = snap.invoices.sortedWith(
                compareByDescending<Invoice> { it.issueDateMillis }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
            ObservedInvoices(
                invoices = sorted,
                syncMetadata = SyncMetadata(
                    fromCache = true,
                    pendingWrites = false,
                    isLocalOnly = true
                )
            )
        }

    override suspend fun saveInvoice(userId: String, invoice: Invoice): Result<String> =
        updateSnapshot { current ->
            require(invoice.items.isNotEmpty()) { "Invoice must have at least one line item" }
            val now = Timestamp(Date())
            val id = invoice.id.ifBlank { "inv_${UUID.randomUUID().toString().take(12)}" }
            val existing = current.invoices.firstOrNull { it.id == id }
            val cleaned = invoice.copy(
                id = id,
                userId = workspaceId,
                invoiceNumber = invoice.invoiceNumber.trim().take(40),
                issueDateMillis = invoice.issueDateMillis.coerceAtLeast(0L),
                dueDateMillis = invoice.dueDateMillis.coerceAtLeast(0L),
                status = invoice.parsedStatus().name,
                currencyCode = invoice.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                customerId = invoice.customerId.trim().take(128),
                customerName = invoice.customerName.trim().take(140),
                customerRegisteredAddress = invoice.customerRegisteredAddress.trim().take(350),
                customerShippingAddress = invoice.customerShippingAddress.trim().take(350),
                customerPan = invoice.customerPan.trim().uppercase().take(20),
                customerGst = invoice.customerGst.trim().uppercase().take(30),
                customerPhone = invoice.customerPhone.trim().take(30),
                customerEmail = invoice.customerEmail.trim().take(120),
                businessName = invoice.businessName.trim().ifEmpty { "My Business" }.take(140),
                businessGst = invoice.businessGst.trim().uppercase().take(30),
                businessAddress = invoice.businessAddress.trim().take(350),
                businessEmail = invoice.businessEmail.trim().take(120),
                businessPhones = invoice.businessPhones.trim().take(80),
                supportPhone = invoice.supportPhone.trim().take(30),
                supportEmail = invoice.supportEmail.trim().take(120),
                signatoryLabel = invoice.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
                items = invoice.items.take(50),
                subtotal = invoice.subtotal.coerceAtLeast(0.0),
                tax1Label = invoice.tax1Label.trim().take(24),
                tax1Rate = invoice.tax1Rate.coerceIn(0.0, 100.0),
                tax1Amount = invoice.tax1Amount.coerceAtLeast(0.0),
                tax2Label = invoice.tax2Label.trim().take(24),
                tax2Rate = invoice.tax2Rate.coerceIn(0.0, 100.0),
                tax2Amount = invoice.tax2Amount.coerceAtLeast(0.0),
                grandTotal = invoice.grandTotal.coerceAtLeast(0.0),
                amountInWords = invoice.amountInWords.trim().ifEmpty { "Zero Only" }.take(400),
                terms = invoice.terms.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(15),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            val updatedList = current.invoices.filterNot { it.id == id } + cleaned
            current.copy(invoices = updatedList) to id
        }

    override suspend fun updateInvoiceStatus(
        userId: String,
        invoiceId: String,
        status: InvoiceStatus
    ): Result<Unit> = updateSnapshot { current ->
        val now = Timestamp(Date())
        val updated = current.invoices.map { inv ->
            if (inv.id == invoiceId) inv.copy(status = status.name, updatedAt = now) else inv
        }
        current.copy(invoices = updated) to Unit
    }

    override suspend fun deleteInvoice(userId: String, invoiceId: String): Result<Unit> =
        updateSnapshot { current ->
            current.copy(invoices = current.invoices.filterNot { it.id == invoiceId }) to Unit
        }

    override fun observeQuotations(userId: String): Flow<ObservedQuotations> =
        stateFlow.map { snap ->
            val sorted = snap.quotations.sortedWith(
                compareByDescending<Quotation> { it.issueDateMillis }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
            ObservedQuotations(
                quotations = sorted,
                syncMetadata = SyncMetadata(
                    fromCache = true,
                    pendingWrites = false,
                    isLocalOnly = true
                )
            )
        }

    override suspend fun saveQuotation(userId: String, quotation: Quotation): Result<String> =
        updateSnapshot { current ->
            require(quotation.items.isNotEmpty()) { "Quotation must have at least one line item" }
            val now = Timestamp(Date())
            val id = quotation.id.ifBlank { "qtn_${UUID.randomUUID().toString().take(12)}" }
            val existing = current.quotations.firstOrNull { it.id == id }
            val persistedStatus = when (val parsed = quotation.parsedStatus()) {
                QuotationStatus.EXPIRED -> QuotationStatus.SENT.name
                else -> parsed.name
            }
            val cleaned = quotation.copy(
                id = id,
                userId = workspaceId,
                quotationNumber = quotation.quotationNumber.trim().take(40),
                issueDateMillis = quotation.issueDateMillis.coerceAtLeast(0L),
                validUntilMillis = quotation.validUntilMillis.coerceAtLeast(0L),
                status = persistedStatus,
                currencyCode = quotation.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                customerId = quotation.customerId.trim().take(128),
                customerName = quotation.customerName.trim().take(140),
                customerRegisteredAddress = quotation.customerRegisteredAddress.trim().take(350),
                customerShippingAddress = quotation.customerShippingAddress.trim().take(350),
                customerPan = quotation.customerPan.trim().uppercase().take(20),
                customerGst = quotation.customerGst.trim().uppercase().take(30),
                customerPhone = quotation.customerPhone.trim().take(30),
                customerEmail = quotation.customerEmail.trim().take(120),
                businessName = quotation.businessName.trim().ifEmpty { "My Business" }.take(140),
                businessGst = quotation.businessGst.trim().uppercase().take(30),
                businessAddress = quotation.businessAddress.trim().take(350),
                businessEmail = quotation.businessEmail.trim().take(120),
                businessPhones = quotation.businessPhones.trim().take(80),
                supportPhone = quotation.supportPhone.trim().take(30),
                supportEmail = quotation.supportEmail.trim().take(120),
                signatoryLabel = quotation.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
                items = quotation.items.take(50),
                subtotal = quotation.subtotal.coerceAtLeast(0.0),
                tax1Label = quotation.tax1Label.trim().take(24),
                tax1Rate = quotation.tax1Rate.coerceIn(0.0, 100.0),
                tax1Amount = quotation.tax1Amount.coerceAtLeast(0.0),
                tax2Label = quotation.tax2Label.trim().take(24),
                tax2Rate = quotation.tax2Rate.coerceIn(0.0, 100.0),
                tax2Amount = quotation.tax2Amount.coerceAtLeast(0.0),
                grandTotal = quotation.grandTotal.coerceAtLeast(0.0),
                amountInWords = quotation.amountInWords.trim().ifEmpty { "Zero Only" }.take(400),
                terms = quotation.terms.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(15),
                notes = quotation.notes.trim().take(400),
                convertedInvoiceId = quotation.convertedInvoiceId.trim().take(128),
                convertedInvoiceNumber = quotation.convertedInvoiceNumber.trim().take(40),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            val updatedList = current.quotations.filterNot { it.id == id } + cleaned
            current.copy(quotations = updatedList) to id
        }

    override suspend fun updateQuotationStatus(
        userId: String,
        quotationId: String,
        status: QuotationStatus
    ): Result<Unit> = updateSnapshot { current ->
        val now = Timestamp(Date())
        val updated = current.quotations.map { q ->
            if (q.id == quotationId) q.copy(status = status.name, updatedAt = now) else q
        }
        current.copy(quotations = updated) to Unit
    }

    override suspend fun markQuotationConverted(
        userId: String,
        quotationId: String,
        invoiceId: String,
        invoiceNumber: String
    ): Result<Unit> = updateSnapshot { current ->
        val now = Timestamp(Date())
        val updated = current.quotations.map { q ->
            if (q.id == quotationId) {
                q.copy(
                    status = QuotationStatus.CONVERTED.name,
                    convertedInvoiceId = invoiceId.trim().take(128),
                    convertedInvoiceNumber = invoiceNumber.trim().take(40),
                    updatedAt = now
                )
            } else {
                q
            }
        }
        current.copy(quotations = updated) to Unit
    }

    override suspend fun deleteQuotation(userId: String, quotationId: String): Result<Unit> =
        updateSnapshot { current ->
            current.copy(quotations = current.quotations.filterNot { it.id == quotationId }) to Unit
        }

    override fun observeTaxPresets(userId: String): Flow<List<TaxPreset>> =
        stateFlow.map { snap -> snap.taxPresets.sortedBy { it.name.lowercase() } }

    override suspend fun saveTaxPreset(userId: String, preset: TaxPreset): Result<String> =
        updateSnapshot { current ->
            val now = Timestamp(Date())
            val id = if (preset.id.isNotBlank() && !preset.id.startsWith("builtin_")) {
                preset.id
            } else {
                "preset_${UUID.randomUUID().toString().take(12)}"
            }
            val cleaned = preset.copy(
                id = id,
                userId = workspaceId,
                name = preset.name.trim().take(80),
                region = preset.region.trim().take(60),
                currencyCode = preset.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                tax1Label = preset.tax1Label.trim().ifEmpty { "Tax" }.take(24),
                tax1Rate = preset.tax1Rate.coerceIn(0.0, 100.0),
                tax2Label = preset.tax2Label.trim().take(24),
                tax2Rate = preset.tax2Rate.coerceIn(0.0, 100.0),
                updatedAt = now
            )
            val updated = current.taxPresets.filterNot { it.id == id } + cleaned
            current.copy(taxPresets = updated) to id
        }

    override suspend fun deleteTaxPreset(userId: String, presetId: String): Result<Unit> =
        updateSnapshot { current ->
            current.copy(taxPresets = current.taxPresets.filterNot { it.id == presetId }) to Unit
        }

    override fun observeRecurringSchedules(userId: String): Flow<List<RecurringSchedule>> =
        stateFlow.map { snap -> snap.recurringSchedules.sortedBy { it.nextDueDateMillis } }

    override suspend fun getActiveDueSchedules(
        userId: String,
        cutoffMillis: Long
    ): List<RecurringSchedule> = withContext(Dispatchers.IO) {
        readSnapshotFromDisk().recurringSchedules.filter {
            it.active && it.nextDueDateMillis <= cutoffMillis
        }
    }

    override suspend fun saveRecurringSchedule(
        userId: String,
        schedule: RecurringSchedule
    ): Result<String> = updateSnapshot { current ->
        require(schedule.items.isNotEmpty()) { "Recurring schedule requires at least one line item" }
        val now = Timestamp(Date())
        val id = schedule.id.ifBlank { "rec_${UUID.randomUUID().toString().take(12)}" }
        val cleaned = schedule.copy(
            id = id,
            userId = workspaceId,
            title = schedule.title.trim().take(120),
            customerId = schedule.customerId.trim().take(128),
            customerName = schedule.customerName.trim().take(140),
            currencyCode = schedule.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
            frequency = schedule.parsedFrequency().name,
            nextDueDateMillis = schedule.nextDueDateMillis.coerceAtLeast(0L),
            lastGeneratedDateMillis = schedule.lastGeneratedDateMillis.coerceAtLeast(0L),
            items = schedule.items.take(50),
            tax1Label = schedule.tax1Label.trim().take(24),
            tax1Rate = schedule.tax1Rate.coerceIn(0.0, 100.0),
            tax2Label = schedule.tax2Label.trim().take(24),
            tax2Rate = schedule.tax2Rate.coerceIn(0.0, 100.0),
            estimatedTotal = schedule.estimatedTotal.coerceAtLeast(0.0),
            updatedAt = now
        )
        val updated = current.recurringSchedules.filterNot { it.id == id } + cleaned
        current.copy(recurringSchedules = updated) to id
    }

    override suspend fun toggleRecurringActive(
        userId: String,
        scheduleId: String,
        active: Boolean
    ): Result<Unit> = updateSnapshot { current ->
        val updated = current.recurringSchedules.map { rec ->
            if (rec.id == scheduleId) rec.copy(active = active, updatedAt = Timestamp(Date())) else rec
        }
        current.copy(recurringSchedules = updated) to Unit
    }

    override suspend fun advanceRecurringSchedule(
        userId: String,
        scheduleId: String,
        nextDueDateMillis: Long,
        lastGeneratedDateMillis: Long
    ): Result<Unit> = updateSnapshot { current ->
        val updated = current.recurringSchedules.map { rec ->
            if (rec.id == scheduleId) {
                rec.copy(
                    nextDueDateMillis = nextDueDateMillis.coerceAtLeast(0L),
                    lastGeneratedDateMillis = lastGeneratedDateMillis.coerceAtLeast(0L),
                    updatedAt = Timestamp(Date())
                )
            } else {
                rec
            }
        }
        current.copy(recurringSchedules = updated) to Unit
    }

    override suspend fun deleteRecurringSchedule(userId: String, scheduleId: String): Result<Unit> =
        updateSnapshot { current ->
            current.copy(recurringSchedules = current.recurringSchedules.filterNot { it.id == scheduleId }) to Unit
        }

    override suspend fun clearLocalWorkspace(userId: String): Result<Unit> =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (storageFile.exists()) storageFile.delete()
                    stateFlow.value = LocalWorkspaceSnapshot()
                }
            }
        }

    suspend fun getSnapshot(): LocalWorkspaceSnapshot = mutex.withLock {
        withContext(Dispatchers.IO) {
            stateFlow.value
        }
    }

    internal fun readSnapshotSync(): LocalWorkspaceSnapshot = readSnapshotFromDisk()

    suspend fun replaceSnapshot(snapshot: LocalWorkspaceSnapshot): Result<Unit> =
        updateSnapshot { snapshot to Unit }

    private suspend fun <T> updateSnapshot(
        transform: (LocalWorkspaceSnapshot) -> Pair<LocalWorkspaceSnapshot, T>
    ): Result<T> = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val (next, value) = transform(stateFlow.value)
                writeSnapshotToDisk(next)
                stateFlow.value = next
                value
            }
        }
    }

    private fun readSnapshotFromDisk(): LocalWorkspaceSnapshot {
        val file = storageFile
        if (!file.exists()) return LocalWorkspaceSnapshot()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val profile = root.optJSONObject("profile")?.let(::decodeProfile)
            val customers = decodeArray(root.optJSONArray("customers"), ::decodeCustomer)
            val invoices = decodeArray(root.optJSONArray("invoices"), ::decodeInvoice)
            val quotations = decodeArray(root.optJSONArray("quotations"), ::decodeQuotation)
            val presets = decodeArray(root.optJSONArray("taxPresets"), ::decodeTaxPreset)
            val recurring = decodeArray(root.optJSONArray("recurringSchedules"), ::decodeRecurring)
            LocalWorkspaceSnapshot(
                profile = profile,
                customers = customers,
                invoices = invoices,
                quotations = quotations,
                taxPresets = presets,
                recurringSchedules = recurring
            )
        }.getOrElse { LocalWorkspaceSnapshot() }
    }

    private fun writeSnapshotToDisk(snapshot: LocalWorkspaceSnapshot) {
        val root = JSONObject().apply {
            if (snapshot.profile != null) {
                put("profile", encodeProfile(snapshot.profile))
            }
            put("customers", JSONArray().apply { snapshot.customers.forEach { put(encodeCustomer(it)) } })
            put("invoices", JSONArray().apply { snapshot.invoices.forEach { put(encodeInvoice(it)) } })
            put("quotations", JSONArray().apply { snapshot.quotations.forEach { put(encodeQuotation(it)) } })
            put("taxPresets", JSONArray().apply { snapshot.taxPresets.forEach { put(encodeTaxPreset(it)) } })
            put("recurringSchedules", JSONArray().apply { snapshot.recurringSchedules.forEach { put(encodeRecurring(it)) } })
        }
        val target = storageFile
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(root.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun <T> decodeArray(array: JSONArray?, mapper: (JSONObject) -> T): List<T> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { add(mapper(it)) }
            }
        }
    }

    private fun decodeStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                add(array.optString(i, ""))
            }
        }.filter { it.isNotBlank() }
    }

    private fun encodeStringList(list: List<String>): JSONArray =
        JSONArray().apply { list.forEach { put(it) } }

    private fun encodeLineItems(items: List<InvoiceLineItem>): JSONArray = JSONArray().apply {
        items.forEach { item ->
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
        decodeArray(array) { obj ->
            val qty = obj.optDouble("quantity", 1.0)
            val price = obj.optDouble("unitPrice", 0.0)
            InvoiceLineItem(
                description = obj.optString("description", ""),
                quantity = qty,
                unitPrice = price,
                amount = obj.optDouble("amount", qty * price)
            )
        }

    private fun encodeProfile(p: BusinessProfile): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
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
        put("updatedAtMillis", p.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
    }

    private fun decodeProfile(o: JSONObject): BusinessProfile {
        val updatedMillis = o.optLong("updatedAtMillis", 0L)
        val ts = if (updatedMillis > 0L) Timestamp(Date(updatedMillis)) else null
        return BusinessProfile(
            id = o.optString("id", "business"),
            userId = o.optString("userId", workspaceId),
            businessName = o.optString("businessName", ""),
            gstNumber = o.optString("gstNumber", ""),
            address = o.optString("address", ""),
            email = o.optString("email", ""),
            phonePrimary = o.optString("phonePrimary", ""),
            phoneSecondary = o.optString("phoneSecondary", ""),
            supportPhone = o.optString("supportPhone", ""),
            supportEmail = o.optString("supportEmail", ""),
            invoicePrefix = o.optString("invoicePrefix", "INV"),
            nextInvoiceNumber = o.optLong("nextInvoiceNumber", 1L),
            nonGstPrefix = o.optString("nonGstPrefix", "BILL"),
            nextNonGstInvoiceNumber = o.optLong("nextNonGstInvoiceNumber", 1L),
            quotationPrefix = o.optString("quotationPrefix", "QTN"),
            nextQuotationNumber = o.optLong("nextQuotationNumber", 1L),
            defaultCurrency = o.optString("defaultCurrency", "INR"),
            defaultTax1Label = o.optString("defaultTax1Label", "CGST"),
            defaultTax1Rate = o.optDouble("defaultTax1Rate", 9.0),
            defaultTax2Label = o.optString("defaultTax2Label", "SGST"),
            defaultTax2Rate = o.optDouble("defaultTax2Rate", 9.0),
            useDualTax = o.optBoolean("useDualTax", true),
            terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultTerms },
            signatoryLabel = o.optString("signatoryLabel", "Authorised Signature"),
            logoBase64 = o.optString("logoBase64", ""),
            watermarkEnabled = o.optBoolean("watermarkEnabled", true),
            recurringRemindersEnabled = o.optBoolean("recurringRemindersEnabled", true),
            recoveryEmail = o.optString("recoveryEmail", ""),
            linkedLocalUserId = o.optString("linkedLocalUserId", ""),
            updatedAt = ts
        )
    }

    private fun encodeCustomer(c: Customer): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("userId", c.userId)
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
        id = o.optString("id", ""),
        userId = o.optString("userId", workspaceId),
        accountName = o.optString("accountName", ""),
        registeredAddress = o.optString("registeredAddress", ""),
        shippingAddress = o.optString("shippingAddress", ""),
        panNumber = o.optString("panNumber", ""),
        gstNumber = o.optString("gstNumber", ""),
        phone = o.optString("phone", ""),
        email = o.optString("email", ""),
        preferredCurrency = o.optString("preferredCurrency", "INR"),
        notes = o.optString("notes", "")
    )

    private fun encodeInvoice(inv: Invoice): JSONObject = JSONObject().apply {
        put("id", inv.id)
        put("userId", inv.userId)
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
        val createdMillis = o.optLong("createdAtMillis", 0L)
        return Invoice(
            id = o.optString("id", ""),
            userId = o.optString("userId", workspaceId),
            invoiceNumber = o.optString("invoiceNumber", ""),
            issueDateMillis = o.optLong("issueDateMillis", System.currentTimeMillis()),
            dueDateMillis = o.optLong("dueDateMillis", System.currentTimeMillis()),
            status = o.optString("status", InvoiceStatus.PENDING.name),
            currencyCode = o.optString("currencyCode", "INR"),
            customerId = o.optString("customerId", ""),
            customerName = o.optString("customerName", ""),
            customerRegisteredAddress = o.optString("customerRegisteredAddress", ""),
            customerShippingAddress = o.optString("customerShippingAddress", ""),
            customerPan = o.optString("customerPan", ""),
            customerGst = o.optString("customerGst", ""),
            customerPhone = o.optString("customerPhone", ""),
            customerEmail = o.optString("customerEmail", ""),
            businessName = o.optString("businessName", ""),
            businessGst = o.optString("businessGst", ""),
            businessAddress = o.optString("businessAddress", ""),
            businessEmail = o.optString("businessEmail", ""),
            businessPhones = o.optString("businessPhones", ""),
            supportPhone = o.optString("supportPhone", ""),
            supportEmail = o.optString("supportEmail", ""),
            signatoryLabel = o.optString("signatoryLabel", "Authorised Signature"),
            items = decodeLineItems(o.optJSONArray("items")),
            subtotal = o.optDouble("subtotal", 0.0),
            tax1Label = o.optString("tax1Label", "CGST"),
            tax1Rate = o.optDouble("tax1Rate", 9.0),
            tax1Amount = o.optDouble("tax1Amount", 0.0),
            tax2Label = o.optString("tax2Label", "SGST"),
            tax2Rate = o.optDouble("tax2Rate", 9.0),
            tax2Amount = o.optDouble("tax2Amount", 0.0),
            useDualTax = o.optBoolean("useDualTax", true),
            isNonGst = o.optBoolean("isNonGst", false),
            grandTotal = o.optDouble("grandTotal", 0.0),
            amountInWords = o.optString("amountInWords", ""),
            terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultTerms },
            createdAt = if (createdMillis > 0L) Timestamp(Date(createdMillis)) else null
        )
    }

    private fun encodeQuotation(q: Quotation): JSONObject = JSONObject().apply {
        put("id", q.id)
        put("userId", q.userId)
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
        val createdMillis = o.optLong("createdAtMillis", 0L)
        return Quotation(
            id = o.optString("id", ""),
            userId = o.optString("userId", workspaceId),
            quotationNumber = o.optString("quotationNumber", ""),
            issueDateMillis = o.optLong("issueDateMillis", System.currentTimeMillis()),
            validUntilMillis = o.optLong("validUntilMillis", System.currentTimeMillis()),
            status = o.optString("status", QuotationStatus.DRAFT.name),
            currencyCode = o.optString("currencyCode", "INR"),
            customerId = o.optString("customerId", ""),
            customerName = o.optString("customerName", ""),
            customerRegisteredAddress = o.optString("customerRegisteredAddress", ""),
            customerShippingAddress = o.optString("customerShippingAddress", ""),
            customerPan = o.optString("customerPan", ""),
            customerGst = o.optString("customerGst", ""),
            customerPhone = o.optString("customerPhone", ""),
            customerEmail = o.optString("customerEmail", ""),
            businessName = o.optString("businessName", ""),
            businessGst = o.optString("businessGst", ""),
            businessAddress = o.optString("businessAddress", ""),
            businessEmail = o.optString("businessEmail", ""),
            businessPhones = o.optString("businessPhones", ""),
            supportPhone = o.optString("supportPhone", ""),
            supportEmail = o.optString("supportEmail", ""),
            signatoryLabel = o.optString("signatoryLabel", "Authorised Signature"),
            items = decodeLineItems(o.optJSONArray("items")),
            subtotal = o.optDouble("subtotal", 0.0),
            tax1Label = o.optString("tax1Label", "CGST"),
            tax1Rate = o.optDouble("tax1Rate", 9.0),
            tax1Amount = o.optDouble("tax1Amount", 0.0),
            tax2Label = o.optString("tax2Label", "SGST"),
            tax2Rate = o.optDouble("tax2Rate", 9.0),
            tax2Amount = o.optDouble("tax2Amount", 0.0),
            useDualTax = o.optBoolean("useDualTax", true),
            nonGst = o.optBoolean("nonGst", false),
            grandTotal = o.optDouble("grandTotal", 0.0),
            amountInWords = o.optString("amountInWords", ""),
            terms = decodeStringList(o.optJSONArray("terms")).ifEmpty { DefaultBillingConfig.defaultQuotationTerms },
            notes = o.optString("notes", ""),
            convertedInvoiceId = o.optString("convertedInvoiceId", ""),
            convertedInvoiceNumber = o.optString("convertedInvoiceNumber", ""),
            createdAt = if (createdMillis > 0L) Timestamp(Date(createdMillis)) else null
        )
    }

    private fun encodeTaxPreset(t: TaxPreset): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("userId", t.userId)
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
        id = o.optString("id", ""),
        userId = o.optString("userId", workspaceId),
        name = o.optString("name", ""),
        region = o.optString("region", ""),
        currencyCode = o.optString("currencyCode", "INR"),
        tax1Label = o.optString("tax1Label", "CGST"),
        tax1Rate = o.optDouble("tax1Rate", 9.0),
        tax2Label = o.optString("tax2Label", "SGST"),
        tax2Rate = o.optDouble("tax2Rate", 9.0),
        useDualTax = o.optBoolean("useDualTax", true)
    )

    private fun encodeRecurring(r: RecurringSchedule): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("userId", r.userId)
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
        id = o.optString("id", ""),
        userId = o.optString("userId", workspaceId),
        title = o.optString("title", ""),
        customerId = o.optString("customerId", ""),
        customerName = o.optString("customerName", ""),
        currencyCode = o.optString("currencyCode", "INR"),
        frequency = o.optString("frequency", BillingFrequency.MONTHLY.name),
        nextDueDateMillis = o.optLong("nextDueDateMillis", System.currentTimeMillis()),
        lastGeneratedDateMillis = o.optLong("lastGeneratedDateMillis", 0L),
        active = o.optBoolean("active", true),
        items = decodeLineItems(o.optJSONArray("items")),
        tax1Label = o.optString("tax1Label", "CGST"),
        tax1Rate = o.optDouble("tax1Rate", 9.0),
        tax2Label = o.optString("tax2Label", "SGST"),
        tax2Rate = o.optDouble("tax2Rate", 9.0),
        useDualTax = o.optBoolean("useDualTax", true),
        estimatedTotal = o.optDouble("estimatedTotal", 0.0)
    )

    companion object {
        fun sanitizeWorkspaceKey(rawId: String): String {
            val cleaned = rawId.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            return cleaned.ifBlank { "guest" }.take(48)
        }
    }
}
