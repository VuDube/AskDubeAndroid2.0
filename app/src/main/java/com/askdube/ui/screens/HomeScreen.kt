package com.askdube.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.askdube.R
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DraftApprovalStatus
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.datastore.UserPreferences
import com.askdube.core.security.KeystoreStatus
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.EmptyStateCard
import com.askdube.ui.components.SectionHeader
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    preferences: UserPreferences,
    activeMatter: MatterEntity?,
    matters: List<MatterEntity>,
    documents: List<DocumentEntity>,
    drafts: List<DraftEntity>,
    telemetry: DeviceTelemetrySnapshot,
    keystoreStatus: KeystoreStatus,
    inferenceStatus: InferenceStatusSnapshot,
    onSelectActiveMatter: (String?) -> Unit,
    onOpenMatter: (String) -> Unit,
    onNavigateChat: () -> Unit,
    onNavigateNewMatter: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateResearch: () -> Unit,
    onNavigateForensics: () -> Unit,
    onNavigateDrafting: () -> Unit,
    onNavigateSearch: () -> Unit
) {
    var showMatterPicker by remember { mutableStateOf(false) }

    val pendingDrafts = remember(drafts) {
        drafts.filter { it.approvalStatus != DraftApprovalStatus.APPROVED.name }
    }
    val attentionDocs = remember(documents) {
        documents.filter {
            it.state == DocumentState.FAILED.name ||
                it.state == DocumentState.OCR_REQUIRED.name ||
                it.state == DocumentState.CONFLICT.name
        }
    }

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = "AskDube",
                subtitle = "Good day, ${preferences.practitionerName}",
                onSearchClick = onNavigateSearch
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Active Matter Context Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ACTIVE MATTER CONTEXT",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { showMatterPicker = true },
                                modifier = Modifier.testTag("home_switch_matter_button")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Switch")
                            }
                        }
                        if (activeMatter != null) {
                            Text(
                                text = activeMatter.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${activeMatter.reference} • ${activeMatter.type} • ${activeMatter.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(label = activeMatter.confidentiality.replace("_", " "), tone = BadgeTone.INFO)
                                TextButton(onClick = { onOpenMatter(activeMatter.id) }) {
                                    Text("Open Workspace")
                                }
                            }
                        } else {
                            Text(
                                text = "No active matter selected",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Select or create a matter to isolate documents, research, and forensic chronologies.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 6 Quick Actions
            item {
                SectionHeader(title = "Quick Actions")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 2
                ) {
                    QuickActionCard("New Chat", Icons.Default.AddComment, Modifier.weight(1f).testTag("home_quick_action_chat"), onNavigateChat)
                    QuickActionCard("New Matter", Icons.Default.CreateNewFolder, Modifier.weight(1f).testTag("home_quick_action_matter"), onNavigateNewMatter)
                    QuickActionCard("Import Docs", Icons.Default.UploadFile, Modifier.weight(1f).testTag("home_quick_action_import"), onNavigateLibrary)
                    QuickActionCard("Research Law", Icons.Default.Policy, Modifier.weight(1f).testTag("home_quick_action_research"), onNavigateResearch)
                    QuickActionCard("Forensic Audit", Icons.Default.FactCheck, Modifier.weight(1f).testTag("home_quick_action_forensics"), onNavigateForensics)
                    QuickActionCard("Draft Document", Icons.Default.EditNote, Modifier.weight(1f).testTag("home_quick_action_draft"), onNavigateDrafting)
                }
            }

            // Truthful System Status
            item {
                SectionHeader(title = "Workspace & Device Status")
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadge(
                                label = if (inferenceStatus.artifactPresentOnDisk) "Qwen3-0.6B Installed" else "Model Not Installed",
                                tone = if (inferenceStatus.artifactPresentOnDisk) BadgeTone.SUCCESS else BadgeTone.INFO
                            )
                            StatusBadge(
                                label = if (keystoreStatus.masterKeyExists) "Keystore Key Active" else "Keystore Pending",
                                tone = if (keystoreStatus.masterKeyExists) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                            StatusBadge(
                                label = when {
                                    preferences.offlineOnlyMode -> "Offline Mode Enforced"
                                    !telemetry.isNetworkAvailable -> "Device Offline"
                                    preferences.onlineResearchEnabled -> "Online Research Enabled"
                                    else -> "Online Research Disabled"
                                },
                                tone = if (preferences.offlineOnlyMode || !telemetry.isNetworkAvailable) BadgeTone.NEUTRAL else BadgeTone.INFO
                            )
                        }
                        Text(
                            text = "Free RAM: ${DateTimeUtils.formatBytes(telemetry.availableRamBytes)} / ${DateTimeUtils.formatBytes(telemetry.totalRamBytes)} • Free Storage: ${DateTimeUtils.formatBytes(telemetry.availableStorageBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Genuine Pending Actions
            if (pendingDrafts.isNotEmpty() || attentionDocs.isNotEmpty()) {
                item {
                    SectionHeader(title = "Requires Practitioner Attention")
                }
                items(pendingDrafts.take(3), key = { "draft_${it.id}" }) { draft ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateDrafting() },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draft.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Draft — Not Approved • v${draft.versionNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge("Awaiting Review", BadgeTone.WARNING)
                        }
                    }
                }
                items(attentionDocs.take(3), key = { "doc_attn_${it.id}" }) { doc ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateLibrary() },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(doc.extractionWarning ?: doc.state, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            StatusBadge(doc.state.replace("_", " "), BadgeTone.WARNING)
                        }
                    }
                }
            }

            // Recent Matters or Empty State
            if (matters.isEmpty() && documents.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Start Your Legal Workspace",
                        description = "Create a confidential matter or import pleadings, contracts, and statements to begin local FTS4 indexing and forensic analysis.",
                        primaryActionLabel = "Create First Matter",
                        onPrimaryAction = onNavigateNewMatter,
                        secondaryActionLabel = "Import Documents",
                        onSecondaryAction = onNavigateLibrary,
                        illustrationRes = R.drawable.img_empty_matters
                    )
                }
            } else {
                if (matters.isNotEmpty()) {
                    item {
                        SectionHeader("Recent Matters", "View All", onNavigateNewMatter)
                    }
                    items(matters.take(3), key = { "m_${it.id}" }) { matter ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMatter(matter.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Gavel, contentDescription = null, tint = PrimaryNavy)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(matter.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${matter.reference} • ${matter.type}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(matter.status, BadgeTone.INFO)
                            }
                        }
                    }
                }

                if (documents.isNotEmpty()) {
                    item {
                        SectionHeader("Recent Documents", "Library", onNavigateLibrary)
                    }
                    items(documents.take(3), key = { "d_${it.id}" }) { doc ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateLibrary() },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = PrimaryNavy)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(doc.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${doc.providerSource} • ${DateTimeUtils.formatBytes(doc.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(
                                    label = doc.state.replace("_", " "),
                                    tone = if (doc.state == DocumentState.FAILED.name || doc.state == DocumentState.OCR_REQUIRED.name) BadgeTone.WARNING else BadgeTone.SUCCESS
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMatterPicker) {
        ModalBottomSheet(onDismissRequest = { showMatterPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Active Matter", style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = {
                        onSelectActiveMatter(null)
                        showMatterPicker = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("No active matter (General Workspace)")
                }
                matters.forEach { matter ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectActiveMatter(matter.id)
                                showMatterPicker = false
                            },
                        shape = RoundedCornerShape(10.dp),
                        tonalElevation = if (matter.id == activeMatter?.id) 2.dp else 0.dp
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(matter.name, fontWeight = FontWeight.SemiBold)
                            Text("${matter.reference} • ${matter.type}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(76.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryNavy, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
