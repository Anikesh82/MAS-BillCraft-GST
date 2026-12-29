package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Customer
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.domain.ClientDisplayFormatter
import com.example.domain.CurrencyCatalog
import com.example.domain.MoneyFormatter
import com.example.domain.ValidationUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InvoiceStatusBadge
import com.example.ui.components.UiDateFormatter
import com.example.ui.theme.MonoFinancialMedium
import com.example.ui.theme.MonoFinancialSmall
import com.example.viewmodel.BillingWorkspaceState

@Composable
fun CustomersScreen(
    workspace: BillingWorkspaceState,
    onCheckCanAddCustomer: () -> Boolean,
    onSaveCustomer: (Customer) -> Unit,
    onDeleteCustomer: (Customer) -> Unit,
    onCreateInvoiceForCustomer: (Customer) -> Unit,
    onCreateQuotationForCustomer: ((Customer) -> Unit)? = null,
    onPreviewInvoice: (Invoice) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedCustomer = remember(selectedCustomerId, workspace.customers) {
        selectedCustomerId?.let { id -> workspace.customers.firstOrNull { it.id == id } }
    }

    if (selectedCustomer != null) {
        CustomerDetailView(
            customer = selectedCustomer,
            invoices = workspace.invoices.filter {
                it.customerId == selectedCustomer.id ||
                    it.customerName.equals(selectedCustomer.accountName, ignoreCase = true)
            },
            onBack = { selectedCustomerId = null },
            onEdit = { editingCustomer = selectedCustomer },
            onDelete = {
                onDeleteCustomer(selectedCustomer)
                selectedCustomerId = null
            },
            onCreateInvoice = { onCreateInvoiceForCustomer(selectedCustomer) },
            onCreateQuote = onCreateQuotationForCustomer?.let { cb -> { cb(selectedCustomer) } },
            onPreviewInvoice = onPreviewInvoice
        )
    } else {
        val filtered = remember(workspace.customers, searchQuery) {
            val q = searchQuery.trim().lowercase()
            workspace.customers.filter { c ->
                q.isEmpty() ||
                    c.accountName.lowercase().contains(q) ||
                    c.gstNumber.lowercase().contains(q) ||
                    c.phone.lowercase().contains(q)
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Customers",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            workspace.accessPolicy.maxCustomers?.let { limit ->
                                Text(
                                    text = "${workspace.customers.size}/$limit Guest Limit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (onCheckCanAddCustomer()) {
                                    showAddDialog = true
                                }
                            },
                            modifier = Modifier.testTag("add_customer_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Client")
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name, GSTIN, or phone") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_search_input")
                    )
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Groups,
                            title = if (workspace.customers.isEmpty()) "No Saved Customers Yet" else "No Matching Customers",
                            subtitle = "Save client details (Account Name, Registered & Shipping Address, PAN, GSTIN) once for instant autofill and full billing history.",
                            actionLabel = if (workspace.customers.isEmpty()) "Add First Customer" else null,
                            actionTestTag = "empty_add_customer_btn",
                            onAction = if (workspace.customers.isEmpty()) {
                                {
                                    if (onCheckCanAddCustomer()) {
                                        showAddDialog = true
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { cust ->
                        val custInvoices = workspace.invoices.filter {
                            it.customerId == cust.id || it.customerName.equals(cust.accountName, ignoreCase = true)
                        }
                        val totalBilled = custInvoices.sumOf { it.grandTotal }
                        CustomerListCard(
                            customer = cust,
                            invoiceCount = custInvoices.size,
                            totalBilled = totalBilled,
                            onOpenDetail = { selectedCustomerId = cust.id },
                            onQuickBill = { onCreateInvoiceForCustomer(cust) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CustomerEditorDialog(
            existing = null,
            defaultCurrency = workspace.profile.defaultCurrency.ifBlank { "INR" },
            onDismiss = { showAddDialog = false },
            onSave = {
                onSaveCustomer(it)
                showAddDialog = false
            }
        )
    }

    editingCustomer?.let { target ->
        CustomerEditorDialog(
            existing = target,
            defaultCurrency = workspace.profile.defaultCurrency.ifBlank { "INR" },
            onDismiss = { editingCustomer = null },
            onSave = {
                onSaveCustomer(it)
                editingCustomer = null
            }
        )
    }
}

@Composable
private fun CustomerListCard(
    customer: Customer,
    invoiceCount: Int,
    totalBilled: Double,
    onOpenDetail: () -> Unit,
    onQuickBill: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("customer_card_${customer.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = customer.accountName.take(2).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = customer.accountName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (customer.gstNumber.isNotBlank()) {
                    Text(
                        text = "GSTIN: ${customer.gstNumber}",
                        style = MonoFinancialSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "$invoiceCount bill${if (invoiceCount == 1) "" else "s"} • ${MoneyFormatter.formatCurrency(totalBilled, customer.preferredCurrency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onQuickBill,
                modifier = Modifier.testTag("quick_bill_customer_${customer.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.ReceiptLong,
                    contentDescription = "New invoice for ${customer.accountName}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerDetailView(
    customer: Customer,
    invoices: List<Invoice>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCreateInvoice: () -> Unit,
    onCreateQuote: (() -> Unit)? = null,
    onPreviewInvoice: (Invoice) -> Unit
) {
    BackHandler(onBack = onBack)
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val totalBilled = invoices.sumOf { it.grandTotal }
    val pending = invoices.filter { it.effectiveStatus() != InvoiceStatus.PAID }.sumOf { it.grandTotal }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = customer.accountName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("customer_detail_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to customers")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("customer_detail_edit_btn")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit customer")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.testTag("customer_detail_delete_btn")) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete customer", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Total Billed", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            MoneyFormatter.formatCurrency(totalBilled, customer.preferredCurrency),
                                            style = MonoFinancialMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Pending Balance", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            MoneyFormatter.formatCurrency(pending, customer.preferredCurrency),
                                            style = MonoFinancialMedium
                                        )
                                    }
                                }
                            }

                            if (customer.gstNumber.isNotBlank()) {
                                DetailRow("G.S.T. NO.", customer.gstNumber)
                            }
                            if (customer.panNumber.isNotBlank()) {
                                DetailRow("PAN", customer.panNumber)
                            }
                            if (customer.registeredAddress.isNotBlank()) {
                                DetailRow("Registered Address", customer.registeredAddress)
                            }
                            val distinctShip = ClientDisplayFormatter.distinctShippingAddress(
                                registeredRaw = customer.registeredAddress,
                                shippingRaw = customer.shippingAddress,
                                clientName = customer.accountName
                            )
                            if (!distinctShip.isNullOrBlank()) {
                                DetailRow("Shipping Address", distinctShip)
                            }
                            if (customer.phone.isNotBlank()) {
                                DetailRow("Phone", customer.phone)
                            }
                            if (customer.email.isNotBlank()) {
                                DetailRow("Email", customer.email)
                            }

                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onCreateInvoice,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("customer_detail_new_invoice_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("New Invoice for ${customer.accountName}")
                            }
                            if (onCreateQuote != null) {
                                OutlinedButton(
                                    onClick = onCreateQuote,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("customer_detail_new_quote_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("New Quotation for ${customer.accountName}")
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Billing History (${invoices.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                if (invoices.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.ReceiptLong,
                            title = "No Invoices for This Client",
                            subtitle = "Generate a GST invoice for ${customer.accountName} and it will appear here automatically."
                        )
                    }
                } else {
                    items(invoices, key = { it.id }) { inv ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPreviewInvoice(inv) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(inv.invoiceNumber, style = MonoFinancialSmall, color = MaterialTheme.colorScheme.primary)
                                        InvoiceStatusBadge(inv.effectiveStatus())
                                    }
                                    Text(
                                        UiDateFormatter.formatDisplayDate(inv.issueDateMillis),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        MoneyFormatter.formatCurrency(inv.grandTotal, inv.currencyCode),
                                        style = MonoFinancialMedium
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Filled.PictureAsPdf,
                                        contentDescription = "Preview PDF",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Customer?") },
            text = { Text("Remove ${customer.accountName} from your customer directory? Past invoices will remain intact.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun CustomerEditorDialog(
    existing: Customer?,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var accountName by remember { mutableStateOf(existing?.accountName.orEmpty()) }
    var regAddress by remember { mutableStateOf(existing?.registeredAddress.orEmpty()) }
    var shipAddress by remember { mutableStateOf(existing?.shippingAddress.orEmpty()) }
    var sameAsReg by remember {
        mutableStateOf(
            existing != null &&
                (existing.shippingAddress.isBlank() ||
                    ClientDisplayFormatter.addressesMatch(existing.registeredAddress, existing.shippingAddress))
        )
    }
    var pan by remember { mutableStateOf(existing?.panNumber.orEmpty()) }
    var gst by remember { mutableStateOf(existing?.gstNumber.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var email by remember { mutableStateOf(existing?.email.orEmpty()) }
    var currency by remember { mutableStateOf(existing?.preferredCurrency?.ifBlank { null } ?: defaultCurrency) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val gstError = ValidationUtils.validateGstin(gst, required = false)
    val panError = ValidationUtils.validatePan(pan, required = false)
    val phoneError = ValidationUtils.validatePhone(phone, required = false)
    val emailError = ValidationUtils.validateEmail(email, required = false)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Customer" else "Edit Customer") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text("Account / Company Name *") },
                    placeholder = { Text(ValidationUtils.Placeholders.CLIENT_NAME) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_name_input")
                )
                OutlinedTextField(
                    value = regAddress,
                    onValueChange = { regAddress = it },
                    label = { Text("Registered Address") },
                    placeholder = { Text(ValidationUtils.Placeholders.ADDRESS) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { sameAsReg = !sameAsReg }
                ) {
                    Checkbox(checked = sameAsReg, onCheckedChange = { sameAsReg = it })
                    Text("Shipping address same as registered", style = MaterialTheme.typography.bodySmall)
                }
                if (!sameAsReg) {
                    OutlinedTextField(
                        value = shipAddress,
                        onValueChange = { shipAddress = it },
                        label = { Text("Shipping Address") },
                        placeholder = { Text(ValidationUtils.Placeholders.SHIPPING_ADDRESS) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = gst,
                    onValueChange = { gst = it.uppercase().take(15) },
                    label = { Text("G.S.T. NO.") },
                    placeholder = { Text(ValidationUtils.Placeholders.GSTIN) },
                    isError = gstError != null,
                    supportingText = {
                        when {
                            gstError != null -> Text(gstError)
                            gst.length >= 2 -> ValidationUtils.stateNameFromGstin(gst)?.let { Text("State: $it") }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_gst_input")
                )
                OutlinedTextField(
                    value = pan,
                    onValueChange = { pan = it.uppercase().take(10) },
                    label = { Text("PAN") },
                    placeholder = { Text(ValidationUtils.Placeholders.PAN) },
                    isError = panError != null,
                    supportingText = panError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_pan_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    placeholder = { Text(ValidationUtils.Placeholders.PHONE) },
                    isError = phoneError != null,
                    supportingText = phoneError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    placeholder = { Text(ValidationUtils.Placeholders.EMAIL) },
                    isError = emailError != null,
                    supportingText = emailError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Preferred Currency", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CurrencyCatalog.supportedCurrencies) { info ->
                        FilterChip(
                            selected = currency == info.code,
                            onClick = { currency = info.code },
                            label = { Text(info.code) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val nameErr = ValidationUtils.validateRequiredText(accountName, "Account Name")
                    when {
                        nameErr != null -> errorMsg = nameErr
                        gstError != null -> errorMsg = gstError
                        panError != null -> errorMsg = panError
                        phoneError != null -> errorMsg = phoneError
                        emailError != null -> errorMsg = emailError
                        else -> onSave(
                            Customer(
                                id = existing?.id.orEmpty(),
                                userId = existing?.userId.orEmpty(),
                                accountName = accountName.trim(),
                                registeredAddress = regAddress.trim(),
                                shippingAddress = if (
                                    sameAsReg ||
                                    ClientDisplayFormatter.addressesMatch(regAddress, shipAddress)
                                ) {
                                    ""
                                } else {
                                    shipAddress.trim()
                                },
                                panNumber = pan.trim().uppercase(),
                                gstNumber = gst.trim().uppercase(),
                                phone = phone.trim(),
                                email = email.trim(),
                                preferredCurrency = currency,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_customer_dialog_btn")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
