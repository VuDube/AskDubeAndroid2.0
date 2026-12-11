package com.askdube.core.forensics

import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ChronologyEventEntity
import com.askdube.core.database.ContradictionEntity
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentDao
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DraftingAndResearchDao
import com.askdube.core.database.EvidenceItemEntity
import com.askdube.core.database.FinancialEntryEntity
import com.askdube.core.database.ForensicDao
import com.askdube.core.database.MatterPartyEntity
import com.askdube.core.database.MatterDao
import com.askdube.core.database.ObligationEntity
import com.askdube.core.database.ReviewDecisionStatus
import com.askdube.core.database.WorkflowRunEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ForensicAuditSummary(
    val workflowRunId: String,
    val documentsScanned: Int,
    val chronologyEventsAdded: Int,
    val evidenceItemsAdded: Int,
    val obligationsAdded: Int,
    val financialEntriesAdded: Int,
    val contradictionsFlagged: Int,
    val warnings: List<String>
)

class ForensicAuditEngine(
    private val documentDao: DocumentDao,
    private val matterDao: MatterDao,
    private val forensicDao: ForensicDao,
    private val auditDao: DraftingAndResearchDao
) {
    suspend fun runDeterministicAudit(
        matterId: String,
        auditName: String,
        selectedDocumentIds: Set<String>,
        includeChronology: Boolean,
        includeFinancials: Boolean,
        includeObligations: Boolean,
        includeContradictions: Boolean
    ): ForensicAuditSummary = withContext(Dispatchers.IO) {
        val runId = IdGenerator.newId()
        val now = DateTimeUtils.nowMillis()
        val warnings = mutableListOf<String>()

        auditDao.upsertWorkflowRun(
            WorkflowRunEntity(
                id = runId,
                matterId = matterId,
                workflowName = auditName.ifBlank { "Forensic Matter Audit" },
                skillId = "forensics.document_audit",
                status = "Running",
                currentStage = "Source Inventory",
                completedStagesCount = 0,
                totalStagesCount = 5,
                startedAt = now,
                updatedAt = now
            )
        )

        val allMatterDocs = mutableListOf<DocumentEntity>()
        val targetDocIds = selectedDocumentIds.toList()
        for (docId in targetDocIds) {
            documentDao.getDocumentById(docId)?.let { allMatterDocs.add(it) }
        }

        val allChunks = mutableListOf<DocumentChunkEntity>()
        for (doc in allMatterDocs) {
            if (!doc.extractionWarning.isNullOrBlank()) {
                warnings.add("${doc.fileName}: ${doc.extractionWarning}")
            }
            allChunks.addAll(documentDao.getChunksForDocument(doc.id))
        }

        var chronoCount = 0
        var evidenceCount = 0
        var obligationCount = 0
        var financialCount = 0
        var contradictionCount = 0

        // 1. Evidence & Party Extraction from real chunks
        for (chunk in allChunks) {
            val sentences = chunk.content.split(Regex("(?<=[.!?])\\s+|\\n"))
                .map { it.trim() }
                .filter { it.length > 16 }

            // Chronology extraction
            if (includeChronology) {
                for (sentence in sentences) {
                    val parsedDate = extractDateSignal(sentence)
                    if (parsedDate != null) {
                        forensicDao.upsertChronologyEvent(
                            ChronologyEventEntity(
                                id = IdGenerator.newId(),
                                matterId = matterId,
                                dateLabel = parsedDate.first,
                                isApproximateDate = false,
                                sortTimestamp = parsedDate.second,
                                eventDescription = sentence.take(260),
                                partyInvolved = detectPartyHint(sentence),
                                sourceDocumentId = chunk.documentId,
                                sourceDocumentTitle = chunk.documentTitle,
                                sourceLocator = "Page ${chunk.pageNumber}, paras ${chunk.paragraphStart}-${chunk.paragraphEnd}",
                                supportingPassage = sentence.take(300),
                                reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                                createdAt = now
                            )
                        )
                        chronoCount++
                        if (chronoCount >= 25) break
                    }
                }
            }

            // Financial extraction (ZAR / R amounts)
            if (includeFinancials) {
                val zarRegex = Regex("(?:ZAR|R)\\s?([0-9]{1,3}(?:[ ,]?[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)")
                for (sentence in sentences) {
                    val match = zarRegex.find(sentence)
                    if (match != null) {
                        val numericStr = match.groupValues[1].replace(",", "").replace(" ", "")
                        val cents = runCatching {
                            BigDecimal(numericStr).multiply(BigDecimal(100)).toLong()
                        }.getOrNull()
                        if (cents != null && cents > 0L) {
                            val isCredit = sentence.contains("paid", true) ||
                                sentence.contains("credit", true) ||
                                sentence.contains("deposit", true) ||
                                sentence.contains("received", true)
                            forensicDao.upsertFinancial(
                                FinancialEntryEntity(
                                    id = IdGenerator.newId(),
                                    matterId = matterId,
                                    dateLabel = extractDateSignal(sentence)?.first ?: "Date not specified",
                                    description = sentence.take(180),
                                    amountCents = cents,
                                    currency = "ZAR",
                                    isDebit = !isCredit,
                                    vatIncluded = sentence.contains("VAT", true),
                                    reconciliationStatus = "Unmatched",
                                    sourceDocumentTitle = chunk.documentTitle,
                                    createdAt = now
                                )
                            )
                            financialCount++
                        }
                    }
                }
            }

            // Obligations & Deadlines extraction
            if (includeObligations) {
                val obligationSentences = sentences.filter { s ->
                    s.contains("shall ", true) || s.contains("must ", true) ||
                        s.contains("undertakes to", true) || s.contains("within ", true)
                }.take(3)
                for (s in obligationSentences) {
                    forensicDao.upsertObligation(
                        ObligationEntity(
                            id = IdGenerator.newId(),
                            matterId = matterId,
                            title = s.take(180),
                            obligor = detectPartyHint(s).ifBlank { "Party to be verified" },
                            beneficiary = "Counterparty / Court",
                            dueDateLabel = extractDateSignal(s)?.first ?: "Check contract/order",
                            status = "Unverified",
                            sourceRef = "${chunk.documentTitle} (p.${chunk.pageNumber})",
                            createdAt = now
                        )
                    )
                    obligationCount++
                }
            }

            // Evidence register item per substantive chunk
            if (evidenceCount < 15 && sentences.isNotEmpty()) {
                forensicDao.upsertEvidence(
                    EvidenceItemEntity(
                        id = IdGenerator.newId(),
                        matterId = matterId,
                        evidenceCode = "EV-${(evidenceCount + 1).toString().padStart(3, '0')}",
                        description = sentences.first().take(180),
                        issueOrElement = "Extracted matter record",
                        sourceDocumentId = chunk.documentId,
                        sourceDocumentTitle = chunk.documentTitle,
                        sourceLocator = "Page ${chunk.pageNumber}, paras ${chunk.paragraphStart}-${chunk.paragraphEnd}",
                        extractedPassage = chunk.content.take(300),
                        sha256Hash = chunk.sha256Hash,
                        verificationStatus = if (chunk.ocrDerived) "OCR-Derived (Verify)" else "Hash Verified",
                        reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                        createdAt = now
                    )
                )
                evidenceCount++
            }
        }

        // Cross-document contradiction check (e.g. differing ZAR amounts or conflicting dates across docs)
        if (includeContradictions && allChunks.size >= 2) {
            val docSummaries = allChunks.groupBy { it.documentTitle }
            val zarRegex = Regex("(?:ZAR|R)\\s?([0-9][0-9 ,]*(?:\\.[0-9]{2})?)")
            val docAmounts = docSummaries.mapValues { (_, list) ->
                list.flatMap { ch -> zarRegex.findAll(ch.content).map { it.value }.toList() }.distinct()
            }.filterValues { it.isNotEmpty() }

            if (docAmounts.size >= 2) {
                val entries = docAmounts.entries.toList()
                val first = entries[0]
                val second = entries[1]
                if (first.value.intersect(second.value.toSet()).isEmpty()) {
                    forensicDao.upsertContradiction(
                        ContradictionEntity(
                            id = IdGenerator.newId(),
                            matterId = matterId,
                            issueCode = "CON-001",
                            propositionA = "References amount(s): ${first.value.take(3).joinToString(", ")}",
                            sourceA = first.key,
                            propositionB = "References amount(s): ${second.value.take(3).joinToString(", ")}",
                            sourceB = second.key,
                            natureOfInconsistency = "Monetary figures differ across matter documents; practitioner verification required.",
                            alternativeExplanation = "Figures may reflect separate invoices, partial payments, VAT exclusivity, or interest.",
                            reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                            createdAt = now
                        )
                    )
                    contradictionCount++
                }
            }
        }

        // Party hints
        val detectedParties = allChunks.flatMap { ch ->
            Regex("\\b(Applicant|Respondent|Plaintiff|Defendant|Accused|Appellant|The State)\\b", RegexOption.IGNORE_CASE)
                .findAll(ch.content)
                .map { it.value.replaceFirstChar { c -> c.uppercase() } to ch.documentTitle }
                .toList()
        }.distinctBy { it.first }.take(6)

        detectedParties.forEach { (role, docTitle) ->
            matterDao.upsertParty(
                MatterPartyEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    name = "$role (Identify party name)",
                    partyType = "Identified Legal Role",
                    role = role,
                    sourceRef = docTitle,
                    createdAt = now
                )
            )
        }

        val completedAt = DateTimeUtils.nowMillis()
        val summaryText = "Scanned ${allMatterDocs.size} doc(s), ${allChunks.size} chunk(s). Added $chronoCount chronology event(s), $evidenceCount evidence item(s), $obligationCount obligation(s), $financialCount financial entry(ies), $contradictionCount contradiction candidate(s)."
        auditDao.upsertWorkflowRun(
            WorkflowRunEntity(
                id = runId,
                matterId = matterId,
                workflowName = auditName.ifBlank { "Forensic Matter Audit" },
                skillId = "forensics.document_audit",
                status = if (warnings.isEmpty()) "Completed" else "Completed with warnings",
                currentStage = "QA & Practitioner Review",
                completedStagesCount = 5,
                totalStagesCount = 5,
                summaryOutput = summaryText,
                startedAt = now,
                updatedAt = completedAt
            )
        )
        auditDao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                eventType = "FORENSIC_AUDIT_COMPLETED",
                description = summaryText,
                createdAt = completedAt
            )
        )

        ForensicAuditSummary(
            workflowRunId = runId,
            documentsScanned = allMatterDocs.size,
            chronologyEventsAdded = chronoCount,
            evidenceItemsAdded = evidenceCount,
            obligationsAdded = obligationCount,
            financialEntriesAdded = financialCount,
            contradictionsFlagged = contradictionCount,
            warnings = warnings
        )
    }

    private fun extractDateSignal(text: String): Pair<String, Long>? {
        val isoRegex = Regex("\\b(20\\d{2}|19\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])\\b")
        isoRegex.find(text)?.let { match ->
            val raw = match.value
            val epoch = runCatching {
                LocalDate.parse(raw).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrDefault(DateTimeUtils.nowMillis())
            return raw to epoch
        }

        val textDateRegex = Regex(
            "\\b([0-3]?\\d)\\s+(January|February|March|April|May|June|July|August|September|October|November|December)\\s+(19\\d{2}|20\\d{2})\\b",
            RegexOption.IGNORE_CASE
        )
        textDateRegex.find(text)?.let { match ->
            val raw = match.value
            val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
            val epoch = runCatching {
                LocalDate.parse(raw.lowercase().replaceFirstChar { it.uppercase() }, fmt)
                    .atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrDefault(DateTimeUtils.nowMillis())
            return raw to epoch
        }
        return null
    }

    private fun detectPartyHint(sentence: String): String {
        val roles = listOf("Applicant", "Respondent", "Plaintiff", "Defendant", "Accused", "State", "Claimant")
        return roles.firstOrNull { sentence.contains(it, ignoreCase = true) } ?: ""
    }
}
