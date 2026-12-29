package com.example.data

import android.content.Context
import com.example.domain.PortableBackupBundle
import com.example.domain.PortableBackupManager
import com.example.domain.PortableRestoreResult
import com.example.viewmodel.BillingWorkspaceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class RecoverableWorkspace(
    val workspaceId: String,
    val fileName: String,
    val label: String,
    val counts: WorkspaceRecordCounts,
    val snapshot: LocalWorkspaceSnapshot
)

/**
 * Scans isolated on-device workspace files (`mas_billcraft_workspaces/ws_*.json`) without
 * deleting or modifying them, so offline bills from Guest Mode, Local User IDs, or prior
 * offline sessions can always be discovered and merged after switching accounts or enabling Cloud Backup.
 */
object OnDeviceWorkspaceRecovery {

    fun workspacesDir(context: Context): File =
        File(context.applicationContext.filesDir, "mas_billcraft_workspaces")

    suspend fun scanRecoverableWorkspaces(
        context: Context,
        excludeWorkspaceId: String
    ): List<RecoverableWorkspace> = withContext(Dispatchers.IO) {
        scanRecoverableWorkspacesInDir(workspacesDir(context), excludeWorkspaceId)
    }

    internal fun scanRecoverableWorkspacesInDir(
        rootDir: File,
        excludeWorkspaceId: String
    ): List<RecoverableWorkspace> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        val excludedKey = LocalBillingStore.sanitizeWorkspaceKey(excludeWorkspaceId)
        val files = rootDir.listFiles { file ->
            file.isFile &&
                file.name.startsWith("ws_") &&
                file.name.endsWith(".json") &&
                !file.name.endsWith(".tmp")
        } ?: return emptyList()

        return files.mapNotNull { file ->
            val key = file.name.removePrefix("ws_").removeSuffix(".json")
            if (key == excludedKey) return@mapNotNull null

            val store = LocalBillingStore(rootDir, key)
            val snap = store.readSnapshotSync()
            val counts = WorkspaceRecordCounts(
                hasProfile = snap.profile?.configured() == true,
                businessName = snap.profile?.businessName.orEmpty(),
                customerCount = snap.customers.size,
                invoiceCount = snap.invoices.size,
                quotationCount = snap.quotations.size,
                taxPresetCount = snap.taxPresets.size,
                recurringCount = snap.recurringSchedules.size
            )
            if (!counts.hasAnyBillingData) return@mapNotNull null

            RecoverableWorkspace(
                workspaceId = key,
                fileName = file.name,
                label = formatWorkspaceLabel(key, snap),
                counts = counts,
                snapshot = snap
            )
        }.sortedByDescending { (it.counts.invoiceCount + it.counts.quotationCount) * 100 + it.counts.totalItems }
    }

    suspend fun importRecoverableWorkspaces(
        workspaces: List<RecoverableWorkspace>,
        targetDataSource: BillingDataSource,
        targetUserId: String,
        existingWorkspace: BillingWorkspaceState
    ): Result<PortableRestoreResult> = runCatching {
        var restoredProfile = false
        var restoredCustomers = 0
        var restoredInvoices = 0
        var restoredQuotations = 0
        var restoredPresets = 0
        var restoredSchedules = 0
        var skippedDuplicates = 0

        var runningWorkspace = existingWorkspace

        for (ws in workspaces) {
            val bundle = PortableBackupBundle(
                billingEmail = ws.snapshot.profile?.recoveryEmail.orEmpty(),
                accountLabel = ws.label,
                profile = ws.snapshot.profile,
                customers = ws.snapshot.customers,
                invoices = ws.snapshot.invoices,
                quotations = ws.snapshot.quotations,
                taxPresets = ws.snapshot.taxPresets,
                recurringSchedules = ws.snapshot.recurringSchedules
            )
            val res = PortableBackupManager.importBundleIntoDataSource(
                bundle = bundle,
                dataSource = targetDataSource,
                targetUserId = targetUserId,
                existingWorkspace = runningWorkspace
            ).getOrThrow()

            if (res.restoredProfile) restoredProfile = true
            restoredCustomers += res.restoredCustomers
            restoredInvoices += res.restoredInvoices
            restoredQuotations += res.restoredQuotations
            restoredPresets += res.restoredPresets
            restoredSchedules += res.restoredSchedules
            skippedDuplicates += res.skippedDuplicates

            runningWorkspace = runningWorkspace.copy(
                profile = if (runningWorkspace.profile.configured()) {
                    runningWorkspace.profile
                } else {
                    ws.snapshot.profile ?: runningWorkspace.profile
                },
                customers = runningWorkspace.customers + ws.snapshot.customers,
                invoices = runningWorkspace.invoices + ws.snapshot.invoices,
                quotations = runningWorkspace.quotations + ws.snapshot.quotations,
                customTaxPresets = runningWorkspace.customTaxPresets + ws.snapshot.taxPresets,
                recurringSchedules = runningWorkspace.recurringSchedules + ws.snapshot.recurringSchedules
            )
        }

        PortableRestoreResult(
            restoredProfile = restoredProfile,
            restoredCustomers = restoredCustomers,
            restoredInvoices = restoredInvoices,
            restoredQuotations = restoredQuotations,
            restoredPresets = restoredPresets,
            restoredSchedules = restoredSchedules,
            skippedDuplicates = skippedDuplicates
        )
    }

    private fun formatWorkspaceLabel(key: String, snap: LocalWorkspaceSnapshot): String {
        val bizSuffix = snap.profile?.businessName?.trim()?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return when {
            key == LocalBillingStore.sanitizeWorkspaceKey(WorkspaceAccessPolicy.GUEST_WORKSPACE_ID) ->
                "Guest Offline Data$bizSuffix"
            key.startsWith("local_") -> {
                val idPart = key.removePrefix("local_").uppercase()
                "User ID ($idPart)$bizSuffix"
            }
            key.startsWith("google_local_") ->
                "Google Offline Copy$bizSuffix"
            else ->
                "Saved Offline Workspace$bizSuffix"
        }
    }
}
