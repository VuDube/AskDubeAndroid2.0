package com.askdube.core.research

import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.DraftingAndResearchDao
import com.askdube.core.database.ForensicDao
import com.askdube.core.database.LegalAuthorityEntity
import com.askdube.core.database.ResearchRecordEntity
import com.askdube.core.datastore.NetworkAccessPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class ResearchResultClassification(val label: String) {
    SEARCH_RESULT("Search Result (Snippet)"),
    RETRIEVED_WEBPAGE("Retrieved Webpage Extract"),
    PRIMARY_PORTAL("Official Primary Source Portal")
}

@Serializable
data class GatewaySearchRequest(
    val query: String,
    val jurisdiction: String = "za",
    val sourceProfile: String = "Official Primary Sources",
    val dateScope: String = "All Dates",
    val limit: Int = 8
)

@Serializable
data class GatewaySearchHit(
    val title: String,
    val url: String,
    val publisher: String = "External Search Provider",
    val sourceType: String = "judgment",
    val snippet: String = "",
    val publishedDate: String = "",
    val providerName: String = "gateway",
    val authorityStatus: String = "Search Result Candidate (Unverified)",
    val currentnessStatus: String = "Currentness Unknown — Verify Subsequent Treatment"
)

@Serializable
data class GatewaySearchResponse(
    val ok: Boolean = false,
    val providerUsed: String = "",
    val results: List<GatewaySearchHit> = emptyList(),
    val warning: String? = null
)

@Serializable
data class GatewayFetchRequest(
    val url: String
)

@Serializable
data class GatewayFetchResponse(
    val ok: Boolean = false,
    val url: String = "",
    val title: String = "",
    val extractedText: String = "",
    val retrievedAtIso: String = "",
    val warning: String? = null
)

data class PrivacyAuditReport(
    val originalQuery: String,
    val deidentifiedQuery: String,
    val detectedEntities: List<String>
)

data class ResearchSearchResponse(
    val records: List<ResearchRecordEntity>,
    val providerUsed: String,
    val warning: String?
)

interface LegalResearchProvider {
    val providerId: String
    val displayName: String

    suspend fun search(
        originalQuery: String,
        deidentifiedQuery: String,
        jurisdiction: String,
        sourceProfile: String,
        dateScope: String,
        matterId: String?
    ): ResearchSearchResponse
}

class ResearchGatewayProvider(
    private val gatewayBaseUrl: String,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) : LegalResearchProvider {
    override val providerId: String = "cloudflare_research_gateway"
    override val displayName: String = "AskDube Research Gateway"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun search(
        originalQuery: String,
        deidentifiedQuery: String,
        jurisdiction: String,
        sourceProfile: String,
        dateScope: String,
        matterId: String?
    ): ResearchSearchResponse = withContext(Dispatchers.IO) {
        if (networkAccessPolicy?.isNetworkAllowed() != true) {
            return@withContext ResearchSearchResponse(
                records = emptyList(),
                providerUsed = displayName,
                warning = "Network access is disabled or the network policy is unavailable. No gateway request was sent."
            )
        }
        val normalizedBase = gatewayBaseUrl.trim().trimEnd('/')
        if (!normalizedBase.startsWith("https://")) {
            return@withContext ResearchSearchResponse(
                records = emptyList(),
                providerUsed = displayName,
                warning = "Research Gateway HTTPS URL is not configured in Settings."
            )
        }
        val endpoint = "$normalizedBase/v1/research/search"
        val now = DateTimeUtils.nowMillis()
        val payload = json.encodeToString(
            GatewaySearchRequest(
                query = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                dateScope = dateScope
            )
        )
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 7000
            readTimeout = 9000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText().take(128_000) } ?: ""
            if (code !in 200..299) {
                return@withContext ResearchSearchResponse(
                    records = emptyList(),
                    providerUsed = displayName,
                    warning = "Gateway returned HTTP $code."
                )
            }
            val parsed = json.decodeFromString<GatewaySearchResponse>(body)
            val records = parsed.results.map { hit ->
                ResearchRecordEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    query = originalQuery,
                    deidentifiedQuery = deidentifiedQuery,
                    jurisdiction = jurisdiction,
                    sourceProfile = "$sourceProfile • ${ResearchResultClassification.SEARCH_RESULT.label}",
                    title = hit.title,
                    publisher = hit.publisher,
                    sourceType = hit.sourceType,
                    sourceUrl = hit.url,
                    passageExcerpt = hit.snippet.ifBlank { "Snippet not supplied by search provider; fetch source URL to inspect full text." },
                    authorityStatus = hit.authorityStatus,
                    currentnessStatus = hit.currentnessStatus,
                    retrievedAt = now,
                    savedOffline = true
                )
            }
            ResearchSearchResponse(
                records = records,
                providerUsed = "$displayName (${parsed.providerUsed.ifBlank { "remote" }})",
                warning = parsed.warning
            )
        } catch (t: Throwable) {
            ResearchSearchResponse(
                records = emptyList(),
                providerUsed = displayName,
                warning = "Research Gateway unreachable: ${t.message ?: "network error"}"
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchDocument(url: String): Result<GatewayFetchResponse> = withContext(Dispatchers.IO) {
        if (networkAccessPolicy?.isNetworkAllowed() != true) {
            return@withContext Result.failure(IllegalStateException("Network access is disabled or the network policy is unavailable."))
        }
        val normalizedBase = gatewayBaseUrl.trim().trimEnd('/')
        if (!normalizedBase.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException("Research Gateway HTTPS URL is not configured."))
        }
        runCatching {
            val conn = (URL("$normalizedBase/v1/research/fetch").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 7000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(json.encodeToString(GatewayFetchRequest(url)).toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText().take(256_000) } ?: ""
                require(code in 200..299) { "Gateway fetch returned HTTP $code" }
                json.decodeFromString<GatewayFetchResponse>(body)
            } finally {
                conn.disconnect()
            }
        }
    }
}

