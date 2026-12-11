package com.askdube.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.askdube.R
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.AdmissionsDenialsEntity
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ChronologyEventEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.ContradictionEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.EvidenceItemEntity
import com.askdube.core.database.FinancialEntryEntity
import com.askdube.core.database.IssueElementEntity
import com.askdube.core.database.LegalAuthorityEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.MatterPartyEntity
import com.askdube.core.database.MatterStatus
import com.askdube.core.database.MatterType
import com.askdube.core.database.ObligationEntity
import com.askdube.core.database.ReviewDecisionStatus
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.ConfidentialityBadge
import com.askdube.ui.components.ConfirmationDialog
import com.askdube.ui.components.EmptyStateCard
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MattersListScreen(
    isExpandedWidth: Boolean = false,
    matters: List<MatterEntity>,
    activeMatterId: String?,
    previewMatter: MatterEntity? = null,
    onSelectPreviewMatter: (String) -> Unit = {},
    onOpenMatter: (String) -> Unit,
    onCreateMatter: (
        name: String,
        reference: String,
        type: MatterType,
        jurisdiction: String,
        court: String,
        caseNumber: String,
        stage: String,
        description: String,
        instructions: String,
        confidentiality: ConfidentialityClass
    ) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterOption by remember { mutableStateOf("All") }
    var showNewMatterSheet by remember { mutableStateOf(false) }

    val filtered = remember(matters, searchQuery, filterOption) {
        matters.filter { m ->
            val matchesFilter = when (filterOption) {
                "Active" -> m.status == MatterStatus.ACTIVE.name
                "Pending" -> m.status == MatterStatus.PENDING.name
                "Archived" -> m.status == MatterStatus.ARCHIVED.name
                "Criminal" -> m.type == MatterType.CRIMINAL.name
                "Civil" -> m.type == MatterType.CIVIL.name
                else -> m.status != MatterStatus.ARCHIVED.name || filterOption == "All"
            }
            val matchesQuery = searchQuery.isBlank() ||
                m.name.contains(searchQuery, ignoreCase = true) ||
                m.reference.contains(searchQuery, ignoreCase = true) ||
                m.caseNumber.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        topBar = { AskDubeTopBar(title = "Matters", subtitle = "${matters.size} total") },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewMatterSheet = true },
                containerColor = PrimaryNavy,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_matter_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create new matter")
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
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search matters by name, reference, or case number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All", "Active", "Pending", "Archived", "Criminal", "Civil").forEach { opt ->
                        FilterChip(
                            selected = filterOption == opt,
                            onClick = { filterOption = opt },
                            label = { Text(opt) }
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyStateCard(
                        title = "No Matters Found",
                        description = "Create a matter to organise parties, documents, chronologies, ZAR schedules, and drafts.",
                        primaryActionLabel = "New Matter",
                        onPrimaryAction = { showNewMatterSheet = true },
                        illustrationRes = R.drawable.img_empty_matters
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(filtered, key = { it.id }) { matter ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isExpandedWidth) onSelectPreviewMatter(matter.id)
                                        else onOpenMatter(matter.id)
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    width = if (matter.id == activeMatterId) 2.dp else 1.dp,
                                    color = if (matter.id == activeMatterId) PrimaryNavy else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(matter.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        StatusBadge(matter.status, BadgeTone.INFO)
                                    }
                                    Text(
                                        text = "${matter.reference} • ${matter.type}" +
                                            (if (matter.courtOrForum.isNotBlank()) " • ${matter.courtOrForum}" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ConfidentialityBadge(matter.confidentiality)
                                        if (matter.id == activeMatterId) {
                                            StatusBadge("Active Context", BadgeTone.SUCCESS)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isExpandedWidth) {
                VerticalDivider()
                val shown = previewMatter ?: filtered.firstOrNull()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (shown == null) {
                        Text("Select a matter from the list to inspect its workspace summary.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(shown.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("${shown.reference} • ${shown.type} • ${shown.jurisdiction}", style = MaterialTheme.typography.bodyMedium)
                        ConfidentialityBadge(shown.confidentiality)
                        if (shown.courtOrForum.isNotBlank()) Text("Court: ${shown.courtOrForum}")
                        if (shown.caseNumber.isNotBlank()) Text("Case No: ${shown.caseNumber}")
                        if (shown.instructions.isNotBlank()) Text("Instructions: ${shown.instructions}")
                        if (shown.description.isNotBlank()) Text("Summary: ${shown.description}")
                        Spacer(Modifier.height(8.dp))
                        PrimaryNavyButton(
                            text = "Open Full 13-Section Workspace",
                            onClick = { onOpenMatter(shown.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showNewMatterSheet) {
        var name by remember { mutableStateOf("") }
        var reference by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(MatterType.CIVIL) }
        var court by remember { mutableStateOf("") }
        var caseNo by remember { mutableStateOf("") }
        var stage by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var instructions by remember { mutableStateOf("") }
        var selectedConf by remember { mutableStateOf(ConfidentialityClass.CONFIDENTIAL) }
        var validationError by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(onDismissRequest = { showNewMatterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Create New Legal Matter", style = MaterialTheme.typography.titleLarge)
                if (validationError != null) {
                    StatusBadge(validationError!!, BadgeTone.ERROR)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Matter Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("matter_name_input")
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Internal Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Matter Type", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MatterType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.name) }
                        )
                    }
                }
                OutlinedTextField(court, { court = it }, label = { Text("Court / Forum (e.g. High Court GP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(caseNo, { caseNo = it }, label = { Text("Case Number (if issued)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(stage, { stage = it }, label = { Text("Procedural Stage") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(instructions, { instructions = it }, label = { Text("Instructions & Scope") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Matter Summary") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Text("Confidentiality Classification", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ConfidentialityClass.CONFIDENTIAL,
                        ConfidentialityClass.HIGHLY_CONFIDENTIAL,
                        ConfidentialityClass.PRIVILEGED,
                        ConfidentialityClass.INTERNAL
                    ).forEach { c ->
                        FilterChip(
                            selected = selectedConf == c,
                            onClick = { selectedConf = c },
                            label = { Text(c.name.replace("_", " ")) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryOutlinedButton("Cancel", { showNewMatterSheet = false }, Modifier.weight(1f))
                    PrimaryNavyButton(
                        text = "Create Matter",
                        onClick = {
                            if (name.isBlank()) {
                                validationError = "Matter Name is required."
                            } else {
                                onCreateMatter(
                                    name,
                                    reference,
                                    selectedType,
                                    "Republic of South Africa",
                                    court,
                                    caseNo,
                                    stage,
                                    description,
                                    instructions,
                                    selectedConf
                                )
                                showNewMatterSheet = false
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_matter_button")
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatterDetailScreen(
    matter: MatterEntity?,
    parties: List<MatterPartyEntity>,
    documents: List<DocumentEntity>,
    chronology: List<ChronologyEventEntity>,
    evidence: List<EvidenceItemEntity>,
    obligations: List<ObligationEntity>,
    financials: List<FinancialEntryEntity>,
    contradictions: List<ContradictionEntity>,
    authorities: List<LegalAuthorityEntity>,
    issues: List<IssueElementEntity>,
    admissions: List<AdmissionsDenialsEntity>,
    drafts: List<DraftEntity>,
    auditEvents: List<AuditEventEntity>,
    onBack: () -> Unit,
    onSetActiveMatter: (String) -> Unit,
    onEditMatter: (MatterEntity, String, String, String, String, String, String, String, ConfidentialityClass) -> Unit,
    onArchiveMatter: (String) -> Unit,
    onDeleteMatter: (String) -> Unit,
    onRunAudit: (String, Set<String>) -> Unit,
    onAddParty: (String, String, String, String, String) -> Unit,
    onAddChronologyEvent: (String, String, Boolean, String, String, String, String) -> Unit,
    onUpdateChronologyReview: (ChronologyEventEntity, ReviewDecisionStatus) -> Unit,
    onUpdateContradictionReview: (ContradictionEntity, ReviewDecisionStatus) -> Unit,
    onAddFinancialEntry: (String, String, String, String, Boolean, Boolean, String) -> Unit,
    onToggleFinancialReconciled: (FinancialEntryEntity) -> Unit,
    onAddIssueElement: (String, String, String, String, String) -> Unit,
    onToggleIssueStatus: (IssueElementEntity) -> Unit,
    onAddLegalAuthority: (String, String, String, String, String, String) -> Unit,
    onUpdateAdmissionReview: (AdmissionsDenialsEntity, ReviewDecisionStatus) -> Unit
) {
    if (matter == null) {
        Scaffold(topBar = { AskDubeTopBar("Matter Not Found", onBack = onBack) }) { p ->
            Column(Modifier.padding(p).padding(16.dp)) { Text("This matter could not be loaded.") }
        }
        return
    }

    var selectedSection by remember { mutableIntStateOf(0) }
    var chronoTimelineMode by remember { mutableStateOf(false) }
    var showEditMatterSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddPartySheet by remember { mutableStateOf(false) }
    var showAddEventSheet by remember { mutableStateOf(false) }
    var showAddFinancialSheet by remember { mutableStateOf(false) }
    var showAddIssueSheet by remember { mutableStateOf(false) }
    var showAddAuthoritySheet by remember { mutableStateOf(false) }

    val sections = listOf(
        "Overview",
        "Parties (${parties.size})",
        "Instructions",
        "Docs (${documents.size})",
        "Chronology (${chronology.size})",
        "Issues (${issues.size})",
        "Evidence (${evidence.size})",
        "Authorities (${authorities.size})",
        "Obligations (${obligations.size})",
        "Financials (${financials.size})",
        "Admissions (${admissions.size})",
        "Contradictions (${contradictions.size})",
        "Drafts (${drafts.size}) & Log"
    )

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = matter.name,
                subtitle = "${matter.reference} • ${matter.status}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showEditMatterSheet = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit matter")
                    }
                    IconButton(onClick = { onArchiveMatter(matter.id) }) {
                        Icon(Icons.Default.Archive, contentDescription = "Archive matter")
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("delete_matter_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = "Delete matter")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sections.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        label = { Text(label) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedSection) {
                    0 -> { // Overview
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Jurisdiction: ${matter.jurisdiction}", fontWeight = FontWeight.Medium)
                                    if (matter.courtOrForum.isNotBlank()) Text("Court / Forum: ${matter.courtOrForum}")
                                    if (matter.caseNumber.isNotBlank()) Text("Case No: ${matter.caseNumber}")
                                    if (matter.proceduralStage.isNotBlank()) Text("Stage: ${matter.proceduralStage}")
                                    Text("Responsible Practitioner: ${matter.responsiblePractitioner}")
                                    if (matter.description.isNotBlank()) Text("Summary: ${matter.description}")
                                    ConfidentialityBadge(matter.confidentiality)
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PrimaryNavyButton(
                                    text = "Set Active Context",
                                    onClick = { onSetActiveMatter(matter.id) },
                                    modifier = Modifier.weight(1f)
                                )
                                SecondaryOutlinedButton(
                                    text = "Run Forensic Audit",
                                    icon = Icons.Default.FactCheck,
                                    enabled = documents.isNotEmpty(),
                                    onClick = { onRunAudit(matter.id, documents.map { it.id }.toSet()) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    1 -> { // Parties
                        item { PrimaryNavyButton("Add Party", { showAddPartySheet = true }, Modifier.fillMaxWidth()) }
                        items(parties, key = { it.id }) { party ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(party.name, fontWeight = FontWeight.SemiBold)
                                    Text("${party.role} • ${party.partyType}", style = MaterialTheme.typography.bodySmall)
                                    if (party.relationshipNote.isNotBlank()) Text(party.relationshipNote, style = MaterialTheme.typography.bodySmall)
                                    if (party.sourceRef.isNotBlank()) Text("Source: ${party.sourceRef}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    2 -> { // Instructions & Scope
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Client Instructions & Procedural Brief", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        matter.instructions.ifBlank { "No formal instructions recorded yet. Tap Edit in the top bar to capture instructions, relief sought, and prescription deadlines." },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    SecondaryOutlinedButton("Edit Matter Metadata & Instructions", { showEditMatterSheet = true }, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }

                    3 -> { // Documents
                        items(documents, key = { it.id }) { doc ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(doc.fileName, fontWeight = FontWeight.SemiBold)
                                    Text("v${doc.versionNumber} • ${doc.chunkCount} chunks • SHA-256 ${doc.sha256Hash.take(12)}", style = MaterialTheme.typography.labelSmall)
                                    StatusBadge(doc.state, BadgeTone.INFO)
                                }
                            }
                        }
                    }

                    4 -> { // Chronology (Timeline vs List toggle)
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                PrimaryNavyButton("Add Event", { showAddEventSheet = true }, Modifier.weight(1f))
                                FilterChip(
                                    selected = chronoTimelineMode,
                                    onClick = { chronoTimelineMode = !chronoTimelineMode },
                                    leadingIcon = { Icon(if (chronoTimelineMode) Icons.Default.ViewList else Icons.Default.Timeline, contentDescription = null) },
                                    label = { Text(if (chronoTimelineMode) "List" else "Timeline") }
                                )
                            }
                        }
                        items(chronology, key = { it.id }) { ev ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = if (chronoTimelineMode) BorderStroke(1.5.dp, PrimaryNavy) else null
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = (if (chronoTimelineMode) "● " else "") + (if (ev.isApproximateDate) "~ ${ev.dateLabel}" else ev.dateLabel),
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy
                                        )
                                        StatusBadge(ev.reviewStatus, BadgeTone.INFO)
                                    }
                                    Text(ev.eventDescription)
                                    if (ev.sourceDocumentTitle.isNotBlank()) {
                                        Text("Source: ${ev.sourceDocumentTitle} (${ev.sourceLocator})", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton({ onUpdateChronologyReview(ev, ReviewDecisionStatus.REVIEWED) }) { Text("Mark Reviewed") }
                                        TextButton({ onUpdateChronologyReview(ev, ReviewDecisionStatus.FLAGGED) }) { Text("Flag") }
                                    }
                                }
                            }
                        }
                    }

                    5 -> { // Issues & Elements
                        item { PrimaryNavyButton("Add Legal Issue / Element", { showAddIssueSheet = true }, Modifier.fillMaxWidth()) }
                        items(issues, key = { it.id }) { issue ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(issue.issueTitle, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        StatusBadge(issue.status, if (issue.status == "Supported") BadgeTone.SUCCESS else BadgeTone.WARNING)
                                    }
                                    Text("Standard / Statute: ${issue.legalStandard}", style = MaterialTheme.typography.bodySmall)
                                    if (issue.onusParty.isNotBlank()) Text("Onus: ${issue.onusParty}", style = MaterialTheme.typography.labelSmall)
                                    if (issue.evidentialGapNote.isNotBlank()) Text("Gap: ${issue.evidentialGapNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    TextButton({ onToggleIssueStatus(issue) }) { Text("Cycle Status") }
                                }
                            }
                        }
                    }

                    6 -> { // Evidence
                        items(evidence, key = { it.id }) { ev ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${ev.evidenceCode}: ${ev.description}", fontWeight = FontWeight.SemiBold)
                                    Text("Source: ${ev.sourceDocumentTitle} • ${ev.sourceLocator}", style = MaterialTheme.typography.labelSmall)
                                    StatusBadge(ev.verificationStatus, BadgeTone.INFO)
                                }
                            }
                        }
                    }

                    7 -> { // Legal Authorities
                        item { PrimaryNavyButton("Add Legal Authority", { showAddAuthoritySheet = true }, Modifier.fillMaxWidth()) }
                        items(authorities, key = { it.id }) { auth ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(auth.citationTitle, fontWeight = FontWeight.SemiBold)
                                    Text("${auth.authorityType} • ${auth.jurisdiction} • ${auth.neutralCitationOrActNo}", style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusBadge(auth.bindingStatus, BadgeTone.INFO)
                                        StatusBadge(auth.currencyStatus, BadgeTone.WARNING)
                                    }
                                    if (auth.ratioOrRuleSummary.isNotBlank()) {
                                        Text(auth.ratioOrRuleSummary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }

                    8 -> { // Obligations
                        items(obligations, key = { it.id }) { ob ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(ob.title, fontWeight = FontWeight.SemiBold)
                                    Text("Obligor: ${ob.obligor} • Due: ${ob.dueDateLabel}", style = MaterialTheme.typography.bodySmall)
                                    StatusBadge(ob.status, BadgeTone.WARNING)
                                }
                            }
                        }
                    }

                    9 -> { // Financials
                        item {
                            val totalDebits = financials.filter { it.isDebit }.sumOf { it.amountCents }
                            val totalCredits = financials.filter { !it.isDebit }.sumOf { it.amountCents }
                            val outstanding = totalDebits - totalCredits
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("ZAR Financial Reconciliation", style = MaterialTheme.typography.titleMedium)
                                    Text("Total Debits / Claimed: ${DateTimeUtils.formatZar(BigDecimal(totalDebits).divide(BigDecimal(100)))}")
                                    Text("Total Credits / Paid: ${DateTimeUtils.formatZar(BigDecimal(totalCredits).divide(BigDecimal(100)))}")
                                    Text("Net Outstanding: ${DateTimeUtils.formatZar(BigDecimal(outstanding).divide(BigDecimal(100)))}", fontWeight = FontWeight.Bold)
                                    PrimaryNavyButton("Add Financial Entry", { showAddFinancialSheet = true }, Modifier.fillMaxWidth())
                                }
                            }
                        }
                        items(financials, key = { it.id }) { fin ->
                            val zar = DateTimeUtils.formatZar(BigDecimal(fin.amountCents).divide(BigDecimal(100)))
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${if (fin.isDebit) "DEBIT" else "CREDIT"} $zar", fontWeight = FontWeight.Bold)
                                        StatusBadge(fin.reconciliationStatus, if (fin.reconciliationStatus == "Matched") BadgeTone.SUCCESS else BadgeTone.WARNING)
                                    }
                                    Text(fin.description, style = MaterialTheme.typography.bodySmall)
                                    TextButton({ onToggleFinancialReconciled(fin) }) {
                                        Text(if (fin.reconciliationStatus == "Matched") "Unmatch" else "Mark Matched")
                                    }
                                }
                            }
                        }
                    }

                    10 -> { // Admissions & Denials
                        items(admissions, key = { it.id }) { adm ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusBadge(adm.classification, BadgeTone.INFO)
                                        if (adm.withoutPrejudiceFlag) {
                                            StatusBadge("WITHOUT PREJUDICE", BadgeTone.ERROR)
                                        }
                                        StatusBadge(adm.reviewStatus, BadgeTone.NEUTRAL)
                                    }
                                    Text(adm.statementText, style = MaterialTheme.typography.bodySmall)
                                    Text("Party: ${adm.partyName} • ${adm.sourceDocumentTitle} (${adm.sourceLocator})", style = MaterialTheme.typography.labelSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton({ onUpdateAdmissionReview(adm, ReviewDecisionStatus.REVIEWED) }) { Text("Confirm") }
                                        TextButton({ onUpdateAdmissionReview(adm, ReviewDecisionStatus.REJECTED) }) { Text("Dismiss") }
                                    }
                                }
                            }
                        }
                    }

                    11 -> { // Contradictions
                        items(contradictions, key = { it.id }) { con ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${con.issueCode}: ${con.natureOfInconsistency}", fontWeight = FontWeight.SemiBold)
                                    Text("Source A (${con.sourceA}): ${con.propositionA}", style = MaterialTheme.typography.bodySmall)
                                    Text("Source B (${con.sourceB}): ${con.propositionB}", style = MaterialTheme.typography.bodySmall)
                                    Text("Alternative Explanation: ${con.alternativeExplanation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton({ onUpdateContradictionReview(con, ReviewDecisionStatus.REVIEWED) }) { Text("Reviewed") }
                                        TextButton({ onUpdateContradictionReview(con, ReviewDecisionStatus.REJECTED) }) { Text("Dismiss") }
                                    }
                                }
                            }
                        }
                    }

                    12 -> { // Drafts & Audit Log
                        items(drafts, key = { "d_${it.id}" }) { draft ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Draft: ${draft.title}", fontWeight = FontWeight.SemiBold)
                                    StatusBadge(
                                        label = if (draft.approvalStatus == "APPROVED") "Approved" else "Draft — Not Approved",
                                        tone = if (draft.approvalStatus == "APPROVED") BadgeTone.SUCCESS else BadgeTone.WARNING
                                    )
                                }
                            }
                        }
                        items(auditEvents, key = { "a_${it.id}" }) { ev ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(ev.eventType, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(ev.description, style = MaterialTheme.typography.bodySmall)
                                    Text(DateTimeUtils.formatDateTime(ev.createdAt), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditMatterSheet) {
        var eName by remember(matter.id) { mutableStateOf(matter.name) }
        var eRef by remember(matter.id) { mutableStateOf(matter.reference) }
        var eCourt by remember(matter.id) { mutableStateOf(matter.courtOrForum) }
        var eCaseNo by remember(matter.id) { mutableStateOf(matter.caseNumber) }
        var eStage by remember(matter.id) { mutableStateOf(matter.proceduralStage) }
        var eInstructions by remember(matter.id) { mutableStateOf(matter.instructions) }
        var eDesc by remember(matter.id) { mutableStateOf(matter.description) }
        var eConf by remember(matter.id) {
            mutableStateOf(runCatching { ConfidentialityClass.valueOf(matter.confidentiality) }.getOrDefault(ConfidentialityClass.CONFIDENTIAL))
        }
        ModalBottomSheet(onDismissRequest = { showEditMatterSheet = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Edit Matter Metadata", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(eName, { eName = it }, label = { Text("Matter Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eRef, { eRef = it }, label = { Text("Reference") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eCourt, { eCourt = it }, label = { Text("Court / Forum") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eCaseNo, { eCaseNo = it }, label = { Text("Case No") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eStage, { eStage = it }, label = { Text("Procedural Stage") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eInstructions, { eInstructions = it }, label = { Text("Instructions") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(eDesc, { eDesc = it }, label = { Text("Summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Changes", {
                    onEditMatter(matter, eName, eRef, eCourt, eCaseNo, eStage, eDesc, eInstructions, eConf)
                    showEditMatterSheet = false
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmationDialog(
            title = "Delete Matter & Local Indexes?",
            message = "Deleting '${matter.name}' permanently deletes local files, FTS chunks, chronologies, financial entries, and audit links on this device. Remote cloud originals (if any) are untouched.",
            confirmLabel = "Delete Matter",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteMatter(matter.id)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showAddPartySheet) {
        var partyName by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showAddPartySheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add Party", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(partyName, { partyName = it }, label = { Text("Party / Entity Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(role, { role = it }, label = { Text("Role (e.g. Applicant, Accused, Witness)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Relationship Note") }, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Party", {
                    if (partyName.isNotBlank()) {
                        onAddParty(matter.id, partyName, "Party", role.ifBlank { "Party" }, note)
                        showAddPartySheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddEventSheet) {
        var dateLabel by remember { mutableStateOf("") }
        var approx by remember { mutableStateOf(false) }
        var desc by remember { mutableStateOf("") }
        var party by remember { mutableStateOf("") }
        var src by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showAddEventSheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add Chronology Event", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(dateLabel, { dateLabel = it }, label = { Text("Date / Date Range") }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Approximate Date")
                    Switch(checked = approx, onCheckedChange = { approx = it })
                }
                OutlinedTextField(desc, { desc = it }, label = { Text("Event Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(party, { party = it }, label = { Text("Relevant Party") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(src, { src = it }, label = { Text("Source Document & Locator") }, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Event", {
                    if (dateLabel.isNotBlank() && desc.isNotBlank()) {
                        onAddChronologyEvent(matter.id, dateLabel, approx, desc, party, src, "Manual Entry")
                        showAddEventSheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddIssueSheet) {
        var iTitle by remember { mutableStateOf("") }
        var iStd by remember { mutableStateOf("") }
        var iOnus by remember { mutableStateOf("") }
        var iGap by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showAddIssueSheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add Legal Issue / Element", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(iTitle, { iTitle = it }, label = { Text("Issue / Charge / Cause Element") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(iStd, { iStd = it }, label = { Text("Statutory / Common-Law Test") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(iOnus, { iOnus = it }, label = { Text("Onus of Proof") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(iGap, { iGap = it }, label = { Text("Evidential Gap / Note") }, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Issue", {
                    if (iTitle.isNotBlank()) {
                        onAddIssueElement(matter.id, iTitle, iStd, iOnus, iGap)
                        showAddIssueSheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddAuthoritySheet) {
        var aTitle by remember { mutableStateOf("") }
        var aType by remember { mutableStateOf("Statute") }
        var aCit by remember { mutableStateOf("") }
        var aCourt by remember { mutableStateOf("") }
        var aSummary by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showAddAuthoritySheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add Legal Authority", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(aTitle, { aTitle = it }, label = { Text("Case Name or Act Title") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Statute", "Judgment", "Rule", "Directive").forEach { t ->
                        FilterChip(selected = aType == t, onClick = { aType = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(aCit, { aCit = it }, label = { Text("Neutral Citation / Act No") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(aCourt, { aCourt = it }, label = { Text("Court / Legislature") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(aSummary, { aSummary = it }, label = { Text("Ratio / Rule Summary") }, modifier = Modifier.fillMaxWidth())
                PrimaryNavyButton("Save Authority", {
                    if (aTitle.isNotBlank()) {
                        onAddLegalAuthority(matter.id, aTitle, aType, aCit, aCourt, aSummary)
                        showAddAuthoritySheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddFinancialSheet) {
        var dateLabel by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var isDebit by remember { mutableStateOf(true) }
        var vat by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { showAddFinancialSheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add ZAR Financial Entry", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(dateLabel, { dateLabel = it }, label = { Text("Date") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount (ZAR, e.g. 12500.00)") }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Debit / Claimed (off = Credit / Paid)")
                    Switch(checked = isDebit, onCheckedChange = { isDebit = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Includes VAT")
                    Switch(checked = vat, onCheckedChange = { vat = it })
                }
                PrimaryNavyButton("Save Entry", {
                    if (desc.isNotBlank() && amount.isNotBlank()) {
                        onAddFinancialEntry(matter.id, dateLabel, desc, amount, isDebit, vat, "Manual Schedule")
                        showAddFinancialSheet = false
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
