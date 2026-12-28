package com.askdube.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.askdube.BuildConfig
import com.askdube.R
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.ai.ModelLifecycleState
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.ExportArtifactEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.PasskeyCredentialRefEntity
import com.askdube.core.database.SyncConflictEntity
import com.askdube.core.database.SyncJobEntity
import com.askdube.core.database.WorkflowRunEntity
import com.askdube.core.database.WorkflowStepEntity
import com.askdube.core.datastore.ThemeMode
import com.askdube.core.datastore.UserPreferences
import com.askdube.core.drafting.ExportFormat
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.security.BiometricCapability
import com.askdube.core.security.KeystoreStatus
import com.askdube.core.security.PasskeyBackendState
import com.askdube.core.security.PasskeyCredentialManager
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.SectionHeader
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy
import kotlin.math.roundToInt

@Composable
fun WorkflowsScreen(
    workflowRuns: List<WorkflowRunEntity>,
    selectedWorkflowSteps: List<WorkflowStepEntity>,
    onSelectWorkflowRun: (String?) -> Unit,
    onBack: () -> Unit
) {
    var expandedRunId by remember { mutableStateOf<String?>(null) }
    var expandedSkillId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = "Workflows & Skills",
                subtitle = SkillRegistry.currentPackSummary(),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionHeader("Persisted Workflow Runs (${workflowRuns.size})") }
            if (workflowRuns.isEmpty()) {
                item {
                    Text(
                        "No workflow runs recorded yet. Start a 9-Stage Forensic Audit to inspect persisted step telemetry.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                items(workflowRuns, key = { it.id }) { run ->
                    val isExpanded = expandedRunId == run.id
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (isExpanded) null else run.id
                                expandedRunId = next
                                onSelectWorkflowRun(next)
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (isExpanded) PrimaryNavy else MaterialTheme.colorScheme.outline)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(run.workflowName, fontWeight = FontWeight.SemiBold)
                                StatusBadge(run.status, BadgeTone.INFO)
                            }
                            Text(
                                "Skill: ${run.skillId} • Stage: ${run.currentStage} (${run.completedStagesCount}/${run.totalStagesCount})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (run.summaryOutput.isNotBlank()) {
                                Text(run.summaryOutput, style = MaterialTheme.typography.bodySmall)
                            }
                            if (isExpanded) {
                                Spacer(Modifier.height(4.dp))
                                Text("Persisted Stage Ledger:", style = MaterialTheme.typography.labelLarge)
                                if (selectedWorkflowSteps.isEmpty()) {
                                    Text("Loading step records...", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    selectedWorkflowSteps.forEach { step ->
                                        Text(
                                            "${step.stepIndex}. ${step.stepName} [${step.status}] — ${step.detailNote}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            } else {
                                Text("Tap to inspect stage ledger", style = MaterialTheme.typography.labelSmall, color = PrimaryNavy)
                            }
                        }
                    }
                }
            }

            item { SectionHeader("Verified Skill Registry (${SkillRegistry.skills.size} Skills)") }
            if (SkillRegistry.skills.isEmpty()) {
                item {
                    Text(
                        "No verified prompt pack is loaded. Skills are unavailable until all prompt assets pass integrity verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            items(SkillRegistry.skills, key = { it.skillId }) { skill ->
                val isExpanded = expandedSkillId == skill.skillId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedSkillId = if (isExpanded) null else skill.skillId },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(skill.name, fontWeight = FontWeight.SemiBold)
                            Text("v${skill.version}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(skill.purpose, style = MaterialTheme.typography.bodySmall)
                        Text("Status: ${skill.status}", style = MaterialTheme.typography.labelMedium, color = PrimaryNavy)
                        if (isExpanded) {
                            Text("Inputs: ${skill.requiredInputs}", style = MaterialTheme.typography.bodySmall)
                            Text("Output: ${skill.expectedOutput}", style = MaterialTheme.typography.bodySmall)
                            if (skill.schemaId.isNotBlank()) {
                                Text("Schema: ${skill.schemaId}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (skill.safetyRequirements.isNotBlank()) {
                                Text("Safety: ${skill.safetyRequirements}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (skill.failureBehavior.isNotBlank()) {
                                Text("Failure mode: ${skill.failureBehavior}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportsScreen(
    activeMatter: MatterEntity?,
    matters: List<MatterEntity>,
    documents: List<DocumentEntity>,
    drafts: List<DraftEntity>,
    auditEvents: List<AuditEventEntity>,
    exportArtifacts: List<ExportArtifactEntity>,
    onBack: () -> Unit,
    onExportFormatted: (Uri, String, String, ExportFormat) -> Unit
) {
    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }

    val reportTitle = activeMatter?.let { "AskDube_${it.reference}_Report" } ?: "AskDube_Workspace_Report"
    val reportMarkdown = remember(activeMatter, matters, documents, drafts, auditEvents) {
        buildString {
            appendLine("# ASKDUBE WORKSPACE & MATTER REPORT")
            appendLine("Generated: ${DateTimeUtils.formatDateTime(DateTimeUtils.nowMillis())}")
            appendLine("Jurisdiction: Republic of South Africa")
            appendLine()
            if (activeMatter != null) {
                appendLine("## Active Matter: ${activeMatter.name} (${activeMatter.reference})")
                appendLine("- Type: ${activeMatter.type} | Status: ${activeMatter.status}")
                appendLine("- Court: ${activeMatter.courtOrForum.ifBlank { "Not specified" }}")
                appendLine("- Case No: ${activeMatter.caseNumber.ifBlank { "Not specified" }}")
            } else {
                appendLine("## Workspace Summary (${matters.size} Matters)")
            }
            appendLine()
            appendLine("## Document Inventory (${documents.size})")
            documents.take(25).forEach { d ->
                appendLine("- ${d.fileName} | ${d.state} | SHA-256 ${d.sha256Hash.take(12)} | ${d.chunkCount} chunks")
            }
            appendLine()
            appendLine("## Drafts (${drafts.size})")
            drafts.take(20).forEach { dr ->
                appendLine("- ${dr.title} | ${dr.approvalStatus} | v${dr.versionNumber}")
            }
            appendLine()
            appendLine("## Recent Audit Log (${auditEvents.size})")
            auditEvents.take(20).forEach { ev ->
                appendLine("- [${DateTimeUtils.formatDateTime(ev.createdAt)}] ${ev.eventType}: ${ev.description}")
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) onExportFormatted(uri, reportTitle, reportMarkdown, selectedFormat)
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Reports & Exports", subtitle = "${exportArtifacts.size} exported artifacts", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader("Select Export Format")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.extension.uppercase()) }
                        )
                    }
                }
            }
            item {
                PrimaryNavyButton(
                    text = "Export Matter & Audit Report (.${selectedFormat.extension})",
                    icon = Icons.Default.Download,
                    onClick = { exportLauncher.launch("${reportTitle}.${selectedFormat.extension}") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_report_button")
                )
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(reportMarkdown, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp))
                }
            }
            if (exportArtifacts.isNotEmpty()) {
                item { SectionHeader("Verified Export History (${exportArtifacts.size})") }
                items(exportArtifacts, key = { it.id }) { art ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${art.title} (${art.format})", fontWeight = FontWeight.SemiBold)
                            Text("SHA-256: ${art.sha256Hash.take(24)}...", style = MaterialTheme.typography.bodySmall)
                            Text("${art.destinationLabel} • ${DateTimeUtils.formatDateTime(art.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudConnectionsScreen(
    providers: List<CloudProviderEntity>,
    syncJobs: List<SyncJobEntity>,
    unresolvedConflicts: List<SyncConflictEntity>,
    onBack: () -> Unit,
    onConfigureS3: (CloudProviderEntity, String, String, String, String, String) -> Unit,
    onVerifyS3: (CloudProviderEntity) -> Unit,
    onConfigureOAuth: (CloudProviderEntity, String) -> Unit,
    onDisconnect: (CloudProviderEntity) -> Unit,
    onToggleWifiOnly: (CloudProviderEntity) -> Unit,
    onResolveConflict: (SyncConflictEntity, String) -> Unit
) {
    var s3EditingProvider by remember { mutableStateOf<CloudProviderEntity?>(null) }
    var oauthEditingProvider by remember { mutableStateOf<CloudProviderEntity?>(null) }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Cloud Storage & Sync", subtitle = "S3 connection setup • Backup and sync disabled", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(
                        text = "Stage 1 enables only S3 credential setup, connection verification and disconnection; each action requires biometric or device-credential reauthentication. Upload, download, backup, sync and conflict resolution remain disabled. Persistent originals use AKD1 authenticated encryption and the Room vault uses SQLCipher; import temporarily stages plaintext in app-private cache and removes it on normal completion. Portable vault-key recovery and provider transfer acceptance are not complete. Do not upload confidential legal material. Google Drive, OneDrive, SharePoint and Dropbox OAuth flows are not yet implemented.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (unresolvedConflicts.isNotEmpty()) {
                item { SectionHeader("Unresolved Sync Conflicts (${unresolvedConflicts.size})") }
                items(unresolvedConflicts, key = { it.id }) { conflict ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Conflict: ${conflict.fileName}", fontWeight = FontWeight.SemiBold)
                            Text("Local v${conflict.localVersion} (${conflict.localSha256.take(10)}) vs Remote (${conflict.remoteHashOrEtag.take(10)})", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = false, onClick = { onResolveConflict(conflict, "KEEP_BOTH") }) { Text("Keep Both") }
                                TextButton(enabled = false, onClick = { onResolveConflict(conflict, "KEEP_LOCAL") }) { Text("Keep Local") }
                                TextButton(enabled = false, onClick = { onResolveConflict(conflict, "KEEP_REMOTE") }) { Text("Keep Remote") }
                            }
                        }
                    }
                }
            }

            item { SectionHeader("Storage Providers (${providers.size})") }
            items(providers, key = { it.providerId }) { provider ->
                val isS3 = provider.category.contains("S3")
                val isConfigured = provider.connectionStatus != "Not configured"
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(provider.displayName, fontWeight = FontWeight.SemiBold)
                                Text(provider.category, style = MaterialTheme.typography.bodySmall)
                            }
                            StatusBadge(
                                label = provider.connectionStatus,
                                tone = when {
                                    provider.connectionStatus.contains("verified", ignoreCase = true) -> BadgeTone.SUCCESS
                                    provider.connectionStatus.contains("Failed", true) -> BadgeTone.ERROR
                                    isConfigured -> BadgeTone.INFO
                                    else -> BadgeTone.NEUTRAL
                                }
                            )
                        }
                        if (provider.endpointOrBucket.isNotBlank()) {
                            Text("Target: ${provider.endpointOrBucket}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(provider.limitationNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Wi-Fi only sync", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = provider.wifiOnlySync, onCheckedChange = { onToggleWifiOnly(provider) }, enabled = false)
                            }
                            Row {
                                if (isConfigured) {
                                    TextButton(enabled = isS3, onClick = { onDisconnect(provider) }) { Text("Disconnect") }
                                }
                                if (isS3) {
                                    if (isConfigured) {
                                        TextButton(enabled = true, onClick = { onVerifyS3(provider) }) { Text("Verify") }
                                    }
                                    TextButton(enabled = true, onClick = { s3EditingProvider = provider }) { Text("Configure") }
                                } else {
                                    TextButton(enabled = false, onClick = { oauthEditingProvider = provider }) { Text("OAuth pending") }
                                }
                            }
                        }
                    }
                }
            }

            if (syncJobs.isNotEmpty()) {
                item { SectionHeader("Encrypted Sync Queue (${syncJobs.size})") }
                items(syncJobs, key = { it.id }) { job ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${job.providerId} • ${job.operationType}", fontWeight = FontWeight.Medium)
                                StatusBadge(job.status, if (job.status == "SUCCEEDED") BadgeTone.SUCCESS else BadgeTone.INFO)
                            }
                            Text("${DateTimeUtils.formatBytes(job.bytesTransferred)} / ${DateTimeUtils.formatBytes(job.totalBytes)} • Key: ${job.opaqueObjectKey.ifBlank { "pending" }}", style = MaterialTheme.typography.bodySmall)
                            if (!job.errorDetail.isNullOrBlank()) {
                                Text(job.errorDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    s3EditingProvider?.let { provider ->
        var endpoint by remember { mutableStateOf(provider.accountLabel) }
        var region by remember { mutableStateOf("af-south-1") }
        var bucket by remember { mutableStateOf("") }
        var accessKey by remember { mutableStateOf("") }
        var secretKey by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { s3EditingProvider = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Configure ${provider.displayName}", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("HTTPS Endpoint (e.g. https://s3.af-south-1.amazonaws.com)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(region, { region = it }, label = { Text("Region (e.g. af-south-1 / auto)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bucket, { bucket = it }, label = { Text("Bucket Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(accessKey, { accessKey = it }, label = { Text("Access Key ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = secretKey,
                    onValueChange = { secretKey = it },
                    label = { Text("Secret Access Key (Encrypted via Android Keystore)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PrimaryNavyButton("Save Encrypted S3 Config", {
                    onConfigureS3(provider, endpoint, region, bucket, accessKey, secretKey)
                    s3EditingProvider = null
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    oauthEditingProvider?.let { provider ->
        var clientId by remember { mutableStateOf(provider.accountLabel) }
        ModalBottomSheet(onDismissRequest = { oauthEditingProvider = null }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${provider.displayName} Public OAuth 2.0 PKCE Client", style = MaterialTheme.typography.titleMedium)
                Text("No OAuth client secrets are embedded in the APK. Enter your registered public client identifier:", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(clientId, { clientId = it }, label = { Text("Public OAuth Client ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Client ID", {
                    onConfigureOAuth(provider, clientId)
                    oauthEditingProvider = null
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun ModelManagementScreen(
    inferenceStatus: InferenceStatusSnapshot,
    telemetry: DeviceTelemetrySnapshot,
    onBack: () -> Unit,
    onDownloadModel: () -> Unit,
    onPauseDownload: () -> Unit,
    onInitialiseModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onRemoveModel: () -> Unit
) {
    var showRemoveConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AskDubeTopBar(title = "AI Model Management", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(inferenceStatus.descriptor.modelId, style = MaterialTheme.typography.titleLarge)
                        StatusBadge(
                            label = inferenceStatus.lifecycleState.name.replace("_", " "),
                            tone = when (inferenceStatus.lifecycleState) {
                                ModelLifecycleState.READY -> BadgeTone.SUCCESS
                                ModelLifecycleState.FAILED,
                                ModelLifecycleState.INSUFFICIENT_RESOURCES -> BadgeTone.ERROR
                                else -> BadgeTone.INFO
                            }
                        )
                        if (inferenceStatus.lifecycleState == ModelLifecycleState.DOWNLOADING ||
                            inferenceStatus.lifecycleState == ModelLifecycleState.DOWNLOAD_PAUSED
                        ) {
                            LinearProgressIndicator(
                                progress = { inferenceStatus.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${DateTimeUtils.formatBytes(inferenceStatus.downloadedBytes)} / ${DateTimeUtils.formatBytes(inferenceStatus.totalDownloadBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text("Runtime: ${inferenceStatus.descriptor.runtimeName}")
                        Text("Pinned Artifact: ${inferenceStatus.descriptor.pinnedRevision}", style = MaterialTheme.typography.bodySmall)
                        Text("Quantisation: ${inferenceStatus.descriptor.quantisation}")
                        Text("Context Window: ${inferenceStatus.descriptor.contextWindowTokens} tokens")
                        Text(
                            "Artifact Size: " + inferenceStatus.descriptor.approxSizeBytes
                                .takeIf { it > 0L }
                                ?.let(DateTimeUtils::formatBytes)
                                .orEmpty()
                                .ifBlank { "Pending artifact validation" }
                        )
                        Text("Licence: ${inferenceStatus.descriptor.licence}")
                        Text("Cactus JNI Library Bundled: ${if (inferenceStatus.cactusNativeLoaded) "Yes (libcactus.so loaded)" else "Not bundled in APK"}", style = MaterialTheme.typography.bodySmall)
                        inferenceStatus.artifactSha256?.let { sha ->
                            Text("Artifact SHA-256: $sha", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(inferenceStatus.statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("4 GB Device Memory Governor", style = MaterialTheme.typography.titleMedium)
                        Text("Available RAM: ${DateTimeUtils.formatBytes(telemetry.availableRamBytes)} / ${DateTimeUtils.formatBytes(telemetry.totalRamBytes)}")
                        Text("Available Storage: ${DateTimeUtils.formatBytes(telemetry.availableStorageBytes)}")
                        Text("Policy: Maximum 1 generative model loaded at a time; auto-unloads on Android trim-memory pressure.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (inferenceStatus.lifecycleState == ModelLifecycleState.DOWNLOADING) {
                            SecondaryOutlinedButton("Pause Download", onPauseDownload, Modifier.weight(1f))
                        } else if (!inferenceStatus.artifactPresentOnDisk) {
                            PrimaryNavyButton(
                                text = if (inferenceStatus.lifecycleState == ModelLifecycleState.DOWNLOAD_PAUSED) "Resume Download" else "Download unavailable",
                                icon = Icons.Default.Download,
                                enabled = inferenceStatus.descriptor.artifactValidated &&
                                    inferenceStatus.descriptor.defaultSourceUrl.isNotBlank() &&
                                    !inferenceStatus.descriptor.expectedSha256.isNullOrBlank(),
                                onClick = onDownloadModel,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            PrimaryNavyButton(
                                text = if (inferenceStatus.lifecycleState == ModelLifecycleState.READY) "Model Loaded" else "Initialise in RAM",
                                enabled = inferenceStatus.lifecycleState != ModelLifecycleState.READY,
                                onClick = onInitialiseModel,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryOutlinedButton("Unload Buffers", onUnloadModel, Modifier.weight(1f))
                        SecondaryOutlinedButton(
                            text = "Remove Model",
                            enabled = inferenceStatus.artifactPresentOnDisk || inferenceStatus.lifecycleState == ModelLifecycleState.DOWNLOAD_PAUSED,
                            onClick = { showRemoveConfirm = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showRemoveConfirm) {
        ConfirmationDialog(
            title = "Remove Local Model Artifact?",
            message = "This deletes the local Qwen3-0.6B file from device storage. Local FTS4 document retrieval and forensic scans remain functional.",
            confirmLabel = "Remove Model",
            isDestructive = true,
            onConfirm = { onRemoveModel(); showRemoveConfirm = false },
            onDismiss = { showRemoveConfirm = false }
        )
    }
}

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    keystoreStatus: KeystoreStatus,
    biometricCapability: BiometricCapability,
    passkeys: List<PasskeyCredentialRefEntity>,
    auditEvents: List<AuditEventEntity>,
    onBack: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectLockTimeout: (Int) -> Unit,
    onRegisterPasskey: () -> Unit,
    onAuthenticatePasskey: () -> Unit,
    onToggleOnlineResearch: (Boolean) -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onUpdateGatewayUrl: (String) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onChangeFontScale: (Float) -> Unit,
    onSelectPreferredExportFormat: (ExportFormat) -> Unit
) {
    var gatewayInput by remember(preferences.researchGatewayUrl) { mutableStateOf(preferences.researchGatewayUrl) }
    var fontSlider by remember(preferences.fontScaleMultiplier) { mutableFloatStateOf(preferences.fontScaleMultiplier) }
    val passkeyState = remember(preferences.researchGatewayUrl, passkeys.size) {
        PasskeyCredentialManager.inspectBackendState(preferences.researchGatewayUrl, passkeys.isNotEmpty())
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Settings & Security", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SectionHeader("Security & Encryption Status") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatusBadge(
                            label = if (keystoreStatus.masterKeyExists) "Keystore AES-256-GCM Key Active" else "Keystore Unavailable",
                            tone = if (keystoreStatus.masterKeyExists) BadgeTone.SUCCESS else BadgeTone.ERROR,
                            iconOverride = Icons.Default.Security
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Biometric / Device Lock", fontWeight = FontWeight.Medium)
                                Text("Capability: ${biometricCapability.name}", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = preferences.biometricLockEnabled,
                                onCheckedChange = onToggleBiometric,
                                enabled = biometricCapability == BiometricCapability.AVAILABLE
                            )
                        }
                        Text("Background Auto-Lock Timeout", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 1, 5, 15).forEach { mins ->
                                FilterChip(
                                    selected = preferences.lockTimeoutMinutes == mins,
                                    onClick = { onSelectLockTimeout(mins) },
                                    label = { Text(if (mins == 0) "Immediate" else "${mins}m") }
                                )
                            }
                        }
                    }
                }
            }

            item { SectionHeader("Passkeys (WebAuthn / Credential Manager)") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(
                            label = when (passkeyState) {
                                PasskeyBackendState.BACKEND_NOT_CONFIGURED -> "Relying Party Gateway Not Configured"
                                PasskeyBackendState.VERIFICATION_UNAVAILABLE -> "Server Verification Unavailable"
                                PasskeyBackendState.READY_FOR_REGISTRATION -> "Relying Party Ready — No Passkey Enrolled"
                                PasskeyBackendState.REGISTERED -> "Passkey Enrolled (${passkeys.size})"
                            },
                            tone = when (passkeyState) {
                                PasskeyBackendState.REGISTERED -> BadgeTone.SUCCESS
                                PasskeyBackendState.READY_FOR_REGISTRATION -> BadgeTone.INFO
                                PasskeyBackendState.VERIFICATION_UNAVAILABLE -> BadgeTone.WARNING
                                PasskeyBackendState.BACKEND_NOT_CONFIGURED -> BadgeTone.NEUTRAL
                            },
                            iconOverride = Icons.Default.Fingerprint
                        )
                        Text(
                            if (passkeyState == PasskeyBackendState.VERIFICATION_UNAVAILABLE) {
                                "Passkey registration and sign-in are disabled. The gateway does not yet validate WebAuthn signatures, bind challenges to sessions, prevent replay, or persist verified credentials."
                            } else {
                                "Passkeys require a configured HTTPS WebAuthn relying party with durable challenge storage and cryptographic verification."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryOutlinedButton(
                                text = "Register Passkey",
                                enabled = passkeyState == PasskeyBackendState.READY_FOR_REGISTRATION,
                                onClick = onRegisterPasskey,
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryOutlinedButton(
                                text = "Verify Passkey",
                                enabled = passkeys.isNotEmpty() && passkeyState == PasskeyBackendState.REGISTERED,
                                onClick = onAuthenticatePasskey,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (passkeys.isNotEmpty()) {
                            Text("Saved credential references are not proof of a verified passkey.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { SectionHeader("Network & Research Gateway") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsToggleRow("Offline-Only Mode", preferences.offlineOnlyMode, onToggleOfflineMode, "offline_mode_switch")
                        SettingsToggleRow("Online Legal Research Enabled", preferences.onlineResearchEnabled, onToggleOnlineResearch, "online_research_switch")
                        OutlinedTextField(
                            value = gatewayInput,
                            onValueChange = { gatewayInput = it },
                            label = { Text("Cloudflare Research Gateway HTTPS URL") },
                            placeholder = { Text("https://askdube-research-gateway.<subdomain>.workers.dev") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SecondaryOutlinedButton(
                            text = "Save Gateway URL",
                            icon = Icons.Default.CloudDone,
                            onClick = { onUpdateGatewayUrl(gatewayInput) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item { SectionHeader("Appearance, Font Scale & Export Defaults") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Theme", fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onSelectTheme(mode) },
                                    label = { Text(mode.name) }
                                )
                            }
                        }
                        Text("Reading Font Scale: ${(fontSlider * 100).roundToInt()}%", fontWeight = FontWeight.Medium)
                        Slider(
                            value = fontSlider,
                            onValueChange = { fontSlider = it },
                            onValueChangeFinished = { onChangeFontScale(fontSlider) },
                            valueRange = 0.85f..1.40f
                        )
                        Text("Default Export Format", fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = preferences.preferredExportFormat == fmt.name,
                                    onClick = { onSelectPreferredExportFormat(fmt) },
                                    label = { Text(fmt.extension.uppercase()) }
                                )
                            }
                        }
                        SettingsToggleRow("Reduced Motion", preferences.reducedMotion, onToggleReducedMotion)
                        SettingsToggleRow("Haptic Feedback", preferences.hapticFeedbackEnabled, onToggleHaptics)
                    }
                }
            }

            if (auditEvents.isNotEmpty()) {
                item { SectionHeader("Recent Local Security & Audit Events") }
                items(auditEvents.take(12), key = { it.id }) { ev ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${ev.eventType} • ${ev.actor}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(ev.description, style = MaterialTheme.typography.bodySmall)
                            Text(DateTimeUtils.formatDateTime(ev.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    switchTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
fun HelpAndDiagnosticsScreen(
    telemetry: DeviceTelemetrySnapshot,
    keystoreStatus: KeystoreStatus,
    inferenceStatus: InferenceStatusSnapshot,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showSqlCipherLicense by remember { mutableStateOf(false) }
    val thirdPartyLicenseText = remember {
        buildString {
            appendLine("SQLCipher Community Edition 4.21.0")
            appendLine(context.resources.openRawResource(R.raw.sqlcipher_community_license).bufferedReader().use { it.readText() })
            appendLine()
            appendLine("LibTomCrypt 1.18.2 — Unlicense")
            appendLine(context.resources.openRawResource(R.raw.libtomcrypt_unlicense).bufferedReader().use { it.readText() })
            appendLine()
            appendLine("SQLite — Public Domain")
            appendLine(context.resources.openRawResource(R.raw.sqlite_public_domain_notice).bufferedReader().use { it.readText() })
        }
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Help, Diagnostics & About", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("AskDube Legal Workspace", style = MaterialTheme.typography.titleLarge)
                        Text("Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                        Text("South African Criminal & Civil Litigation Workspace. Native Kotlin & Jetpack Compose.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader("Live Device Diagnostics", "Refresh", onRefresh)
                        Text("Device: ${telemetry.deviceModel}")
                        Text("Android: ${telemetry.androidVersion} (API ${telemetry.apiLevel})")
                        Text("ABIs: ${telemetry.supportedAbis.joinToString()}")
                        Text("RAM: ${DateTimeUtils.formatBytes(telemetry.availableRamBytes)} free / ${DateTimeUtils.formatBytes(telemetry.totalRamBytes)} total")
                        Text("Storage: ${DateTimeUtils.formatBytes(telemetry.availableStorageBytes)} free")
                        Text("Network: ${if (telemetry.isNetworkAvailable) "Online" else "Offline"}")
                        Text("Keystore: ${keystoreStatus.algorithm}")
                        Text("AI Runtime: ${inferenceStatus.lifecycleState.name}")
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader("Quick Guide")
                        Text("1. Create a Matter under Matters to keep client documents strictly isolated.")
                        Text("2. Import PDF, DOCX, XLSX, PPTX, RTF, HTML, CSV, TXT, MD, or images in Library with SHA-256 verification and manual OCR transcription.")
                        Text("3. Run the 9-Stage Forensic Audit to extract chronologies, ZAR financials, obligations, admissions, SA citations, and contradiction candidates.")
                        Text("4. Use Legal Research for de-identified SA primary source lookups via Cloudflare Gateway or SAFLII.")
                        Text("5. Draft, QA-check, approve, and export to PDF/MD/TXT/HTML/RTF/CSV via SAF.")
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Open-source notices", style = MaterialTheme.typography.titleMedium)
                        Text("SQLCipher for Android Community Edition 4.21.0 • LibTomCrypt 1.18.2 • SQLite")
                        Text("Copyright (c) 2008-2026, ZETETIC, LLC")
                        TextButton(onClick = { showSqlCipherLicense = !showSqlCipherLicense }) {
                            Text(if (showSqlCipherLicense) "Hide full notices" else "View full licence notices")
                        }
                        if (showSqlCipherLicense) {
                            Text(
                                thirdPartyLicenseText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp)
                                    .verticalScroll(rememberScrollState()),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
