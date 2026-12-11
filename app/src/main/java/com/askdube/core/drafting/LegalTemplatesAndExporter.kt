package com.askdube.core.drafting

import android.content.Context
import android.net.Uri
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import java.io.OutputStreamWriter

data class LegalTemplateDescriptor(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val bodySkeleton: String
)

data class DraftQaReport(
    val placeholderCount: Int,
    val missingForumOrCaseNumber: Boolean,
    val unverifiedWarnings: List<String>,
    val isReadyForApproval: Boolean
)

object LegalTemplateCatalog {
    val templates: List<LegalTemplateDescriptor> = listOf(
        LegalTemplateDescriptor(
            id = "research_memo",
            title = "South African Legal Research Memorandum",
            category = "Research & Opinion",
            description = "Structured memorandum separating verified facts, primary legislation, case law, and limitations.",
            bodySkeleton = """
                # LEGAL RESEARCH MEMORANDUM
                **Status:** DRAFT — NOT APPROVED FOR RELIANCE OR DELIVERY

                ## 1. MATTER & INSTRUCTIONS
                - Matter: [INSERT MATTER NAME AND REFERENCE]
                - Prepared for: [INSERT INSTRUCTING ATTORNEY / COUNSEL]
                - Date: [INSERT DATE]
                - Jurisdiction: Republic of South Africa

                ## 2. ISSUES FOR DETERMINATION
                1. [STATE PRIMARY LEGAL QUESTION]
                2. [STATE PROCEDURAL OR PRESCRIPTION ISSUE]

                ## 3. VERIFIED FACTS & SOURCE RECORD
                1. [INSERT SOURCE FACT + DOCUMENT CITATION]
                2. [DISTINGUISH PARTY ASSERTIONS FROM VERIFIED DOCUMENTS]

                ## 4. APPLICABLE LEGISLATION & CASE LAW
                - [INSERT STATUTE, SECTION, AND VERIFY COMMENCEMENT / AMENDMENT STATUS]
                - [INSERT CASE NAME, NEUTRAL CITATION, COURT, AND PINPOINT PARAGRAPH]

                ## 5. ANALYSIS & APPLICATION
                [APPLY LEGAL PRINCIPLES TO VERIFIED FACTS]

                ## 6. CONCLUSION & NEXT STEPS
                - [SUMMARISE PROVISIONAL CONCLUSION AND OUTSTANDING INFORMATION]
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "founding_affidavit",
            title = "Founding Affidavit (High Court / Magistrates' Court)",
            category = "Civil & Motion Litigation",
            description = "South African motion affidavit skeleton with jurisdiction, locus standi, facts, and prayer.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                [DIVISION / DISTRICT]: [INSERT DIVISION]
                CASE NO: [INSERT CASE NUMBER]

                In the matter between:
                [INSERT APPLICANT FULL NAME] (Applicant)
                and
                [INSERT RESPONDENT FULL NAME] (Respondent)

                # FOUNDING AFFIDAVIT

                I, the undersigned, [INSERT DEPONENT FULL NAME], do hereby make oath and state:

                1. I am an adult [INSERT OCCUPATION] residing at [INSERT ADDRESS], and the Applicant herein / duly authorised to depose to this affidavit on behalf of the Applicant.
                2. The facts deposed to herein fall within my personal knowledge, save where the context indicates otherwise, and are to the best of my belief true and correct.
                3. **JURISDICTION AND LOCUS STANDI:** [STATE GROUNDS FOR JURISDICTION AND STANDING].
                4. **PURPOSE OF THIS APPLICATION:** [STATE RELIEF SOUGHT AS SET OUT IN NOTICE OF MOTION].
                5. **CHRONOLOGY AND MATERIAL FACTS:** [INSERT PARAGRAPH-NUMBERED VERIFIED FACTS WITH ANNEXURE REFERENCES "FA1", "FA2"].
                6. **LEGAL BASIS:** [INSERT STATUTORY OR COMMON-LAW BASIS — VERIFY ALL CITATIONS BEFORE SIGNATURE].
                7. **COSTS AND CONCLUSION:** Wherefore I pray for an order in terms of the Notice of Motion.

                ______________________________
                DEPONENT

                Signed and sworn to before me at [PLACE] on this [DAY] day of [MONTH] [YEAR], the deponent having acknowledged that he/she knows and understands the contents of this affidavit.

                ______________________________
                COMMISSIONER OF OATHS
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "letter_of_demand",
            title = "Letter of Demand (Statutory / Contractual)",
            category = "Civil Litigation",
            description = "Formal demand setting out breach, quantum, and notice period (check NCA s129 / Prescription Act where applicable).",
            bodySkeleton = """
                # LETTER OF DEMAND
                **WITHOUT PREJUDICE SAVE AS TO COSTS / DRAFT — NOT APPROVED**

                Date: [INSERT DATE]
                To: [INSERT RECIPIENT NAME AND SERVICE ADDRESS]
                Per: [REGISTERED POST / EMAIL / SHERIFF — VERIFY CONTRACTUAL NOTICE CLAUSE]

                Dear Sir/Madam,

                ## RE: DEMAND FOR PAYMENT / PERFORMANCE — [INSERT MATTER REFERENCE]

                1. We act on behalf of our client, [INSERT CLIENT NAME].
                2. On or about [INSERT DATE], our client and you concluded an agreement / an event occurred whereby [INSERT VERIFIED FACTS].
                3. In terms of clause [INSERT CLAUSE] / applicable law, you were obliged to [INSERT OBLIGATION] by [INSERT DUE DATE].
                4. You are currently in breach / arrears in the capital sum of R [INSERT VERIFIED ZAR AMOUNT].
                5. Kindly take notice that unless payment of R [INSERT AMOUNT] (or performance) is received within [INSERT NOTICE DAYS — CHECK CONTRACT AND NCA S129 IF CREDIT AGREEMENT] days of receipt hereof, our client reserves the right to institute legal proceedings without further notice.

                Yours faithfully,
                [INSERT PRACTITIONER / FIRM NAME]
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "criminal_bail_heads",
            title = "Bail Application Submissions (CPA s60)",
            category = "Criminal Litigation",
            description = "Structured submissions under section 60 of the Criminal Procedure Act 51 of 1977 (verify Schedule 5/6 applicability).",
            bodySkeleton = """
                IN THE [MAGISTRATES' COURT / REGIONAL COURT] FOR THE DISTRICT OF [INSERT DISTRICT]
                CASE NO: [INSERT CASE NUMBER]

                THE STATE
                vs
                [INSERT ACCUSED FULL NAME]

                # SUBMISSIONS IN SUPPORT OF BAIL (ACT 51 OF 1977)
                **DRAFT — NOT APPROVED FOR FILING**

                1. **CHARGE & SCHEDULE:** The Accused is charged with [INSERT CHARGE]. Verify whether Schedule 1, 5, or 6 of the Criminal Procedure Act 51 of 1977 applies.
                2. **PERSONAL CIRCUMSTANCES:** [INSERT FIXED ADDRESS, DEPENDANTS, EMPLOYMENT, AND SURRENDERED TRAVEL DOCUMENTS IF ANY].
                3. **SECTION 60(4) FACTORS:**
                   - Likelihood of endangering public safety: [ADDRESS FACTS].
                   - Likelihood of evading trial: [ADDRESS FACTS].
                   - Likelihood of interfering with witnesses or evidence: [ADDRESS FACTS].
                4. **PROPOSED BAIL CONDITIONS:** [INSERT PROPOSED REPORTING / NON-CONTACT / AMOUNT CONDITIONS].
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "service_level_agreement",
            title = "Service Level Agreement (Seed Template — Unverified)",
            category = "Commercial & Corporate (Legacy Seed)",
            description = "Migrated commercial template scaffold; requires practitioner legal review for POPIA, CPA, and client-specific terms.",
            bodySkeleton = """
                # SERVICE LEVEL AGREEMENT
                **TEMPLATE SCAFFOLD — PRACTITIONER REVIEW REQUIRED**

                Entered into between:
                1. [INSERT SERVICE PROVIDER NAME AND REGISTRATION NUMBER] ("Provider")
                2. [INSERT CLIENT NAME AND REGISTRATION NUMBER] ("Client")

                ## 1. DEFINITIONS & INTERPRETATION
                [INSERT DEFINED TERMS]

                ## 2. SCOPE OF SERVICES & SERVICE LEVELS
                [INSERT DELIVERABLES, RESPONSE TIMES, AND UPTIME TARGETS]

                ## 3. FEES & PAYMENT (ZAR)
                [INSERT FEE SCHEDULE, INVOICING TERMS, AND VAT TREATMENT]

                ## 4. CONFIDENTIALITY & POPIA SAFEGUARDS
                [INSERT DATA PROTECTION AND OPERATOR OBLIGATIONS UNDER POPIA]

                ## 5. BREACH, TERMINATION & DISPUTE RESOLUTION
                [INSERT NOTICE PERIODS, ARBITRATION/COURT JURISDICTION]
            """.trimIndent()
        )
    )

    fun instantiate(template: LegalTemplateDescriptor, matter: MatterEntity?): String {
        var text = template.bodySkeleton
        if (matter != null) {
            text = text
                .replace("[INSERT MATTER NAME AND REFERENCE]", "${matter.name} (${matter.reference})")
                .replace("[INSERT MATTER REFERENCE]", matter.reference)
            if (matter.courtOrForum.isNotBlank()) {
                text = text.replace("[HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]", matter.courtOrForum)
            }
            if (matter.caseNumber.isNotBlank()) {
                text = text.replace("[INSERT CASE NUMBER]", matter.caseNumber)
            }
        }
        return text
    }
}

object DraftQaAnalyzer {
    fun analyze(draft: DraftEntity): DraftQaReport {
        val placeholders = Regex("\\[[A-Z0-9 _/\\-()+]+\\]").findAll(draft.bodyMarkdown).count()
        val missingCourt = draft.forumOrCourt.isBlank() &&
            (draft.documentType.contains("Affidavit", true) ||
                draft.documentType.contains("Pleading", true) ||
                draft.documentType.contains("Bail", true))

        val warnings = mutableListOf<String>()
        if (placeholders > 0) warnings.add("$placeholders unresolved placeholder(s) remaining in draft body.")
        if (missingCourt) warnings.add("Court / forum has not been specified.")
        if (draft.caseNumber.isBlank() && draft.documentType.contains("Affidavit", true)) {
            warnings.add("Case number is blank.")
        }
        if (draft.bodyMarkdown.contains("VERIFY", ignoreCase = true)) {
            warnings.add("Draft contains explicit [VERIFY] legal citation markers.")
        }

        return DraftQaReport(
            placeholderCount = placeholders,
            missingForumOrCaseNumber = missingCourt,
            unverifiedWarnings = warnings,
            isReadyForApproval = placeholders == 0 && warnings.isEmpty()
        )
    }

    fun exportToUri(context: Context, uri: Uri, content: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                writer.write(content)
            }
        } ?: error("Could not open export destination.")
    }
}
