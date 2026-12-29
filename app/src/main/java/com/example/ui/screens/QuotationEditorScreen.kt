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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Customer
import com.example.data.DefaultBillingConfig
import com.example.data.InvoiceLineItem
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.domain.ClientDisplayFormatter
import com.example.domain.CurrencyCatalog
import com.example.domain.GstTaxCalculator
import com.example.domain.MoneyFormatter
import com.example.domain.ValidationUtils
import com.example.ui.components.UiDateFormatter
import com.example.ui.theme.MonoFinancialLarge
import com.example.ui.theme.MonoFinancialMedium
import com.example.ui.theme.MonoFinancialSmall
import com.example.viewmodel.BillingWorkspaceState

private data class QuotationLineDraft(
    val key: Long,
    val description: String = "",
    val qtyText: String = "1",
    val priceText: String = ""
) {
    val qty: Double get() = qtyText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val unitPrice: Double get() = priceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val amount: Double get() = MoneyFormatter.round2(qty * unitPrice)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotationEditorScreen(
    workspace: BillingWorkspaceState,
    existingQuotation: Quotation? = null,
    prefillCustomer: Customer? = null,
    onBack: () -> Unit,
    onSave: (
        quotation: Quotation,
        saveCustomerToDirectory: Boolean,
        openPdfAfterSave: Boolean
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val profile = workspace.profile
    val isEditing = existingQuotation != null

    var nonGst by remember { mutableStateOf(existingQuotation?.nonGst ?: false) }
    var quotationNumber by remember {
        mutableStateOf(existingQuotation?.quotationNumber ?: workspace.nextFormattedQuotationNumber())
    }
    var issueDateMillis by remember {
        mutableLongStateOf(existingQuotation?.issueDateMillis ?: System.currentTimeMillis())
    }
    var validUntilMillis by remember {
        mutableLongStateOf(
            existingQuotation?.validUntilMillis ?: (System.currentTimeMillis() + 15L * 24 * 60 * 60 * 1000)
        )
    }
    var status by remember {
        mutableStateOf(existingQuotation?.parsedStatus() ?: QuotationStatus.DRAFT)
    }
    var currencyCode by remember {
        mutableStateOf(
            existingQuotation?.currencyCode
                ?: prefillCustomer?.preferredCurrency?.ifBlank { null }
                ?: profile.defaultCurrency.ifBlank { "INR" }
        )
    }

    var selectedCustomerId by remember {
        mutableStateOf(existingQuotation?.customerId ?: prefillCustomer?.id.orEmpty())
    }
    var customerName by remember {
        mutableStateOf(existingQuotation?.customerName ?: prefillCustomer?.accountName.orEmpty())
    }
    var customerRegAddress by remember {
        mutableStateOf(existingQuotation?.customerRegisteredAddress ?: prefillCustomer?.registeredAddress.orEmpty())
    }
    var customerShipAddress by remember {
        mutableStateOf(existingQuotation?.customerShippingAddress ?: prefillCustomer?.shippingAddress.orEmpty())
    }
    var sameAsRegistered by remember {
        mutableStateOf(
            when {
                existingQuotation != null ->
                    existingQuotation.customerShippingAddress.isBlank() ||
                        ClientDisplayFormatter.addressesMatch(
                            existingQuotation.customerRegisteredAddress,
                            existingQuotation.customerShippingAddress
                        )
                prefillCustomer != null ->
                    prefillCustomer.shippingAddress.isBlank() ||
                        ClientDisplayFormatter.addressesMatch(
                            prefillCustomer.registeredAddress,
                            prefillCustomer.shippingAddress
                        )
                else -> false
            }
        )
    }
    var customerPan by remember {
        mutableStateOf(existingQuotation?.customerPan ?: prefillCustomer?.panNumber.orEmpty())
    }
    var customerGst by remember {
        mutableStateOf(existingQuotation?.customerGst ?: prefillCustomer?.gstNumber.orEmpty())
    }
    var customerPhone by remember {
        mutableStateOf(existingQuotation?.customerPhone ?: prefillCustomer?.phone.orEmpty())
    }
    var customerEmail by remember {
        mutableStateOf(existingQuotation?.customerEmail ?: prefillCustomer?.email.orEmpty())
    }
    var saveCustomerToggle by remember { mutableStateOf(false) }

    var useDualTax by remember { mutableStateOf(existingQuotation?.useDualTax ?: profile.useDualTax) }
    var tax1Label by remember {
        mutableStateOf(existingQuotation?.tax1Label ?: profile.defaultTax1Label.ifBlank { "CGST" })
    }
    var tax1RateText by remember {
        mutableStateOf(MoneyFormatter.formatTableValue(existingQuotation?.tax1Rate ?: profile.defaultTax1Rate))
    }
    var tax2Label by remember {
        mutableStateOf(existingQuotation?.tax2Label ?: profile.defaultTax2Label.ifBlank { "SGST" })
    }
    var tax2RateText by remember {
        mutableStateOf(MoneyFormatter.formatTableValue(existingQuotation?.tax2Rate ?: profile.defaultTax2Rate))
    }

    val lineItems = remember {
        mutableStateListOf<QuotationLineDraft>().apply {
            val seed = existingQuotation?.items.orEmpty()
            if (seed.isNotEmpty()) {
                seed.forEachIndexed { idx, item ->
                    add(
                        QuotationLineDraft(
                            key = idx.toLong() + 1L,
                            description = item.description,
                            qtyText = MoneyFormatter.formatTableValue(item.quantity),
                            priceText = MoneyFormatter.formatTableValue(item.unitPrice)
                        )
                    )
                }
            } else {
                add(QuotationLineDraft(key = 1L))
            }
        }
    }
    var nextItemKey by remember { mutableLongStateOf(lineItems.size.toLong() + 2L) }

    var notesText by remember { mutableStateOf(existingQuotation?.notes.orEmpty()) }
    var termsText by remember {
        val initialTerms = existingQuotation?.terms ?: DefaultBillingConfig.defaultQuotationTerms
        mutableStateOf(initialTerms.joinToString("\n"))
    }

    var showCustomerPicker by remember { mutableStateOf(false) }
    var showIssueDatePicker by remember { mutableStateOf(false) }
    var showValidUntilPicker by remember { mutableStateOf(false) }
    var validationBanner by remember { mutableStateOf<String?>(null) }

    val tax1Rate = tax1RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val tax2Rate = tax2RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val effectiveTax1Rate = if (nonGst) 0.0 else tax1Rate
    val effectiveTax2Rate = if (nonGst) 0.0 else tax2Rate
    val effectiveUseDualTax = if (nonGst) false else useDualTax
    val calc = remember(lineItems.toList(), effectiveTax1Rate, effectiveTax2Rate, effectiveUseDualTax, currencyCode) {
        GstTaxCalculator.calculate(
            lineAmounts = lineItems.map { it.amount },
            tax1Rate = effectiveTax1Rate,
            tax2Rate = effectiveTax2Rate,
            useDualTax = effectiveUseDualTax,
            currencyCode = currencyCode
        )
    }

    val gstError = if (nonGst) null else ValidationUtils.validateGstin(customerGst, required = false)
    val panError = ValidationUtils.validatePan(customerPan, required = false)
    val phoneError = ValidationUtils.validatePhone(customerPhone, required = false)
    val emailError = ValidationUtils.validateEmail(customerEmail, required = false)
    val tax1Error = if (nonGst) null else ValidationUtils.validateTaxRate(tax1RateText)
    val tax2Error = if (!nonGst && useDualTax) ValidationUtils.validateTaxRate(tax2RateText) else null

    fun attemptSave(openPdfAfterSave: Boolean) {
        if (quotationNumber.isBlank()) {
            validationBanner = "Quotation number is required."
            return
        }
        if (customerName.isBlank()) {
            validationBanner = "Client Account Name is required."
            return
        }
        if (gstError != null) { validationBanner = gstError; return }
        if (panError != null) { validationBanner = panError; return }
        if (phoneError != null) { validationBanner = phoneError; return }
        if (emailError != null) { validationBanner = emailError; return }
        if (tax1Error != null) { validationBanner = "Tax 1: $tax1Error"; return }
        if (tax2Error != null) { validationBanner = "Tax 2: $tax2Error"; return }

        val validItems = lineItems.filter { it.description.isNotBlank() && it.qty > 0.0 }
        if (validItems.isEmpty()) {
            validationBanner = "Add at least one item with a description and quantity > 0."
            return
        }

        validationBanner = null
        val parsedItems = validItems.map {
            InvoiceLineItem(it.description.trim(), it.qty, it.unitPrice, it.amount)
        }
        val finalCalc = GstTaxCalculator.calculate(
            lineAmounts = parsedItems.map { it.amount },
            tax1Rate = effectiveTax1Rate,
            tax2Rate = effectiveTax2Rate,
            useDualTax = effectiveUseDualTax,
            currencyCode = currencyCode
        )
        val parsedTerms = termsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(15)

        val quotation = Quotation(
            id = existingQuotation?.id.orEmpty(),
            userId = existingQuotation?.userId.orEmpty(),
            quotationNumber = quotationNumber.trim(),
            issueDateMillis = issueDateMillis,
            validUntilMillis = validUntilMillis,
            status = status.name,
            currencyCode = currencyCode,
            customerId = selectedCustomerId,
            customerName = customerName.trim(),
            customerRegisteredAddress = customerRegAddress.trim(),
            customerShippingAddress = if (
                sameAsRegistered ||
                ClientDisplayFormatter.addressesMatch(customerRegAddress, customerShipAddress)
            ) {
                ""
            } else {
                customerShipAddress.trim()
            },
            customerPan = customerPan.trim().uppercase(),
            customerGst = if (nonGst) "" else customerGst.trim().uppercase(),
            customerPhone = customerPhone.trim(),
            customerEmail = customerEmail.trim(),
            businessName = existingQuotation?.businessName?.ifBlank { null } ?: profile.businessName.ifBlank { "My Business" },
            businessGst = if (nonGst) "" else (existingQuotation?.businessGst?.ifBlank { null } ?: profile.gstNumber),
            businessAddress = existingQuotation?.businessAddress?.ifBlank { null } ?: profile.address,
            businessEmail = existingQuotation?.businessEmail?.ifBlank { null } ?: profile.email,
            businessPhones = existingQuotation?.businessPhones?.ifBlank { null } ?: profile.formattedPhones(),
            supportPhone = existingQuotation?.supportPhone?.ifBlank { null } ?: profile.supportPhone.ifBlank { profile.phonePrimary },
            supportEmail = existingQuotation?.supportEmail?.ifBlank { null } ?: profile.supportEmail.ifBlank { profile.email },
            signatoryLabel = existingQuotation?.signatoryLabel?.ifBlank { null } ?: profile.signatoryLabel.ifBlank { "Authorised Signature" },
            items = parsedItems,
            subtotal = finalCalc.subtotal,
            tax1Label = if (nonGst) "" else tax1Label.trim().ifBlank { "CGST" },
            tax1Rate = effectiveTax1Rate,
            tax1Amount = finalCalc.tax1Amount,
            tax2Label = if (!nonGst && useDualTax) tax2Label.trim().ifBlank { "SGST" } else "",
            tax2Rate = if (!nonGst && useDualTax) tax2Rate else 0.0,
            tax2Amount = finalCalc.tax2Amount,
            useDualTax = effectiveUseDualTax,
            nonGst = nonGst,
            grandTotal = finalCalc.grandTotal,
            amountInWords = finalCalc.amountInWords,
            terms = parsedTerms,
            notes = notesText.trim().take(400),
            convertedInvoiceId = existingQuotation?.convertedInvoiceId.orEmpty(),
            convertedInvoiceNumber = existingQuotation?.convertedInvoiceNumber.orEmpty()
        )
        onSave(quotation, saveCustomerToggle, openPdfAfterSave)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            isEditing && nonGst -> "Edit Non-GST Estimate"
                            isEditing -> "Edit GST Quotation"
                            nonGst -> "New Non-GST Estimate"
                            else -> "New GST Quotation"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("quotation_editor_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { attemptSave(openPdfAfterSave = false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_quotation_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Quote")
                    }
                    Button(
                        onClick = { attemptSave(openPdfAfterSave = true) },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("save_and_pdf_quotation_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save & Share PDF")
                    }
                }
            }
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
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (validationBanner != null) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationBanner!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // 0. Tax Mode Toggle
                item {
                    QuoteSectionCard(title = "Quotation Tax Mode") {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !nonGst,
                                onClick = { nonGst = false },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("quote_mode_gst")
                            ) {
                                Text("GST Quotation")
                            }
                            SegmentedButton(
                                selected = nonGst,
                                onClick = { nonGst = true },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("quote_mode_non_gst")
                            ) {
                                Text("Non-GST Estimate")
                            }
                        }
                        Text(
                            text = if (nonGst) {
                                "Hides GSTIN and tax rows on the PDF. Uses your separate ${profile.quotationPrefix.ifBlank { "QTN" }} series without mixing with invoices."
                            } else {
                                "Shows full GSTIN and CGST/SGST or IGST tax breakdown on the quotation PDF. Keeps invoice numbering untouched."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 1. Quotation Details Card
                item {
                    QuoteSectionCard(title = "Quotation Details") {
                        OutlinedTextField(
                            value = quotationNumber,
                            onValueChange = { quotationNumber = it },
                            label = { Text("Quotation Number *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quotation_number_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showIssueDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("quote_issue_date_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Date: ${UiDateFormatter.formatInvoiceDate(issueDateMillis)}")
                            }
                            OutlinedButton(
                                onClick = { showValidUntilPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("quote_valid_until_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Valid Until: ${UiDateFormatter.formatInvoiceDate(validUntilMillis)}")
                            }
                        }

                        if (isEditing && status != QuotationStatus.CONVERTED) {
                            Text(
                                text = "Status",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val editableStatuses = listOf(
                                    QuotationStatus.DRAFT to "Draft",
                                    QuotationStatus.SENT to "Sent",
                                    QuotationStatus.ACCEPTED to "Accepted",
                                    QuotationStatus.DECLINED to "Declined"
                                )
                                items(editableStatuses) { (st, label) ->
                                    FilterChip(
                                        selected = status == st,
                                        onClick = { status = st },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("quote_status_chip_${st.name}")
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Currency",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CurrencyCatalog.supportedCurrencies) { info ->
                                FilterChip(
                                    selected = currencyCode == info.code,
                                    onClick = { currencyCode = info.code },
                                    label = { Text("${info.symbol.trim()} ${info.code}") },
                                    modifier = Modifier.testTag("quote_currency_chip_${info.code}")
                                )
                            }
                        }
                    }
                }

                // 2. Client ("Quote For:") Card
                item {
                    QuoteSectionCard(
                        title = "Client Details (Quote For:)",
                        headerAction = {
                            if (workspace.customers.isNotEmpty()) {
                                TextButton(
                                    onClick = { showCustomerPicker = true },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("quote_pick_saved_customer_btn")
                                ) {
                                    Icon(Icons.Filled.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pick Saved")
                                }
                            }
                        }
                    ) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = {
                                customerName = it
                                selectedCustomerId = ""
                            },
                            label = { Text("Account Name *") },
                            placeholder = { Text(ValidationUtils.Placeholders.CLIENT_NAME) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quote_client_name_input")
                        )
                        OutlinedTextField(
                            value = customerRegAddress,
                            onValueChange = { customerRegAddress = it },
                            label = { Text("Registered Address") },
                            placeholder = { Text(ValidationUtils.Placeholders.ADDRESS) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable { sameAsRegistered = !sameAsRegistered }
                        ) {
                            Checkbox(
                                checked = sameAsRegistered,
                                onCheckedChange = { sameAsRegistered = it }
                            )
                            Text("Shipping address same as registered", style = MaterialTheme.typography.bodySmall)
                        }
                        if (!sameAsRegistered) {
                            OutlinedTextField(
                                value = customerShipAddress,
                                onValueChange = { customerShipAddress = it },
                                label = { Text("Shipping Address") },
                                placeholder = { Text(ValidationUtils.Placeholders.SHIPPING_ADDRESS) },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customerPan,
                                onValueChange = { customerPan = it.uppercase().take(10) },
                                label = { Text("PAN") },
                                placeholder = { Text("AAAAA0000A") },
                                isError = panError != null,
                                supportingText = panError?.let { { Text(it) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.weight(1f)
                            )
                            if (!nonGst) {
                                OutlinedTextField(
                                    value = customerGst,
                                    onValueChange = { customerGst = it.uppercase().take(15) },
                                    label = { Text("G.S.T. NO.") },
                                    placeholder = { Text("27AAAAA0000A1Z5") },
                                    isError = gstError != null,
                                    supportingText = {
                                        when {
                                            gstError != null -> Text(gstError)
                                            customerGst.length >= 2 -> ValidationUtils.stateNameFromGstin(customerGst)?.let {
                                                Text("State: $it")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .testTag("quote_client_gst_input")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customerPhone,
                                onValueChange = { customerPhone = it },
                                label = { Text("Client Phone") },
                                isError = phoneError != null,
                                supportingText = phoneError?.let { { Text(it) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customerEmail,
                                onValueChange = { customerEmail = it },
                                label = { Text("Client Email") },
                                isError = emailError != null,
                                supportingText = emailError?.let { { Text(it) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (selectedCustomerId.isBlank() && customerName.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Save client to Customer Directory", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = saveCustomerToggle,
                                    onCheckedChange = { saveCustomerToggle = it }
                                )
                            }
                        }
                    }
                }

                // 3. Line Items Card
                item {
                    QuoteSectionCard(
                        title = "Quoted Items",
                        headerAction = {
                            TextButton(
                                onClick = { lineItems.add(QuotationLineDraft(key = nextItemKey++)) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quote_add_line_item_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Item")
                            }
                        }
                    ) {
                        lineItems.forEachIndexed { idx, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Item #${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (lineItems.size > 1) {
                                        IconButton(onClick = { lineItems.removeAt(idx) }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Remove item ${idx + 1}",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = item.description,
                                    onValueChange = { lineItems[idx] = item.copy(description = it) },
                                    label = { Text("Description *") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quote_item_desc_$idx")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = item.qtyText,
                                        onValueChange = { lineItems[idx] = item.copy(qtyText = it) },
                                        label = { Text("Qty") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag("quote_item_qty_$idx")
                                    )
                                    OutlinedTextField(
                                        value = item.priceText,
                                        onValueChange = { lineItems[idx] = item.copy(priceText = it) },
                                        label = { Text("Unit Price") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .testTag("quote_item_price_$idx")
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Amount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = MoneyFormatter.formatTableValue(item.amount),
                                            style = MonoFinancialMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. GST Tax Configuration (hidden in Non-GST mode)
                if (!nonGst) {
                    item {
                        QuoteSectionCard(title = "GST & Tax Breakdown") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(workspace.allTaxPresets, key = { it.id }) { preset ->
                                    val isSelected = useDualTax == preset.useDualTax &&
                                        tax1Label.equals(preset.tax1Label, ignoreCase = true) &&
                                        tax1Rate == preset.tax1Rate &&
                                        (!useDualTax || (tax2Label.equals(preset.tax2Label, ignoreCase = true) && tax2Rate == preset.tax2Rate))
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            useDualTax = preset.useDualTax
                                            tax1Label = preset.tax1Label
                                            tax1RateText = MoneyFormatter.formatTableValue(preset.tax1Rate)
                                            tax2Label = preset.tax2Label
                                            tax2RateText = MoneyFormatter.formatTableValue(preset.tax2Rate)
                                        },
                                        label = { Text(preset.name) },
                                        modifier = Modifier.testTag("quote_tax_preset_${preset.id}")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Split into CGST + SGST", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Show separate tax lines on quotation PDF",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = useDualTax,
                                    onCheckedChange = { useDualTax = it }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = tax1Label,
                                    onValueChange = { tax1Label = it.take(24) },
                                    label = { Text("Tax Line 1 Label") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = tax1RateText,
                                    onValueChange = { tax1RateText = it },
                                    label = { Text("Rate (%)") },
                                    isError = tax1Error != null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                            if (useDualTax) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = tax2Label,
                                        onValueChange = { tax2Label = it.take(24) },
                                        label = { Text("Tax Line 2 Label") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = tax2RateText,
                                        onValueChange = { tax2RateText = it },
                                        label = { Text("Rate (%)") },
                                        isError = tax2Error != null,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.8f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Live Summary Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (nonGst) "Live Quotation Summary (Non-GST)" else "Live GST Quotation Summary",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            QuoteSummaryRow("Subtotal", MoneyFormatter.formatCurrency(calc.subtotal, currencyCode))
                            if (!nonGst) {
                                QuoteSummaryRow(
                                    "${tax1Label.ifBlank { "CGST" }} @ ${MoneyFormatter.formatRate(tax1Rate)}",
                                    MoneyFormatter.formatCurrency(calc.tax1Amount, currencyCode)
                                )
                                if (useDualTax) {
                                    QuoteSummaryRow(
                                        "${tax2Label.ifBlank { "SGST" }} @ ${MoneyFormatter.formatRate(tax2Rate)}",
                                        MoneyFormatter.formatCurrency(calc.tax2Amount, currencyCode)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (nonGst) "Quoted Total" else "Quoted Total Incl. Tax",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = MoneyFormatter.formatCurrency(calc.grandTotal, currencyCode),
                                    style = MonoFinancialLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("quote_live_grand_total")
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Amount in Words",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = calc.amountInWords,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Notes & Terms
                item {
                    QuoteSectionCard(title = "Notes & Quotation Terms") {
                        OutlinedTextField(
                            value = notesText,
                            onValueChange = { notesText = it.take(400) },
                            label = { Text("Customer Note (Optional)") },
                            placeholder = { Text("e.g., Prices include standard delivery within city limits") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quote_notes_input")
                        )
                        OutlinedTextField(
                            value = termsText,
                            onValueChange = { termsText = it },
                            label = { Text("Terms & Conditions (One per line)") },
                            minLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quote_terms_input")
                        )
                    }
                }
            }
        }
    }

    if (showCustomerPicker) {
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text("Select Saved Customer") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(300.dp)
                ) {
                    items(workspace.customers, key = { it.id }) { cust ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCustomerId = cust.id
                                    customerName = cust.accountName
                                    customerRegAddress = cust.registeredAddress
                                    customerShipAddress = cust.shippingAddress
                                    sameAsRegistered = cust.shippingAddress.isBlank() ||
                                        ClientDisplayFormatter.addressesMatch(
                                            cust.registeredAddress,
                                            cust.shippingAddress
                                        )
                                    customerPan = cust.panNumber
                                    customerGst = cust.gstNumber
                                    customerPhone = cust.phone
                                    customerEmail = cust.email
                                    if (cust.preferredCurrency.isNotBlank()) {
                                        currencyCode = cust.preferredCurrency
                                    }
                                    showCustomerPicker = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(cust.accountName, style = MaterialTheme.typography.titleSmall)
                                if (cust.gstNumber.isNotBlank()) {
                                    Text("GSTIN: ${cust.gstNumber}", style = MonoFinancialSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                if (cust.registeredAddress.isNotBlank()) {
                                    Text(cust.registeredAddress, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showCustomerPicker = false },
                    modifier = Modifier.height(48.dp)
                ) { Text("Close") }
            }
        )
    }

    if (showIssueDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = issueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showIssueDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { issueDateMillis = it }
                    showIssueDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showIssueDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showValidUntilPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = validUntilMillis)
        DatePickerDialog(
            onDismissRequest = { showValidUntilPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { validUntilMillis = it }
                    showValidUntilPicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showValidUntilPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun QuoteSectionCard(
    title: String,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                headerAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun QuoteSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MonoFinancialMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
