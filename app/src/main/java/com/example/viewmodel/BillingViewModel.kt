package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BillingDataSource
import com.example.data.BillingFrequency
import com.example.data.BusinessProfile
import com.example.data.CapLimitType
import com.example.data.Customer
import com.example.data.DefaultBillingConfig
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.ObservedInvoices
import com.example.data.ObservedQuotations
import com.example.data.OnDeviceWorkspaceRecovery
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.data.RecoverableWorkspace
import com.example.data.RecurringSchedule
import com.example.data.SyncMetadata
import com.example.data.TaxPreset
import com.example.data.WorkspaceAccessPolicy
import com.example.domain.InvoiceNumbering
import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import com.example.domain.PortableRestoreResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class MonthlyRevenuePoint(
    val label: String,
    val year: Int,
    val monthIndex: Int,
    val revenue: Double,
    val taxCollected: Double,
    val invoiceCount: Int
)

data class DashboardMetrics(
    val currencyCode: String,
    val availableCurrencies: List<String>,
    val totalRevenue: Double,
    val thisMonthRevenue: Double,
    val collectedAmount: Double,
    val pendingAmount: Double,
    val overdueCount: Int,
    val totalInvoices: Int,
    val totalTax1: Double,
    val totalTax2: Double,
    val monthlySeries: List<MonthlyRevenuePoint>,
    val dueRecurringSchedules: List<RecurringSchedule>
)

data class BillingWorkspaceState(
    val profile: BusinessProfile = BusinessProfile(),
    val profileExistsInCloud: Boolean = false,
    val customers: List<Customer> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val quotations: List<Quotation> = emptyList(),
    val customTaxPresets: List<TaxPreset> = emptyList(),
    val recurringSchedules: List<RecurringSchedule> = emptyList(),
    val syncMetadata: SyncMetadata = SyncMetadata(),
    val accessPolicy: WorkspaceAccessPolicy = WorkspaceAccessPolicy.googleCloud()
) {
    val allTaxPresets: List<TaxPreset>
        get() = DefaultBillingConfig.builtInTaxPresets + customTaxPresets

    val canCreateInvoice: Boolean
        get() = accessPolicy.canCreateInvoice(invoices.size)

    val canCreateQuotation: Boolean
        get() = accessPolicy.canCreateQuotation(quotations.size)

    val canCreateCustomer: Boolean
        get() = accessPolicy.canCreateCustomer(customers.size)

    fun nextFormattedInvoiceNumber(isNonGst: Boolean = false): String =
        InvoiceNumbering.nextFormattedNumber(profile, isNonGst)

    fun isLatestInSeries(invoice: Invoice): Boolean =
        InvoiceNumbering.isLatestInSeries(invoice, profile)

    fun nextFormattedQuotationNumber(): String =
        InvoiceNumbering.nextFormattedQuotationNumber(profile)

    fun isLatestQuotationInSeries(quotation: Quotation): Boolean =
        InvoiceNumbering.isLatestQuotationInSeries(quotation.quotationNumber, quotation.issueDateMillis, profile)
}

