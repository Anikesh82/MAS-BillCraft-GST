package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.BusinessProfile
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.domain.InvoicePdfGenerator
import com.example.domain.InvoiceTemplate
import com.example.domain.InvoiceTemplatePreferences
import com.example.domain.LogoImageHelper
import com.example.ui.components.InvoiceStatusBadge
import com.example.ui.components.NonGstBadge
import com.example.ui.components.SmartDeleteInvoiceDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class SavedPdfInfo(
    val uri: Uri,
    val fileName: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoicePdfPreviewScreen(
    invoice: Invoice,
    profile: BusinessProfile,
    isLatestInSeries: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleStatus: (InvoiceStatus) -> Unit,
    onDelete: (reuseNumber: Boolean) -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTemplate by remember {
        mutableStateOf(InvoiceTemplatePreferences.getDefaultTemplate(context))
    }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var renderedPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isGenerating by remember { mutableStateOf(true) }
    var isSavingPdf by remember { mutableStateOf(false) }
    var savedPdfInfo by remember { mutableStateOf<SavedPdfInfo?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    fun showPreviewMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val src = pdfFile
        if (destUri != null && src != null && src.exists()) {
            isSavingPdf = true
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Unable to open destination file")

                    val fallbackName = "${invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.pdf"
                    val resolvedName = runCatching {
                        context.contentResolver.query(
                            destUri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                        }
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallbackName

                    withContext(Dispatchers.Main) {
                        isSavingPdf = false
                        savedPdfInfo = SavedPdfInfo(uri = destUri, fileName = resolvedName)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isSavingPdf = false
                        val errMsg = "Could not save PDF: ${e.localizedMessage ?: "Permission or storage error"}"
                        showPreviewMessage(errMsg)
                        onMessage(errMsg)
                    }
                }
            }
        }
    }

    LaunchedEffect(invoice, profile.logoBase64, profile.watermarkEnabled, selectedTemplate) {
        isGenerating = true
        savedPdfInfo = null
        errorText = null
        try {
            val (file, bitmaps) = withContext(Dispatchers.IO) {
                val logoBmp = LogoImageHelper.decodeBase64(profile.logoBase64)
                val generated = InvoicePdfGenerator.generatePdfFile(
                    context = context,
                    invoice = invoice,
                    logoBitmap = logoBmp,
                    watermarkEnabled = profile.watermarkEnabled,
                    template = selectedTemplate
                )
                val pages = InvoicePdfGenerator.renderPdfPagesToBitmaps(generated)
                logoBmp?.recycle()
                generated to pages
            }
            pdfFile = file
            renderedPages = bitmaps
        } catch (e: Exception) {
            errorText = e.localizedMessage ?: "Failed to generate PDF preview"
        } finally {
            isGenerating = false
        }
    }

    DisposableEffect(renderedPages) {
        onDispose {
            // Bitmaps are reclaimed cleanly when preview screen leaves composition
        }
    }

    val currentEffectiveStatus = invoice.effectiveStatus()

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = invoice.invoiceNumber,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InvoiceStatusBadge(status = currentEffectiveStatus)
                            if (invoice.isNonGst) {
                                NonGstBadge()
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_preview_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (currentEffectiveStatus != InvoiceStatus.VOID) {
                        IconButton(
                            onClick = {
                                val next = if (currentEffectiveStatus == InvoiceStatus.PAID) {
                                    InvoiceStatus.PENDING
                                } else {
                                    InvoiceStatus.PAID
                                }
                                onToggleStatus(next)
                            },
                            modifier = Modifier.testTag("pdf_toggle_paid_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = if (currentEffectiveStatus == InvoiceStatus.PAID) "Mark Pending" else "Mark Paid",
                                tint = if (currentEffectiveStatus == InvoiceStatus.PAID) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    if (!invoice.isNonGst && currentEffectiveStatus != InvoiceStatus.VOID) {
                        IconButton(
                            onClick = { onToggleStatus(InvoiceStatus.VOID) },
                            modifier = Modifier.testTag("pdf_void_invoice_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = "Mark invoice Void",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("pdf_edit_invoice_btn")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit invoice")
                    }
                    IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.testTag("pdf_delete_invoice_btn")) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete invoice",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = savedPdfInfo != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    savedPdfInfo?.let { saved ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                )
                                .testTag("pdf_saved_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Saved ${saved.fileName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Downloaded to your selected folder",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(saved.uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        val opened = runCatching {
                                            context.startActivity(Intent.createChooser(viewIntent, "Open PDF"))
                                            true
                                        }.getOrDefault(false)
                                        if (!opened) {
                                            showPreviewMessage("No PDF viewer app found. Saved as ${saved.fileName}.")
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_saved_pdf_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open PDF")
                                }
                                IconButton(
                                    onClick = { savedPdfInfo = null },
                                    modifier = Modifier.testTag("dismiss_saved_pdf_banner_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss saved notice",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                BottomAppBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val suggestedName = "${invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.pdf"
                                saveDocumentLauncher.launch(suggestedName)
                            },
                            enabled = pdfFile != null && !isGenerating && !isSavingPdf,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_pdf_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isSavingPdf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Saving...")
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save PDF")
                            }
                        }
                        Button(
                            onClick = {
                                val file = pdfFile ?: return@Button
                                try {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val billTitle = if (invoice.isNonGst) "Invoice" else "GST Invoice"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "$billTitle ${invoice.invoiceNumber}")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Please find attached $billTitle ${invoice.invoiceNumber} from ${invoice.businessName}."
                                        )
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Invoice PDF"))
                                } catch (e: Exception) {
                                    showPreviewMessage("Unable to share PDF: ${e.localizedMessage}")
                                }
                            },
                            enabled = pdfFile != null && !isGenerating,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_pdf_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share PDF")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(innerPadding)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(InvoiceTemplate.entries) { tmpl ->
                        FilterChip(
                            selected = selectedTemplate == tmpl,
                            onClick = { selectedTemplate = tmpl },
                            label = { Text(tmpl.displayName) },
                            modifier = Modifier.testTag("pdf_template_chip_${tmpl.id}")
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isGenerating -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Rendering ${selectedTemplate.displayName} PDF...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    errorText != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = errorText!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(renderedPages) { index, bitmap ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(4.dp, RoundedCornerShape(6.dp))
                                        .background(Color.White, RoundedCornerShape(6.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                ) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "GST Invoice Page ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(595f / 842f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        SmartDeleteInvoiceDialog(
            invoice = invoice,
            isLatestInSeries = isLatestInSeries,
            onDismiss = { showDeleteDialog = false },
            onDeleteAndReuseNumber = {
                showDeleteDialog = false
                onDelete(true)
            },
            onDeleteKeepSequence = {
                showDeleteDialog = false
                onDelete(false)
            },
            onMarkVoid = if (!invoice.isNonGst && currentEffectiveStatus != InvoiceStatus.VOID) {
                {
                    showDeleteDialog = false
                    onToggleStatus(InvoiceStatus.VOID)
                }
            } else {
                null
            }
        )
    }
}
