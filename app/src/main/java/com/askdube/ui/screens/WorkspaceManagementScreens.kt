package com.askdube.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.askdube.BuildConfig
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.WorkflowRunEntity
import com.askdube.core.datastore.ThemeMode
import com.askdube.core.datastore.UserPreferences
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.security.BiometricCapability
import com.askdube.core.security.KeystoreStatus
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.SectionHeader
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@Composable
fun WorkflowsScreen(
    workflowRuns: List<WorkflowRunEntity>,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = { AskDubeTopBar(title = "Workflows & Skills", subtitle = "Pack ${SkillRegistry.promptPackVersion}", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionHeader("Recent Workflow Executions (${workflowRuns.size})") }
            if (workflowRuns.isEmpty()) {
                item {
                    Text("No workflow runs recorded yet. Start a Forensic Audit to see stage execution logs.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                items(workflowRuns, key = { it.id }) { run ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(run.workflowName, fontWeight = FontWeight.SemiBold)
                                StatusBadge(run.status, BadgeTone.INFO)
                            }
                            Text("Skill: ${run.skillId} • Stage: ${run.currentStage} (${run.completedStagesCount}/${run.totalStagesCount})", style = MaterialTheme.typography.bodySmall)
                            if (run.summaryOutput.isNotBlank()) {
                                Text(run.summaryOutput, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            item { SectionHeader("Versioned Skill Registry (Read-Only)") }
            items(SkillRegistry.skills, key = { it.skillId }) { skill ->
                Card(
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
    onBack: () -> Unit,
    onExportReport: (Uri, String, String) -> Unit
) {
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
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) onExportReport(uri, reportMarkdown, "AskDube_Report.md")
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Reports & Exports", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PrimaryNavyButton(
                    text = "Export Matter & Audit Report (.md)",
                    icon = Icons.Default.Download,
                    onClick = { exportLauncher.launch("AskDube_Matter_Report.md") },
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudConnectionsScreen(
    providers: List<CloudProviderEntity>,
    onBack: () -> Unit,
    onConfigureS3: (CloudProviderEntity, String, String, String, String) -> Unit,
    onDisconnect: (CloudProviderEntity) -> Unit,
    onToggleWifiOnly: (CloudProviderEntity) -> Unit
) {
    var s3EditingProvider by remember { mutableStateOf<CloudProviderEntity?>(null) }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Cloud Storage Connections", subtitle = "Explicit Configuration Required", onBack = onBack) }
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
                        text = "Confidential files are encrypted locally with Android Keystore AES-256-GCM before upload. OAuth drives require registered developer client IDs; S3-compatible buckets can be configured below.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            items(providers, key = { it.providerId }) { provider ->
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
                                label = if (provider.connectionStatus == "Not configured") "Not Configured" else "Configured",
                                tone = if (provider.connectionStatus == "Not configured") BadgeTone.NEUTRAL else BadgeTone.INFO
                            )
                        }
                        if (provider.endpointOrBucket.isNotBlank()) {
                            Text("Target: ${provider.endpointOrBucket}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(provider.limitationNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Wi-Fi only sync", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = provider.wifiOnlySync, onCheckedChange = { onToggleWifiOnly(provider) })
                            }
                            if (provider.category.contains("S3")) {
                                Row {
                                    if (provider.connectionStatus != "Not configured") {
                                        TextButton(onClick = { onDisconnect(provider) }) { Text("Disconnect") }
                                    }
                                    TextButton(onClick = { s3EditingProvider = provider }) { Text("Configure") }
                                }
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
        ModalBottomSheet(onDismissRequest = { s3EditingProvider = null }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Configure ${provider.displayName}", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("HTTPS Endpoint") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(region, { region = it }, label = { Text("Region (e.g. af-south-1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bucket, { bucket = it }, label = { Text("Bucket Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(accessKey, { accessKey = it }, label = { Text("Access Key (Stored Keystore-Encrypted)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Encrypted Config", {
                    onConfigureS3(provider, endpoint, region, bucket, accessKey)
                    s3EditingProvider = null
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
                            tone = if (inferenceStatus.artifactPresentOnDisk) BadgeTone.SUCCESS else BadgeTone.INFO
                        )
                        Text("Runtime: ${inferenceStatus.descriptor.runtimeName}")
                        Text("Quantisation: ${inferenceStatus.descriptor.quantisation}")
                        Text("Context Window: ${inferenceStatus.descriptor.contextWindowTokens} tokens")
                        Text("Approx Artifact Size: ${DateTimeUtils.formatBytes(inferenceStatus.descriptor.approxSizeBytes)}")
                        Text("Licence: ${inferenceStatus.descriptor.licence}")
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryOutlinedButton("Unload Buffers", onUnloadModel, Modifier.weight(1f))
                    SecondaryOutlinedButton(
                        text = "Remove Model",
                        enabled = inferenceStatus.artifactPresentOnDisk,
                        onClick = { showRemoveConfirm = true },
                        modifier = Modifier.weight(1f)
                    )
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
    onBack: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleOnlineResearch: (Boolean) -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit
) {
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
                    }
                }
            }

            item { SectionHeader("Network & Research") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsToggleRow("Offline-Only Mode", preferences.offlineOnlyMode, onToggleOfflineMode, "offline_mode_switch")
                        SettingsToggleRow("Online Legal Research Enabled", preferences.onlineResearchEnabled, onToggleOnlineResearch, "online_research_switch")
                    }
                }
            }

            item { SectionHeader("Appearance & Accessibility") }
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
                        SettingsToggleRow("Reduced Motion", preferences.reducedMotion, onToggleReducedMotion)
                        SettingsToggleRow("Haptic Feedback", preferences.hapticFeedbackEnabled, onToggleHaptics)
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
                        Text("1. Create a Matter under Matters to keep client documents isolated.")
                        Text("2. Import PDF, DOCX, TXT, MD, or pasted text in Library for local FTS4 indexing and SHA-256 verification.")
                        Text("3. Run Forensic Audit to extract chronologies, ZAR financials, obligations, and contradiction candidates.")
                        Text("4. Use Legal Research for de-identified SA primary source lookups.")
                        Text("5. Draft and explicitly review/approve legal documents before SAF export.")
                    }
                }
            }
        }
    }
}
