package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.ActiveLocalSession
import com.example.auth.LocalAuthResult
import com.example.auth.LocalCredentialManager
import com.example.auth.SessionMode
import com.example.auth.authStateFlow
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.data.BillingRepository
import com.example.data.CapLimitType
import com.example.data.CloudBackupMigrationHelper
import com.example.data.CloudMigrationPreview
import com.example.data.Customer
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import com.example.data.LocalBillingStore
import com.example.data.OnDeviceWorkspaceRecovery
import com.example.data.Quotation
import com.example.data.RecoverableWorkspace
import com.example.data.RecurringSchedule
import com.example.data.WorkspaceAccessPolicy
import com.example.domain.AppUpdateChecker
import com.example.domain.AppUpdatePreferences
import com.example.domain.AppUpdateUiState
import com.example.domain.CloudSyncConsentManager
import com.example.ui.components.AppUpdateAvailableDialog
import com.example.ui.components.CloudSyncConsentDialog
import com.example.ui.components.DisableCloudBackupDialog
import com.example.ui.components.LocalToCloudMigrationDialog
import com.example.ui.components.RecoverOnDeviceDataDialog
import com.example.ui.components.UserIdCloudBackupSetupDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InvoiceEditorScreen
import com.example.ui.screens.InvoicePdfPreviewScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.QuotationEditorScreen
import com.example.ui.screens.QuotationPdfPreviewScreen
import com.example.ui.screens.QuotationsScreen
import com.example.ui.screens.RecurringEditorDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BillCraftTheme
import com.example.viewmodel.BillingViewModel
import com.example.viewmodel.UiState
import com.example.worker.RecurringReminderWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BillCraftTheme {
                AppRoot()
            }
        }
    }
}

private enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    INVOICES("invoices", "Invoices", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    QUOTATIONS("quotations", "Quotations", Icons.Filled.RequestQuote, Icons.Outlined.RequestQuote),
    CUSTOMERS("customers", "Customers", Icons.Filled.Groups, Icons.Outlined.Groups),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private sealed interface ActiveOverlay {
    data object None : ActiveOverlay
    data class InvoiceEditor(
        val existing: Invoice? = null,
        val prefillCustomer: Customer? = null,
        val prefillRecurring: RecurringSchedule? = null,
        val sourceQuotation: Quotation? = null
    ) : ActiveOverlay

    data class PdfPreview(val invoiceId: String) : ActiveOverlay

    data class QuotationEditor(
        val existing: Quotation? = null,
        val prefillCustomer: Customer? = null
    ) : ActiveOverlay

    data class QuotationPdfPreview(val quotationId: String) : ActiveOverlay
}

private data class PendingCloudMigration(
    val cloudUid: String,
    val cloudEmail: String?,
    val localUserId: String?,
    val localStoreWorkspaceId: String,
    val recoveryEmail: String?,
    val preview: CloudMigrationPreview
)

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val auth = Firebase.auth
    val firebaseUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val localCredentialManager = remember(context) { LocalCredentialManager(context) }
    val consentManager = remember(context) { CloudSyncConsentManager(context) }

    var localSession by remember { mutableStateOf(localCredentialManager.loadActiveSession()) }
    var hasVisitedAuthManually by rememberSaveable { mutableStateOf(false) }
    var consentTick by remember { mutableStateOf(0) }
    var pendingSessionBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(firebaseUser?.uid) {
        val currentFb = firebaseUser
        if (currentFb != null && localSession is ActiveLocalSession.Guest) {
            localCredentialManager.clearActiveSession()
            localSession = ActiveLocalSession.None
        }
    }

    val sessionMode: SessionMode = remember(firebaseUser?.uid, firebaseUser?.email, localSession, consentTick) {
        when {
            localSession is ActiveLocalSession.LocalUser -> {
                val localUid = (localSession as ActiveLocalSession.LocalUser).userId
                val linkedCloudUid = consentManager.getLinkedCloudUid(localUid)
                val fbUid = firebaseUser?.uid
                val activeCloudUid = if (fbUid != null && fbUid == linkedCloudUid) fbUid else null
                val backupEnabled = activeCloudUid != null &&
                    consentManager.isLocalCloudBackupActive(localUid) &&
                    consentManager.isConsentedForUser(activeCloudUid)
                SessionMode.LocalAccount(
                    userId = localUid,
                    cloudUid = activeCloudUid ?: linkedCloudUid,
                    cloudEmail = if (activeCloudUid != null) firebaseUser?.email else null,
                    cloudBackupEnabled = backupEnabled
                )
            }
            firebaseUser != null -> SessionMode.GoogleCloud(
                uid = firebaseUser!!.uid,
                email = firebaseUser!!.email,
                cloudBackupEnabled = consentManager.isConsentedForUser(firebaseUser!!.uid)
            )
            localSession is ActiveLocalSession.Guest -> SessionMode.GuestLocal
            else -> SessionMode.Unauthenticated
        }
    }

    when (sessionMode) {
        SessionMode.Unauthenticated -> {
            AuthScreen(
                credentialManagerLocal = localCredentialManager,
                consentManager = consentManager,
                allowAutoGoogleSignIn = !hasVisitedAuthManually &&
                    consentManager.hasAnyConsentedUser() &&
                    localCredentialManager.preferAutoGoogleSignIn(),
                onGoogleAuthSuccess = {
                    // Firebase authStateFlow updates automatically; starts with Cloud Backup OFF by default
                },
                onLocalAuthSuccess = { userId ->
                    localSession = ActiveLocalSession.LocalUser(userId)
                },
                onContinueAsGuest = {
                    localCredentialManager.saveActiveSession(ActiveLocalSession.Guest)
                    localSession = ActiveLocalSession.Guest
                }
            )
        }

        is SessionMode.GoogleCloud,
        is SessionMode.LocalAccount,
        SessionMode.GuestLocal -> {
            val sessionKey = when (sessionMode) {
                is SessionMode.GoogleCloud -> if (sessionMode.cloudBackupEnabled) {
                    "google_cloud_${sessionMode.uid}"
                } else {
                    "google_local_${sessionMode.uid}"
                }
                is SessionMode.LocalAccount -> if (sessionMode.cloudBackupEnabled && !sessionMode.cloudUid.isNullOrBlank()) {
                    "local_cloud_${sessionMode.userId}_${sessionMode.cloudUid}"
                } else {
                    "local_offline_${sessionMode.userId}"
                }
                SessionMode.GuestLocal -> WorkspaceAccessPolicy.GUEST_WORKSPACE_ID
                SessionMode.Unauthenticated -> "unauth"
            }

            key(sessionKey) {
                BillingWorkspaceShell(
                    sessionMode = sessionMode,
                    sessionKey = sessionKey,
                    localCredentialManager = localCredentialManager,
                    consentManager = consentManager,
                    pendingSessionBanner = pendingSessionBanner,
                    onPostSessionBanner = { pendingSessionBanner = it },
                    onClearSessionBanner = { pendingSessionBanner = null },
                    onConsentStateChanged = { consentTick++ },
                    onRequestAuthScreen = {
                        hasVisitedAuthManually = true
                        localCredentialManager.clearActiveSession()
                        localSession = ActiveLocalSession.None
                    }
                )
            }
        }
    }
}

