package com.askdube

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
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

class MainActivity : FragmentActivity() {
    private val viewModel: AskDubeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splashScreen.setKeepOnScreenCondition { !viewModel.isAppReady.value }

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
            val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
            val keystoreStatus by viewModel.keystoreStatus.collectAsStateWithLifecycle()
            val biometricCapability by viewModel.biometricCapability.collectAsStateWithLifecycle()
            val inferenceStatus by viewModel.inferenceStatus.collectAsStateWithLifecycle()

            var lockError by remember { mutableStateOf<String?>(null) }

            AskDubeTheme(themeMode = prefs.themeMode) {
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
                        AskDubeAppShell(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun AskDubeAppShell(viewModel: AskDubeViewModel) {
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
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val selectedChatMode by viewModel.selectedChatMode.collectAsStateWithLifecycle()
    val selectedChatSourceIds by viewModel.selectedChatSourceIds.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val researchRecords by viewModel.researchRecords.collectAsStateWithLifecycle()
    val workflowRuns by viewModel.workflowRuns.collectAsStateWithLifecycle()
    val auditEvents by viewModel.auditEvents.collectAsStateWithLifecycle()
    val cloudProviders by viewModel.cloudProviders.collectAsStateWithLifecycle()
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
                        navController = navController,
                        viewModel = viewModel,
                        prefs = prefs,
                        telemetry = telemetry,
                        keystoreStatus = keystoreStatus,
                        biometricCapability = biometricCapability,
                        inferenceStatus = inferenceStatus,
                        matters = matters,
                        activeMatter = activeMatter,
                        documents = documents,
                        conversations = conversations,
                        activeConversation = activeConversation,
                        activeMessages = activeMessages,
                        selectedChatMode = selectedChatMode,
                        selectedChatSourceIds = selectedChatSourceIds,
                        isGenerating = isGenerating,
                        drafts = drafts,
                        researchRecords = researchRecords,
                        workflowRuns = workflowRuns,
                        auditEvents = auditEvents,
                        cloudProviders = cloudProviders,
                        isImporting = isImporting,
                        isSearching = isSearching,
                        lastResearchWarning = lastResearchWarning,
                        isForensicRunning = isForensicRunning,
                        lastForensicSummary = lastForensicSummary
                    )
                }
            } else {
                AppNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    prefs = prefs,
                    telemetry = telemetry,
                    keystoreStatus = keystoreStatus,
                    biometricCapability = biometricCapability,
                    inferenceStatus = inferenceStatus,
                    matters = matters,
                    activeMatter = activeMatter,
                    documents = documents,
                    conversations = conversations,
                    activeConversation = activeConversation,
                    activeMessages = activeMessages,
                    selectedChatMode = selectedChatMode,
                    selectedChatSourceIds = selectedChatSourceIds,
                    isGenerating = isGenerating,
                    drafts = drafts,
                    researchRecords = researchRecords,
                    workflowRuns = workflowRuns,
                    auditEvents = auditEvents,
                    cloudProviders = cloudProviders,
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
    navController: androidx.navigation.NavHostController,
    viewModel: AskDubeViewModel,
    prefs: com.askdube.core.datastore.UserPreferences,
    telemetry: com.askdube.core.common.DeviceTelemetrySnapshot,
    keystoreStatus: com.askdube.core.security.KeystoreStatus,
    biometricCapability: com.askdube.core.security.BiometricCapability,
    inferenceStatus: com.askdube.core.ai.InferenceStatusSnapshot,
    matters: List<com.askdube.core.database.MatterEntity>,
    activeMatter: com.askdube.core.database.MatterEntity?,
    documents: List<com.askdube.core.database.DocumentEntity>,
    conversations: List<com.askdube.core.database.ConversationEntity>,
    activeConversation: com.askdube.core.database.ConversationEntity?,
    activeMessages: List<com.askdube.core.database.ChatMessageEntity>,
    selectedChatMode: com.askdube.core.database.OperatingMode,
    selectedChatSourceIds: Set<String>,
    isGenerating: Boolean,
    drafts: List<com.askdube.core.database.DraftEntity>,
    researchRecords: List<com.askdube.core.database.ResearchRecordEntity>,
    workflowRuns: List<com.askdube.core.database.WorkflowRunEntity>,
    auditEvents: List<com.askdube.core.database.AuditEventEntity>,
    cloudProviders: List<com.askdube.core.database.CloudProviderEntity>,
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
            MattersListScreen(
                matters = matters,
                activeMatterId = activeMatter?.id,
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
                drafts = detailDrafts,
                auditEvents = detailAudit,
                onBack = { navController.popBackStack() },
                onSetActiveMatter = viewModel::setActiveMatter,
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
                onToggleFinancialReconciled = viewModel::toggleFinancialReconciled
            )
        }

        composable<AskDubeRoute.Library> {
            LibraryScreen(
                matters = matters,
                activeMatterId = activeMatter?.id,
                documents = documents,
                isImporting = isImporting,
                onImportUris = viewModel::importDocuments,
                onImportPastedText = viewModel::importPastedText,
                onTogglePinOffline = viewModel::toggleOfflinePin,
                onVerifyIntegrity = viewModel::verifyDocumentIntegrity,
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
                isSearching = isSearching,
                lastWarning = lastResearchWarning,
                records = researchRecords,
                onBack = { navController.popBackStack() },
                onInspectPrivacy = viewModel::inspectResearchPrivacy,
                onExecuteSearch = viewModel::runResearchSearch,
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
                onExportDraft = viewModel::exportTextToUri
            )
        }

        composable<AskDubeRoute.Workflows> {
            WorkflowsScreen(
                workflowRuns = workflowRuns,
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
                onBack = { navController.popBackStack() },
                onExportReport = viewModel::exportTextToUri
            )
        }

        composable<AskDubeRoute.CloudConnections> {
            CloudConnectionsScreen(
                providers = cloudProviders,
                onBack = { navController.popBackStack() },
                onConfigureS3 = viewModel::configureS3Provider,
                onDisconnect = viewModel::disconnectCloudProvider,
                onToggleWifiOnly = viewModel::toggleProviderWifiOnly
            )
        }

        composable<AskDubeRoute.ModelManagement> {
            ModelManagementScreen(
                inferenceStatus = inferenceStatus,
                telemetry = telemetry,
                onBack = { navController.popBackStack() },
                onUnloadModel = viewModel::unloadLocalModel,
                onRemoveModel = viewModel::removeLocalModel
            )
        }

        composable<AskDubeRoute.Settings> {
            SettingsScreen(
                preferences = prefs,
                keystoreStatus = keystoreStatus,
                biometricCapability = biometricCapability,
                onBack = { navController.popBackStack() },
                onToggleBiometric = viewModel::setBiometricLockEnabled,
                onToggleOnlineResearch = viewModel::setOnlineResearchEnabled,
                onToggleOfflineMode = viewModel::setOfflineOnlyMode,
                onSelectTheme = viewModel::setThemeMode,
                onToggleReducedMotion = viewModel::setReducedMotion,
                onToggleHaptics = viewModel::setHapticFeedback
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
