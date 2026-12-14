package com.askdube

import android.app.Application
import com.askdube.core.ai.LocalInferenceManager
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.datastore.UserPreferencesRepository
import com.askdube.core.documents.DocumentIngestionService
import com.askdube.core.forensics.ForensicAuditEngine
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.research.LegalResearchService
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.update.AppUpdateScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AskDubeApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    override fun onCreate() {
        super.onCreate()
        database = AskDubeDatabase.getInstance(this)
        preferencesRepository = UserPreferencesRepository(this)
        documentIngestionService = DocumentIngestionService(
            context = this,
            documentDao = database.documentDao(),
            auditDao = database.draftingAndResearchDao()
        )
        ragEngine = LocalRagEngine(database.documentDao())
        inferenceManager = LocalInferenceManager(this, ragEngine)
        researchService = LegalResearchService(database.draftingAndResearchDao())
        forensicAuditEngine = ForensicAuditEngine(
            documentDao = database.documentDao(),
            matterDao = database.matterDao(),
            forensicDao = database.forensicDao(),
            auditDao = database.draftingAndResearchDao()
        )

        if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) AppUpdateScheduler.schedule(this)

        appScope.launch {
            KeystoreCryptoManager.ensureMasterKey()
            val existingProviders = database.draftingAndResearchDao().observeCloudProviders().first()
            if (existingProviders.isEmpty()) {
                SkillRegistry.defaultCloudProviders.forEach { provider ->
                    database.draftingAndResearchDao().upsertCloudProvider(provider)
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            appScope.launch {
                inferenceManager.unloadModel()
            }
        }
    }
}
