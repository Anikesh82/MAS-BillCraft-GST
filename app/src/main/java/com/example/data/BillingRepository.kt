package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class ObservedInvoices(
    val invoices: List<Invoice>,
    val syncMetadata: SyncMetadata
)

data class ObservedQuotations(
    val quotations: List<Quotation>,
    val syncMetadata: SyncMetadata
)

class BillingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : BillingDataSource {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user write.")
        }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- Business Profile ---

    override fun observeBusinessProfile(userId: String): Flow<BusinessProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/profile/business"
        emitAll(
            userRoot(uid).collection("profile").document("business")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            BusinessProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    override suspend fun saveBusinessProfile(
        userId: String,
        profile: BusinessProfile,
        existsInCloud: Boolean
    ): Result<Unit> {
        val path = "users/$userId/profile/business"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("profile").document("business")
            val sanitizedTerms = profile.terms
                .map { it.trim().take(240) }
                .filter { it.isNotEmpty() }
                .take(15)

            val mutableFields = mutableMapOf<String, Any>(
                "businessName" to profile.businessName.trim().take(120),
                "gstNumber" to profile.gstNumber.trim().uppercase().take(30),
                "address" to profile.address.trim().take(350),
                "email" to profile.email.trim().take(120),
                "phonePrimary" to profile.phonePrimary.trim().take(30),
                "phoneSecondary" to profile.phoneSecondary.trim().take(30),
                "supportPhone" to profile.supportPhone.trim().take(30),
                "supportEmail" to profile.supportEmail.trim().take(120),
                "invoicePrefix" to profile.invoicePrefix.trim().uppercase().ifEmpty { "INV" }.take(16),
                "nextInvoiceNumber" to profile.nextInvoiceNumber.coerceIn(1L, 9_999_999L),
                "nonGstPrefix" to profile.nonGstPrefix.trim().uppercase().ifEmpty { "BILL" }.take(16),
                "nextNonGstInvoiceNumber" to profile.nextNonGstInvoiceNumber.coerceIn(1L, 9_999_999L),
                "quotationPrefix" to profile.quotationPrefix.trim().uppercase().ifEmpty { "QTN" }.take(16),
                "nextQuotationNumber" to profile.nextQuotationNumber.coerceIn(1L, 9_999_999L),
                "defaultCurrency" to profile.defaultCurrency.trim().uppercase().ifEmpty { "INR" }.take(6),
                "defaultTax1Label" to profile.defaultTax1Label.trim().ifEmpty { "CGST" }.take(24),
                "defaultTax1Rate" to profile.defaultTax1Rate.coerceIn(0.0, 100.0),
                "defaultTax2Label" to profile.defaultTax2Label.trim().take(24),
                "defaultTax2Rate" to profile.defaultTax2Rate.coerceIn(0.0, 100.0),
                "useDualTax" to profile.useDualTax,
                "terms" to sanitizedTerms,
                "signatoryLabel" to profile.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
                "logoBase64" to profile.logoBase64.take(250_000),
                "watermarkEnabled" to profile.watermarkEnabled,
                "recurringRemindersEnabled" to profile.recurringRemindersEnabled,
                "recoveryEmail" to profile.recoveryEmail.trim().take(120),
                "linkedLocalUserId" to profile.linkedLocalUserId.trim().uppercase().take(24),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (existsInCloud) {
                docRef.update(mutableFields).await()
            } else {
                mutableFields["userId"] = uid
                mutableFields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(mutableFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsInCloud) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun incrementInvoiceSequence(userId: String, nextNumber: Long): Result<Unit> =
        updateInvoiceSequence(userId, nextNumber, isNonGst = false)

    override suspend fun updateInvoiceSequence(
        userId: String,
        nextNumber: Long,
        isNonGst: Boolean
    ): Result<Unit> {
        val path = "users/$userId/profile/business"
        val fieldName = if (isNonGst) "nextNonGstInvoiceNumber" else "nextInvoiceNumber"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("profile").document("business")
                .update(
                    mapOf(
                        fieldName to nextNumber.coerceIn(1L, 9_999_999L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateQuotationSequence(userId: String, nextNumber: Long): Result<Unit> {
        val path = "users/$userId/profile/business"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("profile").document("business")
                .update(
                    mapOf(
                        "nextQuotationNumber" to nextNumber.coerceIn(1L, 9_999_999L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Customers ---

    override fun observeCustomers(userId: String): Flow<List<Customer>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/customers"
        emitAll(
            userRoot(uid).collection("customers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Customer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.accountName.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    override suspend fun saveCustomer(userId: String, customer: Customer): Result<String> {
        val isUpdate = customer.id.isNotBlank()
        val path = "users/$userId/customers/${customer.id.ifBlank { "new" }}"
        return try {
            val uid = requireUserId(userId)
            val collection = userRoot(uid).collection("customers")
            val docRef = if (isUpdate) collection.document(customer.id) else collection.document()
            val fields = mutableMapOf<String, Any>(
                "accountName" to customer.accountName.trim().take(140),
                "registeredAddress" to customer.registeredAddress.trim().take(350),
                "shippingAddress" to customer.shippingAddress.trim().take(350),
                "panNumber" to customer.panNumber.trim().uppercase().take(20),
                "gstNumber" to customer.gstNumber.trim().uppercase().take(30),
                "phone" to customer.phone.trim().take(30),
                "email" to customer.email.trim().take(120),
                "preferredCurrency" to customer.preferredCurrency.trim().uppercase().ifEmpty { "INR" }.take(6),
                "notes" to customer.notes.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteCustomer(userId: String, customerId: String): Result<Unit> {
        val path = "users/$userId/customers/$customerId"
        return try {
            val uid = requireUserId(userId)
            require(customerId.isNotBlank()) { "Customer ID cannot be blank" }
            userRoot(uid).collection("customers").document(customerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Invoices ---

    override fun observeInvoices(userId: String): Flow<ObservedInvoices> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/invoices"
        emitAll(
            userRoot(uid).collection("invoices")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        Invoice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Invoice> { it.issueDateMillis }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                    ObservedInvoices(
                        invoices = list,
                        syncMetadata = SyncMetadata(
                            fromCache = snapshot.metadata.isFromCache,
                            pendingWrites = snapshot.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    override suspend fun saveInvoice(userId: String, invoice: Invoice): Result<String> {
        val isUpdate = invoice.id.isNotBlank()
        val path = "users/$userId/invoices/${invoice.id.ifBlank { "new" }}"
        return try {
            val uid = requireUserId(userId)
            val collection = userRoot(uid).collection("invoices")
            val docRef = if (isUpdate) collection.document(invoice.id) else collection.document()
            val itemMaps = invoice.items.take(50).map { it.toMap() }
            require(itemMaps.isNotEmpty()) { "Invoice must have at least one line item" }

            val fields = mutableMapOf<String, Any>(
                "invoiceNumber" to invoice.invoiceNumber.trim().take(40),
                "issueDateMillis" to invoice.issueDateMillis.coerceAtLeast(0L),
                "dueDateMillis" to invoice.dueDateMillis.coerceAtLeast(0L),
                "status" to invoice.parsedStatus().name,
                "currencyCode" to invoice.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                "customerId" to invoice.customerId.trim().take(128),
                "customerName" to invoice.customerName.trim().take(140),
                "customerRegisteredAddress" to invoice.customerRegisteredAddress.trim().take(350),
                "customerShippingAddress" to invoice.customerShippingAddress.trim().take(350),
                "customerPan" to invoice.customerPan.trim().uppercase().take(20),
                "customerGst" to invoice.customerGst.trim().uppercase().take(30),
                "customerPhone" to invoice.customerPhone.trim().take(30),
                "customerEmail" to invoice.customerEmail.trim().take(120),
                "businessName" to invoice.businessName.trim().ifEmpty { "My Business" }.take(140),
                "businessGst" to invoice.businessGst.trim().uppercase().take(30),
                "businessAddress" to invoice.businessAddress.trim().take(350),
                "businessEmail" to invoice.businessEmail.trim().take(120),
                "businessPhones" to invoice.businessPhones.trim().take(80),
                "supportPhone" to invoice.supportPhone.trim().take(30),
                "supportEmail" to invoice.supportEmail.trim().take(120),
                "signatoryLabel" to invoice.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
                "items" to itemMaps,
                "subtotal" to invoice.subtotal.coerceAtLeast(0.0),
                "tax1Label" to invoice.tax1Label.trim().take(24),
                "tax1Rate" to invoice.tax1Rate.coerceIn(0.0, 100.0),
                "tax1Amount" to invoice.tax1Amount.coerceAtLeast(0.0),
                "tax2Label" to invoice.tax2Label.trim().take(24),
                "tax2Rate" to invoice.tax2Rate.coerceIn(0.0, 100.0),
                "tax2Amount" to invoice.tax2Amount.coerceAtLeast(0.0),
                "useDualTax" to invoice.useDualTax,
                "isNonGst" to invoice.isNonGst,
                "grandTotal" to invoice.grandTotal.coerceAtLeast(0.0),
                "amountInWords" to invoice.amountInWords.trim().ifEmpty { "Zero Only" }.take(400),
                "terms" to invoice.terms.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(15),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateInvoiceStatus(
        userId: String,
        invoiceId: String,
        status: InvoiceStatus
    ): Result<Unit> {
        val path = "users/$userId/invoices/$invoiceId"
        return try {
            val uid = requireUserId(userId)
            require(invoiceId.isNotBlank()) { "Invoice ID cannot be blank" }
            userRoot(uid).collection("invoices").document(invoiceId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteInvoice(userId: String, invoiceId: String): Result<Unit> {
        val path = "users/$userId/invoices/$invoiceId"
        return try {
            val uid = requireUserId(userId)
            require(invoiceId.isNotBlank()) { "Invoice ID cannot be blank" }
            userRoot(uid).collection("invoices").document(invoiceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Quotations (Strictly separate from Invoices) ---

    override fun observeQuotations(userId: String): Flow<ObservedQuotations> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/quotations"
        emitAll(
            userRoot(uid).collection("quotations")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        Quotation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Quotation> { it.issueDateMillis }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                    ObservedQuotations(
                        quotations = list,
                        syncMetadata = SyncMetadata(
                            fromCache = snapshot.metadata.isFromCache,
                            pendingWrites = snapshot.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    override suspend fun saveQuotation(userId: String, quotation: Quotation): Result<String> {
        val isUpdate = quotation.id.isNotBlank()
        val path = "users/$userId/quotations/${quotation.id.ifBlank { "new" }}"
        return try {
            val uid = requireUserId(userId)
            val collection = userRoot(uid).collection("quotations")
            val docRef = if (isUpdate) collection.document(quotation.id) else collection.document()
            val itemMaps = quotation.items.take(50).map { it.toMap() }
            require(itemMaps.isNotEmpty()) { "Quotation must have at least one line item" }

            val persistedStatus = when (val parsed = quotation.parsedStatus()) {
                QuotationStatus.EXPIRED -> QuotationStatus.SENT.name
                else -> parsed.name
            }

            val fields = mutableMapOf<String, Any>(
                "quotationNumber" to quotation.quotationNumber.trim().take(40),
                "issueDateMillis" to quotation.issueDateMillis.coerceAtLeast(0L),
                "validUntilMillis" to quotation.validUntilMillis.coerceAtLeast(0L),
                "status" to persistedStatus,
                "currencyCode" to quotation.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                "customerId" to quotation.customerId.trim().take(128),
                "customerName" to quotation.customerName.trim().take(140),
                "customerRegisteredAddress" to quotation.customerRegisteredAddress.trim().take(350),
                "customerShippingAddress" to quotation.customerShippingAddress.trim().take(350),
                "customerPan" to quotation.customerPan.trim().uppercase().take(20),
                "customerGst" to quotation.customerGst.trim().uppercase().take(30),
                "customerPhone" to quotation.customerPhone.trim().take(30),
                "customerEmail" to quotation.customerEmail.trim().take(120),
                "businessName" to quotation.businessName.trim().ifEmpty { "My Business" }.take(140),
                "businessGst" to quotation.businessGst.trim().uppercase().take(30),
                "businessAddress" to quotation.businessAddress.trim().take(350),
                "businessEmail" to quotation.businessEmail.trim().take(120),
                "businessPhones" to quotation.businessPhones.trim().take(80),
                "supportPhone" to quotation.supportPhone.trim().take(30),
                "supportEmail" to quotation.supportEmail.trim().take(120),
                "signatoryLabel" to quotation.signatoryLabel.trim().ifEmpty { "Authorised Signature" }.take(80),
                "items" to itemMaps,
                "subtotal" to quotation.subtotal.coerceAtLeast(0.0),
                "tax1Label" to quotation.tax1Label.trim().take(24),
                "tax1Rate" to quotation.tax1Rate.coerceIn(0.0, 100.0),
                "tax1Amount" to quotation.tax1Amount.coerceAtLeast(0.0),
                "tax2Label" to quotation.tax2Label.trim().take(24),
                "tax2Rate" to quotation.tax2Rate.coerceIn(0.0, 100.0),
                "tax2Amount" to quotation.tax2Amount.coerceAtLeast(0.0),
                "useDualTax" to quotation.useDualTax,
                "nonGst" to quotation.nonGst,
                "grandTotal" to quotation.grandTotal.coerceAtLeast(0.0),
                "amountInWords" to quotation.amountInWords.trim().ifEmpty { "Zero Only" }.take(400),
                "terms" to quotation.terms.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(15),
                "notes" to quotation.notes.trim().take(400),
                "convertedInvoiceId" to quotation.convertedInvoiceId.trim().take(128),
                "convertedInvoiceNumber" to quotation.convertedInvoiceNumber.trim().take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateQuotationStatus(
        userId: String,
        quotationId: String,
        status: QuotationStatus
    ): Result<Unit> {
        val path = "users/$userId/quotations/$quotationId"
        return try {
            val uid = requireUserId(userId)
            require(quotationId.isNotBlank()) { "Quotation ID cannot be blank" }
            userRoot(uid).collection("quotations").document(quotationId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun markQuotationConverted(
        userId: String,
        quotationId: String,
        invoiceId: String,
        invoiceNumber: String
    ): Result<Unit> {
        val path = "users/$userId/quotations/$quotationId"
        return try {
            val uid = requireUserId(userId)
            require(quotationId.isNotBlank()) { "Quotation ID cannot be blank" }
            userRoot(uid).collection("quotations").document(quotationId)
                .update(
                    mapOf(
                        "status" to QuotationStatus.CONVERTED.name,
                        "convertedInvoiceId" to invoiceId.trim().take(128),
                        "convertedInvoiceNumber" to invoiceNumber.trim().take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteQuotation(userId: String, quotationId: String): Result<Unit> {
        val path = "users/$userId/quotations/$quotationId"
        return try {
            val uid = requireUserId(userId)
            require(quotationId.isNotBlank()) { "Quotation ID cannot be blank" }
            userRoot(uid).collection("quotations").document(quotationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Custom Regional Tax Presets ---

    override fun observeTaxPresets(userId: String): Flow<List<TaxPreset>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/taxPresets"
        emitAll(
            userRoot(uid).collection("taxPresets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaxPreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    override suspend fun saveTaxPreset(userId: String, preset: TaxPreset): Result<String> {
        val isUpdate = preset.id.isNotBlank() && !preset.id.startsWith("builtin_")
        val path = "users/$userId/taxPresets/${preset.id.ifBlank { "new" }}"
        return try {
            val uid = requireUserId(userId)
            val collection = userRoot(uid).collection("taxPresets")
            val docRef = if (isUpdate) collection.document(preset.id) else collection.document()
            val fields = mutableMapOf<String, Any>(
                "name" to preset.name.trim().take(80),
                "region" to preset.region.trim().take(60),
                "currencyCode" to preset.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                "tax1Label" to preset.tax1Label.trim().ifEmpty { "Tax" }.take(24),
                "tax1Rate" to preset.tax1Rate.coerceIn(0.0, 100.0),
                "tax2Label" to preset.tax2Label.trim().take(24),
                "tax2Rate" to preset.tax2Rate.coerceIn(0.0, 100.0),
                "useDualTax" to preset.useDualTax,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTaxPreset(userId: String, presetId: String): Result<Unit> {
        val path = "users/$userId/taxPresets/$presetId"
        return try {
            val uid = requireUserId(userId)
            require(presetId.isNotBlank()) { "Preset ID cannot be blank" }
            userRoot(uid).collection("taxPresets").document(presetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Recurring Billing Schedules ---

    override fun observeRecurringSchedules(userId: String): Flow<List<RecurringSchedule>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/recurringSchedules"
        emitAll(
            userRoot(uid).collection("recurringSchedules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RecurringSchedule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.nextDueDateMillis }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    override suspend fun getActiveDueSchedules(userId: String, cutoffMillis: Long): List<RecurringSchedule> {
        val path = "users/$userId/recurringSchedules"
        return try {
            val uid = requireUserId(userId)
            val snap = userRoot(uid).collection("recurringSchedules").get().await()
            snap.toObjects(
                RecurringSchedule::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).filter { it.active && it.nextDueDateMillis <= cutoffMillis }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    override suspend fun saveRecurringSchedule(userId: String, schedule: RecurringSchedule): Result<String> {
        val isUpdate = schedule.id.isNotBlank()
        val path = "users/$userId/recurringSchedules/${schedule.id.ifBlank { "new" }}"
        return try {
            val uid = requireUserId(userId)
            val collection = userRoot(uid).collection("recurringSchedules")
            val docRef = if (isUpdate) collection.document(schedule.id) else collection.document()
            val itemMaps = schedule.items.take(50).map { it.toMap() }
            require(itemMaps.isNotEmpty()) { "Recurring schedule requires at least one line item" }

            val fields = mutableMapOf<String, Any>(
                "title" to schedule.title.trim().take(120),
                "customerId" to schedule.customerId.trim().take(128),
                "customerName" to schedule.customerName.trim().take(140),
                "currencyCode" to schedule.currencyCode.trim().uppercase().ifEmpty { "INR" }.take(6),
                "frequency" to schedule.parsedFrequency().name,
                "nextDueDateMillis" to schedule.nextDueDateMillis.coerceAtLeast(0L),
                "lastGeneratedDateMillis" to schedule.lastGeneratedDateMillis.coerceAtLeast(0L),
                "active" to schedule.active,
                "items" to itemMaps,
                "tax1Label" to schedule.tax1Label.trim().take(24),
                "tax1Rate" to schedule.tax1Rate.coerceIn(0.0, 100.0),
                "tax2Label" to schedule.tax2Label.trim().take(24),
                "tax2Rate" to schedule.tax2Rate.coerceIn(0.0, 100.0),
                "useDualTax" to schedule.useDualTax,
                "estimatedTotal" to schedule.estimatedTotal.coerceAtLeast(0.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleRecurringActive(
        userId: String,
        scheduleId: String,
        active: Boolean
    ): Result<Unit> {
        val path = "users/$userId/recurringSchedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("recurringSchedules").document(scheduleId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun advanceRecurringSchedule(
        userId: String,
        scheduleId: String,
        nextDueDateMillis: Long,
        lastGeneratedDateMillis: Long
    ): Result<Unit> {
        val path = "users/$userId/recurringSchedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("recurringSchedules").document(scheduleId)
                .update(
                    mapOf(
                        "nextDueDateMillis" to nextDueDateMillis.coerceAtLeast(0L),
                        "lastGeneratedDateMillis" to lastGeneratedDateMillis.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteRecurringSchedule(userId: String, scheduleId: String): Result<Unit> {
        val path = "users/$userId/recurringSchedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("recurringSchedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        private const val TAG = "BillingRepository"

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val databaseId = context.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(databaseId)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
                instance.firestoreSettings = settings
            } catch (e: IllegalStateException) {
                // Settings were already applied on an earlier initialization of this singleton instance.
                Log.d(TAG, "Firestore persistent cache settings already active")
            }
            return instance
        }
    }
}
