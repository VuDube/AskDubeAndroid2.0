package com.askdube.core.prompts

import com.askdube.core.database.CloudProviderEntity

data class SkillDescriptor(
    val skillId: String,
    val name: String,
    val purpose: String,
    val version: String,
    val status: String,
    val requiredInputs: String,
    val expectedOutput: String
)

object SkillRegistry {
    val promptPackVersion = "za-legal-core-v1.0.0"

    val skills: List<SkillDescriptor> = listOf(
        SkillDescriptor(
            skillId = "legal.research",
            name = "Legal Research",
            purpose = "Issue framing, primary SA authority search, and source verification",
            version = "1.0.0",
            status = "Active (Deterministic + De-identified Research)",
            requiredInputs = "Legal question, jurisdiction, date scope",
            expectedOutput = "Research memorandum + authority links"
        ),
        SkillDescriptor(
            skillId = "forensics.document_audit",
            name = "Forensic Document Audit",
            purpose = "Multi-document extraction check, chronology, financials, and contradiction scan",
            version = "1.0.0",
            status = "Active (On-Device Deterministic Engine)",
            requiredInputs = "Matter ID + indexed documents",
            expectedOutput = "Audit findings + review queue"
        ),
        SkillDescriptor(
            skillId = "forensics.chronology",
            name = "Chronology Builder",
            purpose = "Extract exact/approximate dates with document page & paragraph locators",
            version = "1.0.0",
            status = "Active",
            requiredInputs = "Indexed matter chunks",
            expectedOutput = "Chronological event register"
        ),
        SkillDescriptor(
            skillId = "forensics.financial",
            name = "Financial Reconciliation (ZAR)",
            purpose = "Decimal-safe ZAR debit/credit extraction and discrepancy flagging",
            version = "1.0.0",
            status = "Active",
            requiredInputs = "Invoices, statements, contracts",
            expectedOutput = "ZAR financial schedule"
        ),
        SkillDescriptor(
            skillId = "forensics.contradictions",
            name = "Contradiction Matrix",
            purpose = "Surface conflicting figures/dates across sources for practitioner review",
            version = "1.0.0",
            status = "Active",
            requiredInputs = "2+ matter documents",
            expectedOutput = "Contradiction matrix with alternatives"
        ),
        SkillDescriptor(
            skillId = "litigation.criminal",
            name = "Criminal Litigation Analysis",
            purpose = "Charge elements, CPA s60 bail factors, and evidentiary objection review",
            version = "1.0.0",
            status = "Rule Framework Active",
            requiredInputs = "Charge sheet, docket statements",
            expectedOutput = "Elements & bail checklist"
        ),
        SkillDescriptor(
            skillId = "litigation.civil",
            name = "Civil Litigation Analysis",
            purpose = "Cause of action, pleadings, prescription checks, and quantum schedules",
            version = "1.0.0",
            status = "Rule Framework Active",
            requiredInputs = "Pleadings, contracts, correspondence",
            expectedOutput = "Pleadings & obligation register"
        ),
        SkillDescriptor(
            skillId = "drafting.legal",
            name = "Legal Drafting Studio",
            purpose = "Structured editable SA legal drafts with QA completeness warnings",
            version = "1.0.0",
            status = "Active",
            requiredInputs = "Template, matter metadata, approved instructions",
            expectedOutput = "Editable Markdown/TXT draft + QA checklist"
        )
    )

    val defaultCloudProviders: List<CloudProviderEntity> = listOf(
        CloudProviderEntity(
            providerId = "google_drive",
            displayName = "Google Drive",
            category = "Cloud Drive (OAuth 2.0)",
            connectionStatus = "Not configured",
            limitationNote = "Requires OAuth client registration and Drive API v3 consent before live sync."
        ),
        CloudProviderEntity(
            providerId = "onedrive",
            displayName = "Microsoft OneDrive",
            category = "Cloud Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Azure App Registration and Graph Files.ReadWrite scope."
        ),
        CloudProviderEntity(
            providerId = "sharepoint",
            displayName = "SharePoint Document Libraries",
            category = "Enterprise Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires organisational Microsoft Graph site permissions."
        ),
        CloudProviderEntity(
            providerId = "dropbox",
            displayName = "Dropbox",
            category = "Cloud Drive (OAuth PKCE)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Dropbox App Key configuration."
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
            limitationNote = "Configure R2 account endpoint and bucket."
        ),
        CloudProviderEntity(
            providerId = "backblaze_b2",
            displayName = "Backblaze B2",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure S3-compatible endpoint and bucket."
        ),
        CloudProviderEntity(
            providerId = "minio_custom",
            displayName = "MinIO / Custom S3",
            category = "Self-Hosted S3 Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure self-hosted HTTPS endpoint and bucket."
        )
    )
}
