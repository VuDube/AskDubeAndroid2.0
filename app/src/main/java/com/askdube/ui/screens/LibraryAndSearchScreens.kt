package com.askdube.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.ConversationEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DocumentVersionEntity
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.core.database.SyncConflictEntity
import com.askdube.core.database.SyncJobEntity
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfidentialityBadge
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.EmptyStateCard
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    isExpandedWidth: Boolean = false,
    matters: List<MatterEntity>,
    activeMatterId: String?,
    documents: List<DocumentEntity>,
    selectedDocVersions: List<DocumentVersionEntity> = emptyList(),
    cloudProviders: List<CloudProviderEntity> = emptyList(),
    syncJobs: List<SyncJobEntity> = emptyList(),
    unresolvedConflicts: List<SyncConflictEntity> = emptyList(),
    isImporting: Boolean,
    onSelectDocForDetail: (String?) -> Unit = {},
    onImportUris: (List<Uri>, String?, ConfidentialityClass, Boolean) -> Unit,
    onImportPastedText: (String, String, String?, ConfidentialityClass, Boolean) -> Unit,
    onSaveOcrTranscription: (DocumentEntity, String) -> Unit = { _, _ -> },
    onTogglePinOffline: (DocumentEntity) -> Unit,
    onVerifyIntegrity: (DocumentEntity) -> Unit,
    onQueueCloudUpload: (DocumentEntity, CloudProviderEntity) -> Unit = { _, _ -> },
    onResolveSyncConflict: (SyncConflictEntity, String) -> Unit = { _, _ -> },
    onDeleteLocalCache: (DocumentEntity) -> Unit,
    onDeleteRecord: (DocumentEntity) -> Unit,
    onOpenCloudConnections: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("All Files") }
    var showImportSheet by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var inspectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var docForOcrEntry by remember { mutableStateOf<DocumentEntity?>(null) }
    var docForCloudBackup by remember { mutableStateOf<DocumentEntity?>(null) }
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

    val filterLabels = listOf(
        "All Files", "Recent", "Pinned Offline", "Cloud Only", "Cached",
        "Indexed", "Failed / OCR", "Conflicts", "Archived"
    )

    val filtered = remember(documents, searchQuery, activeFilter, unresolvedConflicts) {
        val now = DateTimeUtils.nowMillis()
        val conflictDocIds = unresolvedConflicts.map { it.documentId }.toSet()
        documents.filter { doc ->
            val matchesFilter = when (activeFilter) {
                "Recent" -> (now - doc.updatedAt) <= 7L * 24 * 60 * 60 * 1000
                "Pinned Offline" -> doc.pinnedOffline || doc.state == DocumentState.PINNED_OFFLINE.name
                "Cloud Only" -> doc.state == DocumentState.CLOUD_ONLY.name
                "Cached" -> doc.state == DocumentState.CACHED.name
                "Indexed" -> doc.state == DocumentState.INDEXED.name || doc.state == DocumentState.PINNED_OFFLINE.name
                "Failed / OCR" -> doc.state == DocumentState.FAILED.name || doc.state == DocumentState.OCR_REQUIRED.name
                "Conflicts" -> doc.state == DocumentState.CONFLICT.name || doc.id in conflictDocIds
                "Archived" -> doc.state == DocumentState.ARCHIVED.name
                else -> doc.state != DocumentState.ARCHIVED.name
            }
            val matchesSearch = searchQuery.isBlank() ||
                doc.fileName.contains(searchQuery, true) ||
                doc.extractedPreview.contains(searchQuery, true)
            matchesFilter && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = "Document Library",
                subtitle = "${documents.size} documents",
                actions = {
                    IconButton(onClick = { showQueueSheet = true }) {
                        Icon(Icons.Default.Sync, contentDescription = "Sync queue & conflicts")
                    }
                }
            )
        },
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
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (unresolvedConflicts.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth().clickable { showQueueSheet = true }
                    ) {
                        Text(
                            text = "${unresolvedConflicts.size} sync conflict(s) require attention (both versions preserved). Tap to resolve.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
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
                    filterLabels.forEach { f ->
                        FilterChip(selected = activeFilter == f, onClick = { activeFilter = f }, label = { Text(f) })
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyStateCard(
                        title = "No Documents in View",
                        description = "Import PDF, DOCX, XLSX, PPTX, RTF, TXT, Markdown, CSV, or HTML files via Android SAF, or paste legal text directly into your encrypted local vault.",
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
                                    .clickable {
                                        onSelectDocForDetail(doc.id)
                                        inspectedDoc = doc
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(doc.fileName, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        StatusBadge(
                                            label = doc.state.replace("_", " "),
                                            tone = when (doc.state) {
                                                DocumentState.FAILED.name, DocumentState.OCR_REQUIRED.name, DocumentState.CONFLICT.name -> BadgeTone.WARNING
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

            if (isExpandedWidth) {
                VerticalDivider()
                val shown = inspectedDoc ?: filtered.firstOrNull()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (shown == null) {
                        Text("Select a document to inspect provenance, page preview, and version history.")
                    } else {
                        DocumentDetailBody(
                            doc = shown,
                            versions = selectedDocVersions,
                            onEnterOcr = { docForOcrEntry = shown },
                            onQueueBackup = { docForCloudBackup = shown },
                            onTogglePin = { onTogglePinOffline(shown) },
                            onVerify = { onVerifyIntegrity(shown) },
                            onDeleteCache = { onDeleteLocalCache(shown) },
                            onRequestDelete = { docPendingDelete = shown }
                        )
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
                    FilterChip(selected = importMatterId == null, onClick = { importMatterId = null }, label = { Text("Unassigned") })
                    matters.forEach { m ->
                        FilterChip(selected = importMatterId == m.id, onClick = { importMatterId = m.id }, label = { Text(m.name) })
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
                    modifier = Modifier.fillMaxWidth().testTag("import_saf_button")
                )
                SecondaryOutlinedButton(
                    text = "Paste Legal Text / Transcript",
                    icon = Icons.Default.NoteAdd,
                    onClick = {
                        showImportSheet = false
                        showPasteSheet = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("import_paste_button")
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

    if (!isExpandedWidth) {
        inspectedDoc?.let { doc ->
            ModalBottomSheet(onDismissRequest = { inspectedDoc = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DocumentDetailBody(
                        doc = doc,
                        versions = selectedDocVersions,
                        onEnterOcr = { docForOcrEntry = doc; inspectedDoc = null },
                        onQueueBackup = { docForCloudBackup = doc; inspectedDoc = null },
                        onTogglePin = { onTogglePinOffline(doc); inspectedDoc = null },
                        onVerify = { onVerifyIntegrity(doc) },
                        onDeleteCache = { onDeleteLocalCache(doc); inspectedDoc = null },
                        onRequestDelete = { docPendingDelete = doc; inspectedDoc = null }
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    docForOcrEntry?.let { doc ->
        var transcript by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { docForOcrEntry = null }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Manual OCR / Transcription for ${doc.fileName}", style = MaterialTheme.typography.titleMedium)
                Text("Transcribed text will be indexed into FTS4 with explicit OCR-derived provenance.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(transcript, { transcript = it }, label = { Text("Enter scanned page transcription") }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Index Transcription", {
                    if (transcript.isNotBlank()) {
                        onSaveOcrTranscription(doc, transcript)
                        docForOcrEntry = null
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    docForCloudBackup?.let { doc ->
        ModalBottomSheet(onDismissRequest = { docForCloudBackup = null }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Cloud backup is currently disabled", style = MaterialTheme.typography.titleMedium)
                Text(
                    "AskDube is protecting this workflow by blocking uploads. Original documents and extracted matter text still require the complete encrypted local-vault migration and portable recovery system. No document will be sent to a cloud provider from this screen.",
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { docForCloudBackup = null }) {
                    Text("Close")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Transfer Queue & Conflicts", style = MaterialTheme.typography.titleMedium)
                if (unresolvedConflicts.isNotEmpty()) {
                    Text("Unresolved Conflicts (${unresolvedConflicts.size})", fontWeight = FontWeight.SemiBold)
                    unresolvedConflicts.forEach { conf ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(conf.fileName, fontWeight = FontWeight.Bold)
                                Text("Local v${conf.localVersion} (${conf.localSha256.take(10)}) vs Remote (${conf.remoteHashOrEtag.take(10)})", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton({ onResolveSyncConflict(conf, "KEEP_BOTH") }) { Text("Keep Both Versions") }
                                    TextButton({ onResolveSyncConflict(conf, "KEEP_LOCAL") }) { Text("Keep Local") }
                                }
                            }
                        }
                    }
                }
                Text("Recent Background Jobs (${syncJobs.size})", fontWeight = FontWeight.SemiBold)
                if (syncJobs.isEmpty()) {
                    Text("No active or historical transfer jobs.", style = MaterialTheme.typography.bodySmall)
                } else {
                    syncJobs.take(15).forEach { job ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${job.operationType} • ${job.providerId}", fontWeight = FontWeight.SemiBold)
                                Text("Status: ${job.status}" + (if (!job.errorDetail.isNullOrBlank()) " — ${job.errorDetail}" else ""), style = MaterialTheme.typography.bodySmall)
                            }
                        }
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
private fun DocumentDetailBody(
    doc: DocumentEntity,
    versions: List<DocumentVersionEntity>,
    onEnterOcr: () -> Unit,
    onQueueBackup: () -> Unit,
    onTogglePin: () -> Unit,
    onVerify: () -> Unit,
    onDeleteCache: () -> Unit,
    onRequestDelete: () -> Unit
) {
    Text(doc.fileName, style = MaterialTheme.typography.titleMedium)
    ConfidentialityBadge(doc.confidentiality)
    Text("Parser: ${doc.parserUsed}", style = MaterialTheme.typography.bodySmall)
    Text("Version: v${doc.versionNumber} • Pages: ${doc.pageCount} • Chunks: ${doc.chunkCount}", style = MaterialTheme.typography.bodySmall)
    Text("SHA-256: ${doc.sha256Hash}", style = MaterialTheme.typography.labelSmall)

    if (doc.extension.equals("pdf", ignoreCase = true) && doc.localFilePath.isNotBlank()) {
        PdfPagePreviewSection(localPath = doc.localFilePath)
    }

    if (doc.extractedPreview.isNotBlank()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
            Text(doc.extractedPreview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
        }
    }

    if (doc.state == DocumentState.OCR_REQUIRED.name || doc.ocrDerived) {
        PrimaryNavyButton(
            text = "Add / Edit OCR Transcription",
            icon = Icons.Default.EditNote,
            onClick = onEnterOcr,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (versions.isNotEmpty()) {
        Text("Version History (${versions.size})", style = MaterialTheme.typography.labelLarge)
        versions.take(5).forEach { v ->
            Text(
                text = "v${v.versionNumber} • ${v.providerSource} • ${v.sha256Hash.take(10)} • ${v.note}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryOutlinedButton(
            text = if (doc.pinnedOffline) "Unpin Offline" else "Pin Offline",
            icon = Icons.Default.PushPin,
            onClick = onTogglePin,
            modifier = Modifier.weight(1f)
        )
        SecondaryOutlinedButton(
            text = "Verify Hash",
            icon = Icons.Default.VerifiedUser,
            onClick = onVerify,
            modifier = Modifier.weight(1f)
        )
    }
    SecondaryOutlinedButton(
        text = "Queue Encrypted Cloud Backup",
        icon = Icons.Default.Backup,
        onClick = onQueueBackup,
        modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onDeleteCache, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.DeleteOutline, contentDescription = null)
            Text(" Delete Local Cache")
        }
        TextButton(onClick = onRequestDelete, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(" Delete Record", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun PdfPagePreviewSection(localPath: String) {
    val context = LocalContext.current
    var readablePath by remember(localPath) { mutableStateOf<String?>(null) }
    var previewError by remember(localPath) { mutableStateOf<String?>(null) }

    LaunchedEffect(localPath) {
        readablePath = null
        previewError = null
        val source = File(localPath)
        if (!source.isFile) {
            previewError = "The local PDF file is unavailable."
        } else if (source.extension.equals("akd1", ignoreCase = true)) {
            runCatching {
                EncryptedDocumentStorage(context).decryptToTemporaryFile(source, "pdf")
            }.onSuccess { temporary ->
                readablePath = temporary.absolutePath
            }.onFailure { error ->
                previewError = "Encrypted PDF could not be authenticated or opened: ${error.message ?: "unknown error"}"
            }
        } else {
            // Compatibility path for legacy records while the startup migration is finalised.
            readablePath = source.absolutePath
        }
    }

    DisposableEffect(localPath, readablePath) {
        onDispose {
            readablePath
                ?.takeIf { it != localPath }
                ?.let { path -> File(path).delete() }
        }
    }

    val resolvedPath = readablePath
    if (resolvedPath == null) {
        Text(previewError ?: "Preparing encrypted PDF preview…", style = MaterialTheme.typography.bodySmall)
        return
    }

    var pageIndex by remember(localPath) { mutableIntStateOf(0) }
    var totalPages by remember(localPath) { mutableIntStateOf(0) }
    var bitmap by remember(localPath) { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(resolvedPath, pageIndex) {
        var bmp: Bitmap? = null
        runCatching {
            val f = File(resolvedPath)
            if (f.exists()) {
                ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        totalPages = renderer.pageCount
                        if (renderer.pageCount > 0) {
                            val clamped = pageIndex.coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(clamped).use { page ->
                                val w = page.width.coerceAtMost(720)
                                val h = (page.height * (w.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp!!.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp!!, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
            }
        }
        bitmap = bmp
        onDispose { bmp?.recycle() }
    }

    bitmap?.let { rendered ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("PDF Page ${pageIndex + 1} / ${totalPages.coerceAtLeast(1)}", style = MaterialTheme.typography.labelMedium)
                    Row {
                        TextButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) { Text("Prev") }
                        TextButton(onClick = { if (pageIndex + 1 < totalPages) pageIndex++ }, enabled = pageIndex + 1 < totalPages) { Text("Next") }
                    }
                }
                Image(
                    bitmap = rendered.asImageBitmap(),
                    contentDescription = "Rendered PDF page ${pageIndex + 1}",
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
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
