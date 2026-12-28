package com.askdube

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.ai.InferenceStreamEvent
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetry
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AdmissionsDenialsEntity
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ChatMessageEntity
import com.askdube.core.database.ChronologyEventEntity
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.ContradictionEntity
import com.askdube.core.database.ConversationEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DocumentVersionEntity
import com.askdube.core.database.DraftApprovalStatus
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.EvidenceItemEntity
import com.askdube.core.database.ExportArtifactEntity
import com.askdube.core.database.FinancialEntryEntity
import com.askdube.core.database.IssueElementEntity
import com.askdube.core.database.LegalAuthorityEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.MatterPartyEntity
import com.askdube.core.database.MatterStatus
import com.askdube.core.database.MatterType
import com.askdube.core.database.ObligationEntity
import com.askdube.core.database.OperatingMode
import com.askdube.core.database.PasskeyCredentialRefEntity
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.core.database.ReviewDecisionStatus
import com.askdube.core.database.SyncConflictEntity
import com.askdube.core.database.SyncJobEntity
import com.askdube.core.database.SyncJobStatus
import com.askdube.core.database.WorkflowRunEntity
import com.askdube.core.database.WorkflowStepEntity
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.documents.MatterDeletionService
import com.askdube.core.datastore.ThemeMode
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.datastore.UserPreferences
import com.askdube.core.drafting.DraftQaAnalyzer
import com.askdube.core.drafting.ExportFormat
import com.askdube.core.drafting.LegalTemplateCatalog
import com.askdube.core.drafting.LegalTemplateDescriptor
import com.askdube.core.forensics.ForensicAuditSummary
import com.askdube.core.rag.VerifiedCitation
import com.askdube.core.research.PrivacyAuditReport
import com.askdube.core.research.ResearchSearchResponse
import com.askdube.core.security.BiometricCapability
import com.askdube.core.security.BiometricLockManager
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.security.KeystoreStatus
import com.askdube.core.security.PasskeyCredentialManager
import com.askdube.core.storage.S3CompatibleStorageProvider
import com.askdube.core.storage.S3ProviderConfig
import com.askdube.core.update.AppUpdateInstallOutcome
import com.askdube.core.update.AppUpdateManager
import com.askdube.core.update.AppUpdateManifest
import com.askdube.core.work.CloudSyncWorker
import com.askdube.core.work.DocumentIngestionWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class AskDubeViewModel @Inject constructor(application: Application) : AndroidViewModel(application) {
    private val app = application as AskDubeApplication
    private val db = app.database
    private val prefsRepo = app.preferencesRepository
    private val json = Json { ignoreUnknownKeys = true }

    private val networkAccessPolicy = NetworkAccessPolicy(prefsRepo)
    private val appUpdateManager = AppUpdateManager(app, BuildConfig.UPDATE_MANIFEST_URL, networkAccessPolicy)
    private val updatePreferences = app.getSharedPreferences(AppUpdateManager.UPDATE_PREFERENCES_NAME, Application.MODE_PRIVATE)
    private var updateCheckJob: Job? = null
    private val _availableUpdate = MutableStateFlow<AppUpdateManifest?>(null)
    val availableUpdate: StateFlow<AppUpdateManifest?> = _availableUpdate.asStateFlow()
    private val _isUpdateInstalling = MutableStateFlow(false)
    val isUpdateInstalling: StateFlow<Boolean> = _isUpdateInstalling.asStateFlow()

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences()
    )

    private val _isAppReady = MutableStateFlow(false)
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _deviceTelemetry = MutableStateFlow(DeviceTelemetry.inspect(app))
    val deviceTelemetry: StateFlow<DeviceTelemetrySnapshot> = _deviceTelemetry.asStateFlow()

    private val _keystoreStatus = MutableStateFlow(KeystoreCryptoManager.inspectStatus())
    val keystoreStatus: StateFlow<KeystoreStatus> = _keystoreStatus.asStateFlow()

    private val _biometricCapability = MutableStateFlow(BiometricLockManager.checkCapability(app))
    val biometricCapability: StateFlow<BiometricCapability> = _biometricCapability.asStateFlow()

    val inferenceStatus: StateFlow<InferenceStatusSnapshot> = app.inferenceManager.status

    val matters: StateFlow<List<MatterEntity>> = db.matterDao().observeAllMatters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeMatter: StateFlow<MatterEntity?> = combine(matters, preferences) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeMatterId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val documents: StateFlow<List<DocumentEntity>> = db.documentDao().observeAllDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedDocIdForVersions = MutableStateFlow<String?>(null)
    val selectedDocVersions: StateFlow<List<DocumentVersionEntity>> = _selectedDocIdForVersions.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.documentDao().observeDocumentVersions(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = db.chatDao().observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeConversation: StateFlow<ConversationEntity?> = _activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(null) else db.chatDao().observeConversation(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeMessages: StateFlow<List<ChatMessageEntity>> = _activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.chatDao().observeMessages(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()
    private var generationJob: Job? = null

    val drafts: StateFlow<List<DraftEntity>> = db.draftingAndResearchDao().observeAllDrafts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val researchRecords: StateFlow<List<ResearchRecordEntity>> = db.draftingAndResearchDao().observeAllResearch()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workflowRuns: StateFlow<List<WorkflowRunEntity>> = db.draftingAndResearchDao().observeWorkflowRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedWorkflowRunId = MutableStateFlow<String?>(null)
    val selectedWorkflowSteps: StateFlow<List<WorkflowStepEntity>> = _selectedWorkflowRunId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.draftingAndResearchDao().observeWorkflowSteps(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditEvents: StateFlow<List<AuditEventEntity>> = db.draftingAndResearchDao().observeAuditEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cloudProviders: StateFlow<List<CloudProviderEntity>> = db.draftingAndResearchDao().observeCloudProviders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncJobs: StateFlow<List<SyncJobEntity>> = db.draftingAndResearchDao().observeSyncJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unresolvedConflicts: StateFlow<List<SyncConflictEntity>> = db.draftingAndResearchDao().observeUnresolvedConflicts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exportArtifacts: StateFlow<List<ExportArtifactEntity>> = db.draftingAndResearchDao().observeExportArtifacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val passkeys: StateFlow<List<PasskeyCredentialRefEntity>> = db.draftingAndResearchDao().observePasskeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedMatterIdForDetail = MutableStateFlow<String?>(null)
    val selectedMatterDetail: StateFlow<MatterEntity?> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(null) else db.matterDao().observeMatter(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val detailParties: StateFlow<List<MatterPartyEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.matterDao().observeParties(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailDocuments: StateFlow<List<DocumentEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.documentDao().observeDocumentsForMatter(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailChronology: StateFlow<List<ChronologyEventEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeChronology(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailEvidence: StateFlow<List<EvidenceItemEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeEvidence(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailObligations: StateFlow<List<ObligationEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeObligations(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailFinancials: StateFlow<List<FinancialEntryEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeFinancials(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailContradictions: StateFlow<List<ContradictionEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeContradictions(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailAuthorities: StateFlow<List<LegalAuthorityEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeAuthoritiesForMatter(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailIssues: StateFlow<List<IssueElementEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeIssueElements(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailAdmissions: StateFlow<List<AdmissionsDenialsEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.forensicDao().observeAdmissionsDenials(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailDrafts: StateFlow<List<DraftEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.draftingAndResearchDao().observeDraftsForMatter(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailAuditEvents: StateFlow<List<AuditEventEntity>> = _selectedMatterIdForDetail.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.draftingAndResearchDao().observeAuditEventsForMatter(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedChatMode = MutableStateFlow(OperatingMode.GENERAL_MATTER_ANALYSIS)
    val selectedChatMode: StateFlow<OperatingMode> = _selectedChatMode.asStateFlow()

    private val _selectedChatSourceIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedChatSourceIds: StateFlow<Set<String>> = _selectedChatSourceIds.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>()
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _isImportInProgress = MutableStateFlow(false)
    val isImportInProgress: StateFlow<Boolean> = _isImportInProgress.asStateFlow()

    private val _isResearchSearching = MutableStateFlow(false)
    val isResearchSearching: StateFlow<Boolean> = _isResearchSearching.asStateFlow()

    private val _lastResearchWarning = MutableStateFlow<String?>(null)
    val lastResearchWarning: StateFlow<String?> = _lastResearchWarning.asStateFlow()

    private val _isForensicRunning = MutableStateFlow(false)
    val isForensicRunning: StateFlow<Boolean> = _isForensicRunning.asStateFlow()

    private val _lastForensicSummary = MutableStateFlow<ForensicAuditSummary?>(null)
    val lastForensicSummary: StateFlow<ForensicAuditSummary?> = _lastForensicSummary.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                if (!_isAppReady.value) {
                    _isLocked.value = prefs.onboardingCompleted && prefs.biometricLockEnabled
                    _isAppReady.value = true
                }
            }
        }
    }

    fun onAppBackgrounded() {
        viewModelScope.launch {
            prefsRepo.setLastBackgroundedAtMs(DateTimeUtils.nowMillis())
        }
    }

    fun onAppForegrounded() {
        val prefs = preferences.value
        if (prefs.onboardingCompleted && prefs.biometricLockEnabled && prefs.lastBackgroundedAtMs > 0L) {
            val elapsedMs = DateTimeUtils.nowMillis() - prefs.lastBackgroundedAtMs
            val timeoutMs = prefs.lockTimeoutMinutes.toLong() * 60_000L
            if (elapsedMs >= timeoutMs) {
                _isLocked.value = true
            }
        }
        if (prefs.onboardingCompleted) checkForAppUpdate()
    }

    fun checkForAppUpdate() {
        if (BuildConfig.UPDATE_MANIFEST_URL.isBlank() || updateCheckJob?.isActive == true) return
        updateCheckJob = viewModelScope.launch {
            runCatching { appUpdateManager.checkForUpdate() }
                .onSuccess { update ->
                    if (update != null) {
                        val dismissedVersion = updatePreferences.getInt(AppUpdateManager.DISMISSED_VERSION_CODE_KEY, 0)
                        if (update.versionCode > dismissedVersion) {
                            _availableUpdate.value = update
                        }
                    }
                }
        }
    }

    fun dismissAppUpdate() {
        _availableUpdate.value?.let { update ->
            updatePreferences.edit().putInt(AppUpdateManager.DISMISSED_VERSION_CODE_KEY, update.versionCode).apply()
        }
        _availableUpdate.value = null
    }

    fun installAppUpdate() {
        _availableUpdate.value?.let(::performUpdateInstall)
    }

    fun installLatestUpdate(expectedVersionCode: Int? = null) {
        if (_isUpdateInstalling.value) return
        viewModelScope.launch {
            val update = runCatching { appUpdateManager.checkForUpdate() }.getOrNull()
            if (update == null || (expectedVersionCode != null && update.versionCode < expectedVersionCode)) {
                _snackbarMessages.emit("That AskDube update is no longer available. Check for the latest version again.")
                return@launch
            }
            _availableUpdate.value = update
            performUpdateInstall(update)
        }
    }

    private fun performUpdateInstall(update: AppUpdateManifest) {
        if (_isUpdateInstalling.value) return
        viewModelScope.launch {
            _isUpdateInstalling.value = true
            try {
                appUpdateManager.downloadAndLaunchInstaller(update)
                    .onSuccess { outcome ->
                        when (outcome) {
                            AppUpdateInstallOutcome.INSTALLER_LAUNCHED ->
                                _snackbarMessages.emit("APK downloaded and verified. Complete the update in Android's installer.")
                            AppUpdateInstallOutcome.INSTALL_PERMISSION_REQUIRED ->
                                _snackbarMessages.emit("Allow AskDube to install updates in Android settings, then tap Update now again.")
                        }
                    }
                    .onFailure { error ->
                        _snackbarMessages.emit("Update blocked: ${error.message ?: "download or verification failed"}.")
                    }
            } finally {
                _isUpdateInstalling.value = false
            }
        }
    }

    fun refreshSystemDiagnostics() {
        _deviceTelemetry.value = DeviceTelemetry.inspect(app)
        _keystoreStatus.value = KeystoreCryptoManager.inspectStatus()
        _biometricCapability.value = BiometricLockManager.checkCapability(app)
        app.inferenceManager.refreshStatus()
    }

    fun unlockApp() {
        _isLocked.value = false
        viewModelScope.launch {
            prefsRepo.setLastBackgroundedAtMs(0L)
            logAudit(null, "APP_UNLOCKED", "Local workspace unlocked via device security prompt")
        }
    }

    fun completeOnboarding(practitionerName: String) {
        viewModelScope.launch {
            prefsRepo.setPractitionerName(practitionerName)
            prefsRepo.setOnboardingCompleted(true)
            _keystoreStatus.value = KeystoreCryptoManager.ensureMasterKey()
            logAudit(null, "ONBOARDING_COMPLETED", "Local workspace initialised")
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBiometricLockEnabled(enabled)
            logAudit(null, "SECURITY_SETTING_CHANGED", "Biometric/device lock set to $enabled")
            emitMessage(if (enabled) "Local app lock enabled." else "Local app lock disabled.")
        }
    }

    fun setLockTimeoutMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setLockTimeoutMinutes(minutes)
            emitMessage("Auto-lock timeout set to $minutes minute(s).")
        }
    }

    fun setResearchGatewayUrl(url: String) {
        viewModelScope.launch {
            prefsRepo.setResearchGatewayUrl(url)
            logAudit(null, "GATEWAY_URL_UPDATED", "Research gateway URL updated")
            emitMessage(if (url.isBlank()) "Research gateway cleared." else "Research gateway URL saved.")
        }
    }

    fun setFontScaleMultiplier(scale: Float) {
        viewModelScope.launch { prefsRepo.setFontScaleMultiplier(scale) }
    }

    fun setPreferredExportFormat(format: ExportFormat) {
        viewModelScope.launch {
            prefsRepo.setPreferredExportFormat(format.name)
            emitMessage("Default export format: ${format.displayName}")
        }
    }

    fun setRecoveryConfigured(configured: Boolean) {
        viewModelScope.launch {
            prefsRepo.setRecoveryConfigured(configured)
            logAudit(null, "RECOVERY_UPDATED", "Recovery acknowledgment state updated: $configured")
        }
    }

    fun setOnlineResearchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setOnlineResearchEnabled(enabled)
            logAudit(null, "RESEARCH_SETTING_CHANGED", "Online legal research enabled=$enabled")
        }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setOfflineOnlyMode(enabled)
            emitMessage(if (enabled) "Offline mode active — network requests blocked." else "Offline-only mode turned off.")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setReducedMotion(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticFeedbackEnabled(enabled) }
    }

    fun registerPasskey(activity: Activity) {
        val gateway = preferences.value.researchGatewayUrl
        val displayName = preferences.value.practitionerName
        viewModelScope.launch {
            val outcome = PasskeyCredentialManager.registerPasskey(activity, gateway, displayName, networkAccessPolicy)
            outcome.onSuccess { res ->
                db.draftingAndResearchDao().upsertPasskeyRef(
                    PasskeyCredentialRefEntity(
                        credentialId = res.credentialId,
                        rpId = res.rpId,
                        displayName = displayName,
                        registeredAt = DateTimeUtils.nowMillis()
                    )
                )
                logAudit(null, "PASSKEY_REGISTERED", "Registered passkey for RP '${res.rpId}'")
                emitMessage("Passkey registered with ${res.rpId}.")
            }.onFailure { err ->
                emitMessage(err.message ?: "Passkey registration failed.")
            }
        }
    }

    fun authenticatePasskey(activity: Activity) {
        val gateway = preferences.value.researchGatewayUrl
        viewModelScope.launch {
            val res = PasskeyCredentialManager.authenticateWithPasskey(activity, gateway, networkAccessPolicy)
            res.onSuccess { credId ->
                logAudit(null, "PASSKEY_VERIFIED", "Verified passkey assertion ($credId)")
                emitMessage("Passkey verified ($credId).")
            }.onFailure { err ->
                emitMessage(err.message ?: "Passkey authentication failed.")
            }
        }
    }

    // --- Matters ---
    fun setActiveMatter(matterId: String?) {
        viewModelScope.launch {
            prefsRepo.setActiveMatterId(matterId)
            _selectedChatSourceIds.value = emptySet()
            _selectedMatterIdForDetail.value = matterId
        }
    }

    fun openMatterDetail(matterId: String) {
        _selectedMatterIdForDetail.value = matterId
    }

    fun selectDocumentForDetail(docId: String?) {
        _selectedDocIdForVersions.value = docId
    }

    fun selectWorkflowRun(runId: String?) {
        _selectedWorkflowRunId.value = runId
    }

    fun createMatter(
        name: String,
        reference: String,
        type: MatterType,
        jurisdiction: String,
        courtOrForum: String,
        caseNumber: String,
        proceduralStage: String,
        description: String,
        instructions: String,
        confidentiality: ConfidentialityClass
    ) {
        viewModelScope.launch {
            val now = DateTimeUtils.nowMillis()
            val id = IdGenerator.newId()
            val matter = MatterEntity(
                id = id,
                name = name.trim(),
                reference = reference.trim().ifEmpty { "MAT-${now % 10000}" },
                type = type.name,
                jurisdiction = jurisdiction.trim().ifEmpty { "Republic of South Africa" },
                courtOrForum = courtOrForum.trim(),
                caseNumber = caseNumber.trim(),
                proceduralStage = proceduralStage.trim(),
                description = description.trim(),
                instructions = instructions.trim(),
                confidentiality = confidentiality.name,
                responsiblePractitioner = preferences.value.practitionerName,
                status = MatterStatus.ACTIVE.name,
                createdAt = now,
                updatedAt = now
            )
            db.matterDao().upsertMatter(matter)
            prefsRepo.setActiveMatterId(id)
            _selectedMatterIdForDetail.value = id
            logAudit(id, "MATTER_CREATED", "Created matter '${matter.name}' (${matter.reference})")
            emitMessage("Matter '${matter.name}' created.")
        }
    }

    fun editMatter(
        matter: MatterEntity,
        name: String,
        reference: String,
        courtOrForum: String,
        caseNumber: String,
        proceduralStage: String,
        description: String,
        instructions: String,
        confidentiality: ConfidentialityClass
    ) {
        viewModelScope.launch {
            val updated = matter.copy(
                name = name.trim().ifEmpty { matter.name },
                reference = reference.trim().ifEmpty { matter.reference },
                courtOrForum = courtOrForum.trim(),
                caseNumber = caseNumber.trim(),
                proceduralStage = proceduralStage.trim(),
                description = description.trim(),
                instructions = instructions.trim(),
                confidentiality = confidentiality.name,
                updatedAt = DateTimeUtils.nowMillis()
            )
            db.matterDao().upsertMatter(updated)
            logAudit(matter.id, "MATTER_UPDATED", "Updated metadata for '${updated.name}'")
            emitMessage("Matter updated.")
        }
    }

    fun updateMatterStatus(matterId: String, status: MatterStatus) {
        viewModelScope.launch {
            db.matterDao().updateMatterStatus(matterId, status.name, DateTimeUtils.nowMillis())
            logAudit(matterId, "MATTER_STATUS_CHANGED", "Matter status changed to ${status.name}")
            emitMessage("Matter marked ${status.name.lowercase()}.")
        }
    }

    fun deleteMatterCompletely(matterId: String) {
        viewModelScope.launch {
            try {
                val outcome = MatterDeletionService(db, EncryptedDocumentStorage(app))
                    .deleteMatter(matterId, preferences.value.practitionerName)

                if (preferences.value.activeMatterId == matterId) {
                    prefsRepo.setActiveMatterId(null)
                }
                if (_selectedMatterIdForDetail.value == matterId) {
                    _selectedMatterIdForDetail.value = null
                }

                if (outcome.encryptedFileCleanupComplete) {
                    emitMessage(
                        "Matter records and ${outcome.documentsRemoved} local document record(s) were deleted. " +
                            "App-managed encrypted originals were removed. SAF exports and remote copies are not covered."
                    )
                } else {
                    emitMessage(
                        "Matter records were removed, but encrypted-file cleanup could not be verified. " +
                            "Deletion is not complete; AskDube will retry orphan cleanup during the next startup."
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                emitMessage(
                    "Matter deletion failed before completion. No successful deletion is being reported. " +
                        "Resolve the storage or database issue and retry."
                )
            }
        }
    }

    fun addParty(matterId: String, name: String, partyType: String, role: String, relationshipNote: String) {
        viewModelScope.launch {
            db.matterDao().upsertParty(
                MatterPartyEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    name = name.trim(),
                    partyType = partyType.trim().ifEmpty { "Individual / Entity" },
                    role = role.trim(),
                    relationshipNote = relationshipNote.trim(),
                    createdAt = DateTimeUtils.nowMillis()
                )
            )
            logAudit(matterId, "PARTY_ADDED", "Added party '$name' ($role)")
            emitMessage("Party added.")
        }
    }

    fun addIssueElement(matterId: String, issueTitle: String, legalStandard: String, onusParty: String, gapNote: String) {
        viewModelScope.launch {
            db.forensicDao().upsertIssueElement(
                IssueElementEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    issueTitle = issueTitle.trim(),
                    legalStandard = legalStandard.trim(),
                    onusParty = onusParty.trim(),
                    status = "Open",
                    evidentialGapNote = gapNote.trim(),
                    createdAt = DateTimeUtils.nowMillis()
                )
            )
            logAudit(matterId, "ISSUE_ADDED", "Added issue/element '$issueTitle'")
            emitMessage("Issue element saved.")
        }
    }

    fun toggleIssueStatus(issue: IssueElementEntity) {
        viewModelScope.launch {
            val next = if (issue.status == "Open") "Supported" else if (issue.status == "Supported") "Gapped" else "Open"
            db.forensicDao().upsertIssueElement(issue.copy(status = next))
        }
    }

    fun addLegalAuthority(matterId: String, title: String, authorityType: String, citationNo: String, court: String, summary: String) {
        viewModelScope.launch {
            db.forensicDao().upsertLegalAuthority(
                LegalAuthorityEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    citationTitle = title.trim(),
                    authorityType = authorityType,
                    neutralCitationOrActNo = citationNo.trim(),
                    courtOrIssuer = court.trim(),
                    ratioOrRuleSummary = summary.trim(),
                    currencyStatus = "Currency/status not independently verified.",
                    checkedAt = DateTimeUtils.nowMillis()
                )
            )
            logAudit(matterId, "AUTHORITY_ADDED", "Added authority '$title'")
            emitMessage("Authority saved to Matter Register.")
        }
    }

    fun updateAdmissionReview(item: AdmissionsDenialsEntity, status: ReviewDecisionStatus) {
        viewModelScope.launch {
            db.forensicDao().upsertAdmissionDenial(item.copy(reviewStatus = status.name))
        }
    }

    // --- Documents & Ingestion ---
    fun importDocuments(uris: List<Uri>, matterId: String?, confidentiality: ConfidentialityClass, pinOffline: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportInProgress.value = true
            var successCount = 0
            var failCount = 0
            try {
                val workIds = mutableListOf<java.util.UUID>()
                for (uri in uris) {
                    val permission = runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    if (permission.isFailure) {
                        failCount++
                        continue
                    }
                    workIds += DocumentIngestionWorker.enqueue(
                        context = app,
                        uri = uri,
                        matterId = matterId,
                        confidentiality = confidentiality,
                        pinOffline = pinOffline
                    )
                }

                val workManager = WorkManager.getInstance(app)
                for (workId in workIds) {
                    val info = workManager.getWorkInfoByIdFlow(workId).first { it?.state?.isFinished == true }
                    if (info?.state == androidx.work.WorkInfo.State.SUCCEEDED) successCount++ else failCount++
                }
            } finally {
                _isImportInProgress.value = false
            }
            emitMessage(
                when {
                    failCount == 0 && successCount > 0 -> "Imported $successCount document(s) into the encrypted local vault."
                    successCount == 0 -> "Import failed for $failCount file(s). Re-select files if the system document permission was unavailable."
                    else -> "Imported $successCount file(s); $failCount failed."
                }
            )
        }
    }

    fun importPastedText(title: String, body: String, matterId: String?, confidentiality: ConfidentialityClass, pinOffline: Boolean) {
        viewModelScope.launch {
            _isImportInProgress.value = true
            val res = app.documentIngestionService.importPastedText(title, body, matterId, confidentiality, pinOffline)
            _isImportInProgress.value = false
            res.onSuccess {
                emitMessage("Saved '${it.document.title}' (${it.chunkCount} indexed chunks).")
            }.onFailure {
                emitMessage(it.message ?: "Failed to save text.")
            }
        }
    }

    fun saveOcrTranscription(doc: DocumentEntity, transcribedText: String) {
        viewModelScope.launch {
            val res = app.documentIngestionService.savePractitionerTranscription(doc, transcribedText)
            res.onSuccess {
                emitMessage("Indexed transcription for '${it.fileName}' (${it.chunkCount} chunks).")
            }.onFailure {
                emitMessage(it.message ?: "Failed to save transcription.")
            }
        }
    }

    fun toggleOfflinePin(doc: DocumentEntity) {
        viewModelScope.launch {
            val nextPinned = !doc.pinnedOffline
            val nextState = when {
                nextPinned -> DocumentState.PINNED_OFFLINE.name
                doc.chunkCount > 0 -> DocumentState.INDEXED.name
                else -> DocumentState.CACHED.name
            }
            db.documentDao().upsertDocument(
                doc.copy(
                    pinnedOffline = nextPinned,
                    state = nextState,
                    updatedAt = DateTimeUtils.nowMillis()
                )
            )
            emitMessage(if (nextPinned) "Pinned offline." else "Offline pin removed.")
        }
    }

    fun verifyDocumentIntegrity(doc: DocumentEntity) {
        viewModelScope.launch {
            val (_, message) = app.documentIngestionService.verifyIntegrity(doc)
            emitMessage(message)
        }
    }

    fun deleteLocalDocumentCache(doc: DocumentEntity) {
        viewModelScope.launch {
            app.documentIngestionService.deleteLocalCacheOnly(doc)
            emitMessage("Deleted local cached copy of ${doc.fileName}.")
        }
    }

    fun deleteDocumentRecord(doc: DocumentEntity) {
        viewModelScope.launch {
            if (doc.localFilePath.isNotBlank()) File(doc.localFilePath).delete()
            db.documentDao().deleteChunksForDocument(doc.id)
            db.documentDao().deleteDocumentById(doc.id)
            _selectedChatSourceIds.value = _selectedChatSourceIds.value - doc.id
            logAudit(doc.matterId, "DOCUMENT_REMOVED", "Deleted document record '${doc.fileName}' from local library")
            emitMessage("Document removed from Library.")
        }
    }

    fun queueCloudUpload(doc: DocumentEntity, provider: CloudProviderEntity) {
        viewModelScope.launch {
            emitMessage(
                "Cloud backup for '${doc.fileName}' to ${provider.displayName} is disabled until local vault encryption and portable recovery are complete and verified."
            )
        }
    }

    fun resolveSyncConflict(conflict: SyncConflictEntity, strategy: String) {
        viewModelScope.launch {
            val doc = db.documentDao().getDocumentById(conflict.documentId)
            val now = DateTimeUtils.nowMillis()
            when (strategy) {
                "KEEP_BOTH" -> {
                    if (doc != null) {
                        db.documentDao().upsertDocumentVersion(
                            DocumentVersionEntity(
                                id = IdGenerator.newId(),
                                documentId = doc.id,
                                matterId = doc.matterId,
                                versionNumber = doc.versionNumber + 1,
                                sha256Hash = conflict.remoteHashOrEtag,
                                sizeBytes = doc.sizeBytes,
                                providerSource = conflict.providerId,
                                providerRevisionId = conflict.remoteHashOrEtag,
                                note = "Remote conflict version preserved (${conflict.remoteModifiedLabel})",
                                createdAt = now
                            )
                        )
                        db.documentDao().upsertDocument(doc.copy(state = DocumentState.INDEXED.name, updatedAt = now))
                    }
                    db.draftingAndResearchDao().upsertSyncConflict(conflict.copy(resolutionStatus = "RESOLVED_KEPT_BOTH"))
                }
                "KEEP_LOCAL" -> {
                    if (doc != null) {
                        db.documentDao().upsertDocument(doc.copy(state = DocumentState.INDEXED.name, updatedAt = now))
                    }
                    db.draftingAndResearchDao().upsertSyncConflict(conflict.copy(resolutionStatus = "RESOLVED_KEPT_LOCAL"))
                }
                else -> {
                    db.draftingAndResearchDao().upsertSyncConflict(conflict.copy(resolutionStatus = "RESOLVED_KEPT_REMOTE"))
                }
            }
            logAudit(conflict.matterId, "SYNC_CONFLICT_RESOLVED", "Resolved sync conflict on '${conflict.fileName}' ($strategy)")
            emitMessage("Conflict resolved ($strategy); both version hashes recorded.")
        }
    }

    // --- Chat ---
    fun setOperatingMode(mode: OperatingMode) {
        _selectedChatMode.value = mode
        viewModelScope.launch {
            activeConversation.value?.let { conv ->
                db.chatDao().upsertConversation(conv.copy(operatingMode = mode.name, updatedAt = DateTimeUtils.nowMillis()))
            }
        }
    }

    fun toggleChatSource(documentId: String) {
        val current = _selectedChatSourceIds.value
        _selectedChatSourceIds.value = if (documentId in current) current - documentId else current + documentId
    }

    fun clearChatSources() {
        _selectedChatSourceIds.value = emptySet()
    }

    fun startNewConversation() {
        _activeConversationId.value = null
    }

    fun selectConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        viewModelScope.launch {
            val conv = conversations.value.firstOrNull { it.id == conversationId }
            if (conv != null) {
                runCatching { OperatingMode.valueOf(conv.operatingMode) }.getOrNull()?.let {
                    _selectedChatMode.value = it
                }
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            db.chatDao().deleteMessagesForConversation(conversationId)
            db.chatDao().deleteConversationById(conversationId)
            if (_activeConversationId.value == conversationId) _activeConversationId.value = null
            emitMessage("Conversation deleted.")
        }
    }

    fun sendChatMessage(promptText: String) {
        val cleanPrompt = promptText.trim()
        if (cleanPrompt.isEmpty() || _isGenerating.value) return

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            val now = DateTimeUtils.nowMillis()
            val matter = activeMatter.value
            val mode = _selectedChatMode.value

            val convId = _activeConversationId.value ?: IdGenerator.newId().also { newId ->
                db.chatDao().upsertConversation(
                    ConversationEntity(
                        id = newId,
                        matterId = matter?.id,
                        title = cleanPrompt.take(48),
                        operatingMode = mode.name,
                        selectedDocumentIdsJson = json.encodeToString(_selectedChatSourceIds.value.toList()),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                _activeConversationId.value = newId
            }

            db.chatDao().upsertMessage(
                ChatMessageEntity(
                    id = IdGenerator.newId(),
                    conversationId = convId,
                    isUser = true,
                    content = cleanPrompt,
                    executionLabel = "User Query",
                    createdAt = now
                )
            )

            val prefs = preferences.value
            val telemetry = DeviceTelemetry.inspect(app)
            _deviceTelemetry.value = telemetry

            try {
                app.inferenceManager.executeLocalAnalysis(
                    prompt = cleanPrompt,
                    mode = mode,
                    activeMatter = matter,
                    selectedDocumentIds = _selectedChatSourceIds.value,
                    onlineResearchEnabled = prefs.onlineResearchEnabled && !prefs.offlineOnlyMode,
                    networkAvailable = telemetry.isNetworkAvailable && !prefs.offlineOnlyMode
                ).collect { event ->
                    when (event) {
                        is InferenceStreamEvent.PartialText -> Unit
                        is InferenceStreamEvent.Completed -> {
                            val citationsJson = json.encodeToString(event.citations)
                            db.chatDao().upsertMessage(
                                ChatMessageEntity(
                                    id = IdGenerator.newId(),
                                    conversationId = convId,
                                    isUser = false,
                                    content = event.finalText,
                                    executionLabel = event.executionLabel,
                                    citationsJson = citationsJson,
                                    createdAt = DateTimeUtils.nowMillis()
                                )
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emitMessage(
                    "Local analysis was not produced because required verified prompt assets or a local inference component are unavailable. No answer was generated."
                )
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        _isGenerating.value = false
        emitMessageFromCoroutine("Generation stopped.")
    }

    fun parseCitations(citationsJson: String): List<VerifiedCitation> {
        return runCatching { json.decodeFromString<List<VerifiedCitation>>(citationsJson) }
            .getOrDefault(emptyList())
    }

    // --- Forensics ---
    fun runForensicAudit(
        matterId: String,
        auditName: String,
        documentIds: Set<String>,
        includeChronology: Boolean,
        includeFinancials: Boolean,
        includeObligations: Boolean,
        includeContradictions: Boolean
    ) {
        viewModelScope.launch {
            _isForensicRunning.value = true
            _selectedMatterIdForDetail.value = matterId
            val summary = app.forensicAuditEngine.runDeterministicAudit(
                matterId = matterId,
                auditName = auditName,
                selectedDocumentIds = documentIds,
                includeChronology = includeChronology,
                includeFinancials = includeFinancials,
                includeObligations = includeObligations,
                includeContradictions = includeContradictions
            )
            _lastForensicSummary.value = summary
            _selectedWorkflowRunId.value = summary.workflowRunId
            _isForensicRunning.value = false
            emitMessage("Audit complete: ${summary.chronologyEventsAdded} dates, ${summary.admissionsAdded} admissions, ${summary.financialEntriesAdded} ZAR items.")
        }
    }

    fun addChronologyEvent(
        matterId: String,
        dateLabel: String,
        isApproximate: Boolean,
        description: String,
        party: String,
        sourceTitle: String,
        locator: String
    ) {
        viewModelScope.launch {
            val now = DateTimeUtils.nowMillis()
            db.forensicDao().upsertChronologyEvent(
                ChronologyEventEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    dateLabel = dateLabel.trim(),
                    isApproximateDate = isApproximate,
                    sortTimestamp = now,
                    eventDescription = description.trim(),
                    partyInvolved = party.trim(),
                    sourceDocumentTitle = sourceTitle.trim(),
                    sourceLocator = locator.trim(),
                    reviewStatus = ReviewDecisionStatus.REVIEWED.name,
                    createdAt = now
                )
            )
            emitMessage("Chronology event saved.")
        }
    }

    fun updateChronologyReview(event: ChronologyEventEntity, status: ReviewDecisionStatus) {
        viewModelScope.launch {
            db.forensicDao().upsertChronologyEvent(event.copy(reviewStatus = status.name))
        }
    }

    fun updateContradictionReview(item: ContradictionEntity, status: ReviewDecisionStatus) {
        viewModelScope.launch {
            db.forensicDao().upsertContradiction(item.copy(reviewStatus = status.name))
        }
    }

    fun addFinancialEntry(
        matterId: String,
        dateLabel: String,
        description: String,
        amountRandText: String,
        isDebit: Boolean,
        vatIncluded: Boolean,
        sourceTitle: String
    ) {
        viewModelScope.launch {
            val cents = runCatching {
                BigDecimal(amountRandText.trim().replace(",", "")).multiply(BigDecimal(100)).toLong()
            }.getOrNull()
            if (cents == null || cents <= 0L) {
                emitMessage("Enter a valid positive ZAR amount.")
                return@launch
            }
            db.forensicDao().upsertFinancial(
                FinancialEntryEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    dateLabel = dateLabel.trim().ifEmpty { "Undated" },
                    description = description.trim(),
                    amountCents = cents,
                    currency = "ZAR",
                    isDebit = isDebit,
                    vatIncluded = vatIncluded,
                    reconciliationStatus = "Unmatched",
                    sourceDocumentTitle = sourceTitle.trim(),
                    createdAt = DateTimeUtils.nowMillis()
                )
            )
            emitMessage("Financial entry added.")
        }
    }

    fun toggleFinancialReconciled(entry: FinancialEntryEntity) {
        viewModelScope.launch {
            val next = if (entry.reconciliationStatus == "Matched") "Unmatched" else "Matched"
            db.forensicDao().upsertFinancial(entry.copy(reconciliationStatus = next))
        }
    }

    // --- Drafting & Multi-Format Export ---
    fun createDraftFromTemplate(template: LegalTemplateDescriptor, matter: MatterEntity?, customTitle: String) {
        viewModelScope.launch {
            val now = DateTimeUtils.nowMillis()
            val body = LegalTemplateCatalog.instantiate(template, matter)
            val draft = DraftEntity(
                id = IdGenerator.newId(),
                matterId = matter?.id,
                title = customTitle.trim().ifEmpty { template.title },
                documentType = template.title,
                forumOrCourt = matter?.courtOrForum ?: "",
                caseNumber = matter?.caseNumber ?: "",
                bodyMarkdown = body,
                approvalStatus = DraftApprovalStatus.DRAFT.name,
                createdAt = now,
                updatedAt = now
            )
            db.draftingAndResearchDao().upsertDraft(draft)
            logAudit(matter?.id, "DRAFT_CREATED", "Created draft '${draft.title}'")
            emitMessage("Draft '${draft.title}' created.")
        }
    }

    fun createDraftFromResearchRecord(record: ResearchRecordEntity, matter: MatterEntity?) {
        viewModelScope.launch {
            val now = DateTimeUtils.nowMillis()
            val body = """
                # LEGAL RESEARCH MEMORANDUM — ${record.title}
                **Status:** DRAFT — NOT APPROVED FOR RELIANCE OR DELIVERY

                ## 1. AUTHORITY SOURCE
                - Title: ${record.title}
                - Publisher: ${record.publisher}
                - Jurisdiction: ${record.jurisdiction}
                - Source URL: ${record.sourceUrl}
                - Currentness: ${record.currentnessStatus}

                ## 2. EXTRACTED NOTE / EXCERPT
                ${record.passageExcerpt}

                ## 3. APPLICATION TO MATTER
                [APPLY PRINCIPLES TO ${matter?.name ?: "MATTER FACTS"} AND VERIFY PINPOINT PARAGRAPHS]
            """.trimIndent()
            db.draftingAndResearchDao().upsertDraft(
                DraftEntity(
                    id = IdGenerator.newId(),
                    matterId = matter?.id ?: record.matterId,
                    title = "Memo: ${record.title.take(64)}",
                    documentType = "Research Memorandum",
                    forumOrCourt = matter?.courtOrForum ?: "",
                    caseNumber = matter?.caseNumber ?: "",
                    bodyMarkdown = body,
                    createdAt = now,
                    updatedAt = now
                )
            )
            logAudit(matter?.id, "DRAFT_CREATED", "Created memo draft from research '${record.title}'")
            emitMessage("Draft memo created in Drafting Studio.")
        }
    }

    fun updateDraftBody(draft: DraftEntity, newTitle: String, newBody: String, court: String, caseNo: String) {
        viewModelScope.launch {
            val updated = draft.copy(
                title = newTitle.trim().ifEmpty { draft.title },
                bodyMarkdown = newBody,
                forumOrCourt = court.trim(),
                caseNumber = caseNo.trim(),
                approvalStatus = DraftApprovalStatus.DRAFT.name,
                approvedBy = null,
                approvedAt = null,
                versionNumber = draft.versionNumber + 1,
                updatedAt = DateTimeUtils.nowMillis()
            )
            db.draftingAndResearchDao().upsertDraft(updated)
            emitMessage("Draft saved (v${updated.versionNumber} • Draft — Not Approved).")
        }
    }

    fun approveDraft(draft: DraftEntity) {
        viewModelScope.launch {
            val now = DateTimeUtils.nowMillis()
            val practitioner = preferences.value.practitionerName
            db.draftingAndResearchDao().upsertDraft(
                draft.copy(
                    approvalStatus = DraftApprovalStatus.APPROVED.name,
                    approvedBy = practitioner,
                    approvedAt = now,
                    updatedAt = now
                )
            )
            logAudit(draft.matterId, "DRAFT_APPROVED", "Draft '${draft.title}' approved by $practitioner")
            emitMessage("Draft marked Approved by $practitioner.")
        }
    }

    fun deleteDraft(draft: DraftEntity) {
        viewModelScope.launch {
            db.draftingAndResearchDao().deleteDraftById(draft.id)
            logAudit(draft.matterId, "DRAFT_DELETED", "Deleted draft '${draft.title}'")
            emitMessage("Draft deleted.")
        }
    }

    fun exportContentWithFormat(
        uri: Uri,
        title: String,
        body: String,
        format: ExportFormat,
        matter: MatterEntity?
    ) {
        viewModelScope.launch {
            val rendered = runCatching { DraftQaAnalyzer.renderExportBytes(title, body, format, matter) }
            rendered.fold(
                onSuccess = { exportRes ->
                    val writeRes = DraftQaAnalyzer.exportBytesToUri(app, uri, exportRes.bytes)
                    writeRes.onSuccess {
                        db.draftingAndResearchDao().insertExportArtifact(
                            ExportArtifactEntity(
                                id = IdGenerator.newId(),
                                matterId = matter?.id,
                                title = title,
                                format = format.name,
                                sha256Hash = exportRes.sha256Hash,
                                destinationLabel = uri.lastPathSegment ?: "SAF Destination",
                                createdAt = DateTimeUtils.nowMillis()
                            )
                        )
                        logAudit(
                            matter?.id,
                            "DOCUMENT_EXPORTED",
                            "Exported '$title' as ${format.name} (SHA-256 ${exportRes.sha256Hash.take(12)})"
                        )
                        emitMessage("Exported '$title' (${format.extension.uppercase()}).")
                    }.onFailure { err ->
                        emitMessage("Export failed: ${err.message}")
                    }
                },
                onFailure = { err ->
                    emitMessage("Render failed: ${err.message}")
                }
            )
        }
    }

    // --- Legal Research ---
    fun inspectResearchPrivacy(query: String): PrivacyAuditReport {
        return app.researchService.inspectAndDeidentifyQuery(query)
    }

    fun runResearchSearch(
        originalQuery: String,
        deidentifiedQuery: String,
        jurisdiction: String,
        sourceProfile: String,
        dateScope: String,
        matterId: String?
    ) {
        viewModelScope.launch {
            _isResearchSearching.value = true
            _lastResearchWarning.value = null
            val prefs = preferences.value
            val telemetry = DeviceTelemetry.inspect(app)
            _deviceTelemetry.value = telemetry
            val response: ResearchSearchResponse = app.researchService.executeSearch(
                query = originalQuery,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                matterId = matterId,
                onlineEnabled = prefs.onlineResearchEnabled && !prefs.offlineOnlyMode,
                networkAvailable = telemetry.isNetworkAvailable && !prefs.offlineOnlyMode,
                dateScope = dateScope,
                gatewayUrl = prefs.researchGatewayUrl
            )
            _lastResearchWarning.value = response.warning
            _isResearchSearching.value = false
            emitMessage("Saved ${response.records.size} source(s) offline via ${response.providerUsed}.")
        }
    }

    fun saveResearchRecordToMatterAuthorities(record: ResearchRecordEntity, matterId: String) {
        viewModelScope.launch {
            app.researchService.saveRecordToAuthorityRegister(record, matterId, db.forensicDao())
            emitMessage("Saved '${record.title.take(40)}' to Matter Authority Register.")
        }
    }

    fun deleteResearchRecord(record: ResearchRecordEntity) {
        viewModelScope.launch {
            db.draftingAndResearchDao().deleteResearchById(record.id)
            emitMessage("Research record removed.")
        }
    }

    // --- Cloud Providers & Model Management ---
    fun configureS3Full(
        provider: CloudProviderEntity,
        endpoint: String,
        region: String,
        bucket: String,
        accessKey: String,
        secretKey: String
    ) {
        viewModelScope.launch {
            val normalizedEndpoint = endpoint.trim()
            val normalizedRegion = region.trim()
            val normalizedBucket = bucket.trim()
            val normalizedAccessKey = accessKey.trim()
            val normalizedSecretKey = secretKey.trim()
            val endpointUri = runCatching { java.net.URI(normalizedEndpoint) }.getOrNull()
            val validConfig = endpointUri?.scheme.equals("https", ignoreCase = true) &&
                !endpointUri?.host.isNullOrBlank() &&
                endpointUri?.userInfo == null &&
                endpointUri?.query == null &&
                endpointUri?.fragment == null &&
                normalizedRegion.isNotBlank() &&
                normalizedBucket.isNotBlank() &&
                normalizedAccessKey.isNotBlank() &&
                normalizedSecretKey.isNotBlank()
            if (!validConfig) {
                emitMessage("S3 configuration was not saved. Provide an HTTPS endpoint, region, bucket, access key and secret key; endpoint credentials, query strings and fragments are not accepted.")
                return@launch
            }

            val configObj = JSONObject()
                .put("endpoint", normalizedEndpoint)
                .put("region", normalizedRegion)
                .put("bucket", normalizedBucket)
                .put("accessKey", normalizedAccessKey)
                .put("secretKey", normalizedSecretKey)
                .toString()
            val encrypted = KeystoreCryptoManager.encryptString(configObj).getOrElse { failure ->
                emitMessage("S3 credentials were not saved because Android Keystore encryption failed. Existing provider configuration was left unchanged.")
                logAudit(null, "STORAGE_PROVIDER_CONFIG_FAILED", "S3 credential encryption failed (${failure.javaClass.simpleName}); no plaintext credentials were persisted.")
                return@launch
            }
            check(encrypted.isNotBlank()) {
                "Android Keystore returned an empty encrypted S3 configuration."
            }
            db.draftingAndResearchDao().updateCloudProvider(
                provider.copy(
                    endpointOrBucket = "$normalizedBucket ($normalizedRegion)",
                    accountLabel = normalizedEndpoint,
                    encryptedConfigJson = encrypted,
                    connectionStatus = "Configured (Credentials Encrypted — Tap Verify)"
                )
            )
            logAudit(null, "STORAGE_PROVIDER_UPDATED", "Updated encrypted S3 config for ${provider.displayName}")
            emitMessage("${provider.displayName} encrypted credentials saved.")
        }
    }

    fun verifyS3Connection(provider: CloudProviderEntity) {
        viewModelScope.launch {
            if (!networkAccessPolicy.isNetworkAllowed()) {
                emitMessage("Cloud provider verification is blocked while Offline-only mode is enabled.")
                return@launch
            }
            if (provider.encryptedConfigJson.isBlank()) {
                emitMessage("Configure endpoint, bucket, and credentials first.")
                return@launch
            }
            val decrypted = KeystoreCryptoManager.decryptString(provider.encryptedConfigJson).getOrNull()
            if (decrypted == null) {
                emitMessage("Could not decrypt stored provider configuration.")
                return@launch
            }
            val obj = json.parseToJsonElement(decrypted).jsonObject
            val s3 = S3CompatibleStorageProvider(
                S3ProviderConfig(
                    providerId = provider.providerId,
                    endpoint = obj["endpoint"]?.jsonPrimitive?.content.orEmpty(),
                    region = obj["region"]?.jsonPrimitive?.content.orEmpty(),
                    bucket = obj["bucket"]?.jsonPrimitive?.content.orEmpty(),
                    accessKeyId = obj["accessKey"]?.jsonPrimitive?.content.orEmpty(),
                    secretAccessKey = obj["secretKey"]?.jsonPrimitive?.content.orEmpty()
                ),
                networkAccessPolicy = networkAccessPolicy
            )
            val res = s3.verifyConnection()
            res.onSuccess { msg ->
                db.draftingAndResearchDao().updateCloudProvider(
                    provider.copy(connectionStatus = "Connection verified (test only)", lastSyncedAt = DateTimeUtils.nowMillis())
                )
                logAudit(null, "STORAGE_PROVIDER_VERIFIED", msg)
                emitMessage(msg)
            }.onFailure { err ->
                db.draftingAndResearchDao().updateCloudProvider(
                    provider.copy(connectionStatus = "Verification Failed")
                )
                emitMessage(err.message ?: "Verification failed.")
            }
        }
    }

    fun configureOAuthClientId(provider: CloudProviderEntity, clientId: String) {
        viewModelScope.launch {
            val clean = clientId.trim()
            if (provider.providerId !in setOf("google_drive", "onedrive", "sharepoint", "dropbox") ||
                clean.isBlank() || clean.length > 512 || clean.any { it.isWhitespace() }
            ) {
                emitMessage("OAuth Client ID was not saved. Select a supported provider and enter its valid public client identifier.")
                return@launch
            }
            val enc = KeystoreCryptoManager.encryptString(JSONObject().put("clientId", clean).toString())
                .getOrElse { failure ->
                    emitMessage("OAuth Client ID was not saved because Android Keystore encryption failed. Existing provider configuration was left unchanged.")
                    logAudit(null, "OAUTH_CLIENT_CONFIG_FAILED", "OAuth client configuration encryption failed (${failure.javaClass.simpleName}).")
                    return@launch
                }
            check(enc.isNotBlank()) { "Android Keystore returned an empty OAuth client configuration." }
            db.draftingAndResearchDao().updateCloudProvider(
                provider.copy(
                    accountLabel = clean,
                    encryptedConfigJson = enc,
                    connectionStatus = "Client ID Saved — OAuth PKCE Consent Pending"
                )
            )
            logAudit(null, "OAUTH_CLIENT_CONFIGURED", "Updated OAuth Client ID for ${provider.displayName}")
            emitMessage("Saved public OAuth Client ID for ${provider.displayName}.")
        }
    }

    fun disconnectCloudProvider(provider: CloudProviderEntity) {
        viewModelScope.launch {
            db.draftingAndResearchDao().updateCloudProvider(
                provider.copy(
                    connectionStatus = "Not configured",
                    accountLabel = "",
                    endpointOrBucket = "",
                    encryptedConfigJson = ""
                )
            )
            logAudit(null, "STORAGE_PROVIDER_DISCONNECTED", "Disconnected ${provider.displayName}")
            emitMessage("${provider.displayName} disconnected.")
        }
    }

    fun toggleProviderWifiOnly(provider: CloudProviderEntity) {
        viewModelScope.launch {
            db.draftingAndResearchDao().updateCloudProvider(provider.copy(wifiOnlySync = !provider.wifiOnlySync))
        }
    }

    fun startModelDownload() {
        viewModelScope.launch {
            if (!networkAccessPolicy.isNetworkAllowed()) {
                emitMessage("Model download is blocked while Offline-only mode is enabled.")
                return@launch
            }
            val res = app.inferenceManager.downloadModel()
            res.onFailure { emitMessage(it.message ?: "Model download stopped.") }
        }
    }

    fun pauseModelDownload() {
        app.inferenceManager.pauseDownload()
        emitMessageFromCoroutine("Model download paused; partial progress preserved.")
    }

    fun initialiseLocalModel() {
        viewModelScope.launch {
            val res = app.inferenceManager.initialiseModel()
            res.onSuccess {
                emitMessage("Qwen3-0.6B initialised in RAM.")
            }.onFailure {
                emitMessage(it.message ?: "Could not initialise model.")
            }
        }
    }

    fun unloadLocalModel() {
        viewModelScope.launch {
            app.inferenceManager.unloadModel()
            emitMessage("Model memory buffers released.")
        }
    }

    fun removeLocalModel() {
        viewModelScope.launch {
            app.inferenceManager.removeModelArtifact()
            emitMessage("Local model artifact removed.")
        }
    }

    private suspend fun logAudit(matterId: String?, eventType: String, description: String) {
        db.draftingAndResearchDao().insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                eventType = eventType,
                description = description,
                actor = preferences.value.practitionerName,
                createdAt = DateTimeUtils.nowMillis()
            )
        )
    }

    private suspend fun emitMessage(msg: String) {
        _snackbarMessages.emit(msg)
    }

    private fun emitMessageFromCoroutine(msg: String) {
        viewModelScope.launch { _snackbarMessages.emit(msg) }
    }
}
