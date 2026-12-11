package com.askdube

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.ai.InferenceStreamEvent
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetry
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ChatMessageEntity
import com.askdube.core.database.ChronologyEventEntity
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.ContradictionEntity
import com.askdube.core.database.ConversationEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DraftApprovalStatus
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.EvidenceItemEntity
import com.askdube.core.database.FinancialEntryEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.MatterPartyEntity
import com.askdube.core.database.MatterStatus
import com.askdube.core.database.MatterType
import com.askdube.core.database.ObligationEntity
import com.askdube.core.database.OperatingMode
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.core.database.ReviewDecisionStatus
import com.askdube.core.database.WorkflowRunEntity
import com.askdube.core.datastore.ThemeMode
import com.askdube.core.datastore.UserPreferences
import com.askdube.core.drafting.DraftQaAnalyzer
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class AskDubeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AskDubeApplication
    private val db = app.database
    private val prefsRepo = app.preferencesRepository
    private val json = Json { ignoreUnknownKeys = true }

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

    val auditEvents: StateFlow<List<AuditEventEntity>> = db.draftingAndResearchDao().observeAuditEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cloudProviders: StateFlow<List<CloudProviderEntity>> = db.draftingAndResearchDao().observeCloudProviders()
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

    fun refreshSystemDiagnostics() {
        _deviceTelemetry.value = DeviceTelemetry.inspect(app)
        _keystoreStatus.value = KeystoreCryptoManager.inspectStatus()
        _biometricCapability.value = BiometricLockManager.checkCapability(app)
        app.inferenceManager.refreshStatus()
    }

    fun unlockApp() {
        _isLocked.value = false
        viewModelScope.launch {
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

    // --- Matters ---
    fun setActiveMatter(matterId: String?) {
        viewModelScope.launch {
            prefsRepo.setActiveMatterId(matterId)
            // Enforce strict matter isolation in chat source scope
            _selectedChatSourceIds.value = emptySet()
            _selectedMatterIdForDetail.value = matterId
        }
    }

    fun openMatterDetail(matterId: String) {
        _selectedMatterIdForDetail.value = matterId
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

    fun updateMatterStatus(matterId: String, status: MatterStatus) {
        viewModelScope.launch {
            db.matterDao().updateMatterStatus(matterId, status.name, DateTimeUtils.nowMillis())
            logAudit(matterId, "MATTER_STATUS_CHANGED", "Matter status changed to ${status.name}")
            emitMessage("Matter marked ${status.name.lowercase()}.")
        }
    }

    fun deleteMatterCompletely(matterId: String) {
        viewModelScope.launch {
            val matter = db.matterDao().getMatterById(matterId)
            val docs = db.documentDao().getChunksForMatter(matterId, 1000).map { it.documentId }.distinct()
            docs.forEach { docId ->
                db.documentDao().getDocumentById(docId)?.let { doc ->
                    if (doc.localFilePath.isNotBlank()) File(doc.localFilePath).delete()
                    db.documentDao().deleteChunksForDocument(docId)
                }
            }
            db.documentDao().deleteDocumentsForMatter(matterId)
            db.matterDao().deletePartiesForMatter(matterId)
            db.forensicDao().deleteChronologyForMatter(matterId)
            db.forensicDao().deleteEvidenceForMatter(matterId)
            db.forensicDao().deleteObligationsForMatter(matterId)
            db.forensicDao().deleteFinancialsForMatter(matterId)
            db.forensicDao().deleteContradictionsForMatter(matterId)
            db.matterDao().deleteMatterById(matterId)
            if (preferences.value.activeMatterId == matterId) {
                prefsRepo.setActiveMatterId(null)
            }
            if (_selectedMatterIdForDetail.value == matterId) {
                _selectedMatterIdForDetail.value = null
            }
            logAudit(null, "MATTER_DELETED", "Deleted local matter '${matter?.name ?: matterId}' and associated local indexes.")
            emitMessage("Matter and local indexes deleted.")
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

    // --- Documents & Ingestion ---
    fun importDocuments(uris: List<Uri>, matterId: String?, confidentiality: ConfidentialityClass, pinOffline: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportInProgress.value = true
            var successCount = 0
            var failCount = 0
            for (uri in uris) {
                val res = app.documentIngestionService.importFromUri(
                    uri = uri,
                    matterId = matterId,
                    confidentiality = confidentiality,
                    pinOffline = pinOffline
                )
                if (res.isSuccess) successCount++ else failCount++
            }
            _isImportInProgress.value = false
            emitMessage(
                when {
                    failCount == 0 -> "Imported $successCount document(s) into local vault."
                    successCount == 0 -> "Import failed for $failCount file(s)."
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

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            val conv = conversations.value.firstOrNull { it.id == conversationId } ?: return@launch
            db.chatDao().upsertConversation(
                conv.copy(title = newTitle.trim().ifEmpty { conv.title }, updatedAt = DateTimeUtils.nowMillis())
            )
            emitMessage("Conversation renamed.")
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
            _isForensicRunning.value = false
            emitMessage("Forensic audit complete: ${summary.chronologyEventsAdded} dates, ${summary.financialEntriesAdded} ZAR entries.")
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

    // --- Drafting & Export ---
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

    fun exportTextToUri(uri: Uri, content: String, label: String) {
        viewModelScope.launch {
            val res = DraftQaAnalyzer.exportToUri(app, uri, content)
            res.onSuccess {
                logAudit(activeMatter.value?.id, "DOCUMENT_EXPORTED", "Exported '$label'")
                emitMessage("Exported '$label'.")
            }.onFailure {
                emitMessage("Export failed: ${it.message}")
            }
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
                networkAvailable = telemetry.isNetworkAvailable && !prefs.offlineOnlyMode
            )
            _lastResearchWarning.value = response.warning
            _isResearchSearching.value = false
            emitMessage("Saved ${response.records.size} research source(s) offline.")
        }
    }

    fun deleteResearchRecord(record: ResearchRecordEntity) {
        viewModelScope.launch {
            db.draftingAndResearchDao().deleteResearchById(record.id)
            emitMessage("Research record removed.")
        }
    }

    // --- Cloud Providers & Model Management ---
    fun configureS3Provider(
        provider: CloudProviderEntity,
        endpoint: String,
        region: String,
        bucket: String,
        accessKey: String
    ) {
        viewModelScope.launch {
            val payload = """{"endpoint":"${endpoint.trim()}","region":"${region.trim()}","bucket":"${bucket.trim()}","accessKeyPrefix":"${accessKey.take(4)}"}"""
            val encrypted = KeystoreCryptoManager.encryptString(payload).getOrDefault("")
            val hasConfig = endpoint.isNotBlank() && bucket.isNotBlank()
            db.draftingAndResearchDao().updateCloudProvider(
                provider.copy(
                    endpointOrBucket = if (hasConfig) "$bucket ($region)" else "",
                    accountLabel = if (hasConfig) endpoint.trim() else "",
                    encryptedConfigJson = encrypted,
                    connectionStatus = if (hasConfig) "Configured (Credentials Encrypted — Sync Pending Verification)" else "Not configured"
                )
            )
            logAudit(null, "STORAGE_PROVIDER_UPDATED", "Updated configuration for ${provider.displayName}")
            emitMessage("${provider.displayName} configuration saved.")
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
