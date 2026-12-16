package com.askdube.core.prompts

import android.content.Context
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PromptFileRef(
    val id: String,
    val path: String,
    val version: String
)

@Serializable
data class SkillDescriptor(
    val skillId: String,
    val slug: String = "",
    val name: String,
    val purpose: String,
    val version: String,
    val status: String = "Active",
    val executionEngine: String = "Deterministic",
    val requiredInputs: String,
    val expectedOutput: String,
    val schemaId: String = "",
    val safetyRequirements: String = "",
    val sourceRequirements: String = "",
    val failureBehavior: String = "",
    val changeHistory: List<String> = emptyList()
)

@Serializable
data class PromptPackManifest(
    val packId: String,
    val version: String,
    val jurisdiction: String,
    val updatedAtUtc: String = "",
    val systemPrompts: List<PromptFileRef> = emptyList(),
    val policies: List<PromptFileRef> = emptyList(),
    val schemas: List<PromptFileRef> = emptyList(),
    val skills: List<SkillDescriptor> = emptyList()
)

data class LoadedPromptPack(
    val manifest: PromptPackManifest,
    val manifestSha256: String,
    val systemPromptText: String,
    val loadedFromAssets: Boolean
)

object SkillRegistry {
    const val promptPackVersion = "za-legal-core-v1.1.0"
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedPack: LoadedPromptPack? = null

    fun loadFromAssets(context: Context): LoadedPromptPack {
        cachedPack?.let { return it }
        return synchronized(this) {
            cachedPack?.let { return it }
            val loaded = runCatching {
                val manifestRaw = context.assets.open("prompts/manifest.json").bufferedReader().use { it.readText() }
                val manifest = json.decodeFromString<PromptPackManifest>(manifestRaw)
                val sha = KeystoreCryptoManager.sha256(manifestRaw.toByteArray(Charsets.UTF_8))
                val systemPrompt = buildString {
                    manifest.systemPrompts.forEach { ref ->
                        runCatching {
                            context.assets.open("prompts/${ref.path}").bufferedReader().use { appendLine(it.readText()) }
                            appendLine()
                        }
                    }
                    manifest.policies.forEach { ref ->
                        runCatching {
                            context.assets.open("prompts/${ref.path}").bufferedReader().use { appendLine(it.readText()) }
                            appendLine()
                        }
                    }
                }.trim()
                val normalizedSkills = manifest.skills.map(::markExecutionUnverified)
                LoadedPromptPack(
                    manifest = manifest.copy(skills = normalizedSkills),
                    manifestSha256 = sha,
                    systemPromptText = systemPrompt,
                    loadedFromAssets = true
                )
            }.getOrElse {
                LoadedPromptPack(
                    manifest = PromptPackManifest(
                        packId = "askdube-za-legal-core",
                        version = promptPackVersion,
                        jurisdiction = "Republic of South Africa",
                        skills = defaultSkills.map(::markExecutionUnverified)
                    ),
                    manifestSha256 = "fallback-in-memory",
                    systemPromptText = "AskDube South African Legal System Prompt (fallback).",
                    loadedFromAssets = false
                )
            }
            cachedPack = loaded
            loaded
        }
    }

    fun parseManifestJson(rawJson: String): PromptPackManifest = json.decodeFromString(rawJson)

    val skills: List<SkillDescriptor>
        get() = cachedPack?.manifest?.skills?.takeIf { it.isNotEmpty() }
            ?: defaultSkills.map(::markExecutionUnverified)

    private fun markExecutionUnverified(skill: SkillDescriptor): SkillDescriptor =
        skill.copy(status = "Declared — execution not independently verified")

    fun currentPackVersion(): String = cachedPack?.manifest?.version ?: promptPackVersion

    fun currentPackHash(): String = cachedPack?.manifestSha256 ?: "unloaded"

