package com.example.data

import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import com.example.viewmodel.BillingWorkspaceState
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class WorkspaceRecordCounts(
    val hasProfile: Boolean = false,
    val businessName: String = "",
    val customerCount: Int = 0,
    val invoiceCount: Int = 0,
    val quotationCount: Int = 0,
    val taxPresetCount: Int = 0,
    val recurringCount: Int = 0
) {
    val totalItems: Int
        get() = (if (hasProfile) 1 else 0) + customerCount + invoiceCount + quotationCount + taxPresetCount + recurringCount

    val hasAnyBillingData: Boolean
        get() = hasProfile || customerCount > 0 || invoiceCount > 0 || quotationCount > 0 || taxPresetCount > 0 || recurringCount > 0
}

data class CloudMigrationPreview(
    val local: WorkspaceRecordCounts,
    val cloud: WorkspaceRecordCounts,
    val cloudReachable: Boolean
)

data class CloudMigrationResult(
    val uploadedProfile: Boolean = false,
    val uploadedCustomers: Int = 0,
    val uploadedInvoices: Int = 0,
    val uploadedQuotations: Int = 0,
    val uploadedPresets: Int = 0,
    val uploadedSchedules: Int = 0,
    val skippedDuplicates: Int = 0
) {
    val totalUploaded: Int
        get() = (if (uploadedProfile) 1 else 0) + uploadedCustomers + uploadedInvoices + uploadedQuotations + uploadedPresets + uploadedSchedules
}

/**
 * Inspects local vs server record counts and performs deduplicated, user-confirmed
 * migrations between LocalBillingStore and Firestore BillingRepository.
 */
object CloudBackupMigrationHelper {

    suspend fun inspectLocalCounts(localStore: LocalBillingStore): WorkspaceRecordCounts {
        val snap = localStore.getSnapshot()
        return WorkspaceRecordCounts(
            hasProfile = snap.profile?.configured() == true,
            businessName = snap.profile?.businessName.orEmpty(),
            customerCount = snap.customers.size,
            invoiceCount = snap.invoices.size,
            quotationCount = snap.quotations.size,
            taxPresetCount = snap.taxPresets.size,
            recurringCount = snap.recurringSchedules.size
        )
    }