class LegalResearchService(
    private val dao: DraftingAndResearchDao,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) {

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

        // Case numbers like 12345/2024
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
        networkAvailable: Boolean,
        dateScope: String = "All Dates",
        gatewayUrl: String = ""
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

        if (!onlineEnabled || !networkAvailable || networkAccessPolicy?.isNetworkAllowed() != true) {
            val reason = if (networkAccessPolicy?.isNetworkAllowed() != true) {
                "Offline-only mode is enabled or network policy is unavailable. No network request was sent."
            } else if (!onlineEnabled) {
                "Online research is disabled in Settings. Showing official South African primary source query portals saved locally (no network request sent)."
            } else {
                "Device is offline. Generated de-identified official source reference entries locally without transmitting a network request."
            }
            return@withContext ResearchSearchResponse(
                records = officialDirectory,
                providerUsed = "Offline Primary Source Directory",
                warning = reason
            )
        }

        val combined = mutableListOf<ResearchRecordEntity>()
        val warnings = mutableListOf<String>()
        var providerLabel = "Official SA Direct Query"

        // 1. Try Cloudflare Research Gateway if configured
        if (gatewayUrl.trim().startsWith("https://")) {
            val gwResponse = ResearchGatewayProvider(gatewayUrl, networkAccessPolicy).search(
                originalQuery = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                dateScope = dateScope,
                matterId = matterId
            )
            if (gwResponse.records.isNotEmpty()) {
                combined.addAll(gwResponse.records)
                providerLabel = gwResponse.providerUsed
            }
            gwResponse.warning?.let { warnings.add(it) }
        }

        // 2. Direct SAFLII primary source query if needed / requested
        if (combined.isEmpty() || sourceProfile.contains("SAFLII", true) || sourceProfile.contains("Official", true)) {
            val safliiResults = querySafliiDirect(
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                encoded = encoded,
                jurisdiction = jurisdiction,
                sourceProfile = sourceProfile,
                matterId = matterId,
                now = now
            )
            combined.addAll(safliiResults.first)
            safliiResults.second?.let { warnings.add(it) }
            if (safliiResults.first.isNotEmpty() && providerLabel == "Official SA Direct Query") {
                providerLabel = "SAFLII Direct Portal"
            }
        }

        val finalRecords = if (combined.isNotEmpty()) {
            (combined + officialDirectory).distinctBy { it.sourceUrl }.take(12)
        } else {
            officialDirectory
        }

        finalRecords.forEach { dao.upsertResearch(it) }
        dao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                eventType = "LEGAL_RESEARCH_RUN",
                description = "Executed de-identified research query: '$deidentifiedQuery' [$jurisdiction / $dateScope] via $providerLabel",
                createdAt = now
            )
        )
        ResearchSearchResponse(
            records = finalRecords,
            providerUsed = providerLabel,
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" | ")
        )
    }

    suspend fun saveRecordToAuthorityRegister(
        record: ResearchRecordEntity,
        matterId: String,
        forensicDao: ForensicDao
    ) = withContext(Dispatchers.IO) {
        val now = DateTimeUtils.nowMillis()
        forensicDao.upsertLegalAuthority(
            LegalAuthorityEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                citationTitle = record.title,
                authorityType = record.sourceType.replaceFirstChar { it.uppercase() },
                jurisdiction = record.jurisdiction,
                neutralCitationOrActNo = record.title.take(120),
                courtOrIssuer = record.publisher,
                pinpointSectionOrPara = "See source link — pinpoint paragraph to be verified by practitioner",
                ratioOrRuleSummary = record.passageExcerpt,
                bindingStatus = if (record.jurisdiction.contains("Foreign", true)) "Persuasive / Comparative Only" else "Primary Candidate (Verify)",
                currencyStatus = "Currency/status not independently verified.",
                checkedAt = now,
                sourceUrl = record.sourceUrl
            )
        )
        dao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                eventType = "AUTHORITY_SAVED",
                description = "Saved authority '${record.title}' to Matter Authority Register.",
                createdAt = now
            )
        )
    }

    private suspend fun querySafliiDirect(
        query: String,
        deidentifiedQuery: String,
        encoded: String,
        jurisdiction: String,
        sourceProfile: String,
        matterId: String?,
        now: Long
    ): Pair<List<ResearchRecordEntity>, String?> {
        if (networkAccessPolicy?.isNetworkAllowed() != true) {
            return emptyList<ResearchRecordEntity>() to "Direct SAFLII access is blocked because network permission is unavailable or Offline-only mode is enabled."
        }
        val liveResults = mutableListOf<ResearchRecordEntity>()
        var warning: String? = null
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
                conn.inputStream.bufferedReader().use { it.readText().take(24_000) }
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
                            sourceProfile = "$sourceProfile • ${ResearchResultClassification.RETRIEVED_WEBPAGE.label}",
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
                warning = "SAFLII returned HTTP $code without parseable judgment links; direct query portals included."
            }
        } catch (t: Throwable) {
            warning = "SAFLII direct lookup unavailable (${t.message ?: "network error"}); showing direct primary-source query portals."
        }
        return liveResults to warning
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
        val tag = ResearchResultClassification.PRIMARY_PORTAL.label
        return listOf(
            ResearchRecordEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = "$sourceProfile • $tag",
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
                sourceProfile = "$sourceProfile • $tag",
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
                sourceProfile = "$sourceProfile • $tag",
                title = "Office of the Chief Justice — South African Judiciary",
                publisher = "Judiciary of South Africa (judiciary.org.za)",
                sourceType = "judgment",
                sourceUrl = "https://www.judiciary.org.za/",
                passageExcerpt = "Official Constitutional Court, SCA, and High Court judgments, practice directives, and court rules.",
                authorityStatus = "Official Primary Source",
                currentnessStatus = "Verify Practice Directives",
                retrievedAt = now,
                savedOffline = true
            ),
            ResearchRecordEntity(
                id = IdGenerator.newId(),
                matterId = matterId,
                query = query,
                deidentifiedQuery = deidentifiedQuery,
                jurisdiction = jurisdiction,
                sourceProfile = "$sourceProfile • $tag",
                title = "South African Law Reform Commission & Justice Portal",
                publisher = "Department of Justice (justice.gov.za)",
                sourceType = "legislation",
                sourceUrl = "https://www.justice.gov.za/legislation/acts/acts_full.html",
                passageExcerpt = "Department of Justice consolidated legislation index, Rules Board rules, and court notices.",
                authorityStatus = "Official Primary Source",
                currentnessStatus = "Verify Latest Amendments",
                retrievedAt = now,
                savedOffline = true
            )
        )
    }
}
