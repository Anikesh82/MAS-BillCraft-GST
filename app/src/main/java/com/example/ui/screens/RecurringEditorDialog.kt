package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillingFrequency
import com.example.data.InvoiceLineItem
import com.example.data.RecurringSchedule
import com.example.domain.CurrencyCatalog
import com.example.domain.GstTaxCalculator
import com.example.domain.MoneyFormatter
import com.example.ui.components.UiDateFormatter
import com.example.ui.theme.MonoFinancialMedium
import com.example.viewmodel.BillingWorkspaceState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringEditorDialog(
    workspace: BillingWorkspaceState,
    existing: RecurringSchedule? = null,
    onDismiss: () -> Unit,
    onSave: (RecurringSchedule) -> Unit
) {
    val profile = workspace.profile
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var customerId by remember { mutableStateOf(existing?.customerId.orEmpty()) }
    var customerName by remember { mutableStateOf(existing?.customerName.orEmpty()) }
    var frequency by remember { mutableStateOf(existing?.parsedFrequency() ?: BillingFrequency.MONTHLY) }
    var nextDueMillis by remember {
        mutableLongStateOf(existing?.nextDueDateMillis ?: (System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000))
    }
    var currencyCode by remember { mutableStateOf(existing?.currencyCode ?: profile.defaultCurrency.ifBlank { "INR" }) }
    var itemDesc by remember { mutableStateOf(existing?.items?.firstOrNull()?.description.orEmpty()) }
    var itemQtyText by remember {
        mutableStateOf(MoneyFormatter.formatTableValue(existing?.items?.firstOrNull()?.quantity ?: 1.0))
    }
    var itemPriceText by remember {
        mutableStateOf(
            existing?.items?.firstOrNull()?.unitPrice?.let { MoneyFormatter.formatTableValue(it) }.orEmpty()
        )
    }
    var useDualTax by remember { mutableStateOf(existing?.useDualTax ?: profile.useDualTax) }
    var tax1Label by remember { mutableStateOf(existing?.tax1Label ?: profile.defaultTax1Label.ifBlank { "CGST" }) }
    var tax1RateText by remember {
        mutableStateOf(MoneyFormatter.formatTableValue(existing?.tax1Rate ?: profile.defaultTax1Rate))
    }
    var tax2Label by remember { mutableStateOf(existing?.tax2Label ?: profile.defaultTax2Label.ifBlank { "SGST" }) }
    var tax2RateText by remember {
        mutableStateOf(MoneyFormatter.formatTableValue(existing?.tax2Rate ?: profile.defaultTax2Rate))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val qty = itemQtyText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val unitPrice = itemPriceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val lineAmount = MoneyFormatter.round2(qty * unitPrice)
    val tax1Rate = tax1RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val tax2Rate = tax2RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val calc = GstTaxCalculator.calculate(listOf(lineAmount), tax1Rate, tax2Rate, useDualTax, currencyCode)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Recurring Schedule" else "Edit Recurring Schedule") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Schedule Name *") },
                    placeholder = { Text("e.g., Monthly Maintenance Retainer") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_title_input")
                )

                if (workspace.customers.isNotEmpty()) {
                    Text("Quick-fill Customer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(workspace.customers, key = { it.id }) { cust ->
                            FilterChip(
                                selected = customerId == cust.id,
                                onClick = {
                                    customerId = cust.id
                                    customerName = cust.accountName
                                    if (cust.preferredCurrency.isNotBlank()) currencyCode = cust.preferredCurrency
                                },
                                label = { Text(cust.accountName) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        customerId = ""
                    },
                    label = { Text("Client Account Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_customer_input")
                )

                Text("Billing Frequency", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BillingFrequency.entries) { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.displayName) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Next Due Date: ${UiDateFormatter.formatDisplayDate(nextDueMillis)}")
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CurrencyCatalog.supportedCurrencies) { info ->
                        FilterChip(
                            selected = currencyCode == info.code,
                            onClick = { currencyCode = info.code },
                            label = { Text(info.code) }
                        )
                    }
                }

                OutlinedTextField(
                    value = itemDesc,
                    onValueChange = { itemDesc = it },
                    label = { Text("Recurring Service / Item *") },
                    placeholder = { Text("e.g., Site Supervision & Consulting") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_item_desc_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = itemQtyText,
                        onValueChange = { itemQtyText = it },
                        label = { Text("Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = itemPriceText,
                        onValueChange = { itemPriceText = it },
                        label = { Text("Unit Price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("recurring_price_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Separate CGST & SGST lines", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useDualTax, onCheckedChange = { useDualTax = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tax1RateText,
                        onValueChange = { tax1RateText = it },
                        label = { Text("$tax1Label %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    if (useDualTax) {
                        OutlinedTextField(
                            value = tax2RateText,
                            onValueChange = { tax2RateText = it },
                            label = { Text("$tax2Label %") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Estimated Total (incl. tax)", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = MoneyFormatter.formatCurrency(calc.grandTotal, currencyCode),
                            style = MonoFinancialMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        errorText = "Schedule name is required"
                        return@Button
                    }
                    if (customerName.isBlank()) {
                        errorText = "Client name is required"
                        return@Button
                    }
                    if (itemDesc.isBlank() || qty <= 0.0) {
                        errorText = "Enter item description and quantity > 0"
                        return@Button
                    }
                    onSave(
                        RecurringSchedule(
                            id = existing?.id.orEmpty(),
                            userId = existing?.userId.orEmpty(),
                            title = title.trim(),
                            customerId = customerId,
                            customerName = customerName.trim(),
                            currencyCode = currencyCode,
                            frequency = frequency.name,
                            nextDueDateMillis = nextDueMillis,
                            lastGeneratedDateMillis = existing?.lastGeneratedDateMillis ?: 0L,
                            active = existing?.active ?: true,
                            items = listOf(InvoiceLineItem(itemDesc.trim(), qty, unitPrice, lineAmount)),
                            tax1Label = tax1Label.trim().ifBlank { "CGST" },
                            tax1Rate = tax1Rate,
                            tax2Label = if (useDualTax) tax2Label.trim().ifBlank { "SGST" } else "",
                            tax2Rate = if (useDualTax) tax2Rate else 0.0,
                            useDualTax = useDualTax,
                            estimatedTotal = calc.grandTotal
                        )
                    )
                },
                modifier = Modifier.testTag("save_recurring_schedule_btn")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = nextDueMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { nextDueMillis = it }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