    suspend fun inspectCloudCounts(
        db: FirebaseFirestore,
        uid: String
    ): Pair<Boolean, WorkspaceRecordCounts> {
        return try {
            val root = db.collection("users").document(uid)
            val profileSnap = root.collection("profile").document("business").get().await()
            val cloudProfile = if (profileSnap.exists()) {
                profileSnap.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            val customersSnap = root.collection("customers").get().await()
            val invoicesSnap = root.collection("invoices").get().await()
            val quotationsSnap = root.collection("quotations").get().await()
            val presetsSnap = root.collection("taxPresets").get().await()
            val schedulesSnap = root.collection("recurringSchedules").get().await()

            true to WorkspaceRecordCounts(
                hasProfile = cloudProfile?.configured() == true,
                businessName = cloudProfile?.businessName.orEmpty(),
                customerCount = customersSnap.size(),
                invoiceCount = invoicesSnap.size(),
                quotationCount = quotationsSnap.size(),
                taxPresetCount = presetsSnap.size(),
                recurringCount = schedulesSnap.size()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false to WorkspaceRecordCounts()
        }
    }

    suspend fun inspectForBackupActivation(
        localStore: LocalBillingStore,
        db: FirebaseFirestore,
        uid: String
    ): CloudMigrationPreview {
        val local = inspectLocalCounts(localStore)
        val (reachable, cloud) = inspectCloudCounts(db, uid)
        return CloudMigrationPreview(
            local = local,
            cloud = cloud,
            cloudReachable = reachable
        )
    }

    suspend fun migrateLocalToCloud(
        localStore: LocalBillingStore,
        db: FirebaseFirestore,
        repository: BillingRepository,
        uid: String,
        recoveryEmail: String? = null,
        linkedLocalUserId: String? = null
    ): Result<CloudMigrationResult> = runCatching {
        val localSnap = localStore.getSnapshot()
        val root = db.collection("users").document(uid)

        val profileDoc = root.collection("profile").document("business").get().await()
        val cloudProfile = if (profileDoc.exists()) {
            profileDoc.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
            null
        }
        val cloudCustomers = root.collection("customers").get().await().toObjects(
            Customer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val cloudInvoices = root.collection("invoices").get().await().toObjects(
            Invoice::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val cloudQuotations = root.collection("quotations").get().await().toObjects(
            Quotation::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val cloudPresets = root.collection("taxPresets").get().await().toObjects(
            TaxPreset::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val cloudSchedules = root.collection("recurringSchedules").get().await().toObjects(
            RecurringSchedule::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )

        var uploadedProfile = false
        val localProfile = localSnap.profile
        val resolvedRecoveryEmail = recoveryEmail?.trim()?.take(120)?.ifBlank { null }
            ?: localProfile?.recoveryEmail?.trim()?.take(120)?.ifBlank { null }
            ?: localProfile?.email?.trim()?.take(120)?.ifBlank { null }
            ?: cloudProfile?.recoveryEmail?.trim()?.take(120).orEmpty()
        val resolvedLocalId = linkedLocalUserId?.trim()?.uppercase()?.take(24)?.ifBlank { null }
            ?: localProfile?.linkedLocalUserId?.trim()?.uppercase()?.take(24)?.ifBlank { null }
            ?: cloudProfile?.linkedLocalUserId?.trim()?.uppercase()?.take(24).orEmpty()

        if (cloudProfile == null) {
            if (localProfile != null || resolvedRecoveryEmail.isNotBlank() || resolvedLocalId.isNotBlank()) {
                val baseProfile = localProfile ?: BusinessProfile(userId = uid)
                val toSave = baseProfile.copy(
                    id = "business",
                    userId = uid,
                    recoveryEmail = resolvedRecoveryEmail.ifBlank { baseProfile.email },
                    linkedLocalUserId = resolvedLocalId
                )
                repository.saveBusinessProfile(uid, toSave, existsInCloud = false).getOrThrow()
                uploadedProfile = localProfile?.configured() == true
            }
        } else if (localProfile != null) {
            val nextGstSeq = maxOf(cloudProfile.nextInvoiceNumber, localProfile.nextInvoiceNumber)
            val nextNonGstSeq = maxOf(cloudProfile.nextNonGstInvoiceNumber, localProfile.nextNonGstInvoiceNumber)
            val nextQtnSeq = maxOf(cloudProfile.nextQuotationNumber, localProfile.nextQuotationNumber)
            val merged = cloudProfile.copy(
                businessName = cloudProfile.businessName.ifBlank { localProfile.businessName },
                gstNumber = cloudProfile.gstNumber.ifBlank { localProfile.gstNumber },
                address = cloudProfile.address.ifBlank { localProfile.address },
                email = cloudProfile.email.ifBlank { localProfile.email },
                phonePrimary = cloudProfile.phonePrimary.ifBlank { localProfile.phonePrimary },
                phoneSecondary = cloudProfile.phoneSecondary.ifBlank { localProfile.phoneSecondary },
                supportPhone = cloudProfile.supportPhone.ifBlank { localProfile.supportPhone },
                supportEmail = cloudProfile.supportEmail.ifBlank { localProfile.supportEmail },
                nextInvoiceNumber = nextGstSeq,
                nextNonGstInvoiceNumber = nextNonGstSeq,
                nextQuotationNumber = nextQtnSeq,
                logoBase64 = cloudProfile.logoBase64.ifBlank { localProfile.logoBase64 },
                recoveryEmail = resolvedRecoveryEmail.ifBlank { cloudProfile.recoveryEmail },
                linkedLocalUserId = resolvedLocalId.ifBlank { cloudProfile.linkedLocalUserId }
            )
            if (merged != cloudProfile) {
                repository.saveBusinessProfile(uid, merged, existsInCloud = true).getOrThrow()
            }
        }

        // Migrate customers & maintain local->cloud customer ID mapping
        val customerIdMap = mutableMapOf<String, String>()
        var uploadedCustomers = 0
        var skipped = 0

        localSnap.customers.forEach { localCust ->
            val match = cloudCustomers.firstOrNull { existing ->
                existing.accountName.trim().equals(localCust.accountName.trim(), ignoreCase = true) &&
                    existing.gstNumber.trim().equals(localCust.gstNumber.trim(), ignoreCase = true) &&
                    existing.phone.trim() == localCust.phone.trim()
            }
            if (match != null) {
                if (localCust.id.isNotBlank()) customerIdMap[localCust.id] = match.id
                skipped++
            } else {
                val createdId = repository.saveCustomer(
                    uid,
                    localCust.copy(
                        id = "",
                        userId = uid,
                        accountName = localCust.accountName.trim().ifBlank { "Customer" }.take(140)
                    )
                ).getOrThrow()
                if (localCust.id.isNotBlank()) customerIdMap[localCust.id] = createdId
                uploadedCustomers++
            }
        }

        // Migrate invoices (dedup by invoiceNumber + grandTotal + customerName)
        var uploadedInvoices = 0
        localSnap.invoices.forEachIndexed { idx, localInv ->
            if (localInv.items.isEmpty()) {
                skipped++
                return@forEachIndexed
            }
            val safeNumber = localInv.invoiceNumber.trim().ifBlank { "INV-${idx + 1}" }.take(40)
            val safeCustomerName = localInv.customerName.trim().ifBlank { "Walk-in Client" }.take(140)
            val duplicate = cloudInvoices.any { existing ->
                existing.invoiceNumber.trim().equals(safeNumber, ignoreCase = true) &&
                    kotlin.math.abs(existing.grandTotal - localInv.grandTotal) < 0.01 &&
                    existing.customerName.trim().equals(safeCustomerName, ignoreCase = true)
            }
            if (duplicate) {
                skipped++
            } else {
                val remappedCustId = customerIdMap[localInv.customerId] ?: localInv.customerId
                repository.saveInvoice(
                    uid,
                    localInv.copy(
                        id = "",
                        userId = uid,
                        invoiceNumber = safeNumber,
                        customerId = remappedCustId,
                        customerName = safeCustomerName,
                        businessName = localInv.businessName.trim().ifBlank { "My Business" }.take(140),
                        amountInWords = localInv.amountInWords.trim().ifBlank { "Zero Only" }.take(400)
                    )
                ).getOrThrow()
                uploadedInvoices++
            }
        }

        // Migrate quotations (dedup by quotationNumber + grandTotal + customerName)
        var uploadedQuotations = 0
        localSnap.quotations.forEachIndexed { idx, localQtn ->
            if (localQtn.items.isEmpty()) {
                skipped++
                return@forEachIndexed
            }
            val safeNumber = localQtn.quotationNumber.trim().ifBlank { "QTN-${idx + 1}" }.take(40)
            val safeCustomerName = localQtn.customerName.trim().ifBlank { "Walk-in Client" }.take(140)
            val duplicate = cloudQuotations.any { existing ->
                existing.quotationNumber.trim().equals(safeNumber, ignoreCase = true) &&
                    kotlin.math.abs(existing.grandTotal - localQtn.grandTotal) < 0.01 &&
                    existing.customerName.trim().equals(safeCustomerName, ignoreCase = true)
            }
            if (duplicate) {
                skipped++
            } else {
                val remappedCustId = customerIdMap[localQtn.customerId] ?: localQtn.customerId
                repository.saveQuotation(
                    uid,
                    localQtn.copy(
                        id = "",
                        userId = uid,
                        quotationNumber = safeNumber,
                        customerId = remappedCustId,
                        customerName = safeCustomerName,
                        businessName = localQtn.businessName.trim().ifBlank { "My Business" }.take(140),
                        amountInWords = localQtn.amountInWords.trim().ifBlank { "Zero Only" }.take(400)
                    )
                ).getOrThrow()
                uploadedQuotations++
            }
        }

        // Migrate custom tax presets
        var uploadedPresets = 0
        localSnap.taxPresets.forEach { localPreset ->
            val safeName = localPreset.name.trim().ifBlank { "Custom Tax" }.take(80)
            val duplicate = cloudPresets.any { existing ->
                existing.name.trim().equals(safeName, ignoreCase = true) &&
                    existing.tax1Rate == localPreset.tax1Rate &&
                    existing.tax2Rate == localPreset.tax2Rate
            }
            if (duplicate) {
                skipped++
            } else {
                repository.saveTaxPreset(
                    uid,
                    localPreset.copy(
                        id = "",
                        userId = uid,
                        name = safeName,
                        tax1Label = localPreset.tax1Label.trim().ifBlank { "Tax" }.take(24)
                    )
                ).getOrThrow()
                uploadedPresets++
            }
        }

        // Migrate recurring schedules
        var uploadedSchedules = 0
        localSnap.recurringSchedules.forEach { localRec ->
            if (localRec.items.isEmpty()) {
                skipped++
                return@forEach
            }
            val safeTitle = localRec.title.trim().ifBlank { "Recurring Bill" }.take(120)
            val safeCustName = localRec.customerName.trim().ifBlank { "Client" }.take(140)
            val duplicate = cloudSchedules.any { existing ->
                existing.title.trim().equals(safeTitle, ignoreCase = true) &&
                    existing.customerName.trim().equals(safeCustName, ignoreCase = true) &&
                    existing.parsedFrequency() == localRec.parsedFrequency()
            }
            if (duplicate) {
                skipped++
            } else {
                val remappedCustId = customerIdMap[localRec.customerId] ?: localRec.customerId
                repository.saveRecurringSchedule(
                    uid,
                    localRec.copy(
                        id = "",
                        userId = uid,
                        title = safeTitle,
                        customerId = remappedCustId,
                        customerName = safeCustName
                    )
                ).getOrThrow()
                uploadedSchedules++
            }
        }

        CloudMigrationResult(
            uploadedProfile = uploadedProfile,
            uploadedCustomers = uploadedCustomers,
            uploadedInvoices = uploadedInvoices,
            uploadedQuotations = uploadedQuotations,
            uploadedPresets = uploadedPresets,
            uploadedSchedules = uploadedSchedules,
            skippedDuplicates = skipped
        )
    }

    suspend fun stampRecoveryMetadataIfNeeded(
        db: FirebaseFirestore,
        repository: BillingRepository,
        uid: String,
        recoveryEmail: String?,
        linkedLocalUserId: String?
    ): Result<Unit> = runCatching {
        val cleanEmail = recoveryEmail?.trim()?.take(120).orEmpty()
        val cleanLocal = linkedLocalUserId?.trim()?.uppercase()?.take(24).orEmpty()
        if (cleanEmail.isBlank() && cleanLocal.isBlank()) return@runCatching

        val root = db.collection("users").document(uid)
        val doc = root.collection("profile").document("business").get().await()
        val existing = if (doc.exists()) {
            doc.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
            null
        }
        val base = existing ?: BusinessProfile(userId = uid)
        val updated = base.copy(
            recoveryEmail = cleanEmail.ifBlank { base.recoveryEmail },
            linkedLocalUserId = cleanLocal.ifBlank { base.linkedLocalUserId }
        )
        if (existing == null || updated != existing) {
            repository.saveBusinessProfile(uid, updated, existsInCloud = existing != null).getOrThrow()
        }
    }

    suspend fun snapshotCloudToLocal(
        db: FirebaseFirestore,
        uid: String,
        localStore: LocalBillingStore
    ): Result<Unit> = runCatching {
        val root = db.collection("users").document(uid)
        val profileDoc = root.collection("profile").document("business").get().await()
        val profile = if (profileDoc.exists()) {
            profileDoc.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
            null
        }
        val customers = root.collection("customers").get().await().toObjects(
            Customer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val invoices = root.collection("invoices").get().await().toObjects(
            Invoice::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val quotations = root.collection("quotations").get().await().toObjects(
            Quotation::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val presets = root.collection("taxPresets").get().await().toObjects(
            TaxPreset::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        val schedules = root.collection("recurringSchedules").get().await().toObjects(
            RecurringSchedule::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )

        val hasMeaningfulCloudData = (profile?.configured() == true) ||
            customers.isNotEmpty() ||
            invoices.isNotEmpty() ||
            quotations.isNotEmpty() ||
            presets.isNotEmpty() ||
            schedules.isNotEmpty()

        if (!hasMeaningfulCloudData) return@runCatching

        val localSnap = localStore.getSnapshot()
        val existingLocalState = BillingWorkspaceState(
            profile = localSnap.profile ?: BusinessProfile(),
            customers = localSnap.customers,
            invoices = localSnap.invoices,
            quotations = localSnap.quotations,
            customTaxPresets = localSnap.taxPresets,
            recurringSchedules = localSnap.recurringSchedules
        )

        val cloudBundle = PortableBackupBundle(
            billingEmail = profile?.recoveryEmail.orEmpty(),
            profile = profile,
            customers = customers,
            invoices = invoices,
            quotations = quotations,
            taxPresets = presets,
            recurringSchedules = schedules
        )

        PortableBackupManager.importBundleIntoDataSource(
            bundle = cloudBundle,
            dataSource = localStore,
            targetUserId = profile?.userId ?: uid,
            existingWorkspace = existingLocalState
        ).getOrThrow()
    }
}
