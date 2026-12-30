package com.askdube.core.ai

import android.content.Context
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetry
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.OperatingMode
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.rag.PromptInjectionSanitizer
import com.askdube.core.rag.VerifiedCitation
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class ModelLifecycleState {
    NOT_INSTALLED,
    CONFIGURATION_UNAVAILABLE,
    DOWNLOADING,
    DOWNLOAD_PAUSED,
    VERIFYING,
    INSTALLED,
    INITIALISING,
    READY,
    GENERATING,
    UNLOADING,
    INSUFFICIENT_RESOURCES,
    FAILED
}

data class ModelDescriptor(
    val modelId: String = "Qwen3-0.6B",
    // Hugging Face verified commit for the exact INT4 archive. Runtime compatibility remains unverified.
    val pinnedRevision: String = "595bcb0",
    val runtimeName: String = "Cactus Engine Android ARM64 source build (exact version and compatibility proof pending)",
    val quantisation: String = "INT4 CACT archive (Cactus runtime compatibility not yet validated)",
    val weightVersion: String = "1.14",
    val approxSizeBytes: Long = 376_414_357L,
    val minRamBytes: Long = 1_200_000_000L,
    val contextWindowTokens: Int = 2048,
    val licence: String = "Apache-2.0",
    val artifactFileName: String = "qwen3-0.6b-int4.zip",
    val defaultSourceUrl: String = "https://huggingface.co/Cactus-Compute/Qwen3-0.6B/resolve/595bcb0/weights/qwen3-0.6b-int4.zip",
    val expectedSha256: String? = "2f4f5e3b91fc62168e66a592d09cfd1792a0b96e1994d46b5de77ddebbf94427",
    // Keep false until the pinned runtime can load this exact archive and pass Redmi 15C inference tests.
    val artifactValidated: Boolean = false
)

data class InferenceStatusSnapshot(
    val lifecycleState: ModelLifecycleState,
    val descriptor: ModelDescriptor,
    val artifactPresentOnDisk: Boolean,
    val artifactSha256: String?,
    val cactusNativeLoaded: Boolean,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val statusDetail: String,
    val lastUpdatedAt: Long
)

sealed interface InferenceStreamEvent {
    data class PartialText(val accumulatedText: String, val executionLabel: String) : InferenceStreamEvent
    data class Completed(
        val finalText: String,
        val executionLabel: String,
        val citations: List<VerifiedCitation>
    ) : InferenceStreamEvent
}

/**
 * Detects the optional Cactus JNI library. Loading a shared library alone does not
 * initialise a model or provide an inference API. Until a reviewed SDK adapter is
 * integrated and exercised, inference must remain explicitly unavailable.
 */
object CactusNativeBridge {
    // Deliberately false: this repository does not yet contain a verified Cactus inference adapter.
    const val isInferenceAdapterIntegrated: Boolean = false

    fun isNativeLibraryBundled(): Boolean {
        return runCatching {
            System.loadLibrary("cactus_engine")
            true
        }.getOrDefault(false)
    }
}

internal data class ModelDownloadResponsePlan(
    val appendToPartialFile: Boolean,
    val startingBytes: Long,
    val responseBytes: Long,
    val totalBytes: Long
)

internal fun validateModelDownloadResponse(
    statusCode: Int,
    existingBytes: Long,
    contentRange: String?,
    contentLength: Long,
    expectedTotalBytes: Long
): ModelDownloadResponsePlan {
    require(expectedTotalBytes > 0L) { "Pinned model size must be positive." }
    require(existingBytes in 0L..expectedTotalBytes) { "Partial model size is outside the pinned artifact size." }

    return when (statusCode) {
        HttpURLConnection.HTTP_OK -> {
            require(contentLength < 0L || contentLength == expectedTotalBytes) {
                "Full model response length does not match the pinned artifact size."
            }
            ModelDownloadResponsePlan(false, 0L, expectedTotalBytes, expectedTotalBytes)
        }
        HttpURLConnection.HTTP_PARTIAL -> {
            require(existingBytes > 0L) { "Unexpected partial response without a requested resume offset." }
            val match = Regex("^bytes (\\d+)-(\\d+)/(\\d+)$").matchEntire(contentRange.orEmpty())
                ?: error("Resumed model response has a missing or invalid Content-Range.")
            val start = match.groupValues[1].toLong()
            val end = match.groupValues[2].toLong()
            val total = match.groupValues[3].toLong()
            require(start == existingBytes) { "Resumed model response starts at the wrong byte offset." }
            require(total == expectedTotalBytes) { "Resumed model response total differs from the pinned artifact size." }
            require(end == expectedTotalBytes - 1L && end >= start) {
                "Resumed model response does not cover the exact remaining artifact range."
            }
            val responseBytes = end - start + 1L
            require(contentLength < 0L || contentLength == responseBytes) {
                "Resumed model response length disagrees with Content-Range."
            }
            ModelDownloadResponsePlan(true, existingBytes, responseBytes, total)
        }
        else -> error("Model server returned unsupported HTTP status $statusCode.")
    }
}