    private val defaultSkills: List<SkillDescriptor> = listOf(
        SkillDescriptor(
            skillId = "legal.research",
            slug = "legal-research",
            name = "Legal Research",
            purpose = "Issue framing, primary SA authority search, and source verification",
            version = "1.1.0",
            status = "Active (Deterministic + De-identified Research)",
            requiredInputs = "Legal question, jurisdiction, date scope",
            expectedOutput = "Structured 12-part SA legal answer + authority links"
        ),
        SkillDescriptor(
            skillId = "legislation.analysis",
            slug = "legislation-analysis",
            name = "Legislation Analysis",
            purpose = "Analyse SA Acts, sections, commencement, and amendments",
            version = "1.1.0",
            status = "Active (Rule Engine + Retrieval)",
            requiredInputs = "Act title/number or statutory text",
            expectedOutput = "Statutory breakdown with currency tag"
        ),
        SkillDescriptor(
            skillId = "judgment.analysis",
            slug = "judgment-analysis",
            name = "Judgment Analysis",
            purpose = "Distinguish ratio decidendi, obiter dicta, and pinpoint paragraphs",
            version = "1.1.0",
            status = "Active (Local RAG + Rule Engine)",
            requiredInputs = "Judgment text or local indexed case",
            expectedOutput = "Structured case brief"
        ),
        SkillDescriptor(
            skillId = "matter.intake",
            slug = "matter-intake",
            name = "Matter Intake",
            purpose = "Capture criminal or civil matter metadata and confidentiality boundaries",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Matter title, type, confidentiality class",
            expectedOutput = "Persisted MatterEntity + audit record"
        ),
        SkillDescriptor(
            skillId = "document.analysis",
            slug = "document-analysis",
            name = "Document Analysis",
            purpose = "Classify imported documents, provenance, passages, and extraction warnings",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Imported DocumentEntity chunks",
            expectedOutput = "Document dossier + warning flags"
        ),
        SkillDescriptor(
            skillId = "forensics.document_audit",
            slug = "forensic-audit",
            name = "Forensic Document Audit",
            purpose = "Multi-document audit: chronology, evidence, obligations, ZAR financials, admissions & contradictions",
            version = "1.1.0",
            status = "Active (On-Device Deterministic Engine)",
            requiredInputs = "Matter ID + indexed documents",
            expectedOutput = "Audit findings + review queue"
        ),
        SkillDescriptor(
            skillId = "forensics.chronology",
            slug = "chronology",
            name = "Chronology Builder",
            purpose = "Extract exact/approximate dates with document page & paragraph locators",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Indexed matter chunks",
            expectedOutput = "Chronological event register"
        ),
        SkillDescriptor(
            skillId = "forensics.party_authority_map",
            slug = "party-authority-map",
            name = "Party & Authority Map",
            purpose = "Map parties, legal roles, and cited primary authorities without inventing relationships",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Matter documents and party list",
            expectedOutput = "Categorised Party & Authority registers"
        ),
        SkillDescriptor(
            skillId = "forensics.obligation_register",
            slug = "obligation-register",
            name = "Obligation & Deadline Register",
            purpose = "Extract contractual, statutory, and court-ordered obligations and due dates",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Contracts, orders, notices",
            expectedOutput = "Structured ObligationEntity list"
        ),
        SkillDescriptor(
            skillId = "forensics.financial",
            slug = "financial-reconciliation",
            name = "Financial Reconciliation (ZAR)",
            purpose = "Decimal-safe BigDecimal ZAR debit/credit extraction and discrepancy flagging",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Invoices, statements, contracts",
            expectedOutput = "ZAR financial schedule"
        ),
        SkillDescriptor(
            skillId = "forensics.admissions_denials",
            slug = "admissions-denials",
            name = "Admissions, Denials & Communications",
            purpose = "Surface explicit admissions, denials, and settlement privilege flags",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Pleadings, affidavits, correspondence",
            expectedOutput = "Admissions/Denials review register"
        ),
        SkillDescriptor(
            skillId = "forensics.contradictions",
            slug = "contradiction-analysis",
            name = "Contradiction Matrix",
            purpose = "Surface conflicting figures/dates across sources with neutral alternative explanations",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "2+ matter documents",
            expectedOutput = "Contradiction matrix with alternatives"
        ),
        SkillDescriptor(
            skillId = "litigation.criminal",
            slug = "criminal-litigation",
            name = "Criminal Litigation Analysis",
            purpose = "Charge elements, CPA s60 bail factors, Schedule 1/5/6 onus, and s35 objections",
            version = "1.1.0",
            status = "Rule Framework Active",
            requiredInputs = "Charge sheet, docket statements",
            expectedOutput = "Elements & bail checklist"
        ),
        SkillDescriptor(
            skillId = "litigation.civil",
            slug = "civil-litigation",
            name = "Civil Litigation Analysis",
            purpose = "Cause of action, pleadings, prescription checks, and quantum schedules",
            version = "1.1.0",
            status = "Rule Framework Active",
            requiredInputs = "Pleadings, contracts, correspondence",
            expectedOutput = "Issues & obligation register"
        ),
        SkillDescriptor(
            skillId = "drafting.legal",
            slug = "legal-drafting",
            name = "Legal Drafting Studio",
            purpose = "Structured editable SA legal drafts with QA completeness warnings & multi-format export",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Template, matter metadata, instructions",
            expectedOutput = "Editable Markdown/PDF/HTML/RTF/TXT draft"
        ),
        SkillDescriptor(
            skillId = "rag.citation_verification",
            slug = "citation-verification",
            name = "Citation Verification",
            purpose = "Validate candidate citations against local DocumentChunkEntity store",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "Candidate citations + chunk store",
            expectedOutput = "Verified vs unverified citation badges"
        ),
        SkillDescriptor(
            skillId = "workflow.quality_assurance",
            slug = "quality-assurance",
            name = "Quality Assurance Check",
            purpose = "Check unresolved placeholders, court metadata, OCR flags, and unverified authorities",
            version = "1.1.0",
            status = "Active",
            requiredInputs = "DraftEntity or Matter audit records",
            expectedOutput = "QA readiness checklist"
        )
    )

