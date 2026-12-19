package com.example.data

import kotlinx.coroutines.flow.Flow

enum class CapLimitType {
    INVOICE_LIMIT,
    CUSTOMER_LIMIT,
    RECURRING_LOCKED,
    CLOUD_SYNC_LOCKED
}

data class WorkspaceAccessPolicy(
    val tierLabel: String,
    val isGuest: Boolean,
    val isCloudSynced: Boolean,
    val maxInvoices: Int? = null,
    val maxCustomers: Int? = null,
    val allowRecurring: Boolean = true,
    val localUserId: String? = null
) {
    fun canCreateInvoice(currentInvoiceCount: Int): Boolean =
        maxInvoices == null || currentInvoiceCount < maxInvoices

    fun canCreateCustomer(currentCustomerCount: Int): Boolean =
        maxCustomers == null || currentCustomerCount < maxCustomers

    companion object {
        const val GUEST_MAX_INVOICES = 5
        const val GUEST_MAX_CUSTOMERS = 3
        const val GUEST_WORKSPACE_ID = "guest_local_workspace"

        fun guest(): WorkspaceAccessPolicy = WorkspaceAccessPolicy(
            tierLabel = "Guest Mode",
            isGuest = true,
            isCloudSynced = false,
            maxInvoices = GUEST_MAX_INVOICES,
            maxCustomers = GUEST_MAX_CUSTOMERS,
            allowRecurring = false
        )

        fun localAccount(userId: String, isCloudSynced: Boolean = false): WorkspaceAccessPolicy = WorkspaceAccessPolicy(
            tierLabel = if (isCloudSynced) "User ID • Cloud Backup" else "User ID • Backup Off",
            isGuest = false,
            isCloudSynced = isCloudSynced,
            maxInvoices = null,
            maxCustomers = null,
            allowRecurring = true,
            localUserId = userId
        )

        fun googleOffline(): WorkspaceAccessPolicy = WorkspaceAccessPolicy(
            tierLabel = "Google • Backup Off",
            isGuest = false,
            isCloudSynced = false,
            maxInvoices = null,
            maxCustomers = null,
            allowRecurring = true
        )

        fun googleCloud(): WorkspaceAccessPolicy = WorkspaceAccessPolicy(
            tierLabel = "Cloud Backup Active",
            isGuest = false,
            isCloudSynced = true,
            maxInvoices = null,
            maxCustomers = null,
            allowRecurring = true
        )
    }
}

interface BillingDataSource {
    fun observeBusinessProfile(userId: String): Flow<BusinessProfile?>
    suspend fun saveBusinessProfile(
        userId: String,
        profile: BusinessProfile,
        existsInCloud: Boolean
    ): Result<Unit>

    suspend fun incrementInvoiceSequence(userId: String, nextNumber: Long): Result<Unit>
    suspend fun updateInvoiceSequence(
        userId: String,
        nextNumber: Long,
        isNonGst: Boolean = false
    ): Result<Unit> = incrementInvoiceSequence(userId, nextNumber)

    fun observeCustomers(userId: String): Flow<List<Customer>>
    suspend fun saveCustomer(userId: String, customer: Customer): Result<String>
    suspend fun deleteCustomer(userId: String, customerId: String): Result<Unit>

    fun observeInvoices(userId: String): Flow<ObservedInvoices>
    suspend fun saveInvoice(userId: String, invoice: Invoice): Result<String>
    suspend fun updateInvoiceStatus(
        userId: String,
        invoiceId: String,
        status: InvoiceStatus
    ): Result<Unit>

    suspend fun deleteInvoice(userId: String, invoiceId: String): Result<Unit>

    fun observeTaxPresets(userId: String): Flow<List<TaxPreset>>
    suspend fun saveTaxPreset(userId: String, preset: TaxPreset): Result<String>
    suspend fun deleteTaxPreset(userId: String, presetId: String): Result<Unit>

    fun observeRecurringSchedules(userId: String): Flow<List<RecurringSchedule>>
    suspend fun getActiveDueSchedules(userId: String, cutoffMillis: Long): List<RecurringSchedule>
    suspend fun saveRecurringSchedule(userId: String, schedule: RecurringSchedule): Result<String>
    suspend fun toggleRecurringActive(
        userId: String,
        scheduleId: String,
        active: Boolean
    ): Result<Unit>

    suspend fun advanceRecurringSchedule(
        userId: String,
        scheduleId: String,
        nextDueDateMillis: Long,
        lastGeneratedDateMillis: Long
    ): Result<Unit>

    suspend fun deleteRecurringSchedule(userId: String, scheduleId: String): Result<Unit>

    suspend fun clearLocalWorkspace(userId: String): Result<Unit> = Result.success(Unit)
}
