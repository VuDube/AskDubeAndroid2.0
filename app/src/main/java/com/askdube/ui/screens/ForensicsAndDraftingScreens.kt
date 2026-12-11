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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DraftApprovalStatus
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.drafting.DraftQaAnalyzer
import com.askdube.core.drafting.ExportFormat
import com.askdube.core.drafting.LegalTemplateCatalog
import com.askdube.core.drafting.LegalTemplateDescriptor
import com.askdube.core.forensics.ForensicAuditSummary
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.EmptyStateCard
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.SectionHeader
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@Composable
fun ForensicsScreen(
    matters: List<MatterEntity>,
    activeMatter: MatterEntity?,
    documents: List<DocumentEntity>,
    isRunning: Boolean,
    lastSummary: ForensicAuditSummary?,
    onBack: () -> Unit,
    onRunAudit: (
        matterId: String,
        auditName: String,
        docIds: Set<String>,
        chrono: Boolean,
        financial: Boolean,
        obligations: Boolean,
        contradictions: Boolean
    ) -> Unit,
    onOpenMatterResults: (String) -> Unit
) {
    var selectedMatterId by remember(activeMatter?.id) { mutableStateOf(activeMatter?.id ?: matters.firstOrNull()?.id) }
    val matterDocs = remember(documents, selectedMatterId) {
        documents.filter { it.matterId == selectedMatterId }
    }
    var selectedDocIds by remember(matterDocs) { mutableStateOf(matterDocs.map { it.id }.toSet()) }
    var auditName by remember { mutableStateOf("Full Forensic Matter Audit") }
    var includeChrono by remember { mutableStateOf(true) }
    var includeFinancials by remember { mutableStateOf(true) }
    var includeObligations by remember { mutableStateOf(true) }
    var includeContradictions by remember { mutableStateOf(true) }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Forensic Investigation", subtitle = "9-Stage On-Device Audit Engine", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isRunning) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (matters.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Matter Selected",
                        description = "Create a matter and import documents first to run a deterministic forensic audit."
                    )
                }
            } else {
                item {
                    SectionHeader("1. Select Matter")
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        matters.forEach { m ->
                            FilterChip(
                                selected = selectedMatterId == m.id,
                                onClick = { selectedMatterId = m.id },
                                label = { Text(m.name) }
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = auditName,
                        onValueChange = { auditName = it },
                        label = { Text("Audit Run Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    SectionHeader("2. Documents in Scope (${selectedDocIds.size}/${matterDocs.size})")
                    if (matterDocs.isEmpty()) {
                        Text("No documents attached to this matter yet. Import documents in Library.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matterDocs.forEach { doc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedDocIds = if (doc.id in selectedDocIds) selectedDocIds - doc.id else selectedDocIds + doc.id
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = doc.id in selectedDocIds,
                                        onCheckedChange = {
                                            selectedDocIds = if (doc.id in selectedDocIds) selectedDocIds - doc.id else selectedDocIds + doc.id
                                        }
                                    )
                                    Column {
                                        Text(doc.fileName, fontWeight = FontWeight.Medium)
                                        Text("${doc.chunkCount} chunks • ${doc.state}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader("3. Audit Scope")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScopeToggleRow("Extract Chronology Events", includeChrono) { includeChrono = it }
                            ScopeToggleRow("Reconcile Financial Amounts (ZAR)", includeFinancials) { includeFinancials = it }
                            ScopeToggleRow("Extract Obligations & Deadlines", includeObligations) { includeObligations = it }
                            ScopeToggleRow("Flag Contradictions, Admissions & SA Citations", includeContradictions) { includeContradictions = it }
                        }
                    }
                }

                item {
                    PrimaryNavyButton(
                        text = "Start 9-Stage Forensic Audit",
                        icon = Icons.Default.FactCheck,
                        enabled = selectedMatterId != null && selectedDocIds.isNotEmpty() && !isRunning,
                        onClick = {
                            selectedMatterId?.let { id ->
                                onRunAudit(id, auditName, selectedDocIds, includeChrono, includeFinancials, includeObligations, includeContradictions)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_forensic_audit_button")
                    )
                }

                lastSummary?.let { summary ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, PrimaryNavy)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Latest Audit Outcome", style = MaterialTheme.typography.titleMedium)
                                StatusBadge("Workflow Stages Logged: ${summary.workflowStepsRecorded}/9", BadgeTone.SUCCESS)
                                Text("Documents scanned: ${summary.documentsScanned}")
                                Text("Chronology events added: ${summary.chronologyEventsAdded}")
                                Text("Evidence register items: ${summary.evidenceItemsAdded}")
                                Text("Obligations extracted: ${summary.obligationsAdded}")
                                Text("ZAR financial entries: ${summary.financialEntriesAdded}")
                                Text("Admissions / denials / privilege items: ${summary.admissionsAdded}")
                                Text("SA legal authorities extracted: ${summary.authoritiesAdded}")
                                Text("Contradiction candidates: ${summary.contradictionsFlagged}")
                                summary.warnings.forEach { w ->
                                    Text("Warning: $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                selectedMatterId?.let { mId ->
                                    SecondaryOutlinedButton(
                                        text = "Inspect Results in Matter Workspace",
                                        onClick = { onOpenMatterResults(mId) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftingScreen(
    matters: List<MatterEntity>,
    activeMatter: MatterEntity?,
    drafts: List<DraftEntity>,
    onBack: () -> Unit,
    onCreateFromTemplate: (LegalTemplateDescriptor, MatterEntity?, String) -> Unit,
    onSaveDraft: (DraftEntity, String, String, String, String) -> Unit,
    onApproveDraft: (DraftEntity) -> Unit,
    onDeleteDraft: (DraftEntity) -> Unit,
    onExportFormatted: (Uri, String, String, ExportFormat, MatterEntity?) -> Unit
) {
    var editingDraft by remember { mutableStateOf<DraftEntity?>(null) }
    var showNewDraftSheet by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember {
        listOf("All") + LegalTemplateCatalog.templates.map { it.category }.distinct()
    }
    val filteredTemplates = remember(selectedCategory) {
        if (selectedCategory == "All") LegalTemplateCatalog.templates
        else LegalTemplateCatalog.templates.filter { it.category == selectedCategory }
    }

    editingDraft?.let { draft ->
        DraftEditorScreen(
            draft = draft,
            activeMatter = matters.firstOrNull { it.id == draft.matterId } ?: activeMatter,
            onBack = { editingDraft = null },
            onSave = { t, b, c, cn ->
                onSaveDraft(draft, t, b, c, cn)
                editingDraft = draft.copy(
                    title = t,
                    bodyMarkdown = b,
                    forumOrCourt = c,
                    caseNumber = cn,
                    approvalStatus = DraftApprovalStatus.DRAFT.name,
                    versionNumber = draft.versionNumber + 1
                )
            },
            onApprove = {
                onApproveDraft(draft)
                editingDraft = draft.copy(approvalStatus = DraftApprovalStatus.APPROVED.name)
            },
            onExportFormatted = onExportFormatted
        )
        return
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Drafting Studio", subtitle = "${drafts.size} drafts • ${LegalTemplateCatalog.templates.size} templates", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewDraftSheet = true },
                containerColor = PrimaryNavy,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_draft_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create new draft")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SectionHeader("Saved Drafts") }
            if (drafts.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Legal Drafts Yet",
                        description = "Start from a structured South African litigation or commercial template scaffold.",
                        primaryActionLabel = "New Draft from Template",
                        onPrimaryAction = { showNewDraftSheet = true }
                    )
                }
            } else {
                items(drafts, key = { it.id }) { draft ->
                    val isApproved = draft.approvalStatus == DraftApprovalStatus.APPROVED.name
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingDraft = draft },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(draft.title, fontWeight = FontWeight.SemiBold)
                                Text("${draft.documentType} • v${draft.versionNumber} • ${DateTimeUtils.formatDate(draft.updatedAt)}", style = MaterialTheme.typography.bodySmall)
                                StatusBadge(
                                    label = if (isApproved) "Approved (${draft.approvedBy ?: "Practitioner"})" else "Draft — Not Approved",
                                    tone = if (isApproved) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            IconButton(onClick = { onDeleteDraft(draft) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete draft")
                            }
                        }
                    }
                }
            }

            item { SectionHeader("South African Drafting Templates (${filteredTemplates.size})") }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            items(filteredTemplates, key = { it.id }) { tmpl ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCreateFromTemplate(tmpl, activeMatter, tmpl.title) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tmpl.title, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tmpl.category, style = MaterialTheme.typography.labelMedium, color = PrimaryNavy)
                            if (tmpl.isSeedUnverified) {
                                StatusBadge("Unverified Seed — Verify Before Use", BadgeTone.WARNING)
                            }
                        }
                        Text(tmpl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showNewDraftSheet) {
        var customTitle by remember { mutableStateOf("") }
        var selectedTemplate by remember { mutableStateOf(LegalTemplateCatalog.templates.first()) }
        ModalBottomSheet(onDismissRequest = { showNewDraftSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Create Legal Draft", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(customTitle, { customTitle = it }, label = { Text("Draft Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Template (${LegalTemplateCatalog.templates.size} available)", style = MaterialTheme.typography.labelLarge)
                LegalTemplateCatalog.templates.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedTemplate = t }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(selected = selectedTemplate.id == t.id, onClick = { selectedTemplate = t }, label = { Text(t.title) })
                    }
                }
                PrimaryNavyButton("Create Draft", {
                    onCreateFromTemplate(selectedTemplate, activeMatter, customTitle.ifBlank { selectedTemplate.title })
                    showNewDraftSheet = false
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DraftEditorScreen(
    draft: DraftEntity,
    activeMatter: MatterEntity?,
    onBack: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
    onApprove: () -> Unit,
    onExportFormatted: (Uri, String, String, ExportFormat, MatterEntity?) -> Unit
) {
    var title by remember(draft.id) { mutableStateOf(draft.title) }
    var body by remember(draft.id) { mutableStateOf(draft.bodyMarkdown) }
    var court by remember(draft.id) { mutableStateOf(draft.forumOrCourt) }
    var caseNo by remember(draft.id) { mutableStateOf(draft.caseNumber) }
    var showApproveConfirm by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingFormat by remember { mutableStateOf(ExportFormat.PDF) }

    val qa = remember(title, body, court, caseNo) {
        DraftQaAnalyzer.analyze(draft.copy(title = title, bodyMarkdown = body, forumOrCourt = court, caseNumber = caseNo))
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            onExportFormatted(uri, title, body, pendingFormat, activeMatter)
        }
    }

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = title,
                subtitle = if (draft.approvalStatus == DraftApprovalStatus.APPROVED.name) "Approved" else "Draft — Not Approved",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showFindReplace = !showFindReplace }) {
                        Icon(Icons.Default.FindReplace, contentDescription = "Find and replace")
                    }
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(Icons.Default.Download, contentDescription = "Export draft")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusBadge(
                label = if (draft.approvalStatus == DraftApprovalStatus.APPROVED.name) "Approved" else "Draft — Not Approved for Filing or Delivery",
                tone = if (draft.approvalStatus == DraftApprovalStatus.APPROVED.name) BadgeTone.SUCCESS else BadgeTone.WARNING
            )

            if (showFindReplace) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Find & Replace", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(findQuery, { findQuery = it }, label = { Text("Find") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(replaceQuery, { replaceQuery = it }, label = { Text("Replace") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val matchCount = if (findQuery.isNotEmpty()) body.windowed(findQuery.length).count { it.equals(findQuery, ignoreCase = true) } else 0
                            Text("$matchCount match(es)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterVertically))
                            TextButton(
                                enabled = findQuery.isNotEmpty() && matchCount > 0,
                                onClick = {
                                    val idx = body.indexOf(findQuery, ignoreCase = true)
                                    if (idx >= 0) {
                                        body = body.replaceRange(idx, idx + findQuery.length, replaceQuery)
                                    }
                                }
                            ) { Text("Replace Next") }
                            TextButton(
                                enabled = findQuery.isNotEmpty() && matchCount > 0,
                                onClick = {
                                    body = body.replace(findQuery, replaceQuery, ignoreCase = true)
                                }
                            ) { Text("Replace All") }
                        }
                    }
                }
            }

            OutlinedTextField(title, { title = it }, label = { Text("Document Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(court, { court = it }, label = { Text("Court / Forum") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(caseNo, { caseNo = it }, label = { Text("Case No") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Editable Document Body (Markdown)") },
                minLines = 10,
                modifier = Modifier.fillMaxWidth()
            )

            // QA Review Panel
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("QA & Verification Checklist", fontWeight = FontWeight.SemiBold)
                    if (qa.unverifiedWarnings.isEmpty()) {
                        Text("No unresolved placeholders or missing metadata detected.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        qa.unverifiedWarnings.forEach { w ->
                            Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryOutlinedButton(
                    "Save Draft",
                    { onSave(title, body, court, caseNo) },
                    Modifier
                        .weight(1f)
                        .testTag("save_draft_button")
                )
                PrimaryNavyButton(
                    text = "Approve Draft",
                    icon = Icons.Default.CheckCircle,
                    onClick = { showApproveConfirm = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_draft_button")
                )
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Choose Export Format") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Export '${title}' via Android Storage Access Framework with SHA-256 verification:")
                    ExportFormat.entries.forEach { fmt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pendingFormat = fmt },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = pendingFormat == fmt,
                                onClick = { pendingFormat = fmt },
                                label = { Text(fmt.displayName) }
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                PrimaryNavyButton(
                    text = "Export .${pendingFormat.extension}",
                    onClick = {
                        showExportDialog = false
                        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "AskDube_Draft" }
                        exportLauncher.launch("${safeName}.${pendingFormat.extension}")
                    }
                )
            }
        )
    }

    if (showApproveConfirm) {
        ConfirmationDialog(
            title = "Practitioner Draft Approval",
            message = "Confirm you have verified all facts, dates, court rules, and legal citations in '$title'. Unresolved placeholders: ${qa.placeholderCount}.",
            confirmLabel = "Mark Approved",
            onConfirm = {
                onSave(title, body, court, caseNo)
                onApprove()
                showApproveConfirm = false
            },
            onDismiss = { showApproveConfirm = false }
        )
    }
}
