package com.askdube.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.core.research.PrivacyAuditReport
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SectionHeader
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@Composable
fun MoreScreen(
    onNavigateResearch: () -> Unit,
    onNavigateForensics: () -> Unit,
    onNavigateWorkflows: () -> Unit,
    onNavigateDrafting: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateCloud: () -> Unit,
    onNavigateModels: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateHelp: () -> Unit
) {
    Scaffold(
        topBar = { AskDubeTopBar(title = "More", subtitle = "Legal Tools & Configuration") }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionHeader("Legal Workspace") }
            item {
                MoreNavCard("Legal Research", "De-identified SA primary sources, SAFLII & gov.za", Icons.Default.Policy, onNavigateResearch)
            }
            item {
                MoreNavCard("Forensic Investigation", "Multi-document audit, chronology, ZAR & contradictions", Icons.Default.FactCheck, onNavigateForensics)
            }
            item {
                MoreNavCard("Drafting Studio", "SA legal drafts, QA checks, practitioner approval & export", Icons.Default.EditNote, onNavigateDrafting)
            }
            item {
                MoreNavCard("Workflows & Skills", "Versioned skill registry & execution ledger", Icons.Default.AccountTree, onNavigateWorkflows)
            }
            item {
                MoreNavCard("Reports & Exports", "Matter summary, chronology & financial schedules", Icons.Default.Assessment, onNavigateReports)
            }

            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader("Resources")
            }
            item {
                MoreNavCard("Storage & Cloud Connections", "Google Drive, OneDrive, Dropbox & S3/R2/B2/MinIO", Icons.Default.Cloud, onNavigateCloud)
            }
            item {
                MoreNavCard("AI Model Management", "Qwen3-0.6B Cactus runtime & device memory policy", Icons.Default.Memory, onNavigateModels)
            }

            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader("Application")
            }
            item {
                MoreNavCard("Settings, Security & Privacy", "Biometric lock, Keystore status, offline & theme", Icons.Default.Settings, onNavigateSettings)
            }
            item {
                MoreNavCard("Help, Diagnostics & About", "Device diagnostics, help topics & licences", Icons.Default.HelpOutline, onNavigateHelp)
            }
        }
    }
}

@Composable
private fun MoreNavCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryNavy)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
fun ResearchScreen(
    activeMatter: MatterEntity?,
    onlineResearchEnabled: Boolean,
    offlineOnlyMode: Boolean,
    isSearching: Boolean,
    lastWarning: String?,
    records: List<ResearchRecordEntity>,
    onBack: () -> Unit,
    onInspectPrivacy: (String) -> PrivacyAuditReport,
    onExecuteSearch: (String, String, String, String, String?) -> Unit,
    onDeleteRecord: (ResearchRecordEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var jurisdiction by remember { mutableStateOf("South Africa") }
    var sourceProfile by remember { mutableStateOf("Official Primary Sources") }
    var pendingPrivacyReport by remember { mutableStateOf<PrivacyAuditReport?>(null) }
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = { AskDubeTopBar(title = "Legal Research", subtitle = jurisdiction, onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                if (!onlineResearchEnabled || offlineOnlyMode) {
                    StatusBadge(
                        label = if (offlineOnlyMode) "Offline Mode Active" else "Online Research Disabled (Local Portal Mode)",
                        tone = BadgeTone.WARNING
                    )
                } else {
                    StatusBadge("Online Research Enabled (De-identified Queries)", BadgeTone.INFO)
                }
            }

            if (isSearching) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (!lastWarning.isNullOrBlank()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Text(lastWarning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Research question or statute / case citation") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("research_query_input")
                )
            }

            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Official Primary Sources", "SAFLII", "Courts", "Gov Publications", "Secondary").forEach { prof ->
                        FilterChip(selected = sourceProfile == prof, onClick = { sourceProfile = prof }, label = { Text(prof) })
                    }
                }
            }

            item {
                PrimaryNavyButton(
                    text = "Preview Privacy & Search",
                    enabled = query.isNotBlank() && !isSearching,
                    onClick = { pendingPrivacyReport = onInspectPrivacy(query) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("research_search_button")
                )
            }

            item { SectionHeader("Saved & Retrieved Sources (${records.size})") }

            items(records, key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(rec.title, fontWeight = FontWeight.SemiBold)
                        Text("${rec.publisher} • ${rec.sourceType} • ${DateTimeUtils.formatDate(rec.retrievedAt)}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(rec.authorityStatus, BadgeTone.INFO)
                            StatusBadge(rec.currentnessStatus, BadgeTone.WARNING)
                        }
                        Text(rec.passageExcerpt, style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { runCatching { uriHandler.openUri(rec.sourceUrl) } }) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                                Text(" Open Source")
                            }
                            IconButton(onClick = { onDeleteRecord(rec) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete research record")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPrivacyReport?.let { report ->
        AlertDialog(
            onDismissRequest = { pendingPrivacyReport = null },
            title = { Text("Research Query Privacy Confirmation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confidential matter documents are never uploaded. Only the de-identified query below is used:")
                    Text("Minimised Query: ${report.deidentifiedQuery}", fontWeight = FontWeight.SemiBold)
                    if (report.detectedEntities.isNotEmpty()) {
                        StatusBadge("Redacted: ${report.detectedEntities.joinToString()}", BadgeTone.WARNING)
                    } else {
                        StatusBadge("No PII patterns detected", BadgeTone.SUCCESS)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPrivacyReport = null }) { Text("Cancel") }
            },
            confirmButton = {
                PrimaryNavyButton(
                    text = "Confirm & Search",
                    onClick = {
                        onExecuteSearch(
                            report.originalQuery,
                            report.deidentifiedQuery,
                            jurisdiction,
                            sourceProfile,
                            activeMatter?.id
                        )
                        pendingPrivacyReport = null
                    }
                )
            }
        )
    }
}
