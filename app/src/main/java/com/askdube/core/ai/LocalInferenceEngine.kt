package com.askdube.core.ai

import android.content.Context
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetry
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.OperatingMode
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.rag.VerifiedCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File

enum class ModelLifecycleState {
    NOT_INSTALLED,
    CONFIGURATION_UNAVAILABLE,
    DOWNLOADING,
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
    val runtimeName: String = "Cactus Compute Android SDK (ARM64)",
    val quantisation: String = "Q4 (artifact validation pending)",
    val approxSizeBytes: Long = 450_000_000L,
    val minRamBytes: Long = 1_200_000_000L,
    val contextWindowTokens: Int = 2048,
    val licence: String = "Apache-2.0 (upstream Qwen3-0.6B)",
    val artifactFileName: String = "qwen3-0.6b-q4.cactus"
)

data class InferenceStatusSnapshot(
    val lifecycleState: ModelLifecycleState,
    val descriptor: ModelDescriptor,
    val artifactPresentOnDisk: Boolean,
    val artifactSha256: String?,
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

class LocalInferenceManager(
    private val context: Context,
    private val ragEngine: LocalRagEngine
) {
    private val descriptor = ModelDescriptor()
    private val modelsDir: File by lazy { File(context.filesDir, "models").apply { mkdirs() } }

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
        val exists = modelFile.exists() && modelFile.length() > 1_000_000L

        val state = when {
            !telemetry.isArm64Supported -> ModelLifecycleState.CONFIGURATION_UNAVAILABLE
            exists -> ModelLifecycleState.INSTALLED
            else -> ModelLifecycleState.NOT_INSTALLED
        }

        val detail = when (state) {
            ModelLifecycleState.CONFIGURATION_UNAVAILABLE ->
                "Device ABI (${telemetry.supportedAbis.joinToString()}) is not ARM64; Cactus native ARM64 inference unavailable."
            ModelLifecycleState.INSTALLED ->
                "Model bundle present locally (${DateTimeUtils.formatBytes(modelFile.length())})."
            else ->
                "Qwen3-0.6B model artifact is not installed. Local FTS4 retrieval, forensic scanners, and drafting rules remain active offline."
        }

        return InferenceStatusSnapshot(
            lifecycleState = state,
            descriptor = descriptor,
            artifactPresentOnDisk = exists,
            artifactSha256 = null,
            statusDetail = detail,
            lastUpdatedAt = DateTimeUtils.nowMillis()
        )
    }

    suspend fun unloadModel() {
        _status.value = _status.value.copy(
            lifecycleState = ModelLifecycleState.UNLOADING,
            statusDetail = "Releasing inference buffers...",
            lastUpdatedAt = DateTimeUtils.nowMillis()
        )
        refreshStatus()
    }

    suspend fun removeModelArtifact(): Boolean = withContext(Dispatchers.IO) {
        val deleted = File(modelsDir, descriptor.artifactFileName).delete()
        refreshStatus()
        deleted
    }

    fun executeLocalAnalysis(
        prompt: String,
        mode: OperatingMode,
        activeMatter: MatterEntity?,
        selectedDocumentIds: Set<String>,
        onlineResearchEnabled: Boolean,
        networkAvailable: Boolean
    ): Flow<InferenceStreamEvent> = flow {
        val chunks = ragEngine.retrievePassages(
            query = prompt,
            matterId = activeMatter?.id,
            selectedDocumentIds = selectedDocumentIds,
            maxPassages = 5
        )
        val citations = ragEngine.toVerifiedCitations(chunks)
        val currentStatus = refreshStatus()

        val executionLabel = when {
            currentStatus.lifecycleState == ModelLifecycleState.READY ->
                "Local Cactus Qwen3-0.6B • On-device"
            chunks.isNotEmpty() ->
                "Local FTS4 Retrieval (${chunks.size} passage${if (chunks.size == 1) "" else "s"}) • Neural model not installed"
            else ->
                "Local Legal Rules Engine • Neural model not installed"
        }

        val response = buildStructuredLegalResponse(
            prompt = prompt,
            mode = mode,
            matter = activeMatter,
            chunks = chunks,
            citations = citations,
            modelInstalled = currentStatus.artifactPresentOnDisk,
            onlineResearchEnabled = onlineResearchEnabled,
            networkAvailable = networkAvailable
        )

        emit(InferenceStreamEvent.Completed(response, executionLabel, citations))
    }

    private fun buildStructuredLegalResponse(
        prompt: String,
        mode: OperatingMode,
        matter: MatterEntity?,
        chunks: List<DocumentChunkEntity>,
        citations: List<VerifiedCitation>,
        modelInstalled: Boolean,
        onlineResearchEnabled: Boolean,
        networkAvailable: Boolean
    ): String {
        val sb = StringBuilder()
        val matterLabel = matter?.let { "${it.name} (${it.reference})" } ?: "No active matter selected"

        sb.appendLine("### Summary")
        if (chunks.isNotEmpty()) {
            sb.appendLine(
                "Retrieved ${chunks.size} indexed passage(s) from local matter storage for **$matterLabel** matching your ${mode.name.lowercase().replace('_', ' ')} query."
            )
        } else {
            sb.appendLine(
                "No matching local document passages were found for **$matterLabel**. Below is the structured South African ${mode.name.lowercase().replace('_', ' ')} framework for your query."
            )
        }
        sb.appendLine()

        sb.appendLine("### Facts & Retrieved Source Material")
        if (chunks.isNotEmpty()) {
            chunks.forEachIndexed { idx, chunk ->
                val excerpt = chunk.content.replace("\n", " ").take(260)
                sb.appendLine("${idx + 1}. **${chunk.documentTitle}** (Page ${chunk.pageNumber}, paras ${chunk.paragraphStart}-${chunk.paragraphEnd}): \"$excerpt\"")
            }
        } else {
            sb.appendLine("- Insufficient local document evidence: import or select relevant pleadings, contracts, affidavits, or statements in the **Library** or **Source Selector** to ground factual propositions.")
        }
        sb.appendLine()

        sb.appendLine("### Applicable Law (Republic of South Africa)")
        when (mode) {
            OperatingMode.LEGAL_RESEARCH -> {
                sb.appendLine("- **Jurisdiction default:** Republic of South Africa (Constitution of the Republic of South Africa, 1996; national legislation; Uniform Rules of Court / Magistrates' Courts Rules; binding SCA & Constitutional Court precedent).")
                sb.appendLine("- **Currency notice:** Verify amendment, commencement, and subsequent judicial treatment via official primary sources (gov.za, judiciary.org.za, SAFLII) before relying on any proposition.")
            }
            OperatingMode.FORENSIC_INVESTIGATION -> {
                sb.appendLine("- **Evidence discipline:** Distinguish verified source facts, party assertions, legal propositions, and unresolved gaps. Do not infer missing dates or attribute dishonesty automatically.")
                sb.appendLine("- **Workflow:** Use the **Forensic Audit** workspace under **More** to generate a persisted Chronology, Financial Reconciliation (ZAR), and Contradiction Matrix from these documents.")
            }
            OperatingMode.LEGAL_DRAFTING -> {
                sb.appendLine("- **Drafting standard:** Every draft remains **Draft — Not Approved** until reviewed and explicitly approved by a responsible practitioner.")
                sb.appendLine("- **Mandatory verification:** Confirm court division, case number, party citations, prescription/statutory notice deadlines, and relief sought prior to filing or service.")
            }
            OperatingMode.GENERAL_MATTER_ANALYSIS -> {
                sb.appendLine("- **Matter scope:** Analysis is strictly confined to **$matterLabel** to preserve client confidentiality and prevent cross-matter contamination.")
            }
        }
        sb.appendLine()

        sb.appendLine("### Analysis")
        sb.appendLine("Query focus: _\"${prompt.trim().take(180)}\"_")
        if (chunks.isNotEmpty()) {
            sb.appendLine("- Matched ${citations.size} verified local citation(s) with SHA-256 provenance.")
            sb.appendLine("- Tap any citation chip below to inspect the exact extracted passage, page locator, and document hash.")
        } else {
            sb.appendLine("- No local passages matched the query terms directly. Consider importing documents into this matter or running a de-identified search in **Legal Research**.")
        }
        sb.appendLine()

        sb.appendLine("### Limitations & System Transparency")
        if (!modelInstalled) {
            sb.appendLine("- **On-device generative model not installed:** The Cactus Compute `Qwen3-0.6B` bundle is not yet provisioned on this device, so neural prose synthesis did not run. No confidential data was sent to any external AI provider.")
        }
        val researchNote = when {
            !onlineResearchEnabled -> "Online legal research is currently disabled in Settings."
            !networkAvailable -> "Device is offline; operating strictly on local indexed sources."
            else -> "Online legal research is enabled via the separate **Research** workspace with query de-identification."
        }
        sb.appendLine("- $researchNote")
        sb.appendLine()

        sb.appendLine("### Next Steps")
        if (chunks.isEmpty()) {
            sb.appendLine("1. Import relevant PDF, DOCX, TXT, or pasted text into **$matterLabel**.")
        } else {
            sb.appendLine("1. Inspect the verified citation chips below to confirm source context.")
        }
        sb.appendLine("2. Open **More > Forensic Audit** to extract timelines and financial schedules, or **More > Drafts** to prepare an editable legal document.")

        return sb.toString().trim()
    }
}
