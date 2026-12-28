package com.askdube

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import javax.inject.Provider
import com.askdube.core.ai.LocalInferenceManager
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.datastore.UserPreferencesRepository
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.documents.DocumentIngestionService
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.forensics.ForensicAuditEngine
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.research.LegalResearchService
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.update.AppUpdateScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface AskDubeStartupState {
    data object Initializing : AskDubeStartupState
    data object Ready : AskDubeStartupState
    data class Failed(val userMessage: String) : AskDubeStartupState
}

@HiltAndroidApp
class AskDubeApplication : Application() {
    @Inject lateinit var databaseProvider: Provider<AskDubeDatabase>
    @Inject lateinit var preferencesRepositoryProvider: Provider<UserPreferencesRepository>
    @Inject lateinit var encryptedDocumentStorageProvider: Provider<EncryptedDocumentStorage>
    @Inject lateinit var documentIngestionServiceProvider: Provider<DocumentIngestionService>
    @Inject lateinit var ragEngineProvider: Provider<LocalRagEngine>
    @Inject lateinit var inferenceManagerProvider: Provider<LocalInferenceManager>
    @Inject lateinit var researchServiceProvider: Provider<LegalResearchService>
    @Inject lateinit var forensicAuditEngineProvider: Provider<ForensicAuditEngine>
    lateinit var database: AskDubeDatabase
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var documentIngestionService: DocumentIngestionService
        private set
    lateinit var ragEngine: LocalRagEngine
        private set
    lateinit var inferenceManager: LocalInferenceManager
        private set
    lateinit var researchService: LegalResearchService
        private set
    lateinit var forensicAuditEngine: ForensicAuditEngine
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _startupState = MutableStateFlow<AskDubeStartupState>(AskDubeStartupState.Initializing)
    val startupState: StateFlow<AskDubeStartupState> = _startupState.asStateFlow()
    private var startupJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        launchInitialization()
    }

    fun retryInitialization() {
        launchInitialization()
    }

    suspend fun awaitInitialization(): Boolean {
        return startupState.first { it !is AskDubeStartupState.Initializing } is AskDubeStartupState.Ready
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW &&
            startupState.value is AskDubeStartupState.Ready &&
            ::inferenceManager.isInitialized
        ) {
            appScope.launch { inferenceManager.unloadModel() }
        }
    }

    private fun launchInitialization() {
        if (startupJob?.isActive == true) return
        _startupState.value = AskDubeStartupState.Initializing
        startupJob = appScope.launch {
            try {
                val keystore = KeystoreCryptoManager.ensureMasterKey()
                check(keystore.keystoreAvailable && keystore.masterKeyExists) {
                    "Android Keystore is not available for the local database key."
                }

                // Resolve the dependency graph only after the Keystore master key is ready.
                // Provider<T> injection keeps database creation out of Hilt's eager Application injection.
                val openedDatabase = databaseProvider.get()
                encryptedDocumentStorageProvider.get()
                    .migrateLegacyPlaintextDocuments(openedDatabase)
                database = openedDatabase
                preferencesRepository = preferencesRepositoryProvider.get()
                documentIngestionService = documentIngestionServiceProvider.get()
                ragEngine = ragEngineProvider.get()
                inferenceManager = inferenceManagerProvider.get()
                researchService = researchServiceProvider.get()
                forensicAuditEngine = forensicAuditEngineProvider.get()

                // Load and verify the prompt pack independently of workspace startup.
                // A failed integrity check disables legal AI workflows; it never loads
                // an in-memory fallback or prevents access to the encrypted local vault.
                runCatching { SkillRegistry.loadFromAssets(this@AskDubeApplication) }

                runCatching {
                    val existingProviders = openedDatabase.draftingAndResearchDao().observeCloudProviders().first()
                    if (existingProviders.isEmpty()) {
                        SkillRegistry.defaultCloudProviders.forEach { provider ->
                            openedDatabase.draftingAndResearchDao().upsertCloudProvider(provider)
                        }
                    }
                }

                if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) {
                    runCatching { AppUpdateScheduler.schedule(this@AskDubeApplication) }
                }

                _startupState.value = AskDubeStartupState.Ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e(
                    "AskDubeApplication",
                    "Workspace initialization failed (${failure.javaClass.simpleName}); details are intentionally excluded from logs."
                )
                _startupState.value = AskDubeStartupState.Failed(
                    "AskDube could not unlock its encrypted local workspace. Existing data has not been intentionally replaced. Check available device storage and retry."
                )
            }
        }
    }
}
