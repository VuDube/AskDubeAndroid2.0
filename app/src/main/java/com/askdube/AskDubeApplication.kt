package com.askdube

import android.app.Application
import com.askdube.core.ai.LocalInferenceManager
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.documents.DocumentIngestionService
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.update.AppUpdateScheduler
import com.askdube.data.preferences.UserPreferencesRepository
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

class AskDubeApplication : Application() {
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

    private fun launchInitialization() {
        if (startupJob?.isActive == true) return
        _startupState.value = AskDubeStartupState.Initializing
        startupJob = appScope.launch {
            try {
                val keystore = KeystoreCryptoManager.ensureMasterKey()
                check(keystore.keystoreAvailable && keystore.masterKeyExists) {
                    "Android Keystore is not available for the local database key."
                }

                val openedDatabase = AskDubeDatabase.getInstance(this@AskDubeApplication)
                database = openedDatabase
                preferencesRepository = UserPreferencesRepository(this@AskDubeApplication)
                documentIngestionService = DocumentIngestionService(
                    this@AskDubeApplication,
                    openedDatabase.documentDao(),
                    openedDatabase.draftingAndResearchDao()
                )
                ragEngine = LocalRagEngine(openedDatabase.documentDao())
                inferenceManager = LocalInferenceManager(this@AskDubeApplication, ragEngine)

                runCatching {
                    val existingProviders = openedDatabase.draftingAndResearchDao().observeCloudProviders().first()
                    if (existingProviders.isEmpty()) {
                        openedDatabase.draftingAndResearchDao().insertDefaultCloudProviders()
                    }
                }

                if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) {
                    runCatching { AppUpdateScheduler.schedule(this@AskDubeApplication) }
                }

                _startupState.value = AskDubeStartupState.Ready
            } catch (_: Throwable) {
                _startupState.value = AskDubeStartupState.Failed(
                    "AskDube could not unlock its encrypted local workspace. Existing data has not been intentionally replaced. Check available device storage and retry."
                )
            }
        }
    }
}
