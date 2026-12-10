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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.SyncMetadata
import com.example.domain.AppUpdateManifest
import com.example.domain.MoneyFormatter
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
            "Offline Account",
            StatusOfflineSlate,
            StatusOfflineBg
        )
        syncMetadata.pendingWrites -> Quad(
            Icons.Filled.CloudSync,
            "Saved Offline • Syncing",
            StatusPendingAmber,
            StatusPendingBg
        )
        syncMetadata.fromCache -> Quad(
            Icons.Filled.CloudOff,
            "Offline Mode",
            StatusOfflineSlate,
            StatusOfflineBg
        )
        else -> Quad(
            Icons.Filled.CloudDone,
            "Cloud Synced",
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
