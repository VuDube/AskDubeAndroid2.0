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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.ConversationEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfidentialityBadge
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.EmptyStateCard
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    matters: List<MatterEntity>,
    activeMatterId: String?,
    documents: List<DocumentEntity>,
    isImporting: Boolean,
    onImportUris: (List<Uri>, String?, ConfidentialityClass, Boolean) -> Unit,
    onImportPastedText: (String, String, String?, ConfidentialityClass, Boolean) -> Unit,
    onTogglePinOffline: (DocumentEntity) -> Unit,
    onVerifyIntegrity: (DocumentEntity) -> Unit,
    onDeleteLocalCache: (DocumentEntity) -> Unit,
    onDeleteRecord: (DocumentEntity) -> Unit,
    onOpenCloudConnections: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("All Files") }
    var showImportSheet by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var inspectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var docPendingDelete by remember { mutableStateOf<DocumentEntity?>(null) }

    var importMatterId by remember(activeMatterId) { mutableStateOf(activeMatterId) }
    var importConf by remember { mutableStateOf(ConfidentialityClass.CONFIDENTIAL) }
    var importPinOffline by remember { mutableStateOf(true) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportUris(uris, importMatterId, importConf, importPinOffline)
        }
    }

    val filtered = remember(documents, searchQuery, activeFilter) {
        documents.filter { doc ->
            val matchesFilter = when (activeFilter) {
                "Pinned Offline" -> doc.pinnedOffline
                "Indexed" -> doc.state == DocumentState.INDEXED.name || doc.state == DocumentState.PINNED_OFFLINE.name
                "Failed / OCR" -> doc.state == DocumentState.FAILED.name || doc.state == DocumentState.OCR_REQUIRED.name
                "Cloud Only" -> doc.state == DocumentState.CLOUD_ONLY.name
                else -> true
            }
            val matchesSearch = searchQuery.isBlank() ||
                doc.fileName.contains(searchQuery, true) ||
                doc.extractedPreview.contains(searchQuery, true)
            matchesFilter && matchesSearch
        }
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Document Library", subtitle = "${documents.size} documents") },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showImportSheet = true },
                containerColor = PrimaryNavy,
                contentColor = Color.White,
                modifier = Modifier.testTag("import_documents_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Import documents")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search filenames or extracted content") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All Files", "Pinned Offline", "Indexed", "Failed / OCR", "Cloud Only").forEach { f ->
                    FilterChip(selected = activeFilter == f, onClick = { activeFilter = f }, label = { Text(f) })
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    title = "No Documents in View",
                    description = "Import PDF, DOCX, TXT, Markdown, CSV, or HTML files via Android SAF, or paste legal text directly into your encrypted local vault.",
                    primaryActionLabel = "Import Documents",
                    onPrimaryAction = { showImportSheet = true },
                    secondaryActionLabel = "Cloud Storage Connections",
                    onSecondaryAction = onOpenCloudConnections
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(filtered, key = { it.id }) { doc ->
                        val matterName = matters.firstOrNull { it.id == doc.matterId }?.name ?: "Unassigned"
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectedDoc = doc },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(doc.fileName, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    StatusBadge(
                                        label = doc.state.replace("_", " "),
                                        tone = when (doc.state) {
                                            DocumentState.FAILED.name, DocumentState.OCR_REQUIRED.name -> BadgeTone.WARNING
                                            DocumentState.PINNED_OFFLINE.name, DocumentState.INDEXED.name -> BadgeTone.SUCCESS
                                            else -> BadgeTone.INFO
                                        }
                                    )
                                }
                                Text(
                                    text = "$matterName • ${doc.providerSource} • ${DateTimeUtils.formatBytes(doc.sizeBytes)} • ${doc.chunkCount} chunks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!doc.extractionWarning.isNullOrBlank()) {
                                    Text(
                                        text = doc.extractionWarning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        ModalBottomSheet(onDismissRequest = { showImportSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Import Legal Sources", style = MaterialTheme.typography.titleLarge)
                Text("Destination Matter", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = importMatterId == null,
                        onClick = { importMatterId = null },
                        label = { Text("Unassigned") }
                    )
                    matters.forEach { m ->
                        FilterChip(
                            selected = importMatterId == m.id,
                            onClick = { importMatterId = m.id },
                            label = { Text(m.name) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pin Offline for Instant Search")
                    Switch(checked = importPinOffline, onCheckedChange = { importPinOffline = it })
                }
                PrimaryNavyButton(
                    text = "Select Device / SAF Files",
                    icon = Icons.Default.UploadFile,
                    onClick = {
                        showImportSheet = false
                        safLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_saf_button")
                )
                SecondaryOutlinedButton(
                    text = "Paste Legal Text / Transcript",
                    icon = Icons.Default.NoteAdd,
                    onClick = {
                        showImportSheet = false
                        showPasteSheet = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_paste_button")
                )
                SecondaryOutlinedButton(
                    text = "Manage Cloud Connections",
                    icon = Icons.Default.Cloud,
                    onClick = {
                        showImportSheet = false
                        onOpenCloudConnections()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showPasteSheet) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showPasteSheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Paste Legal Text", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(title, { title = it }, label = { Text("Document Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text("Paste text, judgment excerpt, or statement") }, minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save & Index Locally", {
                    if (body.isNotBlank()) {
                        onImportPastedText(title, body, importMatterId, importConf, importPinOffline)
                        showPasteSheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    inspectedDoc?.let { doc ->
        ModalBottomSheet(onDismissRequest = { inspectedDoc = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(doc.fileName, style = MaterialTheme.typography.titleMedium)
                ConfidentialityBadge(doc.confidentiality)
                Text("Parser: ${doc.parserUsed}", style = MaterialTheme.typography.bodySmall)
                Text("Version: v${doc.versionNumber} • Pages: ${doc.pageCount} • Chunks: ${doc.chunkCount}", style = MaterialTheme.typography.bodySmall)
                Text("SHA-256: ${doc.sha256Hash}", style = MaterialTheme.typography.labelSmall)
                if (doc.extractedPreview.isNotBlank()) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                        Text(doc.extractedPreview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryOutlinedButton(
                        text = if (doc.pinnedOffline) "Unpin Offline" else "Pin Offline",
                        icon = Icons.Default.PushPin,
                        onClick = { onTogglePinOffline(doc); inspectedDoc = null },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = "Verify Hash",
                        icon = Icons.Default.VerifiedUser,
                        onClick = { onVerifyIntegrity(doc) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { onDeleteLocalCache(doc); inspectedDoc = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null)
                        Text(" Delete Local Cache")
                    }
                    TextButton(
                        onClick = { docPendingDelete = doc; inspectedDoc = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text(" Delete Record", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    docPendingDelete?.let { doc ->
        ConfirmationDialog(
            title = "Delete Local Document Record?",
            message = "This removes '${doc.fileName}', its local copy, and its FTS4 index chunks from AskDube. Any remote original in cloud storage or Android Downloads is unaffected.",
            confirmLabel = "Delete Local Copy",
            isDestructive = true,
            onConfirm = {
                onDeleteRecord(doc)
                docPendingDelete = null
            },
            onDismiss = { docPendingDelete = null }
        )
    }
}

@Composable
fun GlobalSearchScreen(
    matters: List<MatterEntity>,
    documents: List<DocumentEntity>,
    conversations: List<ConversationEntity>,
    drafts: List<DraftEntity>,
    researchRecords: List<ResearchRecordEntity>,
    onBack: () -> Unit,
    onOpenMatter: (String) -> Unit,
    onOpenChat: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Global Local Search", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search local matters, documents, drafts, research") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_input")
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Matters", "Documents", "Drafts", "Chats", "Research").forEach { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                }
            }
            val q = query.trim()
            val matchedMatters = if (category in setOf("All", "Matters")) matters.filter { q.isEmpty() || it.name.contains(q, true) || it.reference.contains(q, true) } else emptyList()
            val matchedDocs = if (category in setOf("All", "Documents")) documents.filter { q.isEmpty() || it.fileName.contains(q, true) || it.extractedPreview.contains(q, true) } else emptyList()
            val matchedDrafts = if (category in setOf("All", "Drafts")) drafts.filter { q.isEmpty() || it.title.contains(q, true) || it.bodyMarkdown.contains(q, true) } else emptyList()
            val matchedChats = if (category in setOf("All", "Chats")) conversations.filter { q.isEmpty() || it.title.contains(q, true) } else emptyList()
            val matchedResearch = if (category in setOf("All", "Research")) researchRecords.filter { q.isEmpty() || it.title.contains(q, true) || it.query.contains(q, true) } else emptyList()

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matchedMatters, key = { "sm_${it.id}" }) { m ->
                    Card(Modifier.fillMaxWidth().clickable { onOpenMatter(m.id) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Matter: ${m.name}", fontWeight = FontWeight.SemiBold)
                            Text(m.reference, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(matchedDocs, key = { "sd_${it.id}" }) { d ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Document: ${d.fileName}", fontWeight = FontWeight.SemiBold)
                            Text(d.extractedPreview.take(120), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(matchedDrafts, key = { "sdr_${it.id}" }) { dr ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Draft: ${dr.title}", fontWeight = FontWeight.SemiBold)
                            Text(dr.approvalStatus, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(matchedChats, key = { "sc_${it.id}" }) { c ->
                    Card(Modifier.fillMaxWidth().clickable { onOpenChat(c.id) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Conversation: ${c.title}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                items(matchedResearch, key = { "sr_${it.id}" }) { r ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Research: ${r.title}", fontWeight = FontWeight.SemiBold)
                            Text(r.publisher, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
