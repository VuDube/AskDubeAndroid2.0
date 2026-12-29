package com.askdube

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.AndroidEntryPoint
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.askdube.core.database.MatterStatus
import com.askdube.core.security.BiometricLockManager
import com.askdube.core.security.BiometricCapability
import com.askdube.ui.navigation.AskDubeRoute
import com.askdube.ui.navigation.TopLevelDestination
import com.askdube.ui.screens.AppLockOverlayScreen
import com.askdube.ui.screens.ChatScreen
import com.askdube.ui.screens.CloudConnectionsScreen
import com.askdube.ui.screens.DraftingScreen
import com.askdube.ui.screens.ForensicsScreen
import com.askdube.ui.screens.GlobalSearchScreen
import com.askdube.ui.screens.HelpAndDiagnosticsScreen
import com.askdube.ui.screens.HomeScreen
import com.askdube.ui.screens.LibraryScreen
import com.askdube.ui.screens.MatterDetailScreen
import com.askdube.ui.screens.MattersListScreen
import com.askdube.ui.screens.ModelManagementScreen
import com.askdube.ui.screens.MoreScreen
import com.askdube.ui.screens.OnboardingFlowScreen
import com.askdube.ui.screens.ReportsScreen
import com.askdube.ui.screens.ResearchScreen
import com.askdube.ui.screens.SettingsScreen
import com.askdube.ui.screens.WorkflowsScreen
import com.askdube.ui.theme.AskDubeTheme
import com.askdube.ui.theme.PrimaryNavy

