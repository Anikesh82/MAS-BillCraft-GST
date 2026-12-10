package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.RecurringSchedule
import com.example.domain.MoneyFormatter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InvoiceStatusBadge
import com.example.ui.components.NonGstBadge
import com.example.ui.components.SmartDeleteInvoiceDialog
import com.example.ui.components.UiDateFormatter
import com.example.ui.theme.MonoFinancialMedium
import com.example.ui.theme.MonoFinancialSmall
import com.example.viewmodel.BillingWorkspaceState

@Composable
fun InvoicesScreen(
    workspace: BillingWorkspaceState,
    onCreateInvoice: () -> Unit,
    onPreviewInvoice: (Invoice) -> Unit,
    onEditInvoice: (Invoice) -> Unit,
    onToggleInvoiceStatus: (Invoice, InvoiceStatus) -> Unit,
    onDeleteInvoice: (Invoice, Boolean) -> Unit,
    onVoidInvoice: (Invoice) -> Unit,
    onAddRecurring: () -> Unit,
    onEditRecurring: (RecurringSchedule) -> Unit,
    onToggleRecurring: (RecurringSchedule, Boolean) -> Unit,
    onDeleteRecurring: (RecurringSchedule) -> Unit,
    onGenerateFromRecurring: (RecurringSchedule) -> Unit,
    onOpenAuth: () -> Unit
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0 = Invoices, 1 = Recurring
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var pendingDeleteInvoice by remember { mutableStateOf<Invoice?>(null) }

    val filteredInvoices = remember(workspace.invoices, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        workspace.invoices.filter { inv ->
            val matchesQuery = q.isEmpty() ||
                inv.invoiceNumber.lowercase().contains(q) ||
                inv.customerName.lowercase().contains(q) ||
                inv.customerGst.lowercase().contains(q)
            val eff = inv.effectiveStatus()
            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                "GST" -> !inv.isNonGst
                "NON_GST" -> inv.isNonGst
                else -> eff.name == statusFilter
            }
            matchesQuery && matchesStatus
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
                    Text(
                        text = if (selectedSegment == 0) "Invoices & Bills" else "Recurring Billing",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (selectedSegment == 1 && workspace.accessPolicy.allowRecurring) {
                        Button(
                            onClick = onAddRecurring,
                            modifier = Modifier.testTag("add_recurring_schedule_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Schedule")
                        }
                    } else if (selectedSegment == 0 && workspace.accessPolicy.maxInvoices != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${workspace.invoices.size}/${workspace.accessPolicy.maxInvoices} Guest Limit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedSegment == 0,
                        onClick = { selectedSegment = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("segment_invoices")
                    ) {
                        Text("Invoices (${workspace.invoices.size})")
                    }
                    SegmentedButton(
                        selected = selectedSegment == 1,
                        onClick = { selectedSegment = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("segment_recurring")
                    ) {
                        Text(
                            if (workspace.accessPolicy.allowRecurring) {
                                "Recurring (${workspace.recurringSchedules.size})"
                            } else {
                                "Recurring (Locked)"
                            }
                        )
                    }
                }
            }

            if (selectedSegment == 0) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search invoice #, customer, or GSTIN") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invoice_search_input")
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = listOf(
                            "ALL" to "All",
                            "GST" to "GST",
                            "NON_GST" to "Non-GST",
                            "PENDING" to "Pending",
                            "PAID" to "Paid",
                            "OVERDUE" to "Overdue",
                            "VOID" to "Void"
                        )
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("invoice_filter_$key")
                            )
                        }
                    }
                }

                if (filteredInvoices.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.ReceiptLong,
                            title = if (workspace.invoices.isEmpty()) "No Invoices Yet" else "No Matching Invoices",
                            subtitle = if (workspace.invoices.isEmpty()) {
                                "Tap below to generate your first GST or Non-GST bill with instant bordered A4 PDF."
                            } else {
                                "Try clearing your search or selecting another filter."
                            },
                            actionLabel = if (workspace.invoices.isEmpty()) "New Invoice / Bill" else null,
                            actionTestTag = "invoices_empty_create_btn",
                            onAction = if (workspace.invoices.isEmpty()) onCreateInvoice else null
                        )
                    }
                } else {
                    items(filteredInvoices, key = { it.id }) { invoice ->
                        InvoiceListCard(
                            invoice = invoice,
                            onPreview = { onPreviewInvoice(invoice) },
                            onEdit = { onEditInvoice(invoice) },
                            onDelete = { pendingDeleteInvoice = invoice },
                            onTogglePaid = {
                                val eff = invoice.effectiveStatus()
                                val next = when (eff) {
                                    InvoiceStatus.PAID -> InvoiceStatus.PENDING
                                    InvoiceStatus.VOID -> InvoiceStatus.PENDING
                                    else -> InvoiceStatus.PAID
                                }
                                onToggleInvoiceStatus(invoice, next)
                            }
                        )
                    }
                }
            } else {
                // Recurring Billing Schedules
                if (!workspace.accessPolicy.allowRecurring) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Lock,
                            title = "Recurring Billing Requires an Account",
                            subtitle = "Sign in with a local User ID & Password or Google account to schedule automated recurring invoices and due-date notifications.",
                            actionLabel = "Sign In to Unlock",
                            actionTestTag = "unlock_recurring_signin_btn",
                            onAction = onOpenAuth
                        )
                    }
                } else if (workspace.recurringSchedules.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Repeat,
                            title = "No Recurring Schedules",
                            subtitle = "Automate monthly retainers, maintenance contracts, or quarterly billing with due-date notifications.",
                            actionLabel = "Create Recurring Schedule",
                            actionTestTag = "empty_create_recurring_btn",
                            onAction = onAddRecurring
                        )
                    }
                } else {
                    items(workspace.recurringSchedules, key = { it.id }) { schedule ->
                        RecurringScheduleCard(
                            schedule = schedule,
                            onToggleActive = { onToggleRecurring(schedule, it) },
                            onGenerateNow = { onGenerateFromRecurring(schedule) },
                            onEdit = { onEditRecurring(schedule) },
                            onDelete = { onDeleteRecurring(schedule) }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteInvoice?.let { target ->
        SmartDeleteInvoiceDialog(
            invoice = target,
            isLatestInSeries = workspace.isLatestInSeries(target),
            onDismiss = { pendingDeleteInvoice = null },
            onDeleteAndReuseNumber = {
                pendingDeleteInvoice = null
                onDeleteInvoice(target, true)
            },
            onDeleteKeepSequence = {
                pendingDeleteInvoice = null
                onDeleteInvoice(target, false)
            },
            onMarkVoid = if (!target.isNonGst && target.effectiveStatus() != InvoiceStatus.VOID) {
                {
                    pendingDeleteInvoice = null
                    onVoidInvoice(target)
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun InvoiceListCard(
    invoice: Invoice,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTogglePaid: () -> Unit
) {
    val effStatus = invoice.effectiveStatus()
    val isVoid = effStatus == InvoiceStatus.VOID
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPreview)
            .testTag("invoice_card_${invoice.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = invoice.invoiceNumber,
                        style = MonoFinancialMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    InvoiceStatusBadge(status = effStatus)
                    if (invoice.isNonGst) {
                        NonGstBadge()
                    }
                }
                Text(
                    text = MoneyFormatter.formatCurrency(invoice.grandTotal, invoice.currencyCode),
                    style = MonoFinancialMedium.copy(
                        textDecoration = if (isVoid) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    fontWeight = FontWeight.Bold,
                    color = if (isVoid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = invoice.customerName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(4.dp))

            val taxSummary = when {
                invoice.isNonGst -> "Without GST (No Tax)"
                invoice.useDualTax -> "${invoice.tax1Label} ${MoneyFormatter.formatRate(invoice.tax1Rate)} + ${invoice.tax2Label} ${MoneyFormatter.formatRate(invoice.tax2Rate)}"
                else -> "${invoice.tax1Label} ${MoneyFormatter.formatRate(invoice.tax1Rate)}"
            }
            Text(
                text = "Issued ${UiDateFormatter.formatDisplayDate(invoice.issueDateMillis)} • $taxSummary",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("invoice_pdf_btn_${invoice.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF")
                }
                OutlinedButton(
                    onClick = onTogglePaid,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("invoice_paid_btn_${invoice.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when (effStatus) {
                            InvoiceStatus.PAID -> "Unmark"
                            InvoiceStatus.VOID -> "Restore"
                            else -> "Mark Paid"
                        }
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("invoice_edit_btn_${invoice.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${invoice.invoiceNumber}")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("invoice_delete_btn_${invoice.id}")
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete ${invoice.invoiceNumber}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun RecurringScheduleCard(
    schedule: RecurringSchedule,
    onToggleActive: (Boolean) -> Unit,
    onGenerateNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isDue = schedule.active && schedule.nextDueDateMillis <= System.currentTimeMillis()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isDue) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = schedule.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = schedule.parsedFrequency().displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = schedule.customerName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = schedule.active,
                    onCheckedChange = onToggleActive,
                    modifier = Modifier.testTag("recurring_switch_${schedule.id}")
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Next Due: ${UiDateFormatter.formatDisplayDate(schedule.nextDueDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDue) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isDue) FontWeight.Bold else FontWeight.Normal
                )
                Text(
                    text = MoneyFormatter.formatCurrency(schedule.estimatedTotal, schedule.currencyCode),
                    style = MonoFinancialMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onGenerateNow,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recurring_generate_btn_${schedule.id}"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Generate Invoice Now")
                }
                IconButton(onClick = onEdit, modifier = Modifier.testTag("recurring_edit_btn_${schedule.id}")) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit schedule")
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("recurring_delete_btn_${schedule.id}")) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete schedule",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
