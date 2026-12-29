package com.askdube.core.forensics

import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.AdmissionsDenialsEntity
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
import com.askdube.core.database.LegalAuthorityEntity
import com.askdube.core.database.MatterDao
import com.askdube.core.database.MatterPartyEntity
import com.askdube.core.database.ObligationEntity
import com.askdube.core.database.ReviewDecisionStatus
import com.askdube.core.database.WorkflowRunEntity
import com.askdube.core.database.WorkflowStepEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

data class ForensicAuditSummary(
    val workflowRunId: String,
    val documentsScanned: Int,
    val chronologyEventsAdded: Int,
    val evidenceItemsAdded: Int,
    val obligationsAdded: Int,
    val financialEntriesAdded: Int,
    val contradictionsFlagged: Int,
    val admissionsAdded: Int,
    val authoritiesAdded: Int,
    val workflowStepsRecorded: Int,
    val warnings: List<String>
)


/**
 * Formats the source location of an extracted legal-authority reference.
 * A missing page is explicitly unavailable; it must never be rendered as page 0.
 */
internal fun legalAuthoritySourceLocator(chunk: DocumentChunkEntity): String {
    val pageLabel = chunk.pageNumber.takeIf { it > 0 }?.let { "p.$it" } ?: "page locator unavailable"
    val blockLabel = when {
        chunk.paragraphStart > 0 && chunk.paragraphEnd == chunk.paragraphStart ->
            "extracted block ${chunk.paragraphStart}"
        chunk.paragraphStart > 0 && chunk.paragraphEnd > chunk.paragraphStart ->
            "extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}"
        else -> "extracted block locator unavailable"
    }
    return "Referenced in ${chunk.documentTitle} ($pageLabel; $blockLabel)"
}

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
        require(matterId.isNotBlank()) { "A matter ID is required for forensic analysis." }
        require(selectedDocumentIds.isNotEmpty()) { "Select at least one source document before starting a forensic audit." }
        require(matterDao.getMatterById(matterId) != null) { "The requested matter does not exist." }

        // Preflight every selected source before creating workflow state or reading chunks.
        // Missing documents and cross-matter selections are rejected, never silently skipped.
        val allMatterDocs = selectedDocumentIds.sorted().map { docId ->
            val document = documentDao.getDocumentById(docId)
                ?: throw IllegalArgumentException("Selected source document '$docId' does not exist.")
            require(document.matterId == matterId) {
                "Selected source document '${document.fileName}' does not belong to the requested matter."
            }
            document
        }
        val allChunks = mutableListOf<DocumentChunkEntity>()
        for (document in allMatterDocs) {
            val documentChunks = documentDao.getChunksForDocument(document.id)
            require(documentChunks.all { it.documentId == document.id && it.matterId == matterId }) {
                "A source document contains chunks linked to a different matter or document. Audit was stopped."
            }
            allChunks.addAll(documentChunks)
        }

        val fingerprintParts = mutableListOf(
            "forensic-audit-v1", matterId, auditName.trim(),
            includeChronology.toString(), includeFinancials.toString(),
            includeObligations.toString(), includeContradictions.toString()
        )
        allMatterDocs.sortedBy { it.id }.forEach { document ->
            fingerprintParts += document.id
            fingerprintParts += document.sha256Hash
            fingerprintParts += document.updatedAt.toString()
        }
        allChunks.sortedBy { it.chunkId }.forEach { chunk ->
            fingerprintParts += chunk.chunkId
            fingerprintParts += chunk.sha256Hash
            fingerprintParts += chunk.documentTitle
            fingerprintParts += chunk.content
            fingerprintParts += chunk.pageNumber.toString()
            fingerprintParts += chunk.paragraphStart.toString()
            fingerprintParts += chunk.paragraphEnd.toString()
            fingerprintParts += chunk.ocrDerived.toString()
        }
        val runId = stableId(*fingerprintParts.toTypedArray())
        val now = DateTimeUtils.nowMillis()
        val warnings = mutableListOf<String>()
        val totalStages = 9
        var stepCount = 0

        suspend fun recordStep(index: Int, name: String, status: String, detail: String) {
            stepCount++
            auditDao.upsertWorkflowStep(
                WorkflowStepEntity(
                    id = stableId(runId, "step", index.toString()),
                    workflowRunId = runId,
                    stepIndex = index,
                    stepName = name,
                    status = status,
                    detailNote = detail,
                    completedAt = DateTimeUtils.nowMillis()
                )
            )
            auditDao.upsertWorkflowRun(
                WorkflowRunEntity(
                    id = runId,
                    matterId = matterId,
                    workflowName = auditName.ifBlank { "Forensic Matter Audit" },
                    skillId = "forensics.document_audit",
                    status = "Running",
                    currentStage = name,
                    completedStagesCount = index,
                    totalStagesCount = totalStages,
                    startedAt = now,
                    updatedAt = DateTimeUtils.nowMillis()
                )
            )
        }

        auditDao.upsertWorkflowRun(
            WorkflowRunEntity(
                id = runId,
                matterId = matterId,
                workflowName = auditName.ifBlank { "Forensic Matter Audit" },
                skillId = "forensics.document_audit",
                status = "Running",
                currentStage = "Source Inventory",
                completedStagesCount = 0,
                totalStagesCount = totalStages,
                startedAt = now,
                updatedAt = now
            )
        )

        // Stage 1: Source Inventory
        for (doc in allMatterDocs) {
            if (!doc.extractionWarning.isNullOrBlank()) {
                warnings.add("${doc.fileName}: ${doc.extractionWarning}")
            }
        }
        recordStep(
            1,
            "Source Inventory",
            if (allMatterDocs.isEmpty()) "Completed with warnings" else "Completed",
            "Loaded ${allMatterDocs.size} document(s) and ${allChunks.size} indexed chunk(s)."
        )

        var chronoCount = 0
        var evidenceCount = 0
        var obligationCount = 0
        var financialCount = 0
        var contradictionCount = 0
        var admissionsCount = 0
        var authoritiesCount = 0

        val sentenceCache = allChunks.map { chunk ->
            chunk to chunk.content.split(Regex("(?<=[.!?])\\s+|\\n"))
                .map { it.trim() }
                .filter { it.length > 16 }
        }

        // Stage 2: Chronology Extraction
        if (includeChronology) {
            for ((chunk, sentences) in sentenceCache) {
                for (sentence in sentences) {
                    val parsedDate = extractDateSignal(sentence)
                    if (parsedDate != null) {
                        forensicDao.upsertChronologyEvent(
                            ChronologyEventEntity(
                                id = stableId(runId, "chronology", chunk.chunkId, sentence),
                                matterId = matterId,
                                dateLabel = parsedDate.first,
                                isApproximateDate = false,
                                sortTimestamp = parsedDate.second,
                                eventDescription = sentence.take(260),
                                partyInvolved = detectPartyHint(sentence),
                                sourceDocumentId = chunk.documentId,
                                sourceDocumentTitle = chunk.documentTitle,
                                sourceLocator = buildString {
                                    if (chunk.pageNumber > 0) append("Page ${chunk.pageNumber}; ")
                                    else append("Page locator unavailable; ")
                                    append("extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}")
                                },
                                supportingPassage = sentence.take(300),
                                reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                                createdAt = now
                            )
                        )
                        chronoCount++
                        if (chronoCount >= 35) break
                    }
                }
                if (chronoCount >= 35) break
            }
            recordStep(2, "Chronology Extraction", "Completed", "Extracted $chronoCount dated event(s).")
        } else {
            recordStep(2, "Chronology Extraction", "Skipped", "Disabled in audit scope.")
        }

        // Stage 3: Financial Reconciliation (ZAR)
        if (includeFinancials) {
            val zarRegex = Regex("(?:ZAR|R)\\s?([0-9]{1,3}(?:[ ,]?[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)")
            for ((chunk, sentences) in sentenceCache) {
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
                                sentence.contains("received", true) ||
                                sentence.contains("refund", true)
                            forensicDao.upsertFinancial(
                                FinancialEntryEntity(
                                    id = stableId(runId, "financial", chunk.chunkId, sentence, numericStr),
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
            recordStep(3, "Financial Reconciliation (ZAR)", "Completed", "Extracted $financialCount ZAR entry(ies).")
        } else {
            recordStep(3, "Financial Reconciliation (ZAR)", "Skipped", "Disabled in audit scope.")
        }

        // Stage 4: Obligations & Deadlines
        if (includeObligations) {
            for ((chunk, sentences) in sentenceCache) {
                val obligationSentences = sentences.filter { s ->
                    s.contains("shall ", true) || s.contains("must ", true) ||
                        s.contains("undertakes to", true) || s.contains("within ", true) ||
                        s.contains("ordered to", true)
                }.take(3)
                for (s in obligationSentences) {
                    forensicDao.upsertObligation(
                        ObligationEntity(
                            id = stableId(runId, "obligation", chunk.chunkId, s),
                            matterId = matterId,
                            title = s.take(180),
                            obligor = detectPartyHint(s).ifBlank { "Party to be verified" },
                            beneficiary = "Counterparty / Court",
                            dueDateLabel = extractDateSignal(s)?.first ?: "Check contract/order",
                            status = "Unverified",
                            sourceRef = "${chunk.documentTitle} (${chunk.pageNumber.takeIf { it > 0 }?.let { "p.$it" } ?: "page locator unavailable"}; extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd})",
                            createdAt = now
                        )
                    )
                    obligationCount++
                }
            }
            recordStep(4, "Obligations & Deadlines", "Completed", "Extracted $obligationCount obligation(s).")
        } else {
            recordStep(4, "Obligations & Deadlines", "Skipped", "Disabled in audit scope.")
        }

        // Stage 5: Evidence Verification & Register
        for ((chunk, sentences) in sentenceCache) {
            if (evidenceCount < 20 && sentences.isNotEmpty()) {
                forensicDao.upsertEvidence(
                    EvidenceItemEntity(
                        id = stableId(runId, "evidence", chunk.chunkId),
                        matterId = matterId,
                        evidenceCode = "EV-${(evidenceCount + 1).toString().padStart(3, '0')}",
                        description = sentences.first().take(180),
                        issueOrElement = "Extracted matter record",
                        sourceDocumentId = chunk.documentId,
                        sourceDocumentTitle = chunk.documentTitle,
                        sourceLocator = buildString {
                            if (chunk.pageNumber > 0) append("Page ${chunk.pageNumber}; ")
                            else append("Page locator unavailable; ")
                            append("extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}")
                        },
                        extractedPassage = chunk.content.take(300),
                        sha256Hash = chunk.sha256Hash,
                        verificationStatus = if (chunk.ocrDerived) "OCR-derived; original source hash not independently verified" else "Original source hash not independently verified",
                        reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                        createdAt = now
                    )
                )
                evidenceCount++
            }
        }
        recordStep(5, "Evidence Register", "Completed", "Indexed $evidenceCount evidence candidate(s); original source hashes were not independently revalidated by this audit.")

        // Stage 6: Admissions, Denials & Settlement Privilege
        val admissionPattern = Regex("\\b(admit(?:s|ted)?|acknowledg(?:e|es|ed)|confirm(?:s|ed)|conced(?:e|es|ed)|accept(?:s|ed) liability)\\b", RegexOption.IGNORE_CASE)
        val denialPattern = Regex("\\b(den(?:y|ies|ied)|disput(?:e|es|ed)|pleads not guilty|puts .* to the proof|rejects?)\\b", RegexOption.IGNORE_CASE)
        val privilegePattern = Regex("\\b(without prejudice|settlement offer|in confidence|privileged communication|legal professional privilege)\\b", RegexOption.IGNORE_CASE)

        for ((chunk, sentences) in sentenceCache) {
            for (sentence in sentences) {
                val isWithoutPrejudice = privilegePattern.containsMatchIn(sentence) ||
                    chunk.content.contains("WITHOUT PREJUDICE", ignoreCase = true)
                val classification = when {
                    denialPattern.containsMatchIn(sentence) -> "Denial"
                    admissionPattern.containsMatchIn(sentence) -> "Admission"
                    isWithoutPrejudice -> "Settlement / Privileged Statement"
                    else -> null
                }
                if (classification != null && admissionsCount < 25) {
                    forensicDao.upsertAdmissionDenial(
                        AdmissionsDenialsEntity(
                            id = stableId(runId, "admission", chunk.chunkId, sentence, classification),
                            matterId = matterId,
                            classification = classification,
                            partyName = detectPartyHint(sentence).ifBlank { "Verify declarant" },
                            statementText = sentence.take(300),
                            sourceDocumentTitle = chunk.documentTitle,
                            sourceLocator = buildString {
                            if (chunk.pageNumber > 0) append("Page ${chunk.pageNumber}; ")
                            else append("Page locator unavailable; ")
                            append("extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}")
                        },
                            withoutPrejudiceFlag = isWithoutPrejudice,
                            reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                            createdAt = now
                        )
                    )
                    admissionsCount++
                }
            }
        }
        recordStep(
            6,
            "Admissions, Denials & Communications",
            "Completed",
            "Flagged $admissionsCount admission/denial/privilege item(s)."
        )

        // Stage 7: Cross-Document Contradictions & Gaps (Monetary + Date Variance)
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
                    contradictionCount++
                    forensicDao.upsertContradiction(
                        ContradictionEntity(
                            id = stableId(runId, "contradiction-money", first.key, second.key, first.value.joinToString("|"), second.value.joinToString("|")),
                            matterId = matterId,
                            issueCode = "CON-${contradictionCount.toString().padStart(3, '0')}",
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
                }
            }

            val docDates = docSummaries.mapValues { (_, list) ->
                list.flatMap { ch ->
                    Regex("\\b(20\\d{2}|19\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])\\b")
                        .findAll(ch.content).map { it.value }.toList()
                }.distinct()
            }.filterValues { it.isNotEmpty() }

            if (docDates.size >= 2) {
                val dateEntries = docDates.entries.toList()
                val firstD = dateEntries[0]
                val secondD = dateEntries[1]
                if (firstD.value.intersect(secondD.value.toSet()).isEmpty()) {
                    contradictionCount++
                    forensicDao.upsertContradiction(
                        ContradictionEntity(
                            id = stableId(runId, "contradiction-date", firstD.key, secondD.key, firstD.value.joinToString("|"), secondD.value.joinToString("|")),
                            matterId = matterId,
                            issueCode = "CON-${contradictionCount.toString().padStart(3, '0')}",
                            propositionA = "Cites date(s): ${firstD.value.take(3).joinToString(", ")}",
                            sourceA = firstD.key,
                            propositionB = "Cites date(s): ${secondD.value.take(3).joinToString(", ")}",
                            sourceB = secondD.key,
                            natureOfInconsistency = "Event or contract dates diverge across matter records.",
                            alternativeExplanation = "Dates may denote signature vs commencement, breach vs demand, or sequential steps.",
                            reviewStatus = ReviewDecisionStatus.UNREVIEWED.name,
                            createdAt = now
                        )
                    )
                }
            }
            recordStep(7, "Contradiction & Gap Analysis", "Completed", "Flagged $contradictionCount contradiction candidate(s).")
        } else {
            recordStep(7, "Contradiction & Gap Analysis", "Skipped", "Requires 2+ chunks and contradiction toggle enabled.")
        }

        // Stage 8: Party Hints & South African Authority Extraction
        val detectedParties = allChunks.flatMap { ch ->
            Regex("\\b(Applicant|Respondent|Plaintiff|Defendant|Accused|Appellant|The State)\\b", RegexOption.IGNORE_CASE)
                .findAll(ch.content)
                .map { it.value.replaceFirstChar { c -> c.uppercase() } to ch.documentTitle }
                .toList()
        }.distinctBy { it.first }.take(8)

        detectedParties.forEach { (role, docTitle) ->
            matterDao.upsertParty(
                MatterPartyEntity(
                    id = stableId(runId, "party", role, docTitle),
                    matterId = matterId,
                    name = "$role (Identify party name)",
                    partyType = "Identified Legal Role",
                    role = role,
                    sourceRef = docTitle,
                    createdAt = now
                )
            )
        }

        val actRegex = Regex("\\b([A-Z][A-Za-z'\\- ]{3,45}Act\\s+\\d{1,3}\\s+of\\s+(?:19|20)\\d{2})\\b")
        val caseRegex = Regex("\\b([A-Z][A-Za-z0-9\\s&.'\\-]{2,45}\\s+v\\s+[A-Z][A-Za-z0-9\\s&.'\\-]{2,45}\\s+\\[(?:19|20)\\d{2}\\]\\s+ZA[A-Z]{2,5}\\s+\\d+)\\b")
        val seenAuthorities = mutableSetOf<String>()
        for (chunk in allChunks) {
            actRegex.findAll(chunk.content).forEach { match ->
                val raw = match.groupValues[1].trim()
                if (seenAuthorities.add(raw.lowercase()) && authoritiesCount < 20) {
                    forensicDao.upsertLegalAuthority(
                        LegalAuthorityEntity(
                            id = stableId(runId, "authority-act", chunk.chunkId, raw),
                            matterId = matterId,
                            citationTitle = raw,
                            authorityType = "Legislation",
                            jurisdiction = "Republic of South Africa",
                            neutralCitationOrActNo = raw,
                            courtOrIssuer = "Parliament of South Africa",
                            pinpointSectionOrPara = legalAuthoritySourceLocator(chunk),
                            bindingStatus = "Statute Citation Extracted (Unverified)",
                            currencyStatus = "Currency/status not independently verified.",
                            checkedAt = now
                        )
                    )
                    authoritiesCount++
                }
            }
            caseRegex.findAll(chunk.content).forEach { match ->
                val raw = match.groupValues[1].trim()
                if (seenAuthorities.add(raw.lowercase()) && authoritiesCount < 20) {
                    forensicDao.upsertLegalAuthority(
                        LegalAuthorityEntity(
                            id = stableId(runId, "authority-case", chunk.chunkId, raw),
                            matterId = matterId,
                            citationTitle = raw,
                            authorityType = "Judgment",
                            jurisdiction = "Republic of South Africa",
                            neutralCitationOrActNo = raw,
                            pinpointSectionOrPara = legalAuthoritySourceLocator(chunk),
                            bindingStatus = "Case Citation Extracted (Unverified)",
                            currencyStatus = "Currency/status not independently verified.",
                            checkedAt = now
                        )
                    )
                    authoritiesCount++
                }
            }
        }
        recordStep(
            8,
            "Parties & Legal Authorities",
            "Completed",
            "Mapped ${detectedParties.size} party role(s) and $authoritiesCount authority reference(s)."
        )

        // Stage 9: QA & Completion
        val completedAt = DateTimeUtils.nowMillis()
        val summaryText = "Scanned ${allMatterDocs.size} doc(s), ${allChunks.size} chunk(s). Added $chronoCount chronology event(s), $evidenceCount evidence item(s), $obligationCount obligation(s), $financialCount financial entry(ies), $admissionsCount admission/denial item(s), $authoritiesCount authority ref(s), $contradictionCount contradiction candidate(s)."
        recordStep(9, "QA & Practitioner Review", "Completed", summaryText)
        auditDao.upsertWorkflowRun(
            WorkflowRunEntity(
                id = runId,
                matterId = matterId,
                workflowName = auditName.ifBlank { "Forensic Matter Audit" },
                skillId = "forensics.document_audit",
                status = if (warnings.isEmpty()) "Completed" else "Completed with warnings",
                currentStage = "QA & Practitioner Review",
                completedStagesCount = totalStages,
                totalStagesCount = totalStages,
                summaryOutput = summaryText,
                startedAt = now,
                updatedAt = completedAt
            )
        )
        auditDao.insertAuditEvent(
            AuditEventEntity(
                id = stableId(runId, "completion-event"),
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
            admissionsAdded = admissionsCount,
            authoritiesAdded = authoritiesCount,
            workflowStepsRecorded = stepCount,
            warnings = warnings
        )
    }

    private fun stableId(vararg parts: String): String {
        val input = parts.joinToString(separator = "\u0000").toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        val hex = digest.take(16).joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return "fa_$hex"
    }
    internal fun extractDateSignal(text: String): Pair<String, Long>? {
        val isoRegex = Regex("\\b(20\\d{2}|19\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])\\b")
        isoRegex.find(text)?.let { match ->
            val raw = match.value
            val epoch = runCatching {
                LocalDate.parse(raw).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrNull() ?: return null
            return raw to epoch
        }

        val textDateRegex = Regex(
            "\\b([0-3]?\\d)\\s+(January|February|March|April|May|June|July|August|September|October|November|December)\\s+(19\\d{2}|20\\d{2})\\b",
            RegexOption.IGNORE_CASE
        )
        textDateRegex.find(text)?.let { match ->
            val raw = match.value
            val day = match.groupValues[1].toIntOrNull() ?: return null
            val month = when (match.groupValues[2].lowercase(Locale.ENGLISH)) {
                "january" -> 1
                "february" -> 2
                "march" -> 3
                "april" -> 4
                "may" -> 5
                "june" -> 6
                "july" -> 7
                "august" -> 8
                "september" -> 9
                "october" -> 10
                "november" -> 11
                "december" -> 12
                else -> return null
            }
            val year = match.groupValues[3].toIntOrNull() ?: return null
            val epoch = runCatching {
                LocalDate.of(year, month, day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrNull() ?: return null
            return raw to epoch
        }
        return null
    }

    private fun detectPartyHint(sentence: String): String {
        val roles = listOf("Applicant", "Respondent", "Plaintiff", "Defendant", "Accused", "Appellant", "State", "Claimant")
        return roles.firstOrNull { sentence.contains(it, ignoreCase = true) } ?: ""
    }
}