private fun runAfterCloudReauthentication(
    activity: FragmentActivity,
    action: () -> Unit
) {
    if (BiometricLockManager.checkCapability(activity) != BiometricCapability.AVAILABLE) {
        Toast.makeText(
            activity,
            "Set up a strong biometric or device screen lock before accessing cloud-provider credentials.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    BiometricLockManager.authenticate(
        activity = activity,
        title = "Confirm cloud-provider access",
        subtitle = "Authenticate before viewing, saving or testing provider credentials.",
        onSuccess = action,
        onError = { message ->
            Toast.makeText(activity, "Cloud-provider action cancelled: $message", Toast.LENGTH_LONG).show()
        }
    )
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val viewModel: AskDubeViewModel by viewModels()
    private var pendingUpdateVersionCode: Int? = null

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val app = application as AskDubeApplication
        pendingUpdateVersionCode = intent
            ?.takeIf { it.action == com.askdube.core.update.AppUpdateManager.ACTION_UPDATE_NOW }
            ?.getIntExtra(com.askdube.core.update.AppUpdateManager.EXTRA_VERSION_CODE, 0)
            ?.takeIf { it > 0 }
        enableEdgeToEdge()
        splashScreen.setKeepOnScreenCondition { false }

        setContent {
            val startupState by app.startupState.collectAsStateWithLifecycle()
            LaunchedEffect(startupState) {
                if (startupState is AskDubeStartupState.Ready) viewModel.onAppForegrounded()
            }
            if (startupState is AskDubeStartupState.Ready) {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
            val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
            val keystoreStatus by viewModel.keystoreStatus.collectAsStateWithLifecycle()
            val biometricCapability by viewModel.biometricCapability.collectAsStateWithLifecycle()
            val inferenceStatus by viewModel.inferenceStatus.collectAsStateWithLifecycle()
            val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
            val isUpdateInstalling by viewModel.isUpdateInstalling.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)
            val isExpandedWidth = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(prefs.onboardingCompleted, isLocked) {
                if (prefs.onboardingCompleted && !isLocked) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        val updatePrefs = getSharedPreferences(
                            com.askdube.core.update.AppUpdateManager.UPDATE_PREFERENCES_NAME,
                            MODE_PRIVATE
                        )
                        val alreadyAsked = updatePrefs.getBoolean(
                            com.askdube.core.update.AppUpdateManager.NOTIFICATION_PERMISSION_REQUESTED_KEY,
                            false
                        )
                        val permissionGranted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank() && !alreadyAsked && !permissionGranted) {
                            updatePrefs.edit().putBoolean(
                                com.askdube.core.update.AppUpdateManager.NOTIFICATION_PERMISSION_REQUESTED_KEY,
                                true
                            ).apply()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    val requestedVersion = pendingUpdateVersionCode
                    if (requestedVersion != null) {
                        pendingUpdateVersionCode = null
                        viewModel.installLatestUpdate(requestedVersion)
                    } else {
                        viewModel.checkForAppUpdate()
                    }
                }
            }

            var lockError by remember { mutableStateOf<String?>(null) }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                        Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            AskDubeTheme(
                themeMode = prefs.themeMode,
                fontScaleMultiplier = prefs.fontScaleMultiplier
            ) {
                when {
                    !prefs.onboardingCompleted -> {
                        OnboardingFlowScreen(
                            telemetry = telemetry,
                            keystoreStatus = keystoreStatus,
                            biometricCapability = biometricCapability,
                            inferenceStatus = inferenceStatus,
                            biometricEnabled = prefs.biometricLockEnabled,
                            recoveryConfirmed = prefs.recoveryConfigured,
                            onToggleBiometric = viewModel::setBiometricLockEnabled,
                            onConfirmRecovery = viewModel::setRecoveryConfigured,
                            onComplete = viewModel::completeOnboarding
                        )
                    }
                    isLocked -> {
                        AppLockOverlayScreen(
                            errorText = lockError,
                            onRequestUnlock = {
                                BiometricLockManager.authenticate(
                                    activity = this@MainActivity,
                                    title = "Unlock AskDube",
                                    subtitle = "Authenticate to access confidential legal matters",
                                    onSuccess = {
                                        lockError = null
                                        viewModel.unlockApp()
                                    },
                                    onError = { err -> lockError = err }
                                )
                            }
                        )
                    }
                    else -> {
                        AskDubeAppShell(
                            activity = this@MainActivity,
                            viewModel = viewModel,
                            isExpandedWidth = isExpandedWidth
                        )
                    }
                }

                val update = availableUpdate
                if (update != null && prefs.onboardingCompleted && !isLocked) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissAppUpdate,
                        title = { Text("AskDube ${update.versionName} is available") },
                        text = {
                            Text(
                                buildString {
                                    append("A new version of AskDube is ready to install.")
                                    if (update.releaseNotes.isNotBlank()) {
                                        append("\\n\\nWhat's new:\\n")
                                        append(update.releaseNotes)
                                    }
                                }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = viewModel::installAppUpdate,
                                enabled = !isUpdateInstalling
                            ) {
                                if (isUpdateInstalling) {
                                    CircularProgressIndicator()
                                } else {
                                    Text("Update now")
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissAppUpdate) {
                                Text("Update later")
                            }
                        }
                    )
                }
            }
            } else {
                AskDubeTheme {
                    when (val state = startupState) {
                        AskDubeStartupState.Initializing -> AskDubeStartupScreen()
                        AskDubeStartupState.Ready -> Unit
                        is AskDubeStartupState.Failed -> AskDubeStartupFailureScreen(
                            message = state.userMessage,
                            onRetry = app::retryInitialization
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == com.askdube.core.update.AppUpdateManager.ACTION_UPDATE_NOW) {
            val versionCode = intent.getIntExtra(
                com.askdube.core.update.AppUpdateManager.EXTRA_VERSION_CODE,
                0
            )
            if (versionCode > 0) {
                val app = application as AskDubeApplication
                if (app.startupState.value !is AskDubeStartupState.Ready || viewModel.isLocked.value) {
                    pendingUpdateVersionCode = versionCode
                } else {
                    viewModel.installLatestUpdate(versionCode)
                }
            }
        }
    }
}


@Composable
private fun AskDubeStartupScreen() {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator()
            Text("Securing your local workspace…", style = MaterialTheme.typography.titleMedium)
            Text(
                "AskDube is opening the encrypted matter database. Your legal documents remain on this device.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun AskDubeStartupFailureScreen(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Local workspace unavailable", style = MaterialTheme.typography.titleLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun AskDubeAppShell(
    activity: FragmentActivity,
    viewModel: AskDubeViewModel,
    isExpandedWidth: Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val keystoreStatus by viewModel.keystoreStatus.collectAsStateWithLifecycle()
    val biometricCapability by viewModel.biometricCapability.collectAsStateWithLifecycle()
    val inferenceStatus by viewModel.inferenceStatus.collectAsStateWithLifecycle()
    val matters by viewModel.matters.collectAsStateWithLifecycle()
    val activeMatter by viewModel.activeMatter.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val docVersions by viewModel.selectedDocVersions.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val selectedChatMode by viewModel.selectedChatMode.collectAsStateWithLifecycle()
    val selectedChatSourceIds by viewModel.selectedChatSourceIds.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val researchRecords by viewModel.researchRecords.collectAsStateWithLifecycle()
    val workflowRuns by viewModel.workflowRuns.collectAsStateWithLifecycle()
    val workflowSteps by viewModel.selectedWorkflowSteps.collectAsStateWithLifecycle()
    val auditEvents by viewModel.auditEvents.collectAsStateWithLifecycle()
    val cloudProviders by viewModel.cloudProviders.collectAsStateWithLifecycle()
    val syncJobs by viewModel.syncJobs.collectAsStateWithLifecycle()
    val unresolvedConflicts by viewModel.unresolvedConflicts.collectAsStateWithLifecycle()
    val exportArtifacts by viewModel.exportArtifacts.collectAsStateWithLifecycle()
    val passkeys by viewModel.passkeys.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImportInProgress.collectAsStateWithLifecycle()
    val isSearching by viewModel.isResearchSearching.collectAsStateWithLifecycle()
    val lastResearchWarning by viewModel.lastResearchWarning.collectAsStateWithLifecycle()
    val isForensicRunning by viewModel.isForensicRunning.collectAsStateWithLifecycle()
    val lastForensicSummary by viewModel.lastForensicSummary.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    val activeTopLevel = when {
        currentDest?.hasRoute<AskDubeRoute.Home>() == true -> TopLevelDestination.HOME
        currentDest?.hasRoute<AskDubeRoute.Chat>() == true -> TopLevelDestination.CHAT
        currentDest?.hasRoute<AskDubeRoute.Matters>() == true -> TopLevelDestination.MATTERS
        currentDest?.hasRoute<AskDubeRoute.Library>() == true -> TopLevelDestination.LIBRARY
        currentDest?.hasRoute<AskDubeRoute.More>() == true -> TopLevelDestination.MORE
        else -> null
    }

    fun navigateTopLevel(dest: TopLevelDestination) {
        val route: AskDubeRoute = when (dest) {
            TopLevelDestination.HOME -> AskDubeRoute.Home
            TopLevelDestination.CHAT -> AskDubeRoute.Chat
            TopLevelDestination.MATTERS -> AskDubeRoute.Matters
            TopLevelDestination.LIBRARY -> AskDubeRoute.Library
            TopLevelDestination.MORE -> AskDubeRoute.More
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
        ) {
            if (activeTopLevel != null) {
                NavigationSuiteScaffold(
                    navigationSuiteColors = NavigationSuiteDefaults.colors(
                        navigationBarContainerColor = MaterialTheme.colorScheme.surface,
                        navigationRailContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationSuiteItems = {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = dest == activeTopLevel
                            item(
                                selected = selected,
                                onClick = { navigateTopLevel(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                        tint = if (selected) PrimaryNavy else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                ) {
                    AppNavHost(
                        activity = activity,
                        navController = navController,
                        viewModel = viewModel,
                        isExpandedWidth = isExpandedWidth,
                        prefs = prefs,
                        telemetry = telemetry,
                        keystoreStatus = keystoreStatus,
                        biometricCapability = biometricCapability,
                        inferenceStatus = inferenceStatus,
                        matters = matters,
                        activeMatter = activeMatter,
                        documents = documents,
                        docVersions = docVersions,
                        conversations = conversations,
                        activeConversation = activeConversation,
                        activeMessages = activeMessages,
                        selectedChatMode = selectedChatMode,
                        selectedChatSourceIds = selectedChatSourceIds,
                        isGenerating = isGenerating,
                        drafts = drafts,
                        researchRecords = researchRecords,
                        workflowRuns = workflowRuns,
                        workflowSteps = workflowSteps,
                        auditEvents = auditEvents,
                        cloudProviders = cloudProviders,
                        syncJobs = syncJobs,
                        unresolvedConflicts = unresolvedConflicts,
                        exportArtifacts = exportArtifacts,
                        passkeys = passkeys,
                        isImporting = isImporting,
                        isSearching = isSearching,
                        lastResearchWarning = lastResearchWarning,
                        isForensicRunning = isForensicRunning,
                        lastForensicSummary = lastForensicSummary
                    )
                }
            } else {
                AppNavHost(
                    activity = activity,
                    navController = navController,
                    viewModel = viewModel,
                    isExpandedWidth = isExpandedWidth,
                    prefs = prefs,
                    telemetry = telemetry,
                    keystoreStatus = keystoreStatus,
                    biometricCapability = biometricCapability,
                    inferenceStatus = inferenceStatus,
                    matters = matters,
                    activeMatter = activeMatter,
                    documents = documents,
                    docVersions = docVersions,
                    conversations = conversations,
                    activeConversation = activeConversation,
                    activeMessages = activeMessages,
                    selectedChatMode = selectedChatMode,
                    selectedChatSourceIds = selectedChatSourceIds,
                    isGenerating = isGenerating,
                    drafts = drafts,
                    researchRecords = researchRecords,
                    workflowRuns = workflowRuns,
                    workflowSteps = workflowSteps,
                    auditEvents = auditEvents,
                    cloudProviders = cloudProviders,
                    syncJobs = syncJobs,
                    unresolvedConflicts = unresolvedConflicts,
                    exportArtifacts = exportArtifacts,
                    passkeys = passkeys,
                    isImporting = isImporting,
                    isSearching = isSearching,
                    lastResearchWarning = lastResearchWarning,
                    isForensicRunning = isForensicRunning,
                    lastForensicSummary = lastForensicSummary
                )
            }
        }
    }
}

@Composable
private fun AppNavHost(
    activity: FragmentActivity,
    navController: androidx.navigation.NavHostController,
    viewModel: AskDubeViewModel,
    isExpandedWidth: Boolean,
    prefs: com.askdube.core.datastore.UserPreferences,
    telemetry: com.askdube.core.common.DeviceTelemetrySnapshot,
    keystoreStatus: com.askdube.core.security.KeystoreStatus,
    biometricCapability: com.askdube.core.security.BiometricCapability,
    inferenceStatus: com.askdube.core.ai.InferenceStatusSnapshot,
    matters: List<com.askdube.core.database.MatterEntity>,
    activeMatter: com.askdube.core.database.MatterEntity?,
    documents: List<com.askdube.core.database.DocumentEntity>,
    docVersions: List<com.askdube.core.database.DocumentVersionEntity>,
    conversations: List<com.askdube.core.database.ConversationEntity>,
    activeConversation: com.askdube.core.database.ConversationEntity?,
    activeMessages: List<com.askdube.core.database.ChatMessageEntity>,
    selectedChatMode: com.askdube.core.database.OperatingMode,
    selectedChatSourceIds: Set<String>,
    isGenerating: Boolean,
    drafts: List<com.askdube.core.database.DraftEntity>,
    researchRecords: List<com.askdube.core.database.ResearchRecordEntity>,
    workflowRuns: List<com.askdube.core.database.WorkflowRunEntity>,
    workflowSteps: List<com.askdube.core.database.WorkflowStepEntity>,
    auditEvents: List<com.askdube.core.database.AuditEventEntity>,
    cloudProviders: List<com.askdube.core.database.CloudProviderEntity>,
    syncJobs: List<com.askdube.core.database.SyncJobEntity>,
    unresolvedConflicts: List<com.askdube.core.database.SyncConflictEntity>,
    exportArtifacts: List<com.askdube.core.database.ExportArtifactEntity>,
    passkeys: List<com.askdube.core.database.PasskeyCredentialRefEntity>,
    isImporting: Boolean,
    isSearching: Boolean,
    lastResearchWarning: String?,
    isForensicRunning: Boolean,
    lastForensicSummary: com.askdube.core.forensics.ForensicAuditSummary?
) {
    NavHost(
        navController = navController,
        startDestination = AskDubeRoute.Home
    ) {
        composable<AskDubeRoute.Home> {
            HomeScreen(
                preferences = prefs,
                activeMatter = activeMatter,
                matters = matters,
                documents = documents,
                drafts = drafts,
                telemetry = telemetry,
                keystoreStatus = keystoreStatus,
                inferenceStatus = inferenceStatus,
                onSelectActiveMatter = viewModel::setActiveMatter,
                onOpenMatter = { id ->
                    viewModel.openMatterDetail(id)
                    navController.navigate(AskDubeRoute.MatterDetail(id))
                },
                onNavigateChat = { navController.navigate(AskDubeRoute.Chat) },
                onNavigateNewMatter = { navController.navigate(AskDubeRoute.Matters) },
                onNavigateLibrary = { navController.navigate(AskDubeRoute.Library) },
                onNavigateResearch = { navController.navigate(AskDubeRoute.Research) },
                onNavigateForensics = { navController.navigate(AskDubeRoute.Forensics) },
                onNavigateDrafting = { navController.navigate(AskDubeRoute.Drafting) },
                onNavigateSearch = { navController.navigate(AskDubeRoute.GlobalSearch) }
            )
        }

        composable<AskDubeRoute.Chat> {
            val matterDocs = remember(documents, activeMatter?.id) {
                if (activeMatter == null) documents else documents.filter { it.matterId == activeMatter.id }
            }
            ChatScreen(
                isExpandedWidth = isExpandedWidth,
                activeMatter = activeMatter,
                matters = matters,
                matterDocuments = matterDocs,
                conversations = conversations,
                activeConversation = activeConversation,
                messages = activeMessages,
                selectedMode = selectedChatMode,
                selectedSourceIds = selectedChatSourceIds,
                isGenerating = isGenerating,
                inferenceStatus = inferenceStatus,
                parseCitations = viewModel::parseCitations,
                onSelectMatter = viewModel::setActiveMatter,
                onSelectMode = viewModel::setOperatingMode,
                onToggleSource = viewModel::toggleChatSource,
                onClearSources = viewModel::clearChatSources,
                onSendMessage = viewModel::sendChatMessage,
                onStopGeneration = viewModel::stopGeneration,
                onNewConversation = viewModel::startNewConversation,
                onSelectConversation = viewModel::selectConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onNavigateImport = { navController.navigate(AskDubeRoute.Library) }
            )
        }

        composable<AskDubeRoute.Matters> {
            val detailMatter by viewModel.selectedMatterDetail.collectAsStateWithLifecycle()
            MattersListScreen(
                isExpandedWidth = isExpandedWidth,
                matters = matters,
                activeMatterId = activeMatter?.id,
                previewMatter = detailMatter ?: activeMatter,
                onSelectPreviewMatter = { viewModel.openMatterDetail(it) },
                onOpenMatter = { id ->
                    viewModel.openMatterDetail(id)
                    navController.navigate(AskDubeRoute.MatterDetail(id))
                },
                onCreateMatter = viewModel::createMatter
            )
        }

        composable<AskDubeRoute.MatterDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<AskDubeRoute.MatterDetail>()
            LaunchedEffect(route.matterId) {
                viewModel.openMatterDetail(route.matterId)
            }
            val detailMatter by viewModel.selectedMatterDetail.collectAsStateWithLifecycle()
            val detailParties by viewModel.detailParties.collectAsStateWithLifecycle()
            val detailDocs by viewModel.detailDocuments.collectAsStateWithLifecycle()
            val detailChrono by viewModel.detailChronology.collectAsStateWithLifecycle()
            val detailEvidence by viewModel.detailEvidence.collectAsStateWithLifecycle()
            val detailObligations by viewModel.detailObligations.collectAsStateWithLifecycle()
            val detailFinancials by viewModel.detailFinancials.collectAsStateWithLifecycle()
            val detailContradictions by viewModel.detailContradictions.collectAsStateWithLifecycle()
            val detailAuthorities by viewModel.detailAuthorities.collectAsStateWithLifecycle()
            val detailIssues by viewModel.detailIssues.collectAsStateWithLifecycle()
            val detailAdmissions by viewModel.detailAdmissions.collectAsStateWithLifecycle()
            val detailDrafts by viewModel.detailDrafts.collectAsStateWithLifecycle()
            val detailAudit by viewModel.detailAuditEvents.collectAsStateWithLifecycle()

            MatterDetailScreen(
                matter = detailMatter,
                parties = detailParties,
                documents = detailDocs,
                chronology = detailChrono,
                evidence = detailEvidence,
                obligations = detailObligations,
                financials = detailFinancials,
                contradictions = detailContradictions,
                authorities = detailAuthorities,
                issues = detailIssues,
                admissions = detailAdmissions,
                drafts = detailDrafts,
                auditEvents = detailAudit,
                onBack = { navController.popBackStack() },
                onSetActiveMatter = viewModel::setActiveMatter,
                onEditMatter = viewModel::editMatter,
                onArchiveMatter = { id -> viewModel.updateMatterStatus(id, MatterStatus.ARCHIVED) },
                onDeleteMatter = viewModel::deleteMatterCompletely,
                onRunAudit = { id, docIds ->
                    viewModel.runForensicAudit(id, "Matter Forensic Audit", docIds, true, true, true, true)
                },
                onAddParty = viewModel::addParty,
                onAddChronologyEvent = viewModel::addChronologyEvent,
                onUpdateChronologyReview = viewModel::updateChronologyReview,
                onUpdateContradictionReview = viewModel::updateContradictionReview,
                onAddFinancialEntry = viewModel::addFinancialEntry,
                onToggleFinancialReconciled = viewModel::toggleFinancialReconciled,
                onAddIssueElement = viewModel::addIssueElement,
                onToggleIssueStatus = viewModel::toggleIssueStatus,
                onAddLegalAuthority = viewModel::addLegalAuthority,
                onUpdateAdmissionReview = viewModel::updateAdmissionReview
            )
        }

        composable<AskDubeRoute.Library> {
            LibraryScreen(
                isExpandedWidth = isExpandedWidth,
                matters = matters,
                activeMatterId = activeMatter?.id,
                documents = documents,
                selectedDocVersions = docVersions,
                cloudProviders = cloudProviders,
                syncJobs = syncJobs,
                unresolvedConflicts = unresolvedConflicts,
                isImporting = isImporting,
                onSelectDocForDetail = viewModel::selectDocumentForDetail,
                onImportUris = viewModel::importDocuments,
                onImportPastedText = viewModel::importPastedText,
                onSaveOcrTranscription = viewModel::saveOcrTranscription,
                onTogglePinOffline = viewModel::toggleOfflinePin,
                onVerifyIntegrity = viewModel::verifyDocumentIntegrity,
                onQueueCloudUpload = viewModel::queueCloudUpload,
                onResolveSyncConflict = viewModel::resolveSyncConflict,
                onDeleteLocalCache = viewModel::deleteLocalDocumentCache,
                onDeleteRecord = viewModel::deleteDocumentRecord,
                onOpenCloudConnections = { navController.navigate(AskDubeRoute.CloudConnections) }
            )
        }

        composable<AskDubeRoute.More> {
            MoreScreen(
                onNavigateResearch = { navController.navigate(AskDubeRoute.Research) },
                onNavigateForensics = { navController.navigate(AskDubeRoute.Forensics) },
                onNavigateWorkflows = { navController.navigate(AskDubeRoute.Workflows) },
                onNavigateDrafting = { navController.navigate(AskDubeRoute.Drafting) },
                onNavigateReports = { navController.navigate(AskDubeRoute.Reports) },
                onNavigateCloud = { navController.navigate(AskDubeRoute.CloudConnections) },
                onNavigateModels = { navController.navigate(AskDubeRoute.ModelManagement) },
                onNavigateSettings = { navController.navigate(AskDubeRoute.Settings) },
                onNavigateHelp = { navController.navigate(AskDubeRoute.HelpAndDiagnostics) }
            )
        }

        composable<AskDubeRoute.GlobalSearch> {
            GlobalSearchScreen(
                matters = matters,
                documents = documents,
                conversations = conversations,
                drafts = drafts,
                researchRecords = researchRecords,
                onBack = { navController.popBackStack() },
                onOpenMatter = { id ->
                    viewModel.openMatterDetail(id)
                    navController.navigate(AskDubeRoute.MatterDetail(id))
                },
                onOpenChat = { convId ->
                    viewModel.selectConversation(convId)
                    navController.navigate(AskDubeRoute.Chat)
                }
            )
        }

        composable<AskDubeRoute.Research> {
            ResearchScreen(
                activeMatter = activeMatter,
                onlineResearchEnabled = prefs.onlineResearchEnabled,
                offlineOnlyMode = prefs.offlineOnlyMode,
                gatewayUrl = prefs.researchGatewayUrl,
                isSearching = isSearching,
                lastWarning = lastResearchWarning,
                records = researchRecords,
                onBack = { navController.popBackStack() },
                onInspectPrivacy = viewModel::inspectResearchPrivacy,
                onExecuteSearch = viewModel::runResearchSearch,
                onSaveToMatterAuthorities = viewModel::saveResearchRecordToMatterAuthorities,
                onGenerateDraftMemo = { rec ->
                    viewModel.createDraftFromResearchRecord(rec, activeMatter)
                    navController.navigate(AskDubeRoute.Drafting)
                },
                onDeleteRecord = viewModel::deleteResearchRecord
            )
        }

        composable<AskDubeRoute.Forensics> {
            ForensicsScreen(
                matters = matters,
                activeMatter = activeMatter,
                documents = documents,
                isRunning = isForensicRunning,
                lastSummary = lastForensicSummary,
                onBack = { navController.popBackStack() },
                onRunAudit = viewModel::runForensicAudit,
                onOpenMatterResults = { id ->
                    viewModel.openMatterDetail(id)
                    navController.navigate(AskDubeRoute.MatterDetail(id))
                }
            )
        }

        composable<AskDubeRoute.Drafting> {
            DraftingScreen(
                matters = matters,
                activeMatter = activeMatter,
                drafts = drafts,
                onBack = { navController.popBackStack() },
                onCreateFromTemplate = viewModel::createDraftFromTemplate,
                onSaveDraft = viewModel::updateDraftBody,
                onApproveDraft = viewModel::approveDraft,
                onDeleteDraft = viewModel::deleteDraft,
                onExportFormatted = { uri, title, body, fmt, m ->
                    viewModel.exportContentWithFormat(uri, title, body, fmt, m)
                }
            )
        }

        composable<AskDubeRoute.Workflows> {
            WorkflowsScreen(
                workflowRuns = workflowRuns,
                selectedWorkflowSteps = workflowSteps,
                onSelectWorkflowRun = viewModel::selectWorkflowRun,
                onBack = { navController.popBackStack() }
            )
        }

        composable<AskDubeRoute.Reports> {
            ReportsScreen(
                activeMatter = activeMatter,
                matters = matters,
                documents = documents,
                drafts = drafts,
                auditEvents = auditEvents,
                exportArtifacts = exportArtifacts,
                onBack = { navController.popBackStack() },
                onExportFormatted = { uri, title, body, fmt ->
                    viewModel.exportContentWithFormat(uri, title, body, fmt, activeMatter)
                }
            )
        }

        composable<AskDubeRoute.CloudConnections> {
            CloudConnectionsScreen(
                providers = cloudProviders,
                syncJobs = syncJobs,
                unresolvedConflicts = unresolvedConflicts,
                onBack = { navController.popBackStack() },
                onConfigureS3 = { provider, endpoint, region, bucket, accessKey, secretKey ->
                    runAfterCloudReauthentication(activity) {
                        viewModel.configureS3Full(provider, endpoint, region, bucket, accessKey, secretKey)
                    }
                },
                onVerifyS3 = { provider ->
                    runAfterCloudReauthentication(activity) {
                        viewModel.verifyS3Connection(provider)
                    }
                },
                onConfigureOAuth = viewModel::configureOAuthClientId,
                onDisconnect = { provider ->
                    runAfterCloudReauthentication(activity) {
                        viewModel.disconnectCloudProvider(provider)
                    }
                },
                onToggleWifiOnly = viewModel::toggleProviderWifiOnly,
                onResolveConflict = viewModel::resolveSyncConflict
            )
        }

        composable<AskDubeRoute.ModelManagement> {
            ModelManagementScreen(
                inferenceStatus = inferenceStatus,
                telemetry = telemetry,
                onBack = { navController.popBackStack() },
                onDownloadModel = viewModel::startModelDownload,
                onPauseDownload = viewModel::pauseModelDownload,
                onInitialiseModel = viewModel::initialiseLocalModel,
                onUnloadModel = viewModel::unloadLocalModel,
                onRemoveModel = viewModel::removeLocalModel
            )
        }

        composable<AskDubeRoute.Settings> {
            SettingsScreen(
                preferences = prefs,
                keystoreStatus = keystoreStatus,
                biometricCapability = biometricCapability,
                passkeys = passkeys,
                auditEvents = auditEvents,
                onBack = { navController.popBackStack() },
                onToggleBiometric = viewModel::setBiometricLockEnabled,
                onSelectLockTimeout = viewModel::setLockTimeoutMinutes,
                onRegisterPasskey = { viewModel.registerPasskey(activity) },
                onAuthenticatePasskey = { viewModel.authenticatePasskey(activity) },
                onToggleOnlineResearch = viewModel::setOnlineResearchEnabled,
                onToggleOfflineMode = viewModel::setOfflineOnlyMode,
                onUpdateGatewayUrl = viewModel::setResearchGatewayUrl,
                onSelectTheme = viewModel::setThemeMode,
                onToggleReducedMotion = viewModel::setReducedMotion,
                onToggleHaptics = viewModel::setHapticFeedback,
                onChangeFontScale = viewModel::setFontScaleMultiplier,
                onSelectPreferredExportFormat = viewModel::setPreferredExportFormat
            )
        }

        composable<AskDubeRoute.HelpAndDiagnostics> {
            HelpAndDiagnosticsScreen(
                telemetry = telemetry,
                keystoreStatus = keystoreStatus,
                inferenceStatus = inferenceStatus,
                onRefresh = viewModel::refreshSystemDiagnostics,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
