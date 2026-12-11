package com.askdube.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MatterEntity::class,
        MatterPartyEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        DocumentChunkFtsEntity::class,
        ConversationEntity::class,
        ChatMessageEntity::class,
        ChronologyEventEntity::class,
        EvidenceItemEntity::class,
        ObligationEntity::class,
        FinancialEntryEntity::class,
        ContradictionEntity::class,
        DraftEntity::class,
        ResearchRecordEntity::class,
        WorkflowRunEntity::class,
        AuditEventEntity::class,
        CloudProviderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AskDubeDatabase : RoomDatabase() {
    abstract fun matterDao(): MatterDao
    abstract fun documentDao(): DocumentDao
    abstract fun chatDao(): ChatDao
    abstract fun forensicDao(): ForensicDao
    abstract fun draftingAndResearchDao(): DraftingAndResearchDao

    companion object {
        @Volatile
        private var INSTANCE: AskDubeDatabase? = null

        fun getInstance(context: Context): AskDubeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AskDubeDatabase::class.java,
                    "askdube_workspace.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
