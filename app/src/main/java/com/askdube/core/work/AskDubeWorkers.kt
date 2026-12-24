package com.askdube.core.work

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.askdube.AskDubeApplication
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.SyncJobEntity
import com.askdube.core.database.SyncJobStatus
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Durable background ingestion worker (AGENTS.md §9, §44, §61).
 */
class DocumentIngestionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AskDubeApplication ?: return Result.failure()
        if (!app.awaitInitialization()) return Result.failure()
        val uriString = inputData.getString(KEY_URI) ?: return Result.failure()
        val matterId = inputData.getString(KEY_MATTER_ID)
        val conf = runCatching {
            ConfidentialityClass.valueOf(inputData.getString(KEY_CONFIDENTIALITY) ?: ConfidentialityClass.CONFIDENTIAL.name)
        }.getOrDefault(ConfidentialityClass.CONFIDENTIAL)
        val pinOffline = inputData.getBoolean(KEY_PIN_OFFLINE, true)
        val jobId = inputData.getString(KEY_JOB_ID) ?: IdGenerator.newId()

        val dao = app.database.draftingAndResearchDao()
        val now = DateTimeUtils.nowMillis()
        dao.upsertSyncJob(
            SyncJobEntity(
                id = jobId,
                documentId = null,
                matterId = matterId,
                providerId = "local_saf_import",
                operationType = "INGEST_DOCUMENT",
                status = SyncJobStatus.IN_PROGRESS.name,
                createdAt = now,
                updatedAt = now
            )
        )

        val result = app.documentIngestionService.importFromUri(
            uri = Uri.parse(uriString),
            matterId = matterId,
            confidentiality = conf,
            pinOffline = pinOffline
        )

        val finishTime = DateTimeUtils.nowMillis()
        return result.fold(
            onSuccess = { ingested ->
                runCatching {
                    applicationContext.contentResolver.releasePersistableUriPermission(
                        Uri.parse(uriString),
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                dao.upsertSyncJob(
                    SyncJobEntity(
                        id = jobId,
                        documentId = ingested.document.id,
                        matterId = matterId,
                        providerId = "local_saf_import",
                        operationType = "INGEST_DOCUMENT",
                        status = SyncJobStatus.SUCCEEDED.name,
                        bytesTransferred = ingested.document.sizeBytes,
                        totalBytes = ingested.document.sizeBytes,
                        createdAt = now,
                        updatedAt = finishTime
                    )
                )
                Result.success()
            },
            onFailure = { err ->
                val retryable = err is IOException && runAttemptCount < 5
                dao.upsertSyncJob(
                    SyncJobEntity(
                        id = jobId,
                        documentId = null,
                        matterId = matterId,
                        providerId = "local_saf_import",
                        operationType = "INGEST_DOCUMENT",
                        status = if (retryable) SyncJobStatus.RETRY_SCHEDULED.name else SyncJobStatus.FAILED.name,
                        errorDetail = if (retryable) {
                            "Temporary I/O failure; WorkManager retry scheduled (${runAttemptCount + 1}/5)."
                        } else {
                            err.message ?: "Ingestion error"
                        },
                        createdAt = now,
                        updatedAt = finishTime
                    )
                )
                if (retryable) Result.retry() else Result.failure()
            }
        )
    }

    companion object {
        const val KEY_URI = "uri"
        const val KEY_MATTER_ID = "matter_id"
        const val KEY_CONFIDENTIALITY = "confidentiality"
        const val KEY_PIN_OFFLINE = "pin_offline"
        const val KEY_JOB_ID = "job_id"

        fun enqueue(
            context: Context,
            uri: Uri,
            matterId: String?,
            confidentiality: ConfidentialityClass,
            pinOffline: Boolean
        ): UUID {
            val jobId = IdGenerator.newId()
            val data = Data.Builder()
                .putString(KEY_URI, uri.toString())
                .putString(KEY_MATTER_ID, matterId)
                .putString(KEY_CONFIDENTIALITY, confidentiality.name)
                .putBoolean(KEY_PIN_OFFLINE, pinOffline)
                .putString(KEY_JOB_ID, jobId)
                .build()
            val req = OneTimeWorkRequestBuilder<DocumentIngestionWorker>()
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(req)
            return req.id
        }
    }
}

/**
 * Durable encrypted cloud upload worker with conflict detection (preserves both versions).
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AskDubeApplication ?: return Result.failure()
        if (!app.awaitInitialization()) return Result.failure()
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val docId = inputData.getString(KEY_DOCUMENT_ID) ?: return Result.failure()
        val providerId = inputData.getString(KEY_PROVIDER_ID) ?: return Result.failure()
        val dao = app.database.draftingAndResearchDao()
        val document = app.database.documentDao().getDocumentById(docId)
        val now = DateTimeUtils.nowMillis()

        dao.upsertSyncJob(
            SyncJobEntity(
                id = jobId,
                documentId = docId,
                matterId = document?.matterId,
                providerId = providerId,
                operationType = "ENCRYPTED_UPLOAD",
                status = SyncJobStatus.REQUIRES_USER_ACTION.name,
                errorDetail = "Cloud sync is fail-closed until all confidential local data, extracted derivatives, and portable vault-key recovery are protected and independently tested.",
                createdAt = now,
                updatedAt = now
            )
        )
        return Result.failure()
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_DOCUMENT_ID = "document_id"
        const val KEY_PROVIDER_ID = "provider_id"

        fun enqueueUpload(
            context: Context,
            documentId: String,
            providerId: String,
            wifiOnly: Boolean
        ): String {
            val jobId = IdGenerator.newId()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(
                    Data.Builder()
                        .putString(KEY_JOB_ID, jobId)
                        .putString(KEY_DOCUMENT_ID, documentId)
                        .putString(KEY_PROVIDER_ID, providerId)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "sync_${documentId}_$providerId",
                ExistingWorkPolicy.KEEP,
                req
            )
            return jobId
        }
    }
}
