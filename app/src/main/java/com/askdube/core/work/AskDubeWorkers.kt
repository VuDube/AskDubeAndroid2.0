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
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.SyncConflictEntity
import com.askdube.core.database.SyncJobEntity
import com.askdube.core.database.SyncJobStatus
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.storage.S3CompatibleStorageProvider
import com.askdube.core.storage.S3ProviderConfig
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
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
                dao.upsertSyncJob(
                    SyncJobEntity(
                        id = jobId,
                        documentId = null,
                        matterId = matterId,
                        providerId = "local_saf_import",
                        operationType = "INGEST_DOCUMENT",
                        status = SyncJobStatus.FAILED.name,
                        errorDetail = err.message ?: "Ingestion error",
                        createdAt = now,
                        updatedAt = finishTime
                    )
                )
                Result.failure()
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
        ): String {
            val jobId = IdGenerator.newId()
            val data = Data.Builder()
                .putString(KEY_URI, uri.toString())
                .putString(KEY_MATTER_ID, matterId)
                .putString(KEY_CONFIDENTIALITY, confidentiality.name)
                .putBoolean(KEY_PIN_OFFLINE, pinOffline)
                .putString(KEY_JOB_ID, jobId)
                .build()
            val req = OneTimeWorkRequestBuilder<DocumentIngestionWorker>()
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(req)
            return jobId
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
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val docId = inputData.getString(KEY_DOCUMENT_ID) ?: return Result.failure()
        val providerId = inputData.getString(KEY_PROVIDER_ID) ?: return Result.failure()

        val dao = app.database.draftingAndResearchDao()
        val doc = app.database.documentDao().getDocumentById(docId) ?: return Result.failure()
        val now = DateTimeUtils.nowMillis()

        val providers = dao.observeCloudProviders().firstOrNull() ?: emptyList()
        val providerEntity = providers.firstOrNull { it.providerId == providerId }
        if (providerEntity == null || providerEntity.encryptedConfigJson.isBlank()) {
            dao.upsertSyncJob(
                SyncJobEntity(
                    id = jobId,
                    documentId = docId,
                    matterId = doc.matterId,
                    providerId = providerId,
                    operationType = "ENCRYPTED_UPLOAD",
                    status = SyncJobStatus.REQUIRES_AUTH.name,
                    errorDetail = "Provider '$providerId' is not configured.",
                    createdAt = now,
                    updatedAt = now
                )
            )
            return Result.failure()
        }

        val decryptedJson = KeystoreCryptoManager.decryptString(providerEntity.encryptedConfigJson).getOrNull()
        if (decryptedJson == null) {
            dao.upsertSyncJob(
                SyncJobEntity(
                    id = jobId,
                    documentId = docId,
                    matterId = doc.matterId,
                    providerId = providerId,
                    operationType = "ENCRYPTED_UPLOAD",
                    status = SyncJobStatus.REQUIRES_USER_ACTION.name,
                    errorDetail = "Stored provider configuration could not be decrypted.",
                    createdAt = now,
                    updatedAt = now
                )
            )
            return Result.failure()
        }

        val obj = Json.parseToJsonElement(decryptedJson).jsonObject
        val endpoint = obj["endpoint"]?.jsonPrimitive?.content.orEmpty()
        val region = obj["region"]?.jsonPrimitive?.content.orEmpty()
        val bucket = obj["bucket"]?.jsonPrimitive?.content.orEmpty()
        val accessKey = obj["accessKey"]?.jsonPrimitive?.content.orEmpty()
        val secretKey = obj["secretKey"]?.jsonPrimitive?.content.orEmpty()

        if (endpoint.isBlank() || bucket.isBlank() || accessKey.isBlank() || secretKey.isBlank()) {
            dao.upsertSyncJob(
                SyncJobEntity(
                    id = jobId,
                    documentId = docId,
                    matterId = doc.matterId,
                    providerId = providerId,
                    operationType = "ENCRYPTED_UPLOAD",
                    status = SyncJobStatus.REQUIRES_AUTH.name,
                    errorDetail = "Complete S3 credentials (Access Key + Secret Key) are required for sync.",
                    createdAt = now,
                    updatedAt = now
                )
            )
            return Result.failure()
        }

        val localFile = File(doc.localFilePath)
        if (!localFile.exists()) {
            dao.upsertSyncJob(
                SyncJobEntity(
                    id = jobId,
                    documentId = docId,
                    matterId = doc.matterId,
                    providerId = providerId,
                    operationType = "ENCRYPTED_UPLOAD",
                    status = SyncJobStatus.FAILED.name,
                    errorDetail = "Local file is missing or cache was purged.",
                    createdAt = now,
                    updatedAt = now
                )
            )
            return Result.failure()
        }

        val s3 = S3CompatibleStorageProvider(
            S3ProviderConfig(providerId, endpoint, region, bucket, accessKey, secretKey)
        )
        val remoteExisting = s3.listObjects().getOrDefault(emptyList())
            .firstOrNull { it.displayName == doc.fileName && it.eTagOrHash != doc.sha256Hash }
        if (remoteExisting != null) {
            dao.upsertSyncConflict(
                SyncConflictEntity(
                    id = IdGenerator.newId(),
                    documentId = doc.id,
                    matterId = doc.matterId,
                    providerId = providerId,
                    fileName = doc.fileName,
                    localSha256 = doc.sha256Hash,
                    localVersion = doc.versionNumber,
                    remoteHashOrEtag = remoteExisting.eTagOrHash,
                    remoteModifiedLabel = remoteExisting.lastModifiedLabel,
                    createdAt = now
                )
            )
            dao.upsertSyncJob(
                SyncJobEntity(
                    id = jobId,
                    documentId = docId,
                    matterId = doc.matterId,
                    providerId = providerId,
                    operationType = "ENCRYPTED_UPLOAD",
                    status = SyncJobStatus.CONFLICT.name,
                    errorDetail = "Remote mismatch detected; both local and remote versions preserved.",
                    createdAt = now,
                    updatedAt = now
                )
            )
            return Result.failure()
        }

        dao.upsertSyncJob(
            SyncJobEntity(
                id = jobId,
                documentId = docId,
                matterId = doc.matterId,
                providerId = providerId,
                operationType = "ENCRYPTED_UPLOAD",
                status = SyncJobStatus.IN_PROGRESS.name,
                totalBytes = doc.sizeBytes,
                attemptCount = runAttemptCount + 1,
                createdAt = now,
                updatedAt = now
            )
        )

        val uploadRes = s3.uploadEncryptedDocument(doc, localFile.readBytes())
        return uploadRes.fold(
            onSuccess = { remote ->
                dao.upsertSyncJob(
                    SyncJobEntity(
                        id = jobId,
                        documentId = docId,
                        matterId = doc.matterId,
                        providerId = providerId,
                        operationType = "ENCRYPTED_UPLOAD",
                        status = SyncJobStatus.SUCCEEDED.name,
                        bytesTransferred = remote.sizeBytes,
                        totalBytes = remote.sizeBytes,
                        opaqueObjectKey = remote.objectKey,
                        createdAt = now,
                        updatedAt = DateTimeUtils.nowMillis()
                    )
                )
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = IdGenerator.newId(),
                        matterId = doc.matterId,
                        eventType = "CLOUD_SYNC_UPLOADED",
                        description = "Uploaded client-side AES-256-GCM encrypted '${doc.fileName}' to $providerId (${remote.objectKey})",
                        createdAt = DateTimeUtils.nowMillis()
                    )
                )
                Result.success()
            },
            onFailure = { err ->
                dao.upsertSyncJob(
                    SyncJobEntity(
                        id = jobId,
                        documentId = docId,
                        matterId = doc.matterId,
                        providerId = providerId,
                        operationType = "ENCRYPTED_UPLOAD",
                        status = if (runAttemptCount < 2) SyncJobStatus.RETRY_SCHEDULED.name else SyncJobStatus.FAILED.name,
                        errorDetail = err.message,
                        attemptCount = runAttemptCount + 1,
                        createdAt = now,
                        updatedAt = DateTimeUtils.nowMillis()
                    )
                )
                if (runAttemptCount < 2) Result.retry() else Result.failure()
            }
        )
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
