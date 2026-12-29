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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RequestQuote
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.domain.MoneyFormatter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NonGstBadge
import com.example.ui.components.QuotationStatusBadge
import com.example.ui.components.SmartDeleteQuotationDialog
import com.example.ui.components.UiDateFormatter
import com.example.ui.theme.MonoFinancialMedium
import com.example.ui.theme.MonoFinancialSmall
import com.example.viewmodel.BillingWorkspaceState

@Composable
fun QuotationsScreen(
    workspace: BillingWorkspaceState,
    onCreateQuotation: () -> Unit,
    onPreviewQuotation: (Quotation) -> Unit,
    onEditQuotation: (Quotation) -> Unit,
    onConvertToInvoice: (Quotation) -> Unit,
    onDeleteQuotation: (Quotation, Boolean) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var pendingDeleteQuotation by remember { mutableStateOf<Quotation?>(null) }

    val defaultCurrency = workspace.profile.defaultCurrency.ifBlank { "INR" }
    val pipelineSummary = remember(workspace.quotations, defaultCurrency) {
        val now = System.currentTimeMillis()
        var openCount = 0
        var acceptedOrConvertedCount = 0
        var openQuotedTotal = 0.0
        workspace.quotations.forEach { quote ->
            when (quote.effectiveStatus(now)) {
                QuotationStatus.DRAFT, QuotationStatus.SENT -> {
                    openCount++
                    if (quote.currencyCode.equals(defaultCurrency, ignoreCase = true)) {
                        openQuotedTotal += quote.grandTotal
                    }
                }
                QuotationStatus.ACCEPTED, QuotationStatus.CONVERTED -> acceptedOrConvertedCount++
                else -> Unit
            }
        }
        Triple(openCount, acceptedOrConvertedCount, openQuotedTotal)
    }

    val filteredQuotations = remember(workspace.quotations, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        workspace.quotations.filter { quote ->
            val matchesQuery = q.isEmpty() ||
                quote.quotationNumber.lowercase().contains(q) ||
                quote.customerName.lowercase().contains(q) ||
                quote.customerGst.lowercase().contains(q)
            val eff = quote.effectiveStatus(now)
            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                "GST" -> !quote.nonGst
                "NON_GST" -> quote.nonGst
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quotations & Estimates",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Separate from invoices & dashboard revenue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (workspace.accessPolicy.maxQuotations != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${workspace.quotations.size}/${workspace.accessPolicy.maxQuotations} Guest Limit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCreateQuotation,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quotations_header_create_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Quote")
                        }
                    }
                }
            }

            // Pipeline overview strip (strictly quotations only)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuoteStatPill(
                        label = "Open Quotes",
                        value = "${pipelineSummary.first}",
                        modifier = Modifier.weight(1f)
                    )
                    QuoteStatPill(
                        label = "Accepted",
                        value = "${pipelineSummary.second}",
                        modifier = Modifier.weight(1f)
                    )
                    QuoteStatPill(
                        label = "Open Value",
                        value = MoneyFormatter.formatCurrency(pipelineSummary.third, defaultCurrency),
                        modifier = Modifier.weight(1.35f)
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search quote #, customer, or GSTIN") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quotation_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val filters = listOf(
                        "ALL" to "All",
                        "GST" to "GST",
                        "NON_GST" to "Non-GST",
                        "DRAFT" to "Draft",
                        "SENT" to "Sent",
                        "ACCEPTED" to "Accepted",
                        "CONVERTED" to "Converted",
                        "EXPIRED" to "Expired"
                    )
                    items(filters) { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("quotation_filter_$key")
                        )
                    }
                }
            }

            if (filteredQuotations.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.RequestQuote,
                        title = if (workspace.quotations.isEmpty()) "No Quotations Yet" else "No Matching Quotations",
                        subtitle = if (workspace.quotations.isEmpty()) {
                            "Create GST or Non-GST price quotes with validity dates, share instant PDFs, and convert approved quotes to invoices in one tap."
                        } else {
                            "Try clearing your search or selecting another filter."
                        },
                        actionLabel = if (workspace.quotations.isEmpty()) "Create Quotation" else null,
                        actionTestTag = "quotations_empty_create_btn",
                        onAction = if (workspace.quotations.isEmpty()) onCreateQuotation else null
                    )
                }
            } else {
                items(filteredQuotations, key = { it.id }) { quotation ->
                    QuotationListCard(
                        quotation = quotation,
                        onPreview = { onPreviewQuotation(quotation) },
                        onConvert = { onConvertToInvoice(quotation) },
                        onEdit = { onEditQuotation(quotation) },
                        onDelete = { pendingDeleteQuotation = quotation }
                    )
                }
            }
        }
    }

    pendingDeleteQuotation?.let { target ->
        SmartDeleteQuotationDialog(
            quotation = target,
            isLatestInSeries = workspace.isLatestQuotationInSeries(target),
            onDismiss = { pendingDeleteQuotation = null },
            onDeleteAndReuseNumber = {
                pendingDeleteQuotation = null
                onDeleteQuotation(target, true)
            },
            onDeleteKeepSequence = {
                pendingDeleteQuotation = null
                onDeleteQuotation(target, false)
            }
        )
    }
}

@Composable
private fun QuoteStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MonoFinancialSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuotationListCard(
    quotation: Quotation,
    onPreview: () -> Unit,
    onConvert: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val effStatus = quotation.effectiveStatus()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPreview)
            .testTag("quotation_card_${quotation.id}"),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = quotation.quotationNumber,
                        style = MonoFinancialMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    QuotationStatusBadge(status = effStatus)
                    if (quotation.nonGst) {
                        NonGstBadge()
                    }
                }
                Text(
                    text = MoneyFormatter.formatCurrency(quotation.grandTotal, quotation.currencyCode),
                    style = MonoFinancialMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = quotation.customerName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(4.dp))

            val taxSummary = when {
                quotation.nonGst -> "Without GST (Estimate)"
                quotation.useDualTax -> "${quotation.tax1Label} ${MoneyFormatter.formatRate(quotation.tax1Rate)} + ${quotation.tax2Label} ${MoneyFormatter.formatRate(quotation.tax2Rate)}"
                else -> "${quotation.tax1Label} ${MoneyFormatter.formatRate(quotation.tax1Rate)}"
            }
            val validityPart = if (quotation.validUntilMillis > 0L) {
                "Valid ${UiDateFormatter.formatDisplayDate(quotation.validUntilMillis)} • "
            } else {
                ""
            }
            Text(
                text = "${validityPart}Issued ${UiDateFormatter.formatDisplayDate(quotation.issueDateMillis)} • $taxSummary",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (quotation.convertedInvoiceNumber.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Converted to ${quotation.convertedInvoiceNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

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
                        .height(48.dp)
                        .testTag("quotation_pdf_btn_${quotation.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF / Share", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (effStatus == QuotationStatus.CONVERTED) {
                    OutlinedButton(
                        onClick = onConvert,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quotation_convert_btn_${quotation.id}"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Invoice", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = onConvert,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quotation_convert_btn_${quotation.id}"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("To Invoice", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("quotation_edit_btn_${quotation.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${quotation.quotationNumber}")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("quotation_delete_btn_${quotation.id}")
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete ${quotation.quotationNumber}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
