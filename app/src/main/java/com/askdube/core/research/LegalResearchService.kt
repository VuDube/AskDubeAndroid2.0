package com.askdube.core.research

import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.DraftingAndResearchDao
import com.askdube.core.database.ResearchRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class PrivacyAuditReport(
    val originalQuery: String,
    val deidentifiedQuery: String,
    val detectedEntities: List<String>
)

data class ResearchSearchResponse(
    val records: List<ResearchRecordEntity>,
    val warning: String?
)

class LegalResearchService(private val dao: DraftingAndResearchDao) {

    fun inspectAndDeidentifyQuery(rawQuery: String): PrivacyAuditReport {
        var sanitized = rawQuery.trim()
        val detected = mutableListOf<String>()

        // South African 13-digit ID number pattern
        val idRegex = Regex("\\b\\d{13}\\b")
        if (idRegex.containsMatchIn(sanitized)) {
            detected.add("13-digit ID number")
            sanitized = idRegex.replace(sanitized, "[ID_REDACTED]")
        }

        // Email address
        val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        if (emailRegex.containsMatchIn(sanitized)) {
            detected.add("Email address")
            sanitized = emailRegex.replace(sanitized, "[EMAIL_REDACTED]")
        }

        // Phone numbers
        val phoneRegex = Regex("(\\+27|0)[6-8][0-9]{8}\\b")
        if (phoneRegex.containsMatchIn(sanitized)) {
            detected.add("Phone number")
            sanitized = phoneRegex.replace(sanitized, "[PHONE_REDACTED]")
        }

        // Case numbers like 12345/2024 or CC 45/2023
        val caseRegex = Regex("\\b\\d{2,6}/20\\d{2}\\b")
        if (caseRegex.containsMatchIn(sanitized)) {
            detected.add("Case number")
            sanitized = caseRegex.replace(sanitized, "[CASE_NO_REDACTED]")
        }

        return PrivacyAuditReport(
            originalQuery = rawQuery.trim(),
            deidentifiedQuery = sanitized,
            detectedEntities = detected
        )
    }

    suspend fun executeSearch(
        query: String,
        deidentifiedQuery: String,
        jurisdiction: String,
        sourceProfile: String,
        matterId: String?,
        onlineEnabled: Boolean,
        networkAvailable: Boolean
    ): ResearchSearchResponse = withContext(Dispatchers.IO) {
        val now = DateTimeUtils.nowMillis()
        val encoded = URLEncoder.encode(deidentifiedQuery, "UTF-8")

        val officialDirectory = buildOfficialSourceEntries(
            query = query,
            deidentifiedQuery = deidentifiedQuery,
            encodedQuery = encoded,
            jurisdiction = jurisdiction,
            sourceProfile = sourceProfile,
            matterId = matterId,
            now = now
        )

        if (!onlineEnabled || !networkAvailable) {
            val reason = if (!onlineEnabled) {
                "Online research is disabled in Settings. Showing official South African primary source query portals saved locally (no network request sent)."
            } else {
                "Device is offline. Generated de-identified official source reference entries locally without transmitting a network request."
            }
            return@withContext ResearchSearchResponse(records = officialDirectory, warning = reason)
        }

        // Attempt live connectivity verification against SAFLII / gov.za gateway
        val liveResults = mutableListOf<ResearchRecordEntity>()
        var networkWarning: String? = null
        try {
            val safliiUrl = "https://www.saflii.org/cgi-bin/sinosrch.cgi?query=$encoded"
            val conn = (URL(safliiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "AskDube-Android/1.0 (LegalResearch)")
            }
            val code = conn.responseCode
            val bodySnippet = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText().take(20_000) }
            } else ""
            conn.disconnect()

