package com.askdube.di

import android.content.Context
import com.askdube.core.ai.LocalInferenceManager
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.datastore.UserPreferencesRepository
import com.askdube.core.documents.DocumentIngestionService
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.forensics.ForensicAuditEngine
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.research.LegalResearchService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideAskDubeDatabase(
        @ApplicationContext context: Context
    ): AskDubeDatabase = AskDubeDatabase.getInstance(context)

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(
        @ApplicationContext context: Context
    ): UserPreferencesRepository = UserPreferencesRepository(context)

    @Provides
    @Singleton
    fun provideNetworkAccessPolicy(
        preferencesRepository: UserPreferencesRepository
    ): NetworkAccessPolicy = NetworkAccessPolicy(preferencesRepository)

    @Provides
    @Singleton
    fun provideEncryptedDocumentStorage(
        @ApplicationContext context: Context
    ): EncryptedDocumentStorage = EncryptedDocumentStorage(context)

    @Provides
    @Singleton
    fun provideDocumentIngestionService(
        @ApplicationContext context: Context,
        database: AskDubeDatabase
    ): DocumentIngestionService = DocumentIngestionService(context, database)

    @Provides
    @Singleton
    fun provideLocalRagEngine(
        database: AskDubeDatabase
    ): LocalRagEngine = LocalRagEngine(database.documentDao())

    @Provides
    @Singleton
    fun provideLocalInferenceManager(
        @ApplicationContext context: Context,
        ragEngine: LocalRagEngine,
        networkAccessPolicy: NetworkAccessPolicy
    ): LocalInferenceManager = LocalInferenceManager(context, ragEngine, networkAccessPolicy)

    @Provides
    @Singleton
    fun provideLegalResearchService(
        database: AskDubeDatabase,
        networkAccessPolicy: NetworkAccessPolicy
    ): LegalResearchService =
        LegalResearchService(database.draftingAndResearchDao(), networkAccessPolicy)

    @Provides
    @Singleton
    fun provideForensicAuditEngine(
        database: AskDubeDatabase
    ): ForensicAuditEngine = ForensicAuditEngine(
        documentDao = database.documentDao(),
        matterDao = database.matterDao(),
        forensicDao = database.forensicDao(),
        auditDao = database.draftingAndResearchDao()
    )
}