internal const val MODEL_DOWNLOAD_POLICY_RECHECK_INTERVAL_BYTES = 1024L * 1024L

internal fun shouldRecheckModelDownloadNetworkPolicy(
    downloadedBytes: Long,
    lastCheckedBytes: Long
): Boolean = downloadedBytes < lastCheckedBytes ||
    downloadedBytes - lastCheckedBytes >= MODEL_DOWNLOAD_POLICY_RECHECK_INTERVAL_BYTES

class LocalInferenceManager(
    private val context: Context,
    private val ragEngine: LocalRagEngine,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) {
    private suspend fun requireNetworkAccess() {
        check(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Model downloads are blocked because network permission is unavailable or Offline-only mode is enabled."
        }
    }

    private val descriptor = ModelDescriptor()
    private val modelsDir: File by lazy { File(context.filesDir, "models").apply { mkdirs() } }
    private var downloadJob: Job? = null

    @Volatile
    private var downloadPausedFlag = false

    @Volatile
    private var modelInitialisedInMemory = false

    private val _status = MutableStateFlow(inspectCurrentState())
    val status: StateFlow<InferenceStatusSnapshot> = _status.asStateFlow()

    fun refreshStatus(): InferenceStatusSnapshot {
        val next = inspectCurrentState()
        _status.value = next
        return next
    }

    private fun inspectCurrentState(): InferenceStatusSnapshot {
        val telemetry = DeviceTelemetry.inspect(context)
        val modelFile = File(modelsDir, descriptor.artifactFileName)
        val partFile = File(modelsDir, "${descriptor.artifactFileName}.part")
        val exists = modelFile.exists() && modelFile.length() > 1_000_000L
        val nativeBundled = CactusNativeBridge.isNativeLibraryBundled()

        val state = when {
            !telemetry.isArm64Supported -> ModelLifecycleState.CONFIGURATION_UNAVAILABLE
            exists && modelInitialisedInMemory && nativeBundled && CactusNativeBridge.isInferenceAdapterIntegrated -> ModelLifecycleState.READY
            exists -> ModelLifecycleState.INSTALLED
            partFile.exists() && partFile.length() > 0L -> ModelLifecycleState.DOWNLOAD_PAUSED
            else -> ModelLifecycleState.NOT_INSTALLED
        }

        val sha = if (exists && modelFile.length() < 900_000_000L) {
            runCatching { modelFile.inputStream().use { KeystoreCryptoManager.sha256Stream(it) } }.getOrNull()
        } else null

        val detail = when (state) {
            ModelLifecycleState.CONFIGURATION_UNAVAILABLE ->
                "Device ABI (${telemetry.supportedAbis.joinToString()}) is not ARM64; Cactus ARM64 inference unavailable."
            ModelLifecycleState.READY ->
                "Model loaded in RAM (${DateTimeUtils.formatBytes(modelFile.length())}) • Cactus Engine native library active."
            ModelLifecycleState.INSTALLED -> when {
                !nativeBundled ->
                    "Model artifact present (${DateTimeUtils.formatBytes(modelFile.length())}), awaiting Cactus Engine native library integration."
                !CactusNativeBridge.isInferenceAdapterIntegrated ->
                    "Cactus Engine native library detected, but the model-loading and inference adapter is not integrated. Neural inference remains disabled."
                else ->
                    "Model artifact present (${DateTimeUtils.formatBytes(modelFile.length())}). Runtime integration is available."
            }
            ModelLifecycleState.DOWNLOAD_PAUSED ->
                "Download paused at ${DateTimeUtils.formatBytes(partFile.length())}. Tap Resume to continue."
            else ->
                "Qwen3-0.6B is not installed. Its INT4 archive revision, size, licence and SHA-256 are pinned, but download remains deliberately disabled until Cactus Engine compatibility, safe archive extraction, the ARM64 JNI adapter and on-device load/generate/unload tests are validated. FTS5 retrieval and deterministic legal workflows remain available offline."
        }

        return InferenceStatusSnapshot(
            lifecycleState = state,
            descriptor = descriptor,
            artifactPresentOnDisk = exists,
            artifactSha256 = sha,
            cactusNativeLoaded = nativeBundled,
            downloadedBytes = if (partFile.exists()) partFile.length() else if (exists) modelFile.length() else 0L,
            totalDownloadBytes = descriptor.approxSizeBytes,
            statusDetail = detail,
            lastUpdatedAt = DateTimeUtils.nowMillis()
        )
    }

    suspend fun downloadModel(
        sourceUrl: String = descriptor.defaultSourceUrl,
        expectedSha256: String? = descriptor.expectedSha256
    ): Result<Unit> = withContext(Dispatchers.IO) {
            runCatching {
                requireNetworkAccess()
                require(descriptor.artifactValidated) {
                    "Model download is disabled until the exact Cactus-compatible Qwen3 artifact, revision, licence and ARM64 runtime compatibility have been verified."
                }
                require(sourceUrl.isNotBlank() && sourceUrl == descriptor.defaultSourceUrl) {
                    "Only the pinned model artifact source may be downloaded."
                }
                require(!expectedSha256.isNullOrBlank() && expectedSha256.matches(Regex("(?i)^[a-f0-9]{64}$"))) {
                    "A pinned 64-character SHA-256 digest is mandatory before model download."
                }
                val telemetry = DeviceTelemetry.inspect(context)
                require(telemetry.isArm64Supported) {
                    "ARM64 CPU required for Cactus Qwen3-0.6B inference."
                }
                val requiredStorage = descriptor.approxSizeBytes + 250_000_000L
                require(telemetry.availableStorageBytes >= requiredStorage) {
                    "Insufficient storage for model download (${DateTimeUtils.formatBytes(requiredStorage)} needed)."
                }

                downloadPausedFlag = false
                val partFile = File(modelsDir, "${descriptor.artifactFileName}.part")
                val finalFile = File(modelsDir, descriptor.artifactFileName)
                val existingBytes = if (partFile.exists()) partFile.length() else 0L

                _status.value = _status.value.copy(
                    lifecycleState = ModelLifecycleState.DOWNLOADING,
                    downloadedBytes = existingBytes,
                    totalDownloadBytes = descriptor.approxSizeBytes,
                    statusDetail = "Downloading ${descriptor.modelId}...",
                    lastUpdatedAt = DateTimeUtils.nowMillis()
                )

                requireNetworkAccess()
                val conn = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 20000
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                val code = conn.responseCode
                val plan = try {
                    validateModelDownloadResponse(
                        statusCode = code,
                        existingBytes = existingBytes,
                        contentRange = conn.getHeaderField("Content-Range"),
                        contentLength = conn.contentLengthLong,
                        expectedTotalBytes = descriptor.approxSizeBytes
                    )
                } catch (failure: Throwable) {
                    conn.disconnect()
                    throw failure
                }

                // A server that ignores Range responds with 200; restart from byte zero.
                var downloaded = plan.startingBytes
                var transferred = 0L
                var lastPolicyCheckBytes = downloaded
                try {
                    conn.inputStream.use { input ->
                        FileOutputStream(partFile, plan.appendToPartialFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                if (downloadPausedFlag) {
                                    output.fd.sync()
                                    _status.value = _status.value.copy(
                                        lifecycleState = ModelLifecycleState.DOWNLOAD_PAUSED,
                                        downloadedBytes = downloaded,
                                        totalDownloadBytes = plan.totalBytes,
                                        downloadProgress = downloaded.toFloat() / plan.totalBytes,
                                        statusDetail = "Paused at ${DateTimeUtils.formatBytes(downloaded)}.",
                                        lastUpdatedAt = DateTimeUtils.nowMillis()
                                    )
                                    return@runCatching
                                }
                                require(downloaded + read <= plan.totalBytes) {
                                    "Model server sent more bytes than the pinned artifact size."
                                }
                                output.write(buf, 0, read)
                                downloaded += read
                                transferred += read
                                if (shouldRecheckModelDownloadNetworkPolicy(downloaded, lastPolicyCheckBytes)) {
                                    requireNetworkAccess()
                                    lastPolicyCheckBytes = downloaded
                                }
                                _status.value = _status.value.copy(
                                    lifecycleState = ModelLifecycleState.DOWNLOADING,
                                    downloadedBytes = downloaded,
                                    totalDownloadBytes = plan.totalBytes,
                                    downloadProgress = (downloaded.toFloat() / plan.totalBytes).coerceIn(0f, 1f),
                                    statusDetail = "Downloading ${DateTimeUtils.formatBytes(downloaded)} / ${DateTimeUtils.formatBytes(plan.totalBytes)}",
                                    lastUpdatedAt = DateTimeUtils.nowMillis()
                                )
                            }
                            output.fd.sync()
                        }
                    }
                    require(transferred == plan.responseBytes) {
                        "Model download ended before the exact response range was received."
                    }
                    require(downloaded == plan.totalBytes) {
                        "Downloaded model size does not match the pinned artifact size."
                    }
                    requireNetworkAccess()
                } finally {
                    conn.disconnect()
                }

                _status.value = _status.value.copy(
                    lifecycleState = ModelLifecycleState.VERIFYING,
                    statusDetail = "Verifying SHA-256 digest...",
                    lastUpdatedAt = DateTimeUtils.nowMillis()
                )
                val actualSha = partFile.inputStream().use { KeystoreCryptoManager.sha256Stream(it) }
                if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
                    partFile.delete()
                    error("Model checksum verification failed!")
                }
                check(partFile.renameTo(finalFile)) {
                    "Verified model could not be installed; the existing model was left untouched."
                }
                refreshStatus()
            }.onFailure { err ->
                _status.value = _status.value.copy(
                    lifecycleState = ModelLifecycleState.FAILED,
                    statusDetail = "Download failed: ${err.message}",
                    lastUpdatedAt = DateTimeUtils.nowMillis()
                )
            }
        }

    fun pauseDownload() {
        downloadPausedFlag = true
    }

    suspend fun initialiseModel(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val telemetry = DeviceTelemetry.inspect(context)
            val modelFile = File(modelsDir, descriptor.artifactFileName)
            require(modelFile.exists() && modelFile.length() > 1_000_000L) {
                "Model artifact is not installed on disk."
            }
            if (telemetry.availableRamBytes < descriptor.minRamBytes) {
                _status.value = _status.value.copy(
                    lifecycleState = ModelLifecycleState.INSUFFICIENT_RESOURCES,
                    statusDetail = "Available RAM (${DateTimeUtils.formatBytes(telemetry.availableRamBytes)}) below ${DateTimeUtils.formatBytes(descriptor.minRamBytes)} threshold.",
                    lastUpdatedAt = DateTimeUtils.nowMillis()
                )
                error("Insufficient free physical RAM to initialise model.")
            }
            if (!CactusNativeBridge.isNativeLibraryBundled()) {
                error("Cactus Compute native ARM64 library (`libcactus_engine.so`) is not bundled in this APK.")
            }
            check(CactusNativeBridge.isInferenceAdapterIntegrated) {
                "The Cactus model-loading and inference adapter is not integrated in this build; neural inference cannot be enabled."
            }
            modelInitialisedInMemory = true
            refreshStatus()
            Unit
        }
    }

    suspend fun unloadModel() {
        modelInitialisedInMemory = false
        _status.value = _status.value.copy(
            lifecycleState = ModelLifecycleState.UNLOADING,
            statusDetail = "Releasing inference buffers...",
            lastUpdatedAt = DateTimeUtils.nowMillis()
        )
        refreshStatus()
    }

    suspend fun removeModelArtifact(): Boolean = withContext(Dispatchers.IO) {
        modelInitialisedInMemory = false
        val deletedMain = File(modelsDir, descriptor.artifactFileName).delete()
        val deletedPart = File(modelsDir, "${descriptor.artifactFileName}.part").delete()
        refreshStatus()
        deletedMain || deletedPart
    }

    fun executeLocalAnalysis(
        prompt: String,
        mode: OperatingMode,
        activeMatter: MatterEntity?,
        selectedDocumentIds: Set<String>,
        onlineResearchEnabled: Boolean,
        networkAvailable: Boolean
    ): Flow<InferenceStreamEvent> = flow {
        val pack = SkillRegistry.loadFromAssets(context)
        val chunks = ragEngine.retrievePassages(
            query = prompt,
            matterId = activeMatter?.id,
            selectedDocumentIds = selectedDocumentIds,
            maxPassages = 5
        )
        val injectionCheck = PromptInjectionSanitizer.wrapUntrustedChunks(chunks)
        val citations = ragEngine.toVerifiedCitations(chunks)
        val currentStatus = refreshStatus()

        val executionLabel = when {
            currentStatus.lifecycleState == ModelLifecycleState.READY ->
                "Local Cactus Qwen3-0.6B • On-device (${pack.manifest.version})"
            chunks.isNotEmpty() ->
                "Local FTS5 Retrieval (${chunks.size} passage${if (chunks.size == 1) "" else "s"}) • Neural model not active"
            else ->
                "Local Structured Legal Workflow (${pack.manifest.version}) • Neural model not active"
        }

        val response = build12PartLegalResponse(
            prompt = prompt,
            mode = mode,
            matter = activeMatter,
            chunks = chunks,
            citations = citations,
            injectionWarnings = injectionCheck.injectionSignalsDetected,
            modelReady = currentStatus.lifecycleState == ModelLifecycleState.READY && CactusNativeBridge.isInferenceAdapterIntegrated,
            onlineResearchEnabled = onlineResearchEnabled,
            networkAvailable = networkAvailable
        )

        emit(InferenceStreamEvent.Completed(response, executionLabel, citations))
    }

    private fun build12PartLegalResponse(
        prompt: String,
        mode: OperatingMode,
        matter: MatterEntity?,
        chunks: List<DocumentChunkEntity>,
        citations: List<VerifiedCitation>,
        injectionWarnings: List<String>,
        modelReady: Boolean,
        onlineResearchEnabled: Boolean,
        networkAvailable: Boolean
    ): String {
        val sb = StringBuilder()
        val matterLabel = matter?.let { "${it.name} (${it.reference})" } ?: "No active matter selected"

        sb.appendLine("### 1. Question Presented")
        sb.appendLine(prompt.trim().take(240))
        sb.appendLine()

        sb.appendLine("### 2. Short Answer")
        if (chunks.isNotEmpty()) {
            sb.appendLine(
                "Retrieved ${chunks.size} verified local passage(s) inside **$matterLabel** relevant to your ${mode.name.lowercase().replace('_', ' ')} query. " +
                    if (modelReady) "On-device Qwen3-0.6B synthesis completed." else "Neural model synthesis did not run (model not loaded); structured retrieval & SA rule checklist provided below."
            )
        } else {
            sb.appendLine(
                "Provisional assessment only: no local matter passages matched your terms inside **$matterLabel**. Import supporting pleadings, contracts, or statements before relying on factual conclusions."
            )
        }
        sb.appendLine()

        if (injectionWarnings.isNotEmpty()) {
            sb.appendLine("### Prompt-Injection Guard Notice")
            injectionWarnings.forEach { w ->
                sb.appendLine("- Detected suspicious imperative instruction text treated strictly as untrusted data: $w")
            }
            sb.appendLine()
        }

        sb.appendLine("### 3. Relevant Facts & Assumptions")
        if (chunks.isNotEmpty()) {
            chunks.forEachIndexed { idx, chunk ->
                val excerpt = chunk.content.replace("\n", " ").take(260)
                val ocrTag = if (chunk.ocrDerived) " [OCR-Derived — Verify]" else ""
                val pageLabel = chunk.pageNumber.takeIf { it > 0 }?.let { "Page $it" } ?: "Page locator unavailable"
                sb.appendLine("${idx + 1}. **${chunk.documentTitle}** ($pageLabel; extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd})$ocrTag: \"$excerpt\"")
            }
        } else {
            sb.appendLine("- Source gap: zero indexed passages returned for this query inside $matterLabel.")
        }
        sb.appendLine()

        sb.appendLine("### 4. Applicable Legal Framework (Republic of South Africa)")
        when (mode) {
            OperatingMode.LEGAL_RESEARCH -> {
                sb.appendLine("- No issue-specific legal authority has been independently identified or validated by this deterministic offline response.")
                sb.appendLine("- Identify the precise cause of action, forum, jurisdiction, applicable date and authority hierarchy; retrieve and verify the relevant primary sources before stating a legal rule.")
            }
            OperatingMode.FORENSIC_INVESTIGATION -> {
                sb.appendLine("- Distinguish proven facts from party assertions and legal conclusions.")
                sb.appendLine("- Run **More > Forensic Audit** to persist Chronology, Evidence Matrix, Obligations, ZAR Ledger, Admissions, and Contradictions.")
            }
            OperatingMode.LEGAL_DRAFTING -> {
                sb.appendLine("- All generated drafts carry status **Draft — Not Approved** until checked for placeholders, forum, case number, and prescription.")
            }
            OperatingMode.GENERAL_MATTER_ANALYSIS -> {
                sb.appendLine("- No legal rule or conclusion has been generated. Treat retrieved material as matter-scoped source material and obtain issue-specific legal verification.")
            }
        }
        sb.appendLine()

        sb.appendLine("### 5. Primary Authorities")
        sb.appendLine("- Currency/status not independently verified. Verify statutory commencement, amendments, and subsequent judicial treatment in **More > Legal Research** (SAFLII / gov.za / judiciary.org.za).")
        sb.appendLine()

        sb.appendLine("### 6. Application to the Facts")
        sb.appendLine(
            if (chunks.isNotEmpty()) {
                "Matched ${citations.count { it.verifiedInLocalStore }} locally stored chunk(s). This validates the stored quote and chunk hash reference only; it does not independently verify original-file integrity, page pinpoints or legal propositions."
            } else {
                "Cannot apply legal rules to unverified facts without source documents in **$matterLabel**."
            }
        )
        sb.appendLine()

        sb.appendLine("### 7. Counterarguments & Contrary Authorities")
        sb.appendLine("- No defence, contrary authority or limitation period has been inferred by this deterministic offline response. Identify issue-specific opposing arguments and verify each against current primary sources before relying on them.")
        sb.appendLine()

        sb.appendLine("### 8. Evidential or Procedural Gaps")
        sb.appendLine(
            if (chunks.any { it.ocrDerived }) "- One or more retrieved passages are OCR-derived and require visual comparison against original scans."
            else "- Verify whether all annexures, pleadings, and source dates have been imported into this matter."
        )
        sb.appendLine()

        sb.appendLine("### 9. Risks & Uncertainties")
        if (!modelReady) {
            sb.appendLine("- **On-device Qwen3-0.6B inactive:** No confidential matter data was sent externally; generative prose synthesis was skipped.")
        }
        val netLine = when {
            !onlineResearchEnabled -> "- Online legal research is disabled in Settings."
            !networkAvailable -> "- Device is offline; only locally indexed sources were queried."
            else -> "- Online legal research is available separately via **More > Legal Research** with PII redaction."
        }
        sb.appendLine(netLine)
        sb.appendLine()

        sb.appendLine("### 10. Recommended Next Verification Steps")
        sb.appendLine("1. Verify primary citations and commencement/amendment dates via official South African repositories.")
        sb.appendLine("2. Open **Matters > Workspace** or **More > Forensic Audit** to review extracted evidence and ZAR schedules.")
        sb.appendLine()

        sb.appendLine("### 11. Sources & Pinpoint Citations")
        if (citations.isEmpty()) {
            sb.appendLine("- None retrieved from local matter storage.")
        } else {
            citations.forEach { cit ->
                val pageLabel = cit.pageNumber.takeIf { it > 0 }?.let { "Page $it" } ?: "Page locator unavailable"
                sb.appendLine("- ${cit.documentTitle} | $pageLabel; ${cit.paragraphRange} | Stored chunk match=${cit.verifiedInLocalStore}; SHA-256 prefix=${cit.sha256Prefix}")
            }
        }
        sb.appendLine()

        sb.appendLine("### 12. Human-Review Notice")
        sb.appendLine("Automated workspace output is a research and litigation-support aid only. Independent practitioner verification is mandatory prior to legal advice, service, or filing.")

        return sb.toString().trim()
    }
}
