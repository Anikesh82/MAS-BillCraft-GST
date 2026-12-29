package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.BusinessProfile
import com.example.data.DefaultBillingConfig
import com.example.data.TaxPreset
import com.example.domain.AppUpdateChecker
import com.example.domain.AppUpdateUiState
import com.example.domain.CurrencyCatalog
import com.example.domain.InvoiceNumbering
import com.example.domain.InvoiceTemplate
import com.example.domain.InvoiceTemplatePreferences
import com.example.domain.LogoImageHelper
import com.example.domain.MoneyFormatter
import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import com.example.domain.ValidationUtils
import com.example.ui.components.PortableBackupImportDialog
import com.example.ui.components.SyncStatusChip
import com.example.viewmodel.BillingWorkspaceState
import com.example.worker.RecurringReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    workspace: BillingWorkspaceState,
    userEmail: String?,
    onSaveProfile: (BusinessProfile) -> Unit,
    onSaveTaxPreset: (TaxPreset) -> Unit,
    onDeleteTaxPreset: (String) -> Unit,
    onChangeLocalPassword: (currentPassword: String, newPassword: String, onResult: (String?) -> Unit) -> Unit,
    onToggleCloudBackup: (enable: Boolean) -> Unit,
    onUpdateRecoveryEmail: (String) -> Unit,
    onRestorePortableBackup: (bundle: PortableBackupBundle, onDone: (Boolean) -> Unit) -> Unit,
    onRecoverOfflineWorkspaces: () -> Unit = {},
    onOpenAuth: () -> Unit,
    onResetGuestData: () -> Unit,
    onSignOut: () -> Unit,
    onMessage: (String) -> Unit,
    cloudConsentGrantedAtMillis: Long? = null,
    lastCloudSyncMillis: Long = 0L,
    isBackupTransitioning: Boolean = false,
    updateUiState: AppUpdateUiState = AppUpdateUiState.Idle,
    updateManifestUrl: String = "",
    onSaveUpdateManifestUrl: (String) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenAvailableUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = workspace.profile

    var businessName by remember(p.updatedAt) { mutableStateOf(p.businessName) }
    var gstNumber by remember(p.updatedAt) { mutableStateOf(p.gstNumber) }
    var address by remember(p.updatedAt) { mutableStateOf(p.address) }
    var email by remember(p.updatedAt) { mutableStateOf(p.email) }
    var phonePrimary by remember(p.updatedAt) { mutableStateOf(p.phonePrimary) }
    var phoneSecondary by remember(p.updatedAt) { mutableStateOf(p.phoneSecondary) }
    var supportPhone by remember(p.updatedAt) { mutableStateOf(p.supportPhone) }
    var supportEmail by remember(p.updatedAt) { mutableStateOf(p.supportEmail) }
    var invoicePrefix by remember(p.updatedAt) { mutableStateOf(p.invoicePrefix.ifBlank { "INV" }) }
    var nextInvoiceNumberText by remember(p.updatedAt) { mutableStateOf(p.nextInvoiceNumber.toString()) }
    var nonGstPrefix by remember(p.updatedAt) { mutableStateOf(p.nonGstPrefix.ifBlank { "BILL" }) }
    var nextNonGstNumberText by remember(p.updatedAt) { mutableStateOf(p.nextNonGstInvoiceNumber.toString()) }
    var quotationPrefix by remember(p.updatedAt) { mutableStateOf(p.quotationPrefix.ifBlank { "QTN" }) }
    var nextQuotationNumberText by remember(p.updatedAt) { mutableStateOf(p.nextQuotationNumber.coerceAtLeast(1L).toString()) }
    var defaultCurrency by remember(p.updatedAt) { mutableStateOf(p.defaultCurrency.ifBlank { "INR" }) }
    var useDualTax by remember(p.updatedAt) { mutableStateOf(p.useDualTax) }
    var tax1Label by remember(p.updatedAt) { mutableStateOf(p.defaultTax1Label.ifBlank { "CGST" }) }
    var tax1RateText by remember(p.updatedAt) { mutableStateOf(MoneyFormatter.formatTableValue(p.defaultTax1Rate)) }
    var tax2Label by remember(p.updatedAt) { mutableStateOf(p.defaultTax2Label.ifBlank { "SGST" }) }
    var tax2RateText by remember(p.updatedAt) { mutableStateOf(MoneyFormatter.formatTableValue(p.defaultTax2Rate)) }
    var signatoryLabel by remember(p.updatedAt) { mutableStateOf(p.signatoryLabel.ifBlank { "Authorised Signature" }) }
    var termsText by remember(p.updatedAt) {
        mutableStateOf(p.terms.ifEmpty { DefaultBillingConfig.defaultTerms }.joinToString("\n"))
    }
    var logoBase64 by remember(p.updatedAt) { mutableStateOf(p.logoBase64) }
    var watermarkEnabled by remember(p.updatedAt) { mutableStateOf(p.watermarkEnabled) }
    var recurringRemindersEnabled by remember(p.updatedAt) { mutableStateOf(p.recurringRemindersEnabled) }
    var recoveryEmail by remember(p.updatedAt, userEmail) {
        mutableStateOf(p.recoveryEmail.ifBlank { p.email }.ifBlank { userEmail.orEmpty() })
    }

    var showAddPresetDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showResetGuestConfirm by remember { mutableStateOf(false) }
    var pendingRestoreBundle by remember { mutableStateOf<PortableBackupBundle?>(null) }
    var isRestoringBackup by remember { mutableStateOf(false) }
    var isExportingBackup by remember { mutableStateOf(false) }
    var selectedDefaultTemplate by remember {
        mutableStateOf(InvoiceTemplatePreferences.getDefaultTemplate(context))
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val decodedLogo = remember(logoBase64) { LogoImageHelper.decodeBase64(logoBase64) }

    // Zero-permission Android Photo Picker for optional business logo
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val encoded = LogoImageHelper.uriToCompressedBase64(context, uri)
                withContext(Dispatchers.Main) {
                    if (encoded != null) {
                        logoBase64 = encoded
                        onMessage("Logo loaded — tap Save Profile to sync across devices")
                    } else {
                        onMessage("Could not process logo image. Please choose a smaller PNG or JPG.")
                    }
                }
            }
        }
    }

    // Zero-permission Storage Access Framework picker for .json backup restore
    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = PortableBackupManager.readBackupFromUri(context, uri)
                parsed.onSuccess { bundle ->
                    pendingRestoreBundle = bundle
                }.onFailure { err ->
                    onMessage(err.localizedMessage ?: "Could not read backup JSON file")
                }
            }
        }
    }

    // Android 13+ Runtime Notification Permission for automated recurring billing alerts
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            recurringRemindersEnabled = true
            RecurringReminderWorker.schedulePeriodicReminders(context, true)
            onMessage("Recurring billing notifications enabled")
        } else {
            onMessage("Notification permission denied — you can still manage recurring bills in-app")
        }
    }

    val gstErr = ValidationUtils.validateGstin(gstNumber, required = false)
    val emailErr = ValidationUtils.validateEmail(email, required = false)
    val supportEmailErr = ValidationUtils.validateEmail(supportEmail, required = false)
    val phone1Err = ValidationUtils.validatePhone(phonePrimary, required = false)
    val phone2Err = ValidationUtils.validatePhone(phoneSecondary, required = false)
    val supportPhoneErr = ValidationUtils.validatePhone(supportPhone, required = false)
    val tax1Err = ValidationUtils.validateTaxRate(tax1RateText)
    val tax2Err = if (useDualTax) ValidationUtils.validateTaxRate(tax2RateText) else null

    fun saveAll() {
        when {
            businessName.isBlank() -> {
                validationError = "Business Name is required"
                return
            }
            gstErr != null -> {
                validationError = gstErr
                return
            }
            emailErr != null -> {
                validationError = "Business Email: $emailErr"
                return
            }
            supportEmailErr != null -> {
                validationError = "Support Email: $supportEmailErr"
                return
            }
            phone1Err != null -> {
                validationError = "Primary Phone: $phone1Err"
                return
            }
            phone2Err != null -> {
                validationError = "Secondary Phone: $phone2Err"
                return
            }
            supportPhoneErr != null -> {
                validationError = "Support Phone: $supportPhoneErr"
                return
            }
            tax1Err != null -> {
                validationError = "Default Tax 1: $tax1Err"
                return
            }
            tax2Err != null -> {
                validationError = "Default Tax 2: $tax2Err"
                return
            }
        }

        validationError = null
        val parsedTerms = termsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(15)
        val updated = p.copy(
            businessName = businessName.trim(),
            gstNumber = gstNumber.trim().uppercase(),
            address = address.trim(),
            email = email.trim(),
            phonePrimary = phonePrimary.trim(),
            phoneSecondary = phoneSecondary.trim(),
            supportPhone = supportPhone.trim(),
            supportEmail = supportEmail.trim(),
            invoicePrefix = invoicePrefix.trim().uppercase().ifBlank { "INV" }.take(16),
            nextInvoiceNumber = (nextInvoiceNumberText.toLongOrNull() ?: 1L).coerceIn(1L, 9_999_999L),
            nonGstPrefix = nonGstPrefix.trim().uppercase().ifBlank { "BILL" }.take(16),
            nextNonGstInvoiceNumber = (nextNonGstNumberText.toLongOrNull() ?: 1L).coerceIn(1L, 9_999_999L),
            quotationPrefix = quotationPrefix.trim().uppercase().ifBlank { "QTN" }.take(16),
            nextQuotationNumber = (nextQuotationNumberText.toLongOrNull() ?: 1L).coerceIn(1L, 9_999_999L),
            defaultCurrency = defaultCurrency,
            defaultTax1Label = tax1Label.trim().ifBlank { "CGST" },
            defaultTax1Rate = tax1RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 9.0,
            defaultTax2Label = if (useDualTax) tax2Label.trim().ifBlank { "SGST" } else "",
            defaultTax2Rate = if (useDualTax) tax2RateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 9.0 else 0.0,
            useDualTax = useDualTax,
            terms = parsedTerms,
            signatoryLabel = signatoryLabel.trim().ifBlank { "Authorised Signature" },
            logoBase64 = logoBase64,
            watermarkEnabled = watermarkEnabled,
            recurringRemindersEnabled = recurringRemindersEnabled,
            recoveryEmail = recoveryEmail.trim().ifBlank { email.trim() }
        )
        if (updated.recoveryEmail.isNotBlank()) {
            onUpdateRecoveryEmail(updated.recoveryEmail)
        }
        RecurringReminderWorker.schedulePeriodicReminders(context, recurringRemindersEnabled)
        onSaveProfile(updated)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Business & Tax Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    SyncStatusChip(
                        syncMetadata = workspace.syncMetadata,
                        accessPolicy = workspace.accessPolicy
                    )
                }
            }

            if (validationError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // 1. Business Identity & Optional Logo
            item {
                SettingsCard(title = "Business Identity & Optional Logo") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (decodedLogo != null) {
                                Image(
                                    bitmap = decodedLogo.asImageBitmap(),
                                    contentDescription = "Business logo preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = "No logo uploaded",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Optional PDF Logo", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("upload_logo_btn"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (logoBase64.isBlank()) "Upload Logo" else "Change")
                                }
                                if (logoBase64.isNotBlank()) {
                                    TextButton(
                                        onClick = { logoBase64 = "" },
                                        modifier = Modifier.testTag("remove_logo_btn")
                                    ) {
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Subtle Table Watermark on PDF", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Displays a faint logo or monogram watermark behind invoice rows",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = watermarkEnabled, onCheckedChange = { watermarkEnabled = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Default Invoice PDF Template", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = selectedDefaultTemplate.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(InvoiceTemplate.entries) { tmpl ->
                                FilterChip(
                                    selected = selectedDefaultTemplate == tmpl,
                                    onClick = {
                                        selectedDefaultTemplate = tmpl
                                        InvoiceTemplatePreferences.setDefaultTemplate(context, tmpl)
                                        onMessage("Default PDF template: ${tmpl.displayName}")
                                    },
                                    label = { Text(tmpl.displayName) },
                                    modifier = Modifier.testTag("settings_template_${tmpl.id}")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = businessName,
                        onValueChange = { businessName = it },
                        label = { Text("Business Name *") },
                        placeholder = { Text(ValidationUtils.Placeholders.BUSINESS_NAME) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_business_name_input")
                    )

                    OutlinedTextField(
                        value = gstNumber,
                        onValueChange = { gstNumber = it.uppercase().take(15) },
                        label = { Text("Business GSTIN") },
                        placeholder = { Text(ValidationUtils.Placeholders.GSTIN) },
                        isError = gstErr != null,
                        supportingText = {
                            when {
                                gstErr != null -> Text(gstErr)
                                gstNumber.length >= 2 -> ValidationUtils.stateNameFromGstin(gstNumber)?.let {
                                    Text("Registered State: $it")
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gstin_input")
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Registered Business Address") },
                        placeholder = { Text(ValidationUtils.Placeholders.ADDRESS) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Business Email") },
                        placeholder = { Text(ValidationUtils.Placeholders.EMAIL) },
                        isError = emailErr != null,
                        supportingText = emailErr?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = phonePrimary,
                            onValueChange = { phonePrimary = it },
                            label = { Text("Mobile #1") },
                            placeholder = { Text(ValidationUtils.Placeholders.PHONE) },
                            isError = phone1Err != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = phoneSecondary,
                            onValueChange = { phoneSecondary = it },
                            label = { Text("Mobile #2 (Optional)") },
                            placeholder = { Text(ValidationUtils.Placeholders.PHONE) },
                            isError = phone2Err != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = supportPhone,
                            onValueChange = { supportPhone = it },
                            label = { Text("Footer Support Phone") },
                            placeholder = { Text(ValidationUtils.Placeholders.PHONE) },
                            isError = supportPhoneErr != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = supportEmail,
                            onValueChange = { supportEmail = it },
                            label = { Text("Footer Support Email") },
                            placeholder = { Text(ValidationUtils.Placeholders.EMAIL) },
                            isError = supportEmailErr != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = invoicePrefix,
                            onValueChange = { invoicePrefix = it.uppercase().take(16) },
                            label = { Text("GST Invoice Prefix") },
                            placeholder = { Text(ValidationUtils.Placeholders.INVOICE_PREFIX) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gst_prefix_input")
                        )
                        OutlinedTextField(
                            value = nextInvoiceNumberText,
                            onValueChange = { nextInvoiceNumberText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Next GST #") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gst_next_seq_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = nonGstPrefix,
                            onValueChange = { nonGstPrefix = it.uppercase().take(16) },
                            label = { Text("Non-GST Bill Prefix") },
                            placeholder = { Text("BILL") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_nongst_prefix_input")
                        )
                        OutlinedTextField(
                            value = nextNonGstNumberText,
                            onValueChange = { nextNonGstNumberText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Next Non-GST #") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_nongst_next_seq_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = quotationPrefix,
                            onValueChange = { quotationPrefix = it.uppercase().take(16) },
                            label = { Text("Quotation Prefix") },
                            placeholder = { Text("QTN") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_quote_prefix_input")
                        )
                        OutlinedTextField(
                            value = nextQuotationNumberText,
                            onValueChange = { nextQuotationNumberText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Next Quote #") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_quote_next_seq_input")
                        )
                    }

                    val previewGst = InvoiceNumbering.formatGstNumber(
                        invoicePrefix.ifBlank { "INV" },
                        (nextInvoiceNumberText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    )
                    val previewNonGst = InvoiceNumbering.formatNonGstNumber(
                        nonGstPrefix.ifBlank { "BILL" },
                        (nextNonGstNumberText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    )
                    val previewQuote = InvoiceNumbering.formatQuotationNumber(
                        quotationPrefix.ifBlank { "QTN" },
                        (nextQuotationNumberText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Next GST: $previewGst   •   Next Non-GST: $previewNonGst   •   Next Quote: $previewQuote",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // 2. Primary Local Currency & Regional Tax Defaults
            item {
                SettingsCard(title = "Default Currency & Tax System") {
                    Text(
                        text = "Primary Currency (Defaults to INR ₹)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CurrencyCatalog.supportedCurrencies) { info ->
                            FilterChip(
                                selected = defaultCurrency == info.code,
                                onClick = { defaultCurrency = info.code },
                                label = { Text("${info.symbol.trim()} ${info.code}") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Split Tax Lines (CGST + SGST)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Default for Indian local GST: 9% CGST + 9% SGST on separate rows",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = useDualTax, onCheckedChange = { useDualTax = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = tax1Label,
                            onValueChange = { tax1Label = it.take(24) },
                            label = { Text("Tax 1 Label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tax1RateText,
                            onValueChange = { tax1RateText = it },
                            label = { Text("Rate %") },
                            isError = tax1Err != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.75f)
                        )
                    }

                    if (useDualTax) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = tax2Label,
                                onValueChange = { tax2Label = it.take(24) },
                                label = { Text("Tax 2 Label") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = tax2RateText,
                                onValueChange = { tax2RateText = it },
                                label = { Text("Rate %") },
                                isError = tax2Err != null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Custom Regional Tax Presets", style = MaterialTheme.typography.titleSmall)
                        TextButton(
                            onClick = { showAddPresetDialog = true },
                            modifier = Modifier.testTag("add_tax_preset_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Preset")
                        }
                    }

                    if (workspace.customTaxPresets.isEmpty()) {
                        Text(
                            text = "Built-in presets include India GST (5%, 12%, 18%, 28% CGST+SGST, 18% IGST), UAE VAT 5%, UK VAT 20%, and 0% Export. Add custom regional presets above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        workspace.customTaxPresets.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                    val detail = if (preset.useDualTax) {
                                        "${preset.tax1Label} ${MoneyFormatter.formatRate(preset.tax1Rate)} + ${preset.tax2Label} ${MoneyFormatter.formatRate(preset.tax2Rate)}"
                                    } else {
                                        "${preset.tax1Label} ${MoneyFormatter.formatRate(preset.tax1Rate)}"
                                    }
                                    Text(
                                        "${preset.region.ifBlank { "Custom" }} • $detail",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteTaxPreset(preset.id) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete ${preset.name}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Payment Terms & Signatory
            item {
                SettingsCard(title = "Payment Terms & Authorised Signature") {
                    OutlinedTextField(
                        value = signatoryLabel,
                        onValueChange = { signatoryLabel = it.take(80) },
                        label = { Text("Signature Caption on PDF") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = termsText,
                        onValueChange = { termsText = it },
                        label = { Text("Default Terms & Conditions (one per line)") },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 4. Recurring Billing Notifications
            item {
                SettingsCard(title = "Automated Recurring Notifications") {
                    if (!workspace.accessPolicy.allowRecurring) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Automated recurring billing schedules and due-date notifications are locked in Guest Mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenAuth,
                            modifier = Modifier.testTag("settings_unlock_recurring_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Sign In to Unlock")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable Due-Date Reminders", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Periodic background checks alert you before recurring GST bills are due.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = recurringRemindersEnabled,
                                onCheckedChange = { wantEnabled ->
                                    if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        recurringRemindersEnabled = wantEnabled
                                        RecurringReminderWorker.schedulePeriodicReminders(context, wantEnabled)
                                    }
                                },
                                modifier = Modifier.testTag("recurring_reminders_switch")
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                val sent = RecurringReminderWorker.postNotification(
                                    context,
                                    "MAS BillCraft GST Reminder Ready",
                                    "Automated recurring billing alerts are active for your schedules."
                                )
                                if (sent) {
                                    onMessage("Test recurring reminder notification sent")
                                }
                            },
                            modifier = Modifier.testTag("test_notification_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send Test Reminder")
                        }
                    }
                }
            }

            // Primary Save Business Profile Button
            item {
                Button(
                    onClick = ::saveAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_settings_profile_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Business & Tax Settings", style = MaterialTheme.typography.labelLarge)
                }
            }

            // 5. Cloud Backup & Data Recovery Card
            item {
                val policy = workspace.accessPolicy
                val recoveryEmailErr = ValidationUtils.validateEmail(recoveryEmail, required = false)

                SettingsCard(title = "Cloud Backup & Data Recovery") {
                    if (policy.isGuest) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Guest Mode (Unregistered — Device Only)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Capped at ${policy.maxInvoices} invoices, ${policy.maxQuotations} quotations & ${policy.maxCustomers} customers. Server backup is unavailable for unregistered guest sessions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onOpenAuth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_guest_signin_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign In / Create User ID for Backup")
                        }
                        OutlinedButton(
                            onClick = { showResetGuestConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_reset_guest_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Clear Local Guest Data")
                        }
                    } else {
                        // Registered Account Identity (Google OR User ID)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (policy.isCloudSynced) Icons.Filled.CloudDone else Icons.Filled.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        !policy.localUserId.isNullOrBlank() -> "User ID: ${policy.localUserId}"
                                        !userEmail.isNullOrBlank() -> userEmail
                                        else -> "Signed in with Google"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = when {
                                        !policy.localUserId.isNullOrBlank() && !userEmail.isNullOrBlank() ->
                                            "Linked backup email: $userEmail"
                                        policy.isCloudSynced ->
                                            "Cloud Backup active — safe across uninstall & phone changes."
                                        else ->
                                            "Cloud Backup is OFF by default — all bills stay on this device until you turn it on."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Explicit Opt-In Cloud Backup Switch (Disabled by Default)
                        Surface(
                            color = if (policy.isCloudSynced) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cloud Server Backup",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (policy.isCloudSynced) {
                                                "ON • Syncs profile, clients, GST & Non-GST bills, quotations, and schedules."
                                            } else {
                                                "OFF • Data is NOT sent to servers (on-device only)."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = policy.isCloudSynced,
                                        enabled = !isBackupTransitioning,
                                        onCheckedChange = onToggleCloudBackup,
                                        modifier = Modifier.testTag("settings_cloud_backup_switch")
                                    )
                                }

                                val statusStamp = lastCloudSyncMillis.takeIf { it > 0L } ?: cloudConsentGrantedAtMillis
                                if (policy.isCloudSynced && statusStamp != null && statusStamp > 0L) {
                                    val formatted = java.text.SimpleDateFormat(
                                        "dd MMM yyyy, hh:mm a",
                                        java.util.Locale.getDefault()
                                    ).format(java.util.Date(statusStamp))
                                    Text(
                                        text = "Last backed up: $formatted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Billing Email Portable Backup & Restore
                        Text(
                            text = "Billing Email Backup & Recovery",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Use your billing email as a recovery copy. Send a portable backup file to your inbox or restore from any saved .json backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = recoveryEmail,
                            onValueChange = { recoveryEmail = it.take(120) },
                            label = { Text("Billing / Recovery Email") },
                            placeholder = { Text(ValidationUtils.Placeholders.EMAIL) },
                            isError = recoveryEmailErr != null,
                            supportingText = recoveryEmailErr?.let { { Text(it) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_recovery_email_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (recoveryEmailErr != null) {
                                        onMessage(recoveryEmailErr)
                                        return@OutlinedButton
                                    }
                                    val targetEmail = recoveryEmail.trim().ifBlank { email.trim() }.ifBlank { userEmail.orEmpty() }
                                    if (targetEmail.isNotBlank()) {
                                        onUpdateRecoveryEmail(targetEmail)
                                    }
                                    scope.launch {
                                        isExportingBackup = true
                                        val bundle = PortableBackupManager.buildBundleFromWorkspace(
                                            workspace = workspace,
                                            billingEmail = targetEmail,
                                            accountLabel = policy.localUserId ?: userEmail.orEmpty()
                                        )
                                        val uriRes = PortableBackupManager.writeBackupToShareFile(context, bundle)
                                        isExportingBackup = false
                                        uriRes.onSuccess { uri ->
                                            val launched = PortableBackupManager.launchEmailBackupIntent(
                                                context = context,
                                                recipientEmail = targetEmail,
                                                backupUri = uri,
                                                bundle = bundle
                                            )
                                            if (!launched) {
                                                onMessage("No email or share app found to send the backup file")
                                            }
                                        }.onFailure { err ->
                                            onMessage("Could not prepare backup: ${err.localizedMessage}")
                                        }
                                    }
                                },
                                enabled = !isExportingBackup && !isRestoringBackup,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_email_backup_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isExportingBackup) "Preparing..." else "Email Backup")
                            }

                            OutlinedButton(
                                onClick = {
                                    backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !isExportingBackup && !isRestoringBackup,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_restore_backup_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore File")
                            }
                        }

                        OutlinedButton(
                            onClick = onRecoverOfflineWorkspaces,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_recover_device_bills_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Scan & Recover Offline Device Bills")
                        }

                        if (!policy.localUserId.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { showChangePasswordDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_change_local_password_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Change Local Password")
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (!policy.localUserId.isNullOrBlank()) "Sign Out of User ID" else "Sign Out")
                        }
                    }
                }
            }

            // 8. App Version & Online Update Check
            item {
                var editableFeedUrl by remember(updateManifestUrl) { mutableStateOf(updateManifestUrl) }
                val isChecking = updateUiState is AppUpdateUiState.Checking
                val availableManifest = (updateUiState as? AppUpdateUiState.UpdateAvailable)?.manifest

                SettingsCard(title = "App Version & Updates") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "MAS BillCraft GST v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Build ${BuildConfig.VERSION_CODE} • Checks use < 1 KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (availableManifest != null) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = when (updateUiState) {
                                    AppUpdateUiState.Checking -> "Checking..."
                                    is AppUpdateUiState.UpdateAvailable -> "v${updateUiState.manifest.latestVersionName} Ready"
                                    is AppUpdateUiState.UpToDate -> "Up to date"
                                    else -> "v${BuildConfig.VERSION_NAME}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (availableManifest != null) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = editableFeedUrl,
                        onValueChange = { editableFeedUrl = it },
                        label = { Text("Official Website or version.json HTTPS URL") },
                        placeholder = { Text("https://your-site.onrender.com/downloads/version.json") },
                        supportingText = {
                            Text("Paste your deployed website URL to receive automatic New Version popups.")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_url_input")
                    )

                    if (updateUiState is AppUpdateUiState.Unavailable) {
                        Text(
                            text = updateUiState.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val trimmed = editableFeedUrl.trim()
                                if (trimmed.isNotEmpty() && !AppUpdateChecker.isValidHttpsUrl(trimmed)) {
                                    onMessage("Please enter a valid https:// website URL")
                                } else {
                                    onSaveUpdateManifestUrl(trimmed)
                                    onCheckForUpdates()
                                }
                            },
                            enabled = !isChecking,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_check_updates_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Checking...")
                            } else {
                                Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Check for Updates")
                            }
                        }

                        if (availableManifest != null) {
                            Button(
                                onClick = onOpenAvailableUpdate,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_view_update_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("View v${availableManifest.latestVersionName}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPresetDialog) {
        AddTaxPresetDialog(
            onDismiss = { showAddPresetDialog = false },
            onSave = { preset ->
                onSaveTaxPreset(preset)
                showAddPresetDialog = false
            }
        )
    }

    if (showChangePasswordDialog) {
        ChangeLocalPasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { currentPwd, newPwd, onResult ->
                onChangeLocalPassword(currentPwd, newPwd) { err ->
                    if (err == null) {
                        showChangePasswordDialog = false
                    }
                    onResult(err)
                }
            }
        )
    }

    if (showResetGuestConfirm) {
        AlertDialog(
            onDismissRequest = { showResetGuestConfirm = false },
            title = { Text("Clear Guest Data?") },
            text = { Text("This deletes all local invoices, customers, and settings created in Guest Mode on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetGuestConfirm = false
                    onResetGuestData()
                }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetGuestConfirm = false }) { Text("Cancel") }
            }
        )
    }

    pendingRestoreBundle?.let { bundle ->
        PortableBackupImportDialog(
            bundle = bundle,
            isRestoring = isRestoringBackup,
            onConfirmRestore = {
                isRestoringBackup = true
                onRestorePortableBackup(bundle) { _ ->
                    isRestoringBackup = false
                    pendingRestoreBundle = null
                }
            },
            onDismiss = {
                if (!isRestoringBackup) {
                    pendingRestoreBundle = null
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun AddTaxPresetDialog(
    onDismiss: () -> Unit,
    onSave: (TaxPreset) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var useDual by remember { mutableStateOf(true) }
    var label1 by remember { mutableStateOf("CGST") }
    var rate1 by remember { mutableStateOf("9") }
    var label2 by remember { mutableStateOf("SGST") }
    var rate2 by remember { mutableStateOf("9") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Tax Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name *") },
                    placeholder = { Text("e.g., State Special Tax 10%") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("Region / Country") },
                    placeholder = { Text("e.g., India, Canada, EU") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dual separate tax lines", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useDual, onCheckedChange = { useDual = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label1,
                        onValueChange = { label1 = it.take(24) },
                        label = { Text("Tax 1") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rate1,
                        onValueChange = { rate1 = it },
                        label = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.7f)
                    )
                }
                if (useDual) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = label2,
                            onValueChange = { label2 = it.take(24) },
                            label = { Text("Tax 2") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rate2,
                            onValueChange = { rate2 = it },
                            label = { Text("%") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val r1 = rate1.toDoubleOrNull()
                val r2 = if (useDual) rate2.toDoubleOrNull() else 0.0
                if (name.isBlank()) {
                    error = "Preset name is required"
                    return@Button
                }
                if (r1 == null || r1 < 0.0 || r1 > 100.0 || r2 == null || r2 < 0.0 || r2 > 100.0) {
                    error = "Enter valid rates between 0% and 100%"
                    return@Button
                }
                onSave(
                    TaxPreset(
                        name = name.trim(),
                        region = region.trim(),
                        currencyCode = currency,
                        tax1Label = label1.trim().ifBlank { "Tax" },
                        tax1Rate = r1,
                        tax2Label = if (useDual) label2.trim().ifBlank { "Tax 2" } else "",
                        tax2Rate = r2,
                        useDualTax = useDual
                    )
                )
            }) {
                Text("Save Preset")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ChangeLocalPasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (currentPassword: String, newPassword: String, onResult: (String?) -> Unit) -> Unit
) {
    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Change Local Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = currentPwd,
                    onValueChange = { currentPwd = it.take(72) },
                    label = { Text("Current Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPwd,
                    onValueChange = { newPwd = it.take(72) },
                    label = { Text("New Password") },
                    placeholder = { Text("Min 8 chars, letters + number/symbol") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it.take(72) },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    if (newPwd != confirmPwd) {
                        errorMsg = "New passwords do not match"
                        return@Button
                    }
                    errorMsg = null
                    saving = true
                    onSubmit(currentPwd, newPwd) { err ->
                        saving = false
                        if (err != null) {
                            errorMsg = err
                        }
                    }
                }
            ) {
                Text(if (saving) "Updating..." else "Update Password")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