@Composable
private fun BillingWorkspaceShell(
    sessionMode: SessionMode,
    sessionKey: String,
    localCredentialManager: LocalCredentialManager,
    consentManager: CloudSyncConsentManager,
    pendingSessionBanner: String?,
    onPostSessionBanner: (String) -> Unit,
    onClearSessionBanner: () -> Unit,
    onConsentStateChanged: () -> Unit,
    onRequestAuthScreen: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val accessPolicy = remember(sessionMode) {
        when (sessionMode) {
            is SessionMode.GoogleCloud -> if (sessionMode.cloudBackupEnabled) {
                WorkspaceAccessPolicy.googleCloud()
            } else {
                WorkspaceAccessPolicy.googleOffline()
            }
            is SessionMode.LocalAccount -> WorkspaceAccessPolicy.localAccount(
                userId = sessionMode.userId,
                isCloudSynced = sessionMode.cloudBackupEnabled && !sessionMode.cloudUid.isNullOrBlank()
            )
            SessionMode.GuestLocal,
            SessionMode.Unauthenticated -> WorkspaceAccessPolicy.guest()
        }
    }

    val localStoreWorkspaceId = remember(sessionMode) {
        when (sessionMode) {
            is SessionMode.GoogleCloud -> "google_local_${sessionMode.uid}"
            is SessionMode.LocalAccount -> "local_${sessionMode.userId}"
            SessionMode.GuestLocal,
            SessionMode.Unauthenticated -> WorkspaceAccessPolicy.GUEST_WORKSPACE_ID
        }
    }

    val activeCloudUid = when (sessionMode) {
        is SessionMode.GoogleCloud -> if (sessionMode.cloudBackupEnabled) sessionMode.uid else null
        is SessionMode.LocalAccount -> if (sessionMode.cloudBackupEnabled) sessionMode.cloudUid else null
        else -> null
    }

    val workspaceUserId = activeCloudUid ?: when (sessionMode) {
        is SessionMode.GoogleCloud -> sessionMode.uid
        is SessionMode.LocalAccount -> sessionMode.userId
        SessionMode.GuestLocal,
        SessionMode.Unauthenticated -> WorkspaceAccessPolicy.GUEST_WORKSPACE_ID
    }

    val userEmail = when (sessionMode) {
        is SessionMode.GoogleCloud -> sessionMode.email
        is SessionMode.LocalAccount -> sessionMode.cloudEmail ?: consentManager.getBillingRecoveryEmail(sessionMode.userId)
        else -> null
    }

    val viewModel: BillingViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource = if (accessPolicy.isCloudSynced && activeCloudUid != null) {
                    val db = BillingRepository.createConfiguredFirestore(app)
                    BillingRepository(db)
                } else {
                    LocalBillingStore(app, localStoreWorkspaceId)
                }
                BillingViewModel(dataSource, workspaceUserId, accessPolicy)
            }
        }
    )

    val workspaceUiState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val selectedCurrency by viewModel.selectedDashboardCurrency.collectAsStateWithLifecycle()
    val monthsWindow by viewModel.dashboardMonthsWindow.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val capPrompt by viewModel.capPrompt.collectAsStateWithLifecycle()

    LaunchedEffect(pendingSessionBanner, workspaceUiState is UiState.Success) {
        val banner = pendingSessionBanner
        if (banner != null && workspaceUiState is UiState.Success) {
            viewModel.showMessage(banner)
            onClearSessionBanner()
        }
    }

    var recoverableWorkspaces by remember { mutableStateOf<List<RecoverableWorkspace>>(emptyList()) }
    var isRecoveringWorkspaces by remember { mutableStateOf(false) }
    var hasPromptedAutoRecovery by rememberSaveable(sessionKey) { mutableStateOf(false) }

    LaunchedEffect(sessionKey, workspaceUiState is UiState.Success) {
        val stateSuccess = workspaceUiState as? UiState.Success ?: return@LaunchedEffect
        val ws = stateSuccess.data
        val workspaceIsEmpty = ws.invoices.isEmpty() &&
            ws.quotations.isEmpty() &&
            ws.customers.isEmpty() &&
            !ws.profile.configured()
        if (!accessPolicy.isGuest && workspaceIsEmpty && !hasPromptedAutoRecovery) {
            hasPromptedAutoRecovery = true
            val excludeKey = if (accessPolicy.isCloudSynced) "" else localStoreWorkspaceId
            val found = OnDeviceWorkspaceRecovery.scanRecoverableWorkspaces(context, excludeKey)
            if (found.isNotEmpty()) {
                recoverableWorkspaces = found
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var activeOverlay by remember { mutableStateOf<ActiveOverlay>(ActiveOverlay.None) }
    var editingRecurring by remember { mutableStateOf<RecurringSchedule?>(null) }
    var showNewRecurringDialog by remember { mutableStateOf(false) }

    val updatePrefs = remember(context) { AppUpdatePreferences(context) }
    var updateManifestUrl by remember(updatePrefs) {
        mutableStateOf(updatePrefs.getManifestUrl(BuildConfig.APP_UPDATE_MANIFEST_URL))
    }
    var updateUiState by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    fun runUpdateCheck(isManual: Boolean, overrideUrl: String? = null) {
        val targetUrl = (overrideUrl ?: updateManifestUrl).trim()
        if (targetUrl.isBlank()) {
            if (isManual) {
                updateUiState = AppUpdateUiState.Unavailable(
                    reason = "Set your official website HTTPS URL above to check for updates.",
                    isUnconfigured = true
                )
                viewModel.showMessage("Enter your official website URL to check for updates")
            }
            return
        }
        scope.launch {
            updateUiState = AppUpdateUiState.Checking
            val result = AppUpdateChecker.checkForUpdate(
                manifestUrl = targetUrl,
                installedVersionCode = BuildConfig.VERSION_CODE,
                installedVersionName = BuildConfig.VERSION_NAME
            )
            updateUiState = result
            val now = System.currentTimeMillis()
            if (result is AppUpdateUiState.UpToDate || result is AppUpdateUiState.UpdateAvailable) {
                updatePrefs.recordChecked(now)
            }
            when (result) {
                is AppUpdateUiState.UpdateAvailable -> {
                    val snoozed = !isManual && updatePrefs.isVersionSnoozed(result.manifest.latestVersionCode, now)
                    if (!snoozed) {
                        showUpdateDialog = true
                    }
                }
                is AppUpdateUiState.UpToDate -> {
                    if (isManual) {
                        viewModel.showMessage("You're up to date (v${BuildConfig.VERSION_NAME})")
                    }
                }
                is AppUpdateUiState.Unavailable -> {
                    if (isManual) {
                        viewModel.showMessage(result.reason)
                    }
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(updateManifestUrl) {
        if (updateManifestUrl.isNotBlank() && updatePrefs.shouldRunAutoCheck()) {
            runUpdateCheck(isManual = false)
        }
    }

    var showGoogleConsentDialog by remember { mutableStateOf(false) }
    var showUserIdBackupSetupDialog by remember { mutableStateOf(false) }
    var showDisableBackupDialog by remember { mutableStateOf(false) }
    var pendingMigration by remember { mutableStateOf<PendingCloudMigration?>(null) }
    var isBackupTransitioning by remember { mutableStateOf(false) }

    fun activateCloudConsent(
        cloudUid: String,
        cloudEmail: String?,
        localUserId: String?,
        recoveryEmail: String?
    ) {
        consentManager.bindConsentToUser(cloudUid, cloudEmail)
        if (!localUserId.isNullOrBlank()) {
            consentManager.linkLocalAccountToCloud(localUserId, cloudUid, recoveryEmail)
            consentManager.setLocalCloudBackupActive(localUserId, true)
        }
        if (!recoveryEmail.isNullOrBlank()) {
            consentManager.saveBillingRecoveryEmail(localUserId ?: cloudUid, recoveryEmail)
        }
        consentManager.setLastSyncMillis(cloudUid)
        onConsentStateChanged()
    }

    suspend fun inspectAndPrepareMigration(
        cloudUid: String,
        cloudEmail: String?,
        localUserId: String?,
        recoveryEmail: String?
    ) {
        isBackupTransitioning = true
        val localStore = LocalBillingStore(context, localStoreWorkspaceId)
        val db = BillingRepository.createConfiguredFirestore(context)
        val preview = CloudBackupMigrationHelper.inspectForBackupActivation(localStore, db, cloudUid)

        if (!preview.cloudReachable && preview.local.hasAnyBillingData) {
            isBackupTransitioning = false
            pendingMigration = PendingCloudMigration(
                cloudUid = cloudUid,
                cloudEmail = cloudEmail,
                localUserId = localUserId,
                localStoreWorkspaceId = localStoreWorkspaceId,
                recoveryEmail = recoveryEmail,
                preview = preview
            )
            return
        }

        if (!preview.cloudReachable && !preview.local.hasAnyBillingData) {
            isBackupTransitioning = false
            viewModel.showMessage("Could not reach cloud server — staying offline so your data stays safe.")
            return
        }

        if (preview.local.hasAnyBillingData || preview.cloud.hasAnyBillingData) {
            isBackupTransitioning = false
            pendingMigration = PendingCloudMigration(
                cloudUid = cloudUid,
                cloudEmail = cloudEmail,
                localUserId = localUserId,
                localStoreWorkspaceId = localStoreWorkspaceId,
                recoveryEmail = recoveryEmail,
                preview = preview
            )
        } else {
            val repo = BillingRepository(db)
            CloudBackupMigrationHelper.stampRecoveryMetadataIfNeeded(
                db = db,
                repository = repo,
                uid = cloudUid,
                recoveryEmail = recoveryEmail,
                linkedLocalUserId = localUserId
            )
            isBackupTransitioning = false
            onPostSessionBanner("Cloud Backup is now ON")
            activateCloudConsent(cloudUid, cloudEmail, localUserId, recoveryEmail)
        }
    }

    fun startEnableCloudBackupFlow() {
        when (sessionMode) {
            is SessionMode.GuestLocal,
            SessionMode.Unauthenticated -> {
                viewModel.triggerCapPrompt(CapLimitType.CLOUD_SYNC_LOCKED)
            }
            is SessionMode.GoogleCloud -> {
                showGoogleConsentDialog = true
            }
            is SessionMode.LocalAccount -> {
                showUserIdBackupSetupDialog = true
            }
        }
    }

    fun handleCloudBackupToggle(enable: Boolean) {
        if (enable) {
            startEnableCloudBackupFlow()
        } else {
            showDisableBackupDialog = true
        }
    }

    fun openNewInvoiceChecked(
        prefillCustomer: Customer? = null,
        prefillRecurring: RecurringSchedule? = null,
        sourceQuotation: Quotation? = null
    ) {
        if (viewModel.canStartNewInvoice()) {
            activeOverlay = ActiveOverlay.InvoiceEditor(
                prefillCustomer = prefillCustomer,
                prefillRecurring = prefillRecurring,
                sourceQuotation = sourceQuotation
            )
        }
    }

    fun openNewQuotationChecked(
        prefillCustomer: Customer? = null
    ) {
        if (viewModel.canStartNewQuotation()) {
            activeOverlay = ActiveOverlay.QuotationEditor(
                prefillCustomer = prefillCustomer
            )
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Keep WorkManager synced with the user's recurring reminders preference (disabled in Guest Mode)
    val reminderPref = (workspaceUiState as? UiState.Success)?.data?.profile?.recurringRemindersEnabled
    LaunchedEffect(reminderPref, accessPolicy.allowRecurring) {
        if (!accessPolicy.allowRecurring) {
            RecurringReminderWorker.schedulePeriodicReminders(context, false)
        } else if (reminderPref != null) {
            RecurringReminderWorker.schedulePeriodicReminders(context, reminderPref)
        }
    }

    when (val state = workspaceUiState) {
        UiState.Loading -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (accessPolicy.isCloudSynced) {
                                "Syncing MAS BillCraft GST..."
                            } else {
                                "Loading offline workspace..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is UiState.Error -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Sync Error",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        is UiState.Success -> {
            val workspace = state.data

            when (val overlay = activeOverlay) {
                is ActiveOverlay.InvoiceEditor -> {
                    InvoiceEditorScreen(
                        workspace = workspace,
                        existingInvoice = overlay.existing,
                        prefillCustomer = overlay.prefillCustomer,
                        prefillRecurring = overlay.prefillRecurring,
                        prefillQuotation = overlay.sourceQuotation,
                        onBack = { activeOverlay = ActiveOverlay.None },
                        onSave = { invoice, saveCust, openPdf, sourceRecurringId, sourceQuotationId ->
                            viewModel.saveInvoice(
                                invoice = invoice,
                                saveCustomerToDirectory = saveCust,
                                sourceRecurringId = sourceRecurringId,
                                sourceQuotationId = sourceQuotationId
                            ) { savedId ->
                                activeOverlay = if (openPdf) {
                                    ActiveOverlay.PdfPreview(savedId)
                                } else {
                                    ActiveOverlay.None
                                }
                            }
                        }
                    )
                }

                is ActiveOverlay.PdfPreview -> {
                    val targetInvoice = workspace.invoices.firstOrNull { it.id == overlay.invoiceId }
                    if (targetInvoice == null) {
                        activeOverlay = ActiveOverlay.None
                    } else {
                        InvoicePdfPreviewScreen(
                            invoice = targetInvoice,
                            profile = workspace.profile,
                            isLatestInSeries = workspace.isLatestInSeries(targetInvoice),
                            onBack = { activeOverlay = ActiveOverlay.None },
                            onEdit = {
                                activeOverlay = ActiveOverlay.InvoiceEditor(existing = targetInvoice)
                            },
                            onToggleStatus = { nextStatus ->
                                viewModel.updateInvoiceStatus(targetInvoice.id, nextStatus)
                            },
                            onDelete = { reuseNumber ->
                                viewModel.deleteInvoice(targetInvoice.id, reuseNumber)
                                activeOverlay = ActiveOverlay.None
                            },
                            onMessage = { viewModel.showMessage(it) }
                        )
                    }
                }

                is ActiveOverlay.QuotationEditor -> {
                    QuotationEditorScreen(
                        workspace = workspace,
                        existingQuotation = overlay.existing,
                        prefillCustomer = overlay.prefillCustomer,
                        onBack = { activeOverlay = ActiveOverlay.None },
                        onSave = { quotation, saveCust, openPdf ->
                            viewModel.saveQuotation(
                                quotation = quotation,
                                saveCustomerToDirectory = saveCust
                            ) { savedId ->
                                activeOverlay = if (openPdf) {
                                    ActiveOverlay.QuotationPdfPreview(savedId)
                                } else {
                                    ActiveOverlay.None
                                }
                            }
                        }
                    )
                }

                is ActiveOverlay.QuotationPdfPreview -> {
                    val targetQuotation = workspace.quotations.firstOrNull { it.id == overlay.quotationId }
                    if (targetQuotation == null) {
                        activeOverlay = ActiveOverlay.None
                    } else {
                        QuotationPdfPreviewScreen(
                            quotation = targetQuotation,
                            profile = workspace.profile,
                            isLatestInSeries = workspace.isLatestQuotationInSeries(targetQuotation),
                            onBack = { activeOverlay = ActiveOverlay.None },
                            onEdit = {
                                activeOverlay = ActiveOverlay.QuotationEditor(existing = targetQuotation)
                            },
                            onUpdateStatus = { nextStatus ->
                                viewModel.updateQuotationStatus(targetQuotation.id, nextStatus)
                            },
                            onConvertToInvoice = {
                                openNewInvoiceChecked(sourceQuotation = targetQuotation)
                            },
                            onDelete = { reuseNumber ->
                                viewModel.deleteQuotation(targetQuotation.id, reuseNumber)
                                activeOverlay = ActiveOverlay.None
                            },
                            onMessage = { viewModel.showMessage(it) }
                        )
                    }
                }

                ActiveOverlay.None -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 680.dp

                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar {
                                        MainTab.entries.forEach { tab ->
                                            val selected = activeTab == tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { activeTab = tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                                            )
                                        }
                                    }
                                }
                            },
                            floatingActionButton = {
                                when (activeTab) {
                                    MainTab.DASHBOARD, MainTab.INVOICES -> {
                                        ExtendedFloatingActionButton(
                                            onClick = { openNewInvoiceChecked() },
                                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                            text = { Text("New Invoice") },
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.testTag("fab_new_invoice")
                                        )
                                    }
                                    MainTab.QUOTATIONS -> {
                                        ExtendedFloatingActionButton(
                                            onClick = { openNewQuotationChecked() },
                                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                            text = { Text("New Quote") },
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.testTag("fab_new_quotation")
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useRail) {
                                    NavigationRail(
                                        header = {
                                            FloatingActionButton(
                                                onClick = {
                                                    if (activeTab == MainTab.QUOTATIONS) {
                                                        openNewQuotationChecked()
                                                    } else {
                                                        openNewInvoiceChecked()
                                                    }
                                                },
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier
                                                    .padding(vertical = 8.dp)
                                                    .testTag(
                                                        if (activeTab == MainTab.QUOTATIONS) {
                                                            "rail_new_quotation"
                                                        } else {
                                                            "rail_new_invoice"
                                                        }
                                                    )
                                            ) {
                                                Icon(
                                                    Icons.Filled.Add,
                                                    contentDescription = if (activeTab == MainTab.QUOTATIONS) {
                                                        "New Quotation"
                                                    } else {
                                                        "New Invoice"
                                                    }
                                                )
                                            }
                                        }
                                    ) {
                                        MainTab.entries.forEach { tab ->
                                            val selected = activeTab == tab
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { activeTab = tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f)) {
                                    when (activeTab) {
                                        MainTab.DASHBOARD -> {
                                            val metrics = remember(workspace, selectedCurrency, monthsWindow) {
                                                viewModel.computeDashboardMetrics(
                                                    workspace = workspace,
                                                    selectedCurrencyOverride = selectedCurrency,
                                                    monthsWindow = monthsWindow
                                                )
                                            }
                                            DashboardScreen(
                                                workspace = workspace,
                                                metrics = metrics,
                                                monthsWindow = monthsWindow,
                                                onSelectCurrency = viewModel::setDashboardCurrency,
                                                onSelectMonthsWindow = viewModel::setDashboardMonthsWindow,
                                                onCreateInvoice = { openNewInvoiceChecked() },
                                                onOpenSettings = { activeTab = MainTab.SETTINGS },
                                                onOpenInvoices = { activeTab = MainTab.INVOICES },
                                                onPreviewInvoice = { inv -> activeOverlay = ActiveOverlay.PdfPreview(inv.id) },
                                                onGenerateFromRecurring = { rec ->
                                                    openNewInvoiceChecked(prefillRecurring = rec)
                                                },
                                                onOpenAuth = onRequestAuthScreen,
                                                onConnectGoogle = ::startEnableCloudBackupFlow
                                            )
                                        }

                                        MainTab.INVOICES -> {
                                            InvoicesScreen(
                                                workspace = workspace,
                                                onCreateInvoice = { openNewInvoiceChecked() },
                                                onPreviewInvoice = { inv -> activeOverlay = ActiveOverlay.PdfPreview(inv.id) },
                                                onEditInvoice = { inv -> activeOverlay = ActiveOverlay.InvoiceEditor(existing = inv) },
                                                onToggleInvoiceStatus = { inv, nextStatus ->
                                                    viewModel.updateInvoiceStatus(inv.id, nextStatus)
                                                },
                                                onDeleteInvoice = { inv, reuseNumber ->
                                                    viewModel.deleteInvoice(inv.id, reuseNumber)
                                                },
                                                onVoidInvoice = { inv ->
                                                    viewModel.updateInvoiceStatus(inv.id, InvoiceStatus.VOID)
                                                },
                                                onAddRecurring = {
                                                    if (viewModel.canUseRecurring()) {
                                                        showNewRecurringDialog = true
                                                    }
                                                },
                                                onEditRecurring = { editingRecurring = it },
                                                onToggleRecurring = { rec, active ->
                                                    viewModel.toggleRecurringSchedule(rec.id, active)
                                                },
                                                onDeleteRecurring = { rec ->
                                                    viewModel.deleteRecurringSchedule(rec.id)
                                                },
                                                onGenerateFromRecurring = { rec ->
                                                    openNewInvoiceChecked(prefillRecurring = rec)
                                                },
                                                onOpenAuth = onRequestAuthScreen
                                            )
                                        }

                                        MainTab.QUOTATIONS -> {
                                            QuotationsScreen(
                                                workspace = workspace,
                                                onCreateQuotation = { openNewQuotationChecked() },
                                                onPreviewQuotation = { quote ->
                                                    activeOverlay = ActiveOverlay.QuotationPdfPreview(quote.id)
                                                },
                                                onEditQuotation = { quote ->
                                                    activeOverlay = ActiveOverlay.QuotationEditor(existing = quote)
                                                },
                                                onConvertToInvoice = { quote ->
                                                    openNewInvoiceChecked(sourceQuotation = quote)
                                                },
                                                onDeleteQuotation = { quote, reuseNumber ->
                                                    viewModel.deleteQuotation(quote.id, reuseNumber)
                                                }
                                            )
                                        }

                                        MainTab.CUSTOMERS -> {
                                            CustomersScreen(
                                                workspace = workspace,
                                                onCheckCanAddCustomer = { viewModel.canStartNewCustomer() },
                                                onSaveCustomer = { cust -> viewModel.saveCustomer(cust) },
                                                onDeleteCustomer = { cust -> viewModel.deleteCustomer(cust.id) },
                                                onCreateInvoiceForCustomer = { cust ->
                                                    openNewInvoiceChecked(prefillCustomer = cust)
                                                },
                                                onCreateQuotationForCustomer = { cust ->
                                                    openNewQuotationChecked(prefillCustomer = cust)
                                                },
                                                onPreviewInvoice = { inv -> activeOverlay = ActiveOverlay.PdfPreview(inv.id) }
                                            )
                                        }

                                        MainTab.SETTINGS -> {
                                            SettingsScreen(
                                                workspace = workspace,
                                                userEmail = userEmail,
                                                onSaveProfile = { profile -> viewModel.saveBusinessProfile(profile) },
                                                onSaveTaxPreset = { preset -> viewModel.saveTaxPreset(preset) },
                                                onDeleteTaxPreset = { id -> viewModel.deleteTaxPreset(id) },
                                                onChangeLocalPassword = { currentPwd, newPwd, onResult ->
                                                    val localUid = (sessionMode as? SessionMode.LocalAccount)?.userId
                                                    if (localUid == null) {
                                                        onResult("Not signed into a local account")
                                                    } else {
                                                        scope.launch {
                                                            val res = withContext(Dispatchers.Default) {
                                                                localCredentialManager.changePassword(
                                                                    localUid,
                                                                    currentPwd,
                                                                    newPwd
                                                                )
                                                            }
                                                            when (res) {
                                                                is LocalAuthResult.Success -> {
                                                                    viewModel.showMessage("Local password updated")
                                                                    onResult(null)
                                                                }
                                                                is LocalAuthResult.Error -> {
                                                                    onResult(res.message)
                                                                }
                                                            }
                                                        }
                                                    }
                                                },
                                                onToggleCloudBackup = ::handleCloudBackupToggle,
                                                onUpdateRecoveryEmail = { updatedEmail ->
                                                    val keyId = (sessionMode as? SessionMode.LocalAccount)?.userId
                                                        ?: (sessionMode as? SessionMode.GoogleCloud)?.uid
                                                    if (!keyId.isNullOrBlank()) {
                                                        consentManager.saveBillingRecoveryEmail(keyId, updatedEmail)
                                                    }
                                                },
                                                onRestorePortableBackup = { bundle, onDone ->
                                                    viewModel.restorePortableBackup(bundle) { res ->
                                                        onDone(res.isSuccess)
                                                    }
                                                },
                                                onRecoverOfflineWorkspaces = {
                                                    scope.launch {
                                                        val excludeKey = if (accessPolicy.isCloudSynced) "" else localStoreWorkspaceId
                                                        val found = OnDeviceWorkspaceRecovery.scanRecoverableWorkspaces(context, excludeKey)
                                                        if (found.isEmpty()) {
                                                            viewModel.showMessage("No other offline workspaces with bills found on this device")
                                                        } else {
                                                            recoverableWorkspaces = found
                                                        }
                                                    }
                                                },
                                                onOpenAuth = onRequestAuthScreen,
                                                onResetGuestData = { viewModel.clearLocalWorkspace() },
                                                onSignOut = {
                                                    when (sessionMode) {
                                                        is SessionMode.GoogleCloud -> {
                                                            signOutUser(credentialManager, scope)
                                                            onRequestAuthScreen()
                                                        }
                                                        is SessionMode.LocalAccount -> {
                                                            consentManager.setLocalCloudBackupActive(sessionMode.userId, false)
                                                            if (Firebase.auth.currentUser != null) {
                                                                signOutUser(credentialManager, scope)
                                                            }
                                                            onRequestAuthScreen()
                                                        }
                                                        SessionMode.GuestLocal,
                                                        SessionMode.Unauthenticated -> {
                                                            onRequestAuthScreen()
                                                        }
                                                    }
                                                },
                                                cloudConsentGrantedAtMillis = activeCloudUid
                                                    ?.let { consentManager.getConsentRecord(it)?.consentedAtMillis },
                                                lastCloudSyncMillis = activeCloudUid
                                                    ?.let { consentManager.getLastSyncMillis(it) } ?: 0L,
                                                isBackupTransitioning = isBackupTransitioning,
                                                onMessage = { viewModel.showMessage(it) },
                                                updateUiState = updateUiState,
                                                updateManifestUrl = updateManifestUrl,
                                                onSaveUpdateManifestUrl = { newUrl ->
                                                    updatePrefs.setCustomManifestUrl(newUrl)
                                                    updateManifestUrl = updatePrefs.getManifestUrl(BuildConfig.APP_UPDATE_MANIFEST_URL)
                                                },
                                                onCheckForUpdates = {
                                                    val latestUrl = updatePrefs.getManifestUrl(BuildConfig.APP_UPDATE_MANIFEST_URL)
                                                    updateManifestUrl = latestUrl
                                                    runUpdateCheck(isManual = true, overrideUrl = latestUrl)
                                                },
                                                onOpenAvailableUpdate = {
                                                    if (updateUiState is AppUpdateUiState.UpdateAvailable) {
                                                        showUpdateDialog = true
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showNewRecurringDialog) {
                        RecurringEditorDialog(
                            workspace = workspace,
                            existing = null,
                            onDismiss = { showNewRecurringDialog = false },
                            onSave = { schedule ->
                                viewModel.saveRecurringSchedule(schedule) {
                                    showNewRecurringDialog = false
                                }
                            }
                        )
                    }

                    editingRecurring?.let { rec ->
                        RecurringEditorDialog(
                            workspace = workspace,
                            existing = rec,
                            onDismiss = { editingRecurring = null },
                            onSave = { schedule ->
                                viewModel.saveRecurringSchedule(schedule) {
                                    editingRecurring = null
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    capPrompt?.let { capType ->
        CapLimitUpgradeDialog(
            capType = capType,
            onDismiss = { viewModel.dismissCapPrompt() },
            onSignInWithGoogle = {
                viewModel.dismissCapPrompt()
                onRequestAuthScreen()
            },
            onOpenAuthScreen = {
                viewModel.dismissCapPrompt()
                onRequestAuthScreen()
            }
        )
    }

    if (showGoogleConsentDialog && sessionMode is SessionMode.GoogleCloud) {
        val currentProfile = (workspaceUiState as? UiState.Success)?.data?.profile
        val recEmail = currentProfile?.recoveryEmail?.ifBlank { currentProfile.email }
            ?: consentManager.getBillingRecoveryEmail(sessionMode.uid)
            ?: sessionMode.email
        CloudSyncConsentDialog(
            accountEmail = sessionMode.email,
            onAgree = {
                showGoogleConsentDialog = false
                scope.launch {
                    inspectAndPrepareMigration(
                        cloudUid = sessionMode.uid,
                        cloudEmail = sessionMode.email,
                        localUserId = null,
                        recoveryEmail = recEmail
                    )
                }
            },
            onDecline = {
                showGoogleConsentDialog = false
            }
        )
    }

    if (showUserIdBackupSetupDialog && sessionMode is SessionMode.LocalAccount) {
        val currentProfile = (workspaceUiState as? UiState.Success)?.data?.profile
        val initialRec = currentProfile?.recoveryEmail?.ifBlank { currentProfile.email }
            ?: consentManager.getBillingRecoveryEmail(sessionMode.userId)
            ?: ""
        UserIdCloudBackupSetupDialog(
            localUserId = sessionMode.userId,
            initialRecoveryEmail = initialRec,
            onContinue = { confirmedRecoveryEmail ->
                showUserIdBackupSetupDialog = false
                if (confirmedRecoveryEmail.isNotBlank()) {
                    consentManager.saveBillingRecoveryEmail(sessionMode.userId, confirmedRecoveryEmail)
                }
                val currentFb = Firebase.auth.currentUser
                if (currentFb != null && consentManager.getLinkedCloudUid(sessionMode.userId) == currentFb.uid) {
                    scope.launch {
                        inspectAndPrepareMigration(
                            cloudUid = currentFb.uid,
                            cloudEmail = currentFb.email,
                            localUserId = sessionMode.userId,
                            recoveryEmail = confirmedRecoveryEmail.ifBlank { currentFb.email }
                        )
                    }
                } else {
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            val fb = Firebase.auth.currentUser
                            if (fb != null) {
                                scope.launch {
                                    inspectAndPrepareMigration(
                                        cloudUid = fb.uid,
                                        cloudEmail = fb.email,
                                        localUserId = sessionMode.userId,
                                        recoveryEmail = confirmedRecoveryEmail.ifBlank { fb.email }
                                    )
                                }
                            } else {
                                viewModel.showMessage("Sign-in did not complete")
                            }
                        },
                        onAuthError = { err -> viewModel.showMessage(err) },
                        onAuthCancelled = { /* Stay on-device */ }
                    )
                }
            },
            onDismiss = { showUserIdBackupSetupDialog = false }
        )
    }

    pendingMigration?.let { mig ->
        LocalToCloudMigrationDialog(
            preview = mig.preview,
            accountEmail = mig.cloudEmail,
            localUserId = mig.localUserId,
            isMigrating = isBackupTransitioning,
            onUploadAndMerge = {
                scope.launch {
                    isBackupTransitioning = true
                    val localStore = LocalBillingStore(context, mig.localStoreWorkspaceId)
                    val db = BillingRepository.createConfiguredFirestore(context)
                    val repo = BillingRepository(db)
                    val res = CloudBackupMigrationHelper.migrateLocalToCloud(
                        localStore = localStore,
                        db = db,
                        repository = repo,
                        uid = mig.cloudUid,
                        recoveryEmail = mig.recoveryEmail,
                        linkedLocalUserId = mig.localUserId
                    )
                    isBackupTransitioning = false
                    res.onSuccess { stats ->
                        val serverBills = mig.preview.cloud.invoiceCount
                        val serverQuotes = mig.preview.cloud.quotationCount
                        val msg = if (serverBills > 0 || serverQuotes > 0) {
                            "Cloud Backup ON • Downloaded $serverBills bill(s) & $serverQuotes quote(s); uploaded ${stats.uploadedInvoices} bill(s) & ${stats.uploadedQuotations} quote(s)"
                        } else {
                            "Cloud Backup ON • Uploaded ${stats.uploadedInvoices} bill(s), ${stats.uploadedQuotations} quote(s) & ${stats.uploadedCustomers} customer(s)"
                        }
                        onPostSessionBanner(msg)
                        pendingMigration = null
                        activateCloudConsent(mig.cloudUid, mig.cloudEmail, mig.localUserId, mig.recoveryEmail)
                    }.onFailure { err ->
                        viewModel.showMessage(
                            "Upload failed (${err.localizedMessage ?: "check network"}). Backup stays OFF."
                        )
                    }
                }
            },
            onUseCloudOnly = {
                scope.launch {
                    isBackupTransitioning = true
                    val db = BillingRepository.createConfiguredFirestore(context)
                    val repo = BillingRepository(db)
                    CloudBackupMigrationHelper.stampRecoveryMetadataIfNeeded(
                        db = db,
                        repository = repo,
                        uid = mig.cloudUid,
                        recoveryEmail = mig.recoveryEmail,
                        linkedLocalUserId = mig.localUserId
                    )
                    isBackupTransitioning = false
                    onPostSessionBanner(
                        "Cloud Backup ON • Downloaded ${mig.preview.cloud.invoiceCount} bill(s), ${mig.preview.cloud.quotationCount} quote(s) & ${mig.preview.cloud.customerCount} customer(s) from server"
                    )
                    pendingMigration = null
                    activateCloudConsent(mig.cloudUid, mig.cloudEmail, mig.localUserId, mig.recoveryEmail)
                }
            },
            onCancel = {
                if (!isBackupTransitioning) {
                    pendingMigration = null
                }
            }
        )
    }

    if (showDisableBackupDialog) {
        DisableCloudBackupDialog(
            isProcessing = isBackupTransitioning,
            onConfirmKeepLocalCopy = {
                scope.launch {
                    isBackupTransitioning = true
                    val uidToDisable = activeCloudUid
                    if (uidToDisable != null) {
                        val db = BillingRepository.createConfiguredFirestore(context)
                        val localStore = LocalBillingStore(context, localStoreWorkspaceId)
                        CloudBackupMigrationHelper.snapshotCloudToLocal(db, uidToDisable, localStore)
                        consentManager.revokeConsent(uidToDisable)
                    }
                    if (sessionMode is SessionMode.LocalAccount) {
                        consentManager.setLocalCloudBackupActive(sessionMode.userId, false)
                    }
                    isBackupTransitioning = false
                    showDisableBackupDialog = false
                    onPostSessionBanner("Offline copy saved. Cloud Backup is now OFF.")
                    onConsentStateChanged()
                }
            },
            onDismiss = {
                if (!isBackupTransitioning) {
                    showDisableBackupDialog = false
                }
            }
        )
    }

    val availableUpdate = (updateUiState as? AppUpdateUiState.UpdateAvailable)?.manifest
    if (showUpdateDialog && availableUpdate != null) {
        AppUpdateAvailableDialog(
            installedVersionName = BuildConfig.VERSION_NAME,
            manifest = availableUpdate,
            onUpdateNow = {
                showUpdateDialog = false
                val opened = AppUpdateChecker.openVerifiedDownloadUrl(context, availableUpdate.downloadUrl)
                if (!opened) {
                    viewModel.showMessage("Could not open browser for update download.")
                }
            },
            onLater = {
                updatePrefs.snoozeVersion(availableUpdate.latestVersionCode)
                showUpdateDialog = false
            }
        )
    }

    if (recoverableWorkspaces.isNotEmpty() && pendingMigration == null) {
        RecoverOnDeviceDataDialog(
            workspaces = recoverableWorkspaces,
            isRecovering = isRecoveringWorkspaces,
            onRecoverAll = {
                isRecoveringWorkspaces = true
                viewModel.recoverOnDeviceWorkspaces(recoverableWorkspaces) { res ->
                    isRecoveringWorkspaces = false
                    if (res.isSuccess) {
                        recoverableWorkspaces = emptyList()
                    }
                }
            },
            onDismiss = {
                if (!isRecoveringWorkspaces) {
                    recoverableWorkspaces = emptyList()
                }
            }
        )
    }
}

@Composable
private fun CapLimitUpgradeDialog(
    capType: CapLimitType,
    onDismiss: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onOpenAuthScreen: () -> Unit
) {
    val (title, body) = when (capType) {
        CapLimitType.INVOICE_LIMIT ->
            "Guest Invoice Limit Reached (${WorkspaceAccessPolicy.GUEST_MAX_INVOICES}/${WorkspaceAccessPolicy.GUEST_MAX_INVOICES})" to
                "You can still view, edit, and export PDFs for your existing guest invoices. Sign in with a User ID & Password or Google account for unlimited invoices (guest bills stay separate from your Google cloud account)."
        CapLimitType.QUOTATION_LIMIT ->
            "Guest Quotation Limit Reached (${WorkspaceAccessPolicy.GUEST_MAX_QUOTATIONS}/${WorkspaceAccessPolicy.GUEST_MAX_QUOTATIONS})" to
                "You can still edit, share, or convert your existing guest quotations. Sign in with a User ID & Password or Google account for unlimited GST and Non-GST quotations."
        CapLimitType.CUSTOMER_LIMIT ->
            "Guest Customer Limit Reached (${WorkspaceAccessPolicy.GUEST_MAX_CUSTOMERS}/${WorkspaceAccessPolicy.GUEST_MAX_CUSTOMERS})" to
                "Guest Mode allows saving up to ${WorkspaceAccessPolicy.GUEST_MAX_CUSTOMERS} customers. Sign in with a User ID & Password or Google account to save unlimited clients."
        CapLimitType.RECURRING_LOCKED ->
            "Recurring Billing Requires Sign-In" to
                "Automated recurring billing schedules and due-date notifications unlock when signed in with a User ID & Password or Google account."
        CapLimitType.CLOUD_SYNC_LOCKED ->
            "Cloud Sync Requires Google Sign-In" to
                "Sign in with Google to back up your GST invoices, quotations, customers, and business branding across multiple devices."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onSignInWithGoogle,
                modifier = Modifier.testTag("cap_dialog_google_btn")
            ) {
                Text("Google Cloud Sync")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onOpenAuthScreen,
                    modifier = Modifier.testTag("cap_dialog_userid_btn")
                ) {
                    Text("User ID Login")
                }
                TextButton(onClick = onDismiss) {
                    Text("Not Now")
                }
            }
        }
    )
}