    val defaultCloudProviders: List<CloudProviderEntity> = listOf(
        CloudProviderEntity(
            providerId = "google_drive",
            displayName = "Google Drive",
            category = "Cloud Drive (OAuth 2.0 PKCE)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Google Cloud OAuth 2.0 client ID configuration and Drive API v3 consent before live sync."
        ),
        CloudProviderEntity(
            providerId = "onedrive",
            displayName = "Microsoft OneDrive",
            category = "Cloud Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Azure App Registration (Entra ID) and Graph Files.ReadWrite scope."
        ),
        CloudProviderEntity(
            providerId = "sharepoint",
            displayName = "SharePoint Document Libraries",
            category = "Enterprise Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires organisational Microsoft Graph Sites.ReadWrite.All / tenant consent."
        ),
        CloudProviderEntity(
            providerId = "dropbox",
            displayName = "Dropbox",
            category = "Cloud Drive (OAuth PKCE)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Dropbox App Key (public PKCE client, no embedded secret)."
        ),
        CloudProviderEntity(
            providerId = "amazon_s3",
            displayName = "Amazon S3",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure bucket, region, and short-lived credentials; client-side AES-256-GCM encryption applied prior to upload."
        ),
        CloudProviderEntity(
            providerId = "cloudflare_r2",
            displayName = "Cloudflare R2",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure R2 HTTPS endpoint, auto/region, bucket, and scoped R2 API token."
        ),
        CloudProviderEntity(
            providerId = "backblaze_b2",
            displayName = "Backblaze B2",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure B2 S3-compatible endpoint, region, bucket, and application key."
        ),
        CloudProviderEntity(
            providerId = "minio_custom",
            displayName = "MinIO / Custom S3",
            category = "Self-Hosted S3 Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure self-hosted HTTPS endpoint, region, bucket, and access credentials."
        )
    )
}