            val extractedTitles = Regex("<a[^>]+href=\"([^\"]+)\"[^>]*>([^<]{8,140})</a>", RegexOption.IGNORE_CASE)
                .findAll(bodySnippet)
                .map { it.groupValues[1] to it.groupValues[2].trim() }
                .filter { (href, _) -> href.contains("/za/cases/", ignoreCase = true) || href.contains("saflii", ignoreCase = true) }
                .take(4)
                .toList()

            if (extractedTitles.isNotEmpty()) {
                extractedTitles.forEach { (href, title) ->
                    val fullUrl = if (href.startsWith("http")) href else "https://www.saflii.org$href"
                    liveResults.add(
                        ResearchRecordEntity(
                            id = IdGenerator.newId(),
                            matterId = matterId,
                            query = query,
                            deidentifiedQuery = deidentifiedQuery,
                            jurisdiction = jurisdiction,
                            sourceProfile = sourceProfile,
                            title = title,
                            publisher = "SAFLII",
                            sourceType = "judgment",
                            sourceUrl = fullUrl,
                            passageExcerpt = "Retrieved matching judgment link from SAFLII for '$deidentifiedQuery'. Open source URL to inspect full text and verify currentness.",
                            authorityStatus = "Primary Source Candidate (Unverified)",
                            currentnessStatus = "Currentness Unknown — Verify Subsequent Treatment",
                            retrievedAt = now,
                            savedOffline = true
                        )
                    )
                }
            } else {
                networkWarning = "SAFLII returned HTTP $code without parseable judgment links; showing direct primary-source research portals."
            }
        } catch (t: Throwable) {
            networkWarning = "Live gateway lookup unavailable (${t.message ?: "network error"}). Showing direct primary-source query portals."
        }

        val combined = if (liveResults.isNotEmpty()) liveResults + officialDirectory.take(2) else officialDirectory
        combined.forEach { dao.upsertResearch(it) }
        dao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                eventType = "LEGAL_RESEARCH_RUN",
                description = "Executed de-identified research query: '$deidentifiedQuery' ($sourceProfile)",
                createdAt = now
            )
        )
        ResearchSearchResponse(records = combined, warning = networkWarning)
    }

    private fun buildOfficialSourceEntries(
        query: String,
        deidentifiedQuery: String,
        encodedQuery: String,
        jurisdiction: String,
        sourceProfile: String,
        matterId: String?,
        now: Long
    ): List<ResearchRecordEntity> {
        return listOf(
            ResearchRecordEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                title = "SAFLII Case Law & Legislation Search: $deidentifiedQuery",
                publisher = "Southern African Legal Information Institute (SAFLII)",
                sourceType = "judgment",
                sourceUrl = "https://www.saflii.org/cgi-bin/sinosrch.cgi?query=$encodedQuery",
                passageExcerpt = "Direct SAFLII query portal for South African judgments and legislation. Confirm subsequent appeals and amendment history before citing.",
                authorityStatus = "Primary Repository Portal",
                currentnessStatus = "Currentness Unknown",
                retrievedAt = now,
                savedOffline = true
            ),
            ResearchRecordEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                title = "South African Government Legislation & Gazettes",
                publisher = "Government of South Africa (gov.za)",
                sourceType = "legislation",
                sourceUrl = "https://www.gov.za/documents/acts",
                passageExcerpt = "Official Acts of Parliament, Bills, Regulations, and Government Notices repository.",
                authorityStatus = "Official Primary Source",
                currentnessStatus = "Verify Commencement & Amendments",
                retrievedAt = now,
                savedOffline = true
            ),
            ResearchRecordEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                title = "Office of the Chief Justice — South African Judiciary",
                publisher = "Judiciary of South Africa (judiciary.org.za)",
                sourceType = "judgment",
                sourceUrl = "https://www.judiciary.org.za/",
                passageExcerpt = "Official Constitutional Court, SCA, and High Court judgments, practice directives, and court rules.",
                authorityStatus = "Official Primary Source",
                currentnessStatus = "Verify Practice Directives",
                retrievedAt = now,
                savedOffline = true
            )
        )
    }
}
