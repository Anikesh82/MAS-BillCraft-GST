package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.data.CloudMigrationPreview
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.Quotation
import com.example.data.QuotationStatus
import com.example.data.RecoverableWorkspace
import com.example.data.SyncMetadata
import com.example.domain.AppUpdateManifest
import com.example.domain.MoneyFormatter
import com.example.domain.PortableBackupBundle
import com.example.domain.ValidationUtils
import com.example.ui.theme.MonoFinancialMedium
import com.example.ui.theme.MonoFinancialSmall
import com.example.ui.theme.StatusOfflineBg
import com.example.ui.theme.StatusOfflineSlate
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueRed
import com.example.ui.theme.StatusPaidBg
import com.example.ui.theme.StatusPaidGreen
import com.example.ui.theme.StatusPendingAmber
import com.example.ui.theme.StatusPendingBg
import com.example.viewmodel.MonthlyRevenuePoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UiDateFormatter {
    private val invoiceDateFmt = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
    private val displayFmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)

    fun formatInvoiceDate(millis: Long): String = invoiceDateFmt.format(Date(millis))
    fun formatDisplayDate(millis: Long): String = displayFmt.format(Date(millis))
}

@Composable
fun SyncStatusChip(
    syncMetadata: SyncMetadata,
    accessPolicy: com.example.data.WorkspaceAccessPolicy = com.example.data.WorkspaceAccessPolicy.googleCloud(),
    modifier: Modifier = Modifier
) {
    val (icon, label, fg, bg) = when {
        accessPolicy.isGuest -> Quad(
            Icons.Filled.CloudOff,
            "Guest • Offline",
            StatusPendingAmber,
            StatusPendingBg
        )
        !accessPolicy.isCloudSynced || syncMetadata.isLocalOnly -> Quad(
            Icons.Filled.CloudOff,
            "On-Device • Backup Off",
            StatusOfflineSlate,
            StatusOfflineBg
        )
        syncMetadata.pendingWrites -> Quad(
            Icons.Filled.CloudSync,
            "Cloud • Syncing",
            StatusPendingAmber,
            StatusPendingBg
        )
        syncMetadata.fromCache -> Quad(
            Icons.Filled.CloudOff,
            "Cloud • Cached",
            StatusOfflineSlate,
            StatusOfflineBg
        )
        else -> Quad(
            Icons.Filled.CloudDone,
            "Cloud Backed Up",
            StatusPaidGreen,
            StatusPaidBg
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier.testTag("sync_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun InvoiceStatusBadge(
    status: InvoiceStatus,
    modifier: Modifier = Modifier
) {
    val (label, fg, bg) = when (status) {
        InvoiceStatus.PAID -> Triple("Paid", StatusPaidGreen, StatusPaidBg)
        InvoiceStatus.PENDING -> Triple("Pending", StatusPendingAmber, StatusPendingBg)
        InvoiceStatus.OVERDUE -> Triple("Overdue", StatusOverdueRed, StatusOverdueBg)
        InvoiceStatus.VOID -> Triple("Void", StatusOfflineSlate, StatusOfflineBg)
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun NonGstBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.testTag("non_gst_badge")
    ) {
        Text(
            text = "Non-GST",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SmartDeleteInvoiceDialog(
    invoice: Invoice,
    isLatestInSeries: Boolean,
    onDismiss: () -> Unit,
    onDeleteAndReuseNumber: () -> Unit,
    onDeleteKeepSequence: () -> Unit,
    onMarkVoid: (() -> Unit)? = null
) {
    val billKind = if (invoice.isNonGst) "Non-GST bill" else "GST invoice"
    val canVoid = !invoice.isNonGst && invoice.effectiveStatus() != InvoiceStatus.VOID && onMarkVoid != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${invoice.invoiceNumber}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isLatestInSeries) {
                        "This is the most recent $billKind in its numbering series. Choose whether to reuse ${invoice.invoiceNumber} for your next bill or keep the sequence moving forward."
                    } else {
                        "A newer bill already exists in this series, so deleting ${invoice.invoiceNumber} will keep the next number unchanged to prevent duplicates." +
                            if (canVoid) " For GST audit records, marking it as Void is recommended instead." else ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isLatestInSeries) {
                    Button(
                        onClick = onDeleteAndReuseNumber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delete_reuse_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Delete & Reuse ${invoice.invoiceNumber}")
                    }
                    OutlinedButton(
                        onClick = onDeleteKeepSequence,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delete_keep_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Delete & Keep Next Number")
                    }
                    if (canVoid) {
                        OutlinedButton(
                            onClick = { onMarkVoid?.invoke() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_mark_void_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Mark as Void (Keep GST Record)")
                        }
                    }
                } else {
                    if (canVoid) {
                        Button(
                            onClick = { onMarkVoid?.invoke() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_mark_void_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Mark as Void (Recommended)")
                        }
                    }
                    OutlinedButton(
                        onClick = onDeleteKeepSequence,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delete_keep_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Delete Permanently")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_invoice_btn")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun QuotationStatusBadge(
    status: QuotationStatus,
    modifier: Modifier = Modifier
) {
    val (label, fg, bg) = when (status) {
        QuotationStatus.DRAFT -> Triple("Draft", StatusOfflineSlate, StatusOfflineBg)
        QuotationStatus.SENT -> Triple("Sent", StatusPendingAmber, StatusPendingBg)
        QuotationStatus.ACCEPTED -> Triple("Accepted", StatusPaidGreen, StatusPaidBg)
        QuotationStatus.DECLINED -> Triple("Declined", StatusOverdueRed, StatusOverdueBg)
        QuotationStatus.CONVERTED -> Triple(
            "Converted",
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primaryContainer
        )
        QuotationStatus.EXPIRED -> Triple("Expired", StatusOverdueRed, StatusOverdueBg)
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SmartDeleteQuotationDialog(
    quotation: Quotation,
    isLatestInSeries: Boolean,
    onDismiss: () -> Unit,
    onDeleteAndReuseNumber: () -> Unit,
    onDeleteKeepSequence: () -> Unit
) {
    val quoteKind = if (quotation.nonGst) "Non-GST estimate" else "GST quotation"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${quotation.quotationNumber}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isLatestInSeries) {
                        "This is the most recent $quoteKind in your quotation sequence. Choose whether to reuse ${quotation.quotationNumber} for your next quotation or keep moving forward."
                    } else {
                        "A newer quotation already exists, so deleting ${quotation.quotationNumber} will keep your next quotation number unchanged to prevent duplicates."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isLatestInSeries) {
                    Button(
                        onClick = onDeleteAndReuseNumber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_delete_quote_reuse_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Delete & Reuse ${quotation.quotationNumber}")
                    }
                    OutlinedButton(
                        onClick = onDeleteKeepSequence,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_delete_quote_keep_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Delete & Keep Next Number")
                    }
                } else {
                    Button(
                        onClick = onDeleteKeepSequence,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_delete_quote_keep_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("Delete Quotation Permanently")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cancel_delete_quotation_btn")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AppUpdateAvailableDialog(
    installedVersionName: String,
    manifest: AppUpdateManifest,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "App update available",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "New Version Available",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "v$installedVersionName → v${manifest.latestVersionName}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (manifest.apkSizeLabel.isNotBlank()) {
                        Text(
                            text = manifest.apkSizeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (manifest.releaseNotes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "What's new",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        manifest.releaseNotes.forEach { note ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No uninstall needed — installing this update directly over your current app keeps all invoices, clients, and saved profiles intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("update_dialog_now_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Update Now")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("update_dialog_later_btn")
            ) {
                Text("Later")
            }
        }
    )
}

@Composable
fun CloudSyncConsentDialog(
    accountEmail: String? = null,
    onAgree: () -> Unit,
    onDecline: () -> Unit
) {
    var consentChecked by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDecline,
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudUpload,
                contentDescription = "Cloud sync and backup consent",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Cloud Sync & Backup Consent",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (!accountEmail.isNullOrBlank()) {
                        "With your permission, MAS BillCraft GST will sync and back up your billing records to Firebase Cloud under $accountEmail:"
                    } else {
                        "With your permission, signing in with Google will sync and back up your billing records to Firebase Cloud so you never lose data across devices or reinstalls:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "Business profile, logo, GSTIN, and numbering settings",
                        "Saved customers and billing addresses",
                        "GST & Non-GST invoices, totals, and payment status",
                        "Custom tax presets and recurring billing schedules"
                    ).forEach { item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Your records are stored privately under your account over encrypted HTTPS with per-user access rules, never shared or used for ads. You can revoke consent and switch to offline mode anytime in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { consentChecked = !consentChecked }
                        .padding(vertical = 4.dp)
                        .testTag("consent_checkbox_row")
                ) {
                    Checkbox(
                        checked = consentChecked,
                        onCheckedChange = { consentChecked = it },
                        modifier = Modifier.testTag("consent_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "I consent to sync and back up my billing records to Firebase Cloud.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAgree,
                enabled = consentChecked,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("consent_agree_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Agree & Enable Sync")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDecline,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("consent_decline_btn")
            ) {
                Text("Keep Backup Off")
            }
        }
    )
}

@Composable
fun LocalToCloudMigrationDialog(
    preview: CloudMigrationPreview,
    accountEmail: String?,
    localUserId: String?,
    isMigrating: Boolean,
    onUploadAndMerge: () -> Unit,
    onUseCloudOnly: () -> Unit,
    onCancel: () -> Unit
) {
    val hasLocalData = preview.local.hasAnyBillingData
    val hasCloudData = preview.cloud.hasAnyBillingData

    AlertDialog(
        onDismissRequest = { if (!isMigrating) onCancel() },
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudUpload,
                contentDescription = "Upload existing local bills confirmation",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (hasLocalData) {
                    "Upload Existing Local Bills?"
                } else if (hasCloudData) {
                    "Server Backup Found"
                } else {
                    "Enable Cloud Backup?"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildString {
                        if (hasLocalData) {
                            append("You have existing billing records saved only on this phone. Would you like to upload and merge them into your server backup")
                            if (!accountEmail.isNullOrBlank()) append(" ($accountEmail)")
                            append("?")
                        } else if (hasCloudData) {
                            append("Found a saved server backup")
                            if (!accountEmail.isNullOrBlank()) append(" under $accountEmail")
                            append(". Enabling Cloud Backup will restore your records onto this device.")
                        } else {
                            append("New invoices, customers, and settings will be backed up safely to Firebase Cloud")
                            if (!accountEmail.isNullOrBlank()) append(" ($accountEmail)")
                            append(".")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasLocalData) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (!localUserId.isNullOrBlank()) {
                                    "On This Phone ($localUserId)"
                                } else {
                                    "On This Phone"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildList {
                                    if (preview.local.hasProfile) {
                                        add("Profile: ${preview.local.businessName.ifBlank { "Configured" }}")
                                    }
                                    add("${preview.local.invoiceCount} Invoice(s)")
                                    if (preview.local.quotationCount > 0) add("${preview.local.quotationCount} Quotation(s)")
                                    add("${preview.local.customerCount} Customer(s)")
                                    if (preview.local.taxPresetCount > 0) add("${preview.local.taxPresetCount} Preset(s)")
                                    if (preview.local.recurringCount > 0) add("${preview.local.recurringCount} Schedule(s)")
                                }.joinToString(" • "),
                                style = MonoFinancialSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (hasCloudData) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Already on Server",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = buildList {
                                    if (preview.cloud.hasProfile) {
                                        add("Profile: ${preview.cloud.businessName.ifBlank { "Configured" }}")
                                    }
                                    add("${preview.cloud.invoiceCount} Invoice(s)")
                                    if (preview.cloud.quotationCount > 0) add("${preview.cloud.quotationCount} Quotation(s)")
                                    add("${preview.cloud.customerCount} Customer(s)")
                                }.joinToString(" • "),
                                style = MonoFinancialSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (isMigrating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Uploading and syncing records safely...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasLocalData) {
                    Button(
                        onClick = onUploadAndMerge,
                        enabled = !isMigrating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("migration_upload_merge_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Upload & Merge Local Bills")
                    }
                    OutlinedButton(
                        onClick = onUseCloudOnly,
                        enabled = !isMigrating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("migration_cloud_only_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (hasCloudData) "Load Server Data Only" else "Enable Without Uploading (Local Stays Safe)")
                    }
                } else {
                    Button(
                        onClick = onUseCloudOnly,
                        enabled = !isMigrating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("migration_cloud_only_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (hasCloudData) "Enable & Restore Server Data" else "Enable Cloud Backup")
                    }
                }
                TextButton(
                    onClick = onCancel,
                    enabled = !isMigrating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("migration_cancel_btn")
                ) {
                    Text("Cancel (Keep Backup Off)")
                }
            }
        },
        dismissButton = {}
    )
}

@Composable
fun UserIdCloudBackupSetupDialog(
    localUserId: String,
    initialRecoveryEmail: String,
    onContinue: (recoveryEmail: String) -> Unit,
    onDismiss: () -> Unit
) {
    var recoveryEmail by remember(initialRecoveryEmail) { mutableStateOf(initialRecoveryEmail) }
    var consented by remember { mutableStateOf(false) }
    val emailError = ValidationUtils.validateEmail(recoveryEmail, required = false)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Email,
                contentDescription = "Link billing email for User ID cloud backup",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Enable Server Backup ($localUserId)")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Confirm your Billing Recovery Email, then sign in with Google in the next step to secure private server storage for User ID $localUserId. Your existing local bills will only be uploaded after you confirm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = recoveryEmail,
                    onValueChange = { recoveryEmail = it.take(120) },
                    label = { Text("Billing / Recovery Email") },
                    placeholder = { Text(ValidationUtils.Placeholders.EMAIL) },
                    isError = emailError != null,
                    supportingText = emailError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("userid_backup_recovery_email_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { consented = !consented }
                        .padding(vertical = 4.dp)
                        .testTag("userid_backup_consent_row")
                ) {
                    Checkbox(
                        checked = consented,
                        onCheckedChange = { consented = it },
                        modifier = Modifier.testTag("userid_backup_consent_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "I consent to back up my billing records to Firebase Cloud.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onContinue(recoveryEmail.trim()) },
                enabled = consented && emailError == null,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("userid_backup_continue_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Verify & Continue")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Stay On-Device")
            }
        }
    )
}

@Composable
fun DisableCloudBackupDialog(
    isProcessing: Boolean,
    onConfirmKeepLocalCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = "Turn off Cloud Backup",
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text("Turn Off Cloud Backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "New bills and edits will be saved strictly on this phone and stopped from syncing to servers. We will save a fresh copy of your current server records onto this device before turning backup off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isProcessing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Saving offline copy...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmKeepLocalCopy,
                enabled = !isProcessing,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_disable_backup_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Save Copy & Turn Off")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProcessing,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Keep Backup On")
            }
        }
    )
}

@Composable
fun PortableBackupImportDialog(
    bundle: PortableBackupBundle,
    isRestoring: Boolean,
    onConfirmRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isRestoring) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.Restore,
                contentDescription = "Restore backup bundle",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Restore Backup File?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Verified MAS BillCraft GST backup file. Missing records will be restored and merged into your active workspace without duplicating existing bills.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (bundle.billingEmail.isNotBlank()) {
                            Text(
                                text = "Billing Email: ${bundle.billingEmail}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (bundle.exportedAtMillis > 0L) {
                            Text(
                                text = "Exported: ${UiDateFormatter.formatDisplayDate(bundle.exportedAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = buildList {
                                if (bundle.profile?.configured() == true) add("Business Profile")
                                add("${bundle.invoices.size} Invoice(s)")
                                if (bundle.quotations.isNotEmpty()) add("${bundle.quotations.size} Quotation(s)")
                                add("${bundle.customers.size} Customer(s)")
                                if (bundle.taxPresets.isNotEmpty()) add("${bundle.taxPresets.size} Preset(s)")
                                if (bundle.recurringSchedules.isNotEmpty()) add("${bundle.recurringSchedules.size} Schedule(s)")
                            }.joinToString(" • "),
                            style = MonoFinancialSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isRestoring) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Restoring records...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRestore,
                enabled = !isRestoring,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("portable_restore_confirm_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Restore & Merge")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isRestoring,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RecoverOnDeviceDataDialog(
    workspaces: List<RecoverableWorkspace>,
    isRecovering: Boolean,
    onRecoverAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalInvoices = workspaces.sumOf { it.counts.invoiceCount }
    val totalQuotations = workspaces.sumOf { it.counts.quotationCount }
    val totalCustomers = workspaces.sumOf { it.counts.customerCount }

    AlertDialog(
        onDismissRequest = { if (!isRecovering) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.PhoneAndroid,
                contentDescription = "Offline bills found on device",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Offline Bills Found on Phone",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildString {
                        append("Found $totalInvoices invoice(s)")
                        if (totalQuotations > 0) append(", $totalQuotations quotation(s)")
                        append(" and $totalCustomers customer(s) saved in other offline workspace(s) on this phone. Import them into your current workspace without overwriting or deleting your original files:")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    workspaces.forEach { ws ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = ws.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildList {
                                        if (ws.counts.hasProfile) add("Profile")
                                        add("${ws.counts.invoiceCount} Invoice(s)")
                                        if (ws.counts.quotationCount > 0) add("${ws.counts.quotationCount} Quotation(s)")
                                        add("${ws.counts.customerCount} Customer(s)")
                                        if (ws.counts.taxPresetCount > 0) add("${ws.counts.taxPresetCount} Preset(s)")
                                    }.joinToString(" • "),
                                    style = MonoFinancialSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (isRecovering) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Importing offline records...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onRecoverAll,
                enabled = !isRecovering,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recover_device_all_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Recover & Import All Bills")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isRecovering,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recover_device_dismiss_btn")
            ) {
                Text("Skip for Now")
            }
        }
    )
}

@Composable
fun MonthlyRevenueChartCard(
    series: List<MonthlyRevenuePoint>,
    currencyCode: String,
    availableCurrencies: List<String>,
    selectedMonthsWindow: Int,
    onSelectCurrency: (String) -> Unit,
    onSelectMonthsWindow: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedBarIndex by remember(series.size) {
        mutableIntStateOf((series.size - 1).coerceAtLeast(0))
    }
    val safeIndex = selectedBarIndex.coerceIn(0, (series.size - 1).coerceAtLeast(0))
    val activePoint = series.getOrNull(safeIndex)
    val maxRevenue = remember(series) { (series.maxOfOrNull { it.revenue } ?: 0.0).coerceAtLeast(1.0) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, outlineVariant, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Monthly Revenue",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap any month to inspect revenue & GST",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 12).forEach { months ->
                        FilterChip(
                            selected = selectedMonthsWindow == months,
                            onClick = { onSelectMonthsWindow(months) },
                            label = { Text("${months}M") },
                            modifier = Modifier.testTag("chart_window_${months}m")
                        )
                    }
                }
            }

            if (availableCurrencies.size > 1) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableCurrencies) { code ->
                        FilterChip(
                            selected = code == currencyCode,
                            onClick = { onSelectCurrency(code) },
                            label = { Text(code) },
                            modifier = Modifier.testTag("dashboard_currency_$code")
                        )
                    }
                }
            }

            if (activePoint != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${activePoint.label} ${activePoint.year}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = MoneyFormatter.formatCurrency(activePoint.revenue, currencyCode),
                                style = MonoFinancialMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${activePoint.invoiceCount} bill${if (activePoint.invoiceCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tax: ${MoneyFormatter.formatCurrency(activePoint.taxCollected, currencyCode)}",
                                style = MonoFinancialSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Animated vertical bar chart
            val animatedRatios = series.mapIndexed { idx, pt ->
                val target = if (pt.revenue <= 0.0) 0.04f else (pt.revenue / maxRevenue).toFloat().coerceIn(0.08f, 1f)
                animateFloatAsState(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
                    label = "bar_$idx"
                ).value
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .align(Alignment.TopCenter)
                ) {
                    val count = series.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.56f).coerceIn(10f, 36f)

                    // Subtle horizontal guide lines
                    for (line in 0..2) {
                        val y = size.height * (line / 2f)
                        drawLine(
                            color = outlineVariant.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    series.forEachIndexed { idx, pt ->
                        val ratio = animatedRatios.getOrElse(idx) { 0.04f }
                        val barH = (size.height * ratio).coerceAtLeast(6.dp.toPx())
                        val left = idx * slotW + (slotW - barW) / 2f
                        val top = size.height - barH
                        val isSelected = idx == safeIndex

                        val barColor = when {
                            pt.revenue <= 0.0 -> surfaceVariant
                            isSelected -> primaryColor
                            else -> primaryColor.copy(alpha = 0.28f)
                        }

                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, top),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }

                // Tappable month labels below bars
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    series.forEachIndexed { idx, pt ->
                        val isSelected = idx == safeIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { selectedBarIndex = idx }
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (series.size > 8) pt.label.take(1) else pt.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    actionTestTag: String = "empty_action_button",
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.testTag(actionTestTag),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
