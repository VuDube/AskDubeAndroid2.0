package com.askdube.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.ai.ModelLifecycleState
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.ChatMessageEntity
import com.askdube.core.database.ConversationEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.database.OperatingMode
import com.askdube.core.rag.VerifiedCitation
import com.askdube.ui.components.AskDubeTopBar
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    isExpandedWidth: Boolean = false,
    activeMatter: MatterEntity?,
    matters: List<MatterEntity>,
    matterDocuments: List<DocumentEntity>,
    conversations: List<ConversationEntity>,
    activeConversation: ConversationEntity?,
    messages: List<ChatMessageEntity>,
    selectedMode: OperatingMode,
    selectedSourceIds: Set<String>,
    isGenerating: Boolean,
    inferenceStatus: InferenceStatusSnapshot,
    parseCitations: (String) -> List<VerifiedCitation>,
    onSelectMatter: (String?) -> Unit,
    onSelectMode: (OperatingMode) -> Unit,
    onToggleSource: (String) -> Unit,
    onClearSources: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onNavigateImport: () -> Unit
) {
    var composerText by rememberSaveable { mutableStateOf("") }
    var showConversationsSheet by remember { mutableStateOf(false) }
    var showSourceSelectorSheet by remember { mutableStateOf(false) }
    var inspectedCitation by remember { mutableStateOf<VerifiedCitation?>(null) }
    val clipboard = LocalClipboardManager.current

    Scaffold(
        topBar = {
            AskDubeTopBar(
                title = activeConversation?.title ?: "AskDube Workspace",
                subtitle = activeMatter?.name ?: "General Legal Scope",
                actions = {
                    if (!isExpandedWidth) {
                        IconButton(onClick = { showConversationsSheet = true }) {
                            Icon(Icons.Default.History, contentDescription = "Conversation history")
                        }
                    }
                    IconButton(onClick = onNewConversation) {
                        Icon(Icons.Default.Add, contentDescription = "New conversation")
                    }
                }
            )
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isExpandedWidth) {
                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Matter Scope", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = activeMatter == null,
                                onClick = { onSelectMatter(null) },
                                label = { Text("All") }
                            )
                            matters.forEach { m ->
                                FilterChip(
                                    selected = activeMatter?.id == m.id,
                                    onClick = { onSelectMatter(m.id) },
                                    label = { Text(m.reference) }
                                )
                            }
                        }
                        HorizontalDivider()
                        Text("Conversations (${conversations.size})", style = MaterialTheme.typography.labelLarge)
                        conversations.take(10).forEach { conv ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = if (conv.id == activeConversation?.id) 3.dp else 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectConversation(conv.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        conv.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onDeleteConversation(conv.id) }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete conversation", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Matter Sources (${matterDocuments.size})", style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = onClearSources) { Text("Clear") }
                        }
                        matterDocuments.forEach { doc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleSource(doc.id) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = doc.id in selectedSourceIds, onCheckedChange = { onToggleSource(doc.id) })
                                Text(doc.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                VerticalDivider()
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OperatingMode.entries.forEach { mode ->
                            val label = when (mode) {
                                OperatingMode.LEGAL_RESEARCH -> "Legal Research"
                                OperatingMode.FORENSIC_INVESTIGATION -> "Forensic Audit"
                                OperatingMode.LEGAL_DRAFTING -> "Legal Drafting"
                                OperatingMode.GENERAL_MATTER_ANALYSIS -> "Matter Analysis"
                            }
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { onSelectMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            label = if (inferenceStatus.lifecycleState == ModelLifecycleState.READY) {
                                "Cactus Qwen3-0.6B Ready"
                            } else {
                                "Local FTS5 + structured offline workflow"
                            },
                            tone = if (inferenceStatus.lifecycleState == ModelLifecycleState.READY) {
                                BadgeTone.SUCCESS
                            } else {
                                BadgeTone.INFO
                            }
                        )
                        TextButton(
                            onClick = { showSourceSelectorSheet = true },
                            modifier = Modifier.testTag("chat_source_selector_button")
                        ) {
                            Text(
                                text = if (selectedSourceIds.isEmpty()) {
                                    "Sources: All (${matterDocuments.size})"
                                } else {
                                    "Sources: ${selectedSourceIds.size} selected"
                                }
                            )
                        }
                    }
                }

                if (isGenerating) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "AskDube Legal Assistant",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Select a matter and local documents, or ask a South African legal question. Confidential documents stay on-device.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val prompts = listOf(
                                    "Analyse the key legal issues in this matter.",
                                    "Extract dates and facts from selected documents.",
                                    "Identify financial amounts and discrepancies.",
                                    "Outline applicable South African authorities."
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    prompts.forEach { p ->
                                        AssistChip(
                                            onClick = { composerText = p },
                                            label = { Text(p) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            if (msg.isUser) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Surface(
                                        color = PrimaryNavy,
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(
                                            text = msg.content,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            } else {
                                val citations = remember(msg.citationsJson) { parseCitations(msg.citationsJson) }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = msg.executionLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { clipboard.setText(AnnotatedString(msg.content)) }
                                            ) {
                                                Text("Copy")
                                            }
                                        }
                                        StructuredLegalText(msg.content)

                                        if (citations.isNotEmpty()) {
                                            Text(
                                                text = "Retrieved Local Source Passages",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                citations.forEach { cit ->
                                                    AssistChip(
                                                        onClick = { inspectedCitation = cit },
                                                        leadingIcon = {
                                                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        },
                                                        label = {
                                                            Text(
                                                                "${cit.documentTitle}${cit.pageNumber.takeIf { it > 0 }?.let { " (p.$it)" } ?: " (page unavailable)"}",
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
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

                Surface(
                    tonalElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onNavigateImport) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach or import document")
                        }
                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            placeholder = { Text("Ask AskDube...") },
                            maxLines = 5,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_composer_input")
                        )
                        if (isGenerating) {
                            IconButton(
                                onClick = onStopGeneration,
                                modifier = Modifier.testTag("chat_stop_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop generation", tint = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val textToSend = composerText
                                    composerText = ""
                                    onSendMessage(textToSend)
                                },
                                enabled = composerText.isNotBlank(),
                                modifier = Modifier.testTag("chat_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = PrimaryNavy)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSourceSelectorSheet) {
        ModalBottomSheet(onDismissRequest = { showSourceSelectorSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Source Scope (${activeMatter?.name ?: "All Local"})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClearSources) { Text("Clear") }
                }
                if (matterDocuments.isEmpty()) {
                    Text("No indexed documents in this scope yet. Import documents in Library.", style = MaterialTheme.typography.bodySmall)
                } else {
                    matterDocuments.forEach { doc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleSource(doc.id) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = doc.id in selectedSourceIds,
                                onCheckedChange = { onToggleSource(doc.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.fileName, fontWeight = FontWeight.Medium)
                                Text("${doc.chunkCount} chunks • ${doc.state}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showConversationsSheet) {
        ModalBottomSheet(onDismissRequest = { showConversationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Conversations", style = MaterialTheme.typography.titleMedium)
                if (conversations.isEmpty()) {
                    Text("No saved conversations yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    conversations.forEach { conv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectConversation(conv.id)
                                    showConversationsSheet = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conv.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(DateTimeUtils.formatDateTime(conv.updatedAt), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { onDeleteConversation(conv.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete conversation")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    inspectedCitation?.let { cit ->
        ModalBottomSheet(onDismissRequest = { inspectedCitation = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Source Citation Detail", style = MaterialTheme.typography.titleMedium)
                StatusBadge(
                    label = when {
                        !cit.verifiedInLocalStore -> "Stored Match Not Confirmed"
                        cit.ocrDerived -> "OCR-Derived (Verify Original)"
                        else -> "Stored Chunk Matched"
                    },
                    tone = if (cit.verifiedInLocalStore && !cit.ocrDerived) BadgeTone.INFO else BadgeTone.WARNING
                )
                Text("Document: ${cit.documentTitle}", fontWeight = FontWeight.SemiBold)
                Text(
                    "Locator: ${cit.pageNumber.takeIf { it > 0 }?.let { "Page $it; " } ?: "Page locator unavailable; "}${cit.paragraphRange}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Recorded source digest prefix: ${cit.sha256Prefix} (not revalidated in this view)", style = MaterialTheme.typography.labelSmall)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = cit.quoteExcerpt,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StructuredLegalText(markdownText: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        markdownText.lines().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("### ") -> {
                    Text(
                        text = trimmed.removePrefix("### "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryNavy,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                trimmed.isNotEmpty() -> {
                    Text(
                        text = trimmed.replace("**", "").replace("_", ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