class BillingViewModel(
    private val repository: BillingDataSource,
    private val currentUserId: String,
    val accessPolicy: WorkspaceAccessPolicy = WorkspaceAccessPolicy.googleCloud()
) : ViewModel() {

    private val _selectedDashboardCurrency = MutableStateFlow<String?>(null)
    val selectedDashboardCurrency: StateFlow<String?> = _selectedDashboardCurrency.asStateFlow()

    private val _dashboardMonthsWindow = MutableStateFlow(6)
    val dashboardMonthsWindow: StateFlow<Int> = _dashboardMonthsWindow.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _capPrompt = MutableStateFlow<CapLimitType?>(null)
    val capPrompt: StateFlow<CapLimitType?> = _capPrompt.asStateFlow()

    val workspaceState: StateFlow<UiState<BillingWorkspaceState>> = combine(
        combine(
            repository.observeBusinessProfile(currentUserId),
            repository.observeCustomers(currentUserId),
            repository.observeInvoices(currentUserId)
        ) { profile, customers, observedInvoices ->
            Triple(profile, customers, observedInvoices)
        },
        combine(
            repository.observeQuotations(currentUserId),
            repository.observeTaxPresets(currentUserId),
            repository.observeRecurringSchedules(currentUserId)
        ) { observedQuotations, presets, schedules ->
            Triple(observedQuotations, presets, schedules)
        }
    ) { (profile, customers, observedInvoices), (observedQuotations, presets, schedules) ->
        UiState.Success(
            BillingWorkspaceState(
                profile = profile ?: BusinessProfile(userId = currentUserId),
                profileExistsInCloud = profile != null,
                customers = customers,
                invoices = observedInvoices.invoices,
                quotations = observedQuotations.quotations,
                customTaxPresets = presets,
                recurringSchedules = schedules,
                syncMetadata = observedInvoices.syncMetadata,
                accessPolicy = accessPolicy
            )
        ) as UiState<BillingWorkspaceState>
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing billing workspace", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Unable to sync billing workspace"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun setDashboardCurrency(code: String) {
        _selectedDashboardCurrency.value = code
    }

    fun setDashboardMonthsWindow(months: Int) {
        _dashboardMonthsWindow.value = months
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun triggerCapPrompt(type: CapLimitType) {
        _capPrompt.value = type
    }

    fun dismissCapPrompt() {
        _capPrompt.value = null
    }

    fun canStartNewInvoice(): Boolean {
        val workspace = (workspaceState.value as? UiState.Success)?.data ?: return true
        return if (workspace.canCreateInvoice) {
            true
        } else {
            _capPrompt.value = CapLimitType.INVOICE_LIMIT
            false
        }
    }

    fun canStartNewQuotation(): Boolean {
        val workspace = (workspaceState.value as? UiState.Success)?.data ?: return true
        return if (workspace.canCreateQuotation) {
            true
        } else {
            _capPrompt.value = CapLimitType.QUOTATION_LIMIT
            false
        }
    }

    fun canStartNewCustomer(): Boolean {
        val workspace = (workspaceState.value as? UiState.Success)?.data ?: return true
        return if (workspace.canCreateCustomer) {
            true
        } else {
            _capPrompt.value = CapLimitType.CUSTOMER_LIMIT
            false
        }
    }

    fun canUseRecurring(): Boolean {
        return if (accessPolicy.allowRecurring) {
            true
        } else {
            _capPrompt.value = CapLimitType.RECURRING_LOCKED
            false
        }
    }

    fun computeDashboardMetrics(
        workspace: BillingWorkspaceState,
        selectedCurrencyOverride: String?,
        monthsWindow: Int
    ): DashboardMetrics {
        val defaultCur = workspace.profile.defaultCurrency.ifBlank { "INR" }
        val distinctCurrencies = (listOf(defaultCur) + workspace.invoices.map { it.currencyCode })
            .distinct()
        val activeCurrency = selectedCurrencyOverride?.takeIf { it in distinctCurrencies } ?: defaultCur

        val filtered = workspace.invoices.filter {
            it.currencyCode.equals(activeCurrency, ignoreCase = true) &&
                it.parsedStatus() != InvoiceStatus.VOID
        }
        val now = System.currentTimeMillis()
        val calNow = Calendar.getInstance()
        val curYear = calNow.get(Calendar.YEAR)
        val curMonth = calNow.get(Calendar.MONTH)

        var totalRevenue = 0.0
        var thisMonthRevenue = 0.0
        var collectedAmount = 0.0
        var pendingAmount = 0.0
        var overdueCount = 0
        var totalTax1 = 0.0
        var totalTax2 = 0.0

        filtered.forEach { inv ->
            totalRevenue += inv.grandTotal
            if (!inv.isNonGst) {
                totalTax1 += inv.tax1Amount
                totalTax2 += inv.tax2Amount
            }
            val effStatus = inv.effectiveStatus(now)
            if (effStatus == InvoiceStatus.PAID) {
                collectedAmount += inv.grandTotal
            } else {
                pendingAmount += inv.grandTotal
                if (effStatus == InvoiceStatus.OVERDUE) overdueCount++
            }
            val c = Calendar.getInstance().apply { timeInMillis = inv.issueDateMillis }
            if (c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth) {
                thisMonthRevenue += inv.grandTotal
            }
        }

        val monthLabels = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val series = (monthsWindow - 1 downTo 0).map { offset ->
            val targetCal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -offset)
            }
            val y = targetCal.get(Calendar.YEAR)
            val m = targetCal.get(Calendar.MONTH)
            val monthInvoices = filtered.filter { inv ->
                val c = Calendar.getInstance().apply { timeInMillis = inv.issueDateMillis }
                c.get(Calendar.YEAR) == y && c.get(Calendar.MONTH) == m
            }
            MonthlyRevenuePoint(
                label = monthLabels[m],
                year = y,
                monthIndex = m,
                revenue = monthInvoices.sumOf { it.grandTotal },
                taxCollected = monthInvoices.sumOf { if (it.isNonGst) 0.0 else it.tax1Amount + it.tax2Amount },
                invoiceCount = monthInvoices.size
            )
        }

        val upcomingCutoff = now + 7L * 24 * 60 * 60 * 1000
        val dueRecurring = workspace.recurringSchedules.filter {
            it.active && it.nextDueDateMillis <= upcomingCutoff
        }

        return DashboardMetrics(
            currencyCode = activeCurrency,
            availableCurrencies = distinctCurrencies,
            totalRevenue = totalRevenue,
            thisMonthRevenue = thisMonthRevenue,
            collectedAmount = collectedAmount,
            pendingAmount = pendingAmount,
            overdueCount = overdueCount,
            totalInvoices = filtered.size,
            totalTax1 = totalTax1,
            totalTax2 = totalTax2,
            monthlySeries = series,
            dueRecurringSchedules = dueRecurring
        )
    }

    // --- Mutations ---

    fun saveBusinessProfile(profile: BusinessProfile, onDone: (Boolean) -> Unit = {}) {
        val current = (workspaceState.value as? UiState.Success)?.data
        val existsInCloud = current?.profileExistsInCloud == true
        viewModelScope.launch {
            val result = repository.saveBusinessProfile(currentUserId, profile, existsInCloud)
            result.onSuccess {
                _snackbarMessage.value = if (accessPolicy.isCloudSynced) {
                    "Business profile saved and synced"
                } else {
                    "Business profile saved offline on device"
                }
                onDone(true)
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save profile: ${err.localizedMessage ?: "Unknown error"}"
                onDone(false)
            }
        }
    }

    fun saveCustomer(customer: Customer, onSaved: (String) -> Unit = {}) {
        val current = (workspaceState.value as? UiState.Success)?.data
        if (customer.id.isBlank() && current != null && !current.canCreateCustomer) {
            _capPrompt.value = CapLimitType.CUSTOMER_LIMIT
            return
        }
        viewModelScope.launch {
            val result = repository.saveCustomer(currentUserId, customer)
            result.onSuccess { id ->
                _snackbarMessage.value = if (customer.id.isBlank()) "Customer added" else "Customer updated"
                onSaved(id)
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save customer: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            repository.deleteCustomer(currentUserId, customerId)
                .onSuccess { _snackbarMessage.value = "Customer deleted" }
                .onFailure { err -> _snackbarMessage.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun saveInvoice(
        invoice: Invoice,
        saveCustomerToDirectory: Boolean = false,
        incrementSequenceIfNew: Boolean = true,
        sourceRecurringId: String? = null,
        sourceQuotationId: String? = null,
        onSaved: (String) -> Unit = {}
    ) {
        val workspace = (workspaceState.value as? UiState.Success)?.data
        val isNew = invoice.id.isBlank()
        if (isNew && workspace != null && !workspace.canCreateInvoice) {
            _capPrompt.value = CapLimitType.INVOICE_LIMIT
            return
        }
        viewModelScope.launch {
            var resolvedCustomerId = invoice.customerId
            var skippedCustomerDueToCap = false
            if (saveCustomerToDirectory && resolvedCustomerId.isBlank() && invoice.customerName.isNotBlank()) {
                if (workspace != null && !workspace.canCreateCustomer) {
                    skippedCustomerDueToCap = true
                } else {
                    val newCust = Customer(
                        userId = currentUserId,
                        accountName = invoice.customerName,
                        registeredAddress = invoice.customerRegisteredAddress,
                        shippingAddress = invoice.customerShippingAddress,
                        panNumber = invoice.customerPan,
                        gstNumber = invoice.customerGst,
                        phone = invoice.customerPhone,
                        email = invoice.customerEmail,
                        preferredCurrency = invoice.currencyCode
                    )
                    repository.saveCustomer(currentUserId, newCust).onSuccess { newId ->
                        resolvedCustomerId = newId
                    }
                }
            }

            val finalInvoice = invoice.copy(customerId = resolvedCustomerId)
            val result = repository.saveInvoice(currentUserId, finalInvoice)
            result.onSuccess { savedId ->
                if (isNew && incrementSequenceIfNew && workspace != null) {
                    val isNonGst = finalInvoice.isNonGst
                    val expectedAutoNumber = workspace.nextFormattedInvoiceNumber(isNonGst)
                    val shouldAdvance = finalInvoice.invoiceNumber.trim()
                        .equals(expectedAutoNumber, ignoreCase = true)
                    if (shouldAdvance) {
                        val nextSeq = if (isNonGst) {
                            workspace.profile.nextNonGstInvoiceNumber + 1L
                        } else {
                            workspace.profile.nextInvoiceNumber + 1L
                        }
                        if (workspace.profileExistsInCloud) {
                            repository.updateInvoiceSequence(currentUserId, nextSeq, isNonGst)
                        } else {
                            val updatedProfile = if (isNonGst) {
                                workspace.profile.copy(
                                    businessName = finalInvoice.businessName,
                                    nextNonGstInvoiceNumber = nextSeq
                                )
                            } else {
                                workspace.profile.copy(
                                    businessName = finalInvoice.businessName,
                                    nextInvoiceNumber = nextSeq
                                )
                            }
                            repository.saveBusinessProfile(
                                currentUserId,
                                updatedProfile,
                                existsInCloud = false
                            )
                        }
                    }
                }
                if (!sourceRecurringId.isNullOrBlank() && workspace != null) {
                    val rec = workspace.recurringSchedules.firstOrNull { it.id == sourceRecurringId }
                    if (rec != null) {
                        val nextDue = computeNextDueDate(rec.nextDueDateMillis, rec.parsedFrequency())
                        repository.advanceRecurringSchedule(
                            currentUserId,
                            rec.id,
                            nextDueDateMillis = nextDue,
                            lastGeneratedDateMillis = System.currentTimeMillis()
                        )
                    }
                }
                if (!sourceQuotationId.isNullOrBlank()) {
                    repository.markQuotationConverted(
                        userId = currentUserId,
                        quotationId = sourceQuotationId,
                        invoiceId = savedId,
                        invoiceNumber = finalInvoice.invoiceNumber
                    )
                }
                _snackbarMessage.value = when {
                    !sourceQuotationId.isNullOrBlank() -> "Converted quotation to invoice ${finalInvoice.invoiceNumber}"
                    skippedCustomerDueToCap -> "Invoice ${finalInvoice.invoiceNumber} created (Guest limit: 3 saved customers reached)"
                    isNew && finalInvoice.isNonGst -> "Non-GST Bill ${finalInvoice.invoiceNumber} created"
                    isNew -> "Invoice ${finalInvoice.invoiceNumber} created"
                    else -> "Invoice updated"
                }
                onSaved(savedId)
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save invoice: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun updateInvoiceStatus(invoiceId: String, status: InvoiceStatus) {
        viewModelScope.launch {
            repository.updateInvoiceStatus(currentUserId, invoiceId, status)
                .onSuccess {
                    val label = if (status == InvoiceStatus.VOID) "Void (Cancelled)" else status.name.lowercase().replaceFirstChar { it.uppercase() }
                    _snackbarMessage.value = "Marked invoice as $label"
                }
                .onFailure { err -> _snackbarMessage.value = "Status update failed: ${err.localizedMessage}" }
        }
    }

    fun deleteInvoice(invoiceId: String, reuseNumber: Boolean = false) {
        val workspace = (workspaceState.value as? UiState.Success)?.data
        val targetInvoice = workspace?.invoices?.firstOrNull { it.id == invoiceId }
        viewModelScope.launch {
            repository.deleteInvoice(currentUserId, invoiceId)
                .onSuccess {
                    var rolledBack = false
                    if (reuseNumber && workspace != null && targetInvoice != null && workspace.isLatestInSeries(targetInvoice)) {
                        val currentNext = if (targetInvoice.isNonGst) {
                            workspace.profile.nextNonGstInvoiceNumber
                        } else {
                            workspace.profile.nextInvoiceNumber
                        }
                        val rolledBackSeq = InvoiceNumbering.rolledBackSequence(currentNext)
                        repository.updateInvoiceSequence(currentUserId, rolledBackSeq, targetInvoice.isNonGst)
                        rolledBack = true
                    }
                    _snackbarMessage.value = if (rolledBack && targetInvoice != null) {
                        "Deleted ${targetInvoice.invoiceNumber} — number ready to reuse"
                    } else {
                        "Invoice deleted"
                    }
                }
                .onFailure { err -> _snackbarMessage.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun saveQuotation(
        quotation: Quotation,
        saveCustomerToDirectory: Boolean = false,
        incrementSequenceIfNew: Boolean = true,
        onSaved: (String) -> Unit = {}
    ) {
        val workspace = (workspaceState.value as? UiState.Success)?.data
        val isNew = quotation.id.isBlank()
        if (isNew && workspace != null && !workspace.canCreateQuotation) {
            _capPrompt.value = CapLimitType.QUOTATION_LIMIT
            return
        }
        viewModelScope.launch {
            var resolvedCustomerId = quotation.customerId
            var skippedCustomerDueToCap = false
            if (saveCustomerToDirectory && resolvedCustomerId.isBlank() && quotation.customerName.isNotBlank()) {
                if (workspace != null && !workspace.canCreateCustomer) {
                    skippedCustomerDueToCap = true
                } else {
                    val newCust = Customer(
                        userId = currentUserId,
                        accountName = quotation.customerName,
                        registeredAddress = quotation.customerRegisteredAddress,
                        shippingAddress = quotation.customerShippingAddress,
                        panNumber = quotation.customerPan,
                        gstNumber = quotation.customerGst,
                        phone = quotation.customerPhone,
                        email = quotation.customerEmail,
                        preferredCurrency = quotation.currencyCode
                    )
                    repository.saveCustomer(currentUserId, newCust).onSuccess { newId ->
                        resolvedCustomerId = newId
                    }
                }
            }

            val finalQuotation = quotation.copy(customerId = resolvedCustomerId)
            val result = repository.saveQuotation(currentUserId, finalQuotation)
            result.onSuccess { savedId ->
                if (isNew && incrementSequenceIfNew && workspace != null) {
                    val expectedAutoNumber = workspace.nextFormattedQuotationNumber()
                    val shouldAdvance = finalQuotation.quotationNumber.trim()
                        .equals(expectedAutoNumber, ignoreCase = true)
                    if (shouldAdvance) {
                        val nextSeq = workspace.profile.nextQuotationNumber + 1L
                        if (workspace.profileExistsInCloud) {
                            repository.updateQuotationSequence(currentUserId, nextSeq)
                        } else {
                            val updatedProfile = workspace.profile.copy(
                                businessName = finalQuotation.businessName,
                                nextQuotationNumber = nextSeq
                            )
                            repository.saveBusinessProfile(
                                currentUserId,
                                updatedProfile,
                                existsInCloud = false
                            )
                        }
                    }
                }
                _snackbarMessage.value = when {
                    skippedCustomerDueToCap -> "Quotation ${finalQuotation.quotationNumber} created (Guest limit: 3 saved customers reached)"
                    isNew && finalQuotation.nonGst -> "Non-GST Estimate ${finalQuotation.quotationNumber} created"
                    isNew -> "GST Quotation ${finalQuotation.quotationNumber} created"
                    else -> "Quotation updated"
                }
                onSaved(savedId)
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save quotation: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun updateQuotationStatus(quotationId: String, status: QuotationStatus) {
        viewModelScope.launch {
            repository.updateQuotationStatus(currentUserId, quotationId, status)
                .onSuccess {
                    val label = status.name.lowercase().replaceFirstChar { it.uppercase() }
                    _snackbarMessage.value = "Marked quotation as $label"
                }
                .onFailure { err -> _snackbarMessage.value = "Status update failed: ${err.localizedMessage}" }
        }
    }

    fun deleteQuotation(quotationId: String, reuseNumber: Boolean = false) {
        val workspace = (workspaceState.value as? UiState.Success)?.data
        val targetQuotation = workspace?.quotations?.firstOrNull { it.id == quotationId }
        viewModelScope.launch {
            repository.deleteQuotation(currentUserId, quotationId)
                .onSuccess {
                    var rolledBack = false
                    if (reuseNumber && workspace != null && targetQuotation != null && workspace.isLatestQuotationInSeries(targetQuotation)) {
                        val rolledBackSeq = InvoiceNumbering.rolledBackSequence(workspace.profile.nextQuotationNumber)
                        repository.updateQuotationSequence(currentUserId, rolledBackSeq)
                        rolledBack = true
                    }
                    _snackbarMessage.value = if (rolledBack && targetQuotation != null) {
                        "Deleted ${targetQuotation.quotationNumber} — number ready to reuse"
                    } else {
                        "Quotation deleted"
                    }
                }
                .onFailure { err -> _snackbarMessage.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun saveTaxPreset(preset: TaxPreset, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveTaxPreset(currentUserId, preset)
                .onSuccess {
                    _snackbarMessage.value = "Tax preset saved"
                    onSaved()
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Failed to save preset: ${err.localizedMessage}"
                }
        }
    }

    fun deleteTaxPreset(presetId: String) {
        viewModelScope.launch {
            repository.deleteTaxPreset(currentUserId, presetId)
                .onSuccess { _snackbarMessage.value = "Tax preset removed" }
                .onFailure { err -> _snackbarMessage.value = "Failed to delete preset: ${err.localizedMessage}" }
        }
    }

    fun saveRecurringSchedule(schedule: RecurringSchedule, onSaved: () -> Unit = {}) {
        if (!accessPolicy.allowRecurring) {
            _capPrompt.value = CapLimitType.RECURRING_LOCKED
            return
        }
        viewModelScope.launch {
            repository.saveRecurringSchedule(currentUserId, schedule)
                .onSuccess {
                    _snackbarMessage.value = if (schedule.id.isBlank()) "Recurring schedule created" else "Recurring schedule updated"
                    onSaved()
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Failed to save schedule: ${err.localizedMessage}"
                }
        }
    }

    fun toggleRecurringSchedule(scheduleId: String, active: Boolean) {
        if (!accessPolicy.allowRecurring) {
            _capPrompt.value = CapLimitType.RECURRING_LOCKED
            return
        }
        viewModelScope.launch {
            repository.toggleRecurringActive(currentUserId, scheduleId, active)
                .onFailure { err -> _snackbarMessage.value = "Update failed: ${err.localizedMessage}" }
        }
    }

    fun deleteRecurringSchedule(scheduleId: String) {
        viewModelScope.launch {
            repository.deleteRecurringSchedule(currentUserId, scheduleId)
                .onSuccess { _snackbarMessage.value = "Recurring schedule deleted" }
                .onFailure { err -> _snackbarMessage.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun clearLocalWorkspace(onCleared: () -> Unit = {}) {
        if (accessPolicy.isCloudSynced) return
        viewModelScope.launch {
            repository.clearLocalWorkspace(currentUserId)
                .onSuccess {
                    _snackbarMessage.value = "Local workspace data cleared"
                    onCleared()
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Failed to clear data: ${err.localizedMessage}"
                }
        }
    }

    fun restorePortableBackup(
        bundle: PortableBackupBundle,
        onDone: (Result<PortableRestoreResult>) -> Unit = {}
    ) {
        val current = (workspaceState.value as? UiState.Success)?.data ?: BillingWorkspaceState(
            profile = BusinessProfile(userId = currentUserId),
            accessPolicy = accessPolicy
        )
        viewModelScope.launch {
            val result = PortableBackupManager.importBundleIntoDataSource(
                bundle = bundle,
                dataSource = repository,
                targetUserId = currentUserId,
                existingWorkspace = current
            )
            result.onSuccess { stats ->
                val quoteSuffix = if (stats.restoredQuotations > 0) ", ${stats.restoredQuotations} quotation(s)" else ""
                _snackbarMessage.value = if (stats.restoredInvoices == 0 && stats.restoredQuotations == 0 && stats.restoredCustomers == 0 && !stats.restoredProfile && stats.skippedDuplicates > 0) {
                    "Backup verified • All ${stats.skippedDuplicates} item(s) already on device"
                } else {
                    buildString {
                        append("Downloaded ${stats.restoredInvoices} bill(s)$quoteSuffix & ${stats.restoredCustomers} customer(s) from backup file")
                        if (stats.restoredProfile) append(" (profile restored)")
                        if (stats.skippedDuplicates > 0) append(" • ${stats.skippedDuplicates} already on device")
                    }
                }
            }.onFailure { err ->
                _snackbarMessage.value = "Restore failed: ${err.localizedMessage ?: "Invalid backup file"}"
            }
            onDone(result)
        }
    }

    fun recoverOnDeviceWorkspaces(
        workspaces: List<RecoverableWorkspace>,
        onDone: (Result<PortableRestoreResult>) -> Unit = {}
    ) {
        val current = (workspaceState.value as? UiState.Success)?.data ?: BillingWorkspaceState(
            profile = BusinessProfile(userId = currentUserId),
            accessPolicy = accessPolicy
        )
        viewModelScope.launch {
            val result = OnDeviceWorkspaceRecovery.importRecoverableWorkspaces(
                workspaces = workspaces,
                targetDataSource = repository,
                targetUserId = currentUserId,
                existingWorkspace = current
            )
            result.onSuccess { stats ->
                val quoteSuffix = if (stats.restoredQuotations > 0) ", ${stats.restoredQuotations} quotation(s)" else ""
                _snackbarMessage.value = if (stats.restoredInvoices == 0 && stats.restoredQuotations == 0 && stats.restoredCustomers == 0 && !stats.restoredProfile && stats.skippedDuplicates > 0) {
                    "All ${stats.skippedDuplicates} offline item(s) are already in this workspace"
                } else {
                    buildString {
                        append("Recovered ${stats.restoredInvoices} bill(s)$quoteSuffix & ${stats.restoredCustomers} customer(s) onto this account")
                        if (stats.restoredProfile) append(" (profile restored)")
                        if (stats.skippedDuplicates > 0) append(" • ${stats.skippedDuplicates} already present")
                    }
                }
            }.onFailure { err ->
                _snackbarMessage.value = "Recovery failed: ${err.localizedMessage ?: "Unable to read offline workspace"}"
            }
            onDone(result)
        }
    }

    companion object {
        private const val TAG = "BillingVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun computeNextDueDate(currentDueMillis: Long, frequency: BillingFrequency): Long {
            val base = maxOf(currentDueMillis, System.currentTimeMillis())
            val cal = Calendar.getInstance().apply { timeInMillis = base }
            when (frequency) {
                BillingFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
                BillingFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
                BillingFrequency.QUARTERLY -> cal.add(Calendar.MONTH, 3)
                BillingFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
            }
            return cal.timeInMillis
        }
    }
}
