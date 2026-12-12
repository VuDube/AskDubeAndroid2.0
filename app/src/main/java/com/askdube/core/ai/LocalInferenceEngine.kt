package com.askdube.core.ai

import android.content.Context
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetry
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.OperatingMode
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
    RUNTIME_NOT_INTEGRATED,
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
    val pinnedRevision: String = "Not pinned — compatible Cactus artifact not verified",
    val runtimeName: String = "Cactus Android JNI — integration pending",
    val quantisation: String = "Unverified — do not download or infer",
    val approxSizeBytes: Long = 0L,
    val minRamBytes: Long = 1_200_000_000L,
    val contextWindowTokens: Int = 2048,
    val licence: String = "Not verified — model artifact not selected",
    val artifactFileName: String = "qwen3-0.6b-unverified.model",
    val defaultSourceUrl: String = ""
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
 * Verifies whether Cactus Compute native JNI library (`libcactus.so`) is bundled in the APK
 * and ready for ARM64 execution. Never pretends native inference is active when absent.
 */
object CactusNativeBridge {
    // The repository currently has no Cactus Kotlin/JNI lifecycle bindings. Merely loading
    // a shared object cannot initialise a model or execute inference.
    const val RUNTIME_API_INTEGRATED = false

    fun isNativeLibraryBundled(): Boolean {
        return runCatching {
            System.loadLibrary("cactus")
            true
        }.getOrDefault(false)
    }
}

class LocalInferenceManager(
    private val context: Context,
    private val ragEngine: LocalRagEngine
) {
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
            !CactusNativeBridge.RUNTIME_API_INTEGRATED -> ModelLifecycleState.RUNTIME_NOT_INTEGRATED
            exists && modelInitialisedInMemory && nativeBundled -> ModelLifecycleState.READY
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
            ModelLifecycleState.RUNTIME_NOT_INTEGRATED ->
                "Cactus Kotlin/JNI model lifecycle is not integrated and no compatible model artifact is pinned. Model download and inference are disabled; local FTS4 retrieval and deterministic tools remain available."
            ModelLifecycleState.READY ->
                "Model loaded in RAM (${DateTimeUtils.formatBytes(modelFile.length())}) • Cactus JNI active."
            ModelLifecycleState.INSTALLED ->
                if (nativeBundled) {
                    "Model bundle verified locally (${DateTimeUtils.formatBytes(modelFile.length())}). Tap Initialise to load."
                } else {
                    "Model artifact present (${DateTimeUtils.formatBytes(modelFile.length())}), awaiting Cactus Compute native AAR/JNI library integration."
                }
            ModelLifecycleState.DOWNLOAD_PAUSED ->
                "Download paused at ${DateTimeUtils.formatBytes(partFile.length())}. Tap Resume to continue."
            else ->
                "Qwen3-0.6B artifact is not installed. FTS4 retrieval, forensic scanners, and SA drafting remain active offline."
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

    suspend fun downloadModel(sourceUrl: String = descriptor.defaultSourceUrl, expectedSha256: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!CactusNativeBridge.RUNTIME_API_INTEGRATED) {
                return@withContext Result.failure(IllegalStateException(
                    "Model download is disabled until the Cactus runtime binding, compatible model artifact and immutable SHA-256 manifest are verified."
                ))
            }
            runCatching {
                require(!expectedSha256.isNullOrBlank() && expectedSha256.matches(Regex("[A-Fa-f0-9]{64}"))) {
                    "A pinned 64-character SHA-256 digest is required before model download."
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

                val conn = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 20000
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                val code = conn.responseCode
                if (code !in setOf(200, 206)) {
                    conn.disconnect()
                    error("Download server returned HTTP $code.")
                }

                val append = (code == 206 && existingBytes > 0L)
                val total = (conn.contentLengthLong.takeIf { it > 0 }?.plus(if (append) existingBytes else 0L))
                    ?: descriptor.approxSizeBytes

                var downloaded = if (append) existingBytes else 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        val buf = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            if (downloadPausedFlag) {
                                conn.disconnect()
                                _status.value = _status.value.copy(
                                    lifecycleState = ModelLifecycleState.DOWNLOAD_PAUSED,
                                    downloadedBytes = downloaded,
                                    totalDownloadBytes = total,
                                    downloadProgress = if (total > 0) downloaded.toFloat() / total else 0f,
                                    statusDetail = "Paused at ${DateTimeUtils.formatBytes(downloaded)}.",
                                    lastUpdatedAt = DateTimeUtils.nowMillis()
                                )
                                return@runCatching
                            }
                            output.write(buf, 0, read)
                            downloaded += read
                            _status.value = _status.value.copy(
                                lifecycleState = ModelLifecycleState.DOWNLOADING,
                                downloadedBytes = downloaded,
                                totalDownloadBytes = total,
                                downloadProgress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f,
                                statusDetail = "Downloading ${DateTimeUtils.formatBytes(downloaded)} / ${DateTimeUtils.formatBytes(total)}",
                                lastUpdatedAt = DateTimeUtils.nowMillis()
                            )
                        }
                    }
                }
                conn.disconnect()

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
                partFile.renameTo(finalFile)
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
            require(CactusNativeBridge.RUNTIME_API_INTEGRATED) {
                "Cactus model initialisation is disabled until the real JNI lifecycle API is integrated and tested."
            }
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
                error("Cactus Compute native ARM64 library (`libcactus.so`) is not bundled in this APK.")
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
                "Local FTS4 Retrieval (${chunks.size} passage${if (chunks.size == 1) "" else "s"}) • Neural model not active"
            else ->
                "Local SA Legal Rules Engine (${pack.manifest.version}) • Neural model not active"
        }

        val response = build12PartLegalResponse(
            prompt = prompt,
            mode = mode,
            matter = activeMatter,
            chunks = chunks,
            citations = citations,
            injectionWarnings = injectionCheck.injectionSignalsDetected,
            modelReady = currentStatus.lifecycleState == ModelLifecycleState.READY,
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
                sb.appendLine("${idx + 1}. **${chunk.documentTitle}** (Page ${chunk.pageNumber}, paras ${chunk.paragraphStart}-${chunk.paragraphEnd})$ocrTag: \"$excerpt\"")
            }
        } else {
            sb.appendLine("- Source gap: zero indexed passages returned for this query inside $matterLabel.")
        }
        sb.appendLine()

        sb.appendLine("### 4. Applicable Legal Framework (Republic of South Africa)")
        when (mode) {
            OperatingMode.LEGAL_RESEARCH -> {
                sb.appendLine("- Constitution of the Republic of South Africa, 1996 (supremacy clause s2, Bill of Rights)")
                sb.appendLine("- Relevant national legislation, Uniform Rules of Court / Magistrates' Courts Rules, and binding Constitutional Court / SCA / High Court precedent.")
            }
            OperatingMode.FORENSIC_INVESTIGATION -> {
                sb.appendLine("- Distinguish proven facts from party assertions and legal conclusions.")
                sb.appendLine("- Run **More > Forensic Audit** to persist Chronology, Evidence Matrix, Obligations, ZAR Ledger, Admissions, and Contradictions.")
            }
            OperatingMode.LEGAL_DRAFTING -> {
                sb.appendLine("- All generated drafts carry status **Draft — Not Approved** until checked for placeholders, forum, case number, and prescription.")
            }
            OperatingMode.GENERAL_MATTER_ANALYSIS -> {
                sb.appendLine("- Strict matter isolation enforced for **$matterLabel** under POPIA & attorney-client confidentiality safeguards.")
            }
        }
        sb.appendLine()

        sb.appendLine("### 5. Primary Authorities")
        sb.appendLine("- Currency/status not independently verified. Verify statutory commencement, amendments, and subsequent judicial treatment in **More > Legal Research** (SAFLII / gov.za / judiciary.org.za).")
        sb.appendLine()

        sb.appendLine("### 6. Application to the Facts")
        sb.appendLine(
            if (chunks.isNotEmpty()) {
                "Matched ${citations.count { it.verifiedInLocalStore }} SHA-256 verified local citation(s). Tap citation chips below to inspect original page locators."
            } else {
                "Cannot apply legal rules to unverified facts without source documents in **$matterLabel**."
            }
        )
        sb.appendLine()

        sb.appendLine("### 7. Counterarguments & Contrary Authorities")
        sb.appendLine("- Assess potential defences, statutory notice non-compliance, prescription (Prescription Act 68 of 1969), or competing factual explanations before filing.")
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
                sb.appendLine("- ${cit.documentTitle} | Page ${cit.pageNumber}, ${cit.paragraphRange} | SHA-256 ${cit.sha256Prefix} | Verified=${cit.verifiedInLocalStore}")
            }
        }
        sb.appendLine()

        sb.appendLine("### 12. Human-Review Notice")
        sb.appendLine("Automated workspace output is a research and litigation-support aid only. Independent practitioner verification is mandatory prior to legal advice, service, or filing.")

        return sb.toString().trim()
    }
}
