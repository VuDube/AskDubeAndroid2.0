package com.askdube.core.drafting

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.security.KeystoreCryptoManager
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter

enum class ExportFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String
) {
    PDF("PDF Document (.pdf)", "pdf", "application/pdf"),
    MARKDOWN("Markdown (.md)", "md", "text/markdown"),
    TXT("Plain Text (.txt)", "txt", "text/plain"),
    HTML("Web Report (.html)", "html", "text/html"),
    RTF("Rich Text (.rtf)", "rtf", "application/rtf"),
    CSV("Schedule Table (.csv)", "csv", "text/csv"),
    DOCX("Word Document (.docx)", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("Excel Workbook (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PPTX("PowerPoint Presentation (.pptx)", "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation")
}

data class ExportResult(
    val bytes: ByteArray,
    val sha256Hash: String,
    val format: ExportFormat
)

data class LegalTemplateDescriptor(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val isSeedUnverified: Boolean = false,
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
        // 1. Research & Opinion
        LegalTemplateDescriptor(
            id = "research_memo",
            title = "South African Legal Research Memorandum",
            category = "1. Research & Opinion",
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
            id = "heads_of_argument",
            title = "Heads of Argument (High Court / Magistrates' Court)",
            category = "1. Research & Opinion",
            description = "Structured heads with introduction, issues, material facts, submissions, and list of authorities.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                [DIVISION]: [INSERT DIVISION]
                CASE NO: [INSERT CASE NUMBER]

                In the matter between:
                [INSERT PARTY 1] (Applicant / Appellant / Plaintiff)
                and
                [INSERT PARTY 2] (Respondent / Defendant)

                # HEADS OF ARGUMENT
                **DRAFT — FOR COUNSEL REVIEW ONLY**

                ## A. INTRODUCTION & NATURE OF APPLICATION
                1. [SUMMARISE PROCEDURAL POSTURE AND RELIEF SOUGHT].

                ## B. ISSUES TO BE DETERMINED
                2. [ENUMERATE DISPUTED LEGAL AND FACTUAL ISSUES].

                ## C. COMMON CAUSE & MATERIAL FACTS
                3. [CITE RECORD PAGE AND PARAGRAPH NUMBERS].

                ## D. LEGAL SUBMISSIONS
                4. [STATE STATUTORY FRAMEWORK AND BINDING PRECEDENT].

                ## E. COSTS & ORDER SOUGHT
                5. [SPECIFY COSTS SCALE AND DRAFT ORDER].

                ## LIST OF AUTHORITIES
                - [INSERT VERIFIED LEGISLATION & JUDGMENTS]
            """.trimIndent()
        ),

        // 2. Civil & Motion Litigation
        LegalTemplateDescriptor(
            id = "founding_affidavit",
            title = "Founding Affidavit (High Court / Magistrates' Court)",
            category = "2. Motion Litigation",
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

                Signed and sworn to before me at [PLACE] on this [DAY] day of [MONTH] [YEAR].
                ______________________________
                COMMISSIONER OF OATHS
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "answering_affidavit",
            title = "Answering Affidavit (Uniform Rule 6 / Rule 55)",
            category = "2. Motion Litigation",
            description = "Opposing affidavit responding ad seriatim with points in limine and Plascon-Evans factual disputes.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                CASE NO: [INSERT CASE NUMBER]

                # ANSWERING AFFIDAVIT

                I, [INSERT DEPONENT NAME], state under oath:
                1. **POINTS IN LIMINE:** [SPECIFY JURISDICTION, NON-JOINDER, URGENCY, OR PRESCRIPTION OBJECTIONS].
                2. **FACTUAL OVERVIEW:** [SET OUT RESPONDENT VERSION].
                3. **AD SERIATIM RESPONSE TO FOUNDING AFFIDAVIT:**
                   - Ad paragraph 1-3: [ADMIT / DENY / NOTE].
                   - Ad paragraph [INSERT RANGE]: [RESPOND SPECIFICALLY TO EACH ALLEGATION].
                4. **CONCLUSION:** Praying that the application be dismissed with costs.
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "notice_of_motion",
            title = "Notice of Motion (Long Form)",
            category = "2. Motion Litigation",
            description = "High Court Rule 6(5) Notice of Motion inviting notice of intention to oppose and answering affidavits.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                CASE NO: [INSERT CASE NUMBER]

                # NOTICE OF MOTION

                TAKE NOTICE that [INSERT APPLICANT] intends to make application to this Court for an Order in the following terms:
                1. [PRAYER 1];
                2. [PRAYER 2 — COSTS];
                3. Further and/or alternative relief.

                TAKE FURTHER NOTICE that if you intend opposing this application you are required:
                (a) to notify the Applicant's attorneys in writing within [5 / 10] court days of service hereof; and
                (b) within [15] court days after delivering notice of intention to oppose, to file your answering affidavit(s).

                DATED at [PLACE] on [DATE].
                [INSERT ATTORNEYS ADDRESS & RULE 4A EMAIL]
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "particulars_of_claim",
            title = "Particulars of Claim (Action Proceedings)",
            category = "2. Motion Litigation",
            description = "Rule 18 compliant Particulars of Claim pleading parties, jurisdiction, agreement/delict, breach, and prayer.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                CASE NO: [INSERT CASE NUMBER]

                # PARTICULARS OF CLAIM

                1. **THE PLAINTIFF:** [FULL CITATION & ADDRESS].
                2. **THE DEFENDANT:** [FULL CITATION & SERVICE ADDRESS].
                3. **JURISDICTION:** This Honourable Court has jurisdiction in that [STATE WHOLE CAUSE OF ACTION / DOMICILE].
                4. **MATERIAL FACTS / AGREEMENT:** [PLEAD CONTRACT ANNEXURE / DELICTUAL ELEMENTS].
                5. **BREACH & QUANTUM:** [PLEAD BREACH, COMPUTATION OF R AMOUNT, AND INTEREST].
                6. **DEMAND & PRESCRIPTION:** [CONFIRM DEMAND].

                WHEREFORE Plaintiff claims payment of R [AMOUNT], mora interest a tempore morae, and costs.
            """.trimIndent()
        ),

        // 3. Civil Pre-Action & Plea
        LegalTemplateDescriptor(
            id = "letter_of_demand",
            title = "Letter of Demand (Statutory / Contractual)",
            category = "3. Civil Pre-Action",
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
            id = "special_plea_prescription",
            title = "Special Plea of Prescription (Act 68 of 1969)",
            category = "3. Civil Pre-Action",
            description = "Special plea raising extinctive prescription under sections 11 and 12 of the Prescription Act 68 of 1969.",
            bodySkeleton = """
                IN THE [HIGH COURT OF SOUTH AFRICA / MAGISTRATES' COURT]
                CASE NO: [INSERT CASE NUMBER]

                # DEFENDANT'S SPECIAL PLEA OF PRESCRIPTION

                1. In terms of section 11(d) of the Prescription Act 68 of 1969, the debt alleged by Plaintiff prescribes after three years from the date it became due.
                2. The debt became due and Plaintiff had knowledge of the debtor and facts on [INSERT EARLIER DATE].
                3. Summons was served only on [INSERT SERVICE DATE], more than three years thereafter, without interruption under s14 or s15.
                WHEREFORE Defendant prays that Plaintiff's claim be dismissed with costs.
            """.trimIndent()
        ),

        // 4. Criminal Litigation
        LegalTemplateDescriptor(
            id = "criminal_bail_heads",
            title = "Bail Application Submissions (CPA s60)",
            category = "4. Criminal Litigation",
            description = "Structured submissions under section 60 of the Criminal Procedure Act 51 of 1977 (verify Schedule 5/6 applicability).",
            bodySkeleton = """
                IN THE [MAGISTRATES' COURT / REGIONAL COURT] FOR THE DISTRICT OF [INSERT DISTRICT]
                CASE NO: [INSERT CASE NUMBER]

                THE STATE vs [INSERT ACCUSED FULL NAME]

                # SUBMISSIONS IN SUPPORT OF BAIL (ACT 51 OF 1977)
                **DRAFT — NOT APPROVED FOR FILING**

                1. **CHARGE & SCHEDULE:** Accused is charged with [INSERT CHARGE]. Verify Schedule 1, 5, or 6 of Act 51 of 1977 (onus check).
                2. **PERSONAL CIRCUMSTANCES:** [FIXED ADDRESS, DEPENDANTS, EMPLOYMENT, PASSPORT STATUS].
                3. **SECTION 60(4) FACTORS:**
                   - Public safety risk: [FACTS]
                   - Flight risk: [FACTS]
                   - Witness interference risk: [FACTS]
                   - Undermine criminal justice system / exceptional circumstances (if Sch 6): [FACTS]
                4. **PROPOSED BAIL CONDITIONS:** [REPORTING / NON-CONTACT / BAIL AMOUNT IN ZAR].
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "s174_discharge_application",
            title = "Application for Discharge (CPA s174)",
            category = "4. Criminal Litigation",
            description = "Application at close of the State's case where there is no prima facie evidence upon which a reasonable court might convict.",
            bodySkeleton = """
                IN THE [COURT] — CASE NO: [INSERT CASE NUMBER]
                # APPLICATION IN TERMS OF SECTION 174 OF ACT 51 OF 1977

                1. **LEGAL TEST:** Whether at the close of the State's case there is evidence upon which a reasonable court acting carefully might convict (*S v Lubaxa* 2001 (2) SACR 703 (SCA) — VERIFY CITATION).
                2. **ELEMENTS NOT PROVED BY STATE:** [SPECIFY ELEMENT(S) AND TRANSCRIPT REFERENCES].
                3. **SUBMISSION:** Accused is entitled to discharge without being placed on defence (Constitution s35(3)(h)).
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "notice_of_appeal_criminal",
            title = "Notice of Application for Leave to Appeal (CPA s309B / s316)",
            category = "4. Criminal Litigation",
            description = "Notice setting out grounds of appeal against conviction and/or sentence within statutory time limits.",
            bodySkeleton = """
                IN THE [COURT] — CASE NO: [INSERT CASE NUMBER]
                # APPLICATION FOR LEAVE TO APPEAL (ACT 51 OF 1977)

                1. **CONVICTION GROUNDS:** The learned Magistrate / Judge erred in fact and law by [SPECIFY MISDIRECTIONS].
                2. **SENTENCE GROUNDS:** The sentence induces a sense of shock / over-emphasises deterrence relative to triad factors (*S v Zinn* — VERIFY CITATION).
                3. **TEST:** Reasonable prospect that another court would come to a different conclusion.
            """.trimIndent()
        ),

        // 5. Evidence & Forensics
        LegalTemplateDescriptor(
            id = "forensic_audit_report",
            title = "Forensic Evidence & Contradiction Dossier",
            category = "5. Evidence & Forensics",
            description = "Structured report compiling chronology, ZAR reconciliation, admissions/denials, and cross-document discrepancies.",
            bodySkeleton = """
                # FORENSIC LITIGATION AUDIT REPORT
                **Matter:** [INSERT MATTER NAME AND REFERENCE]
                **Status:** DRAFT — PRACTITIONER VERIFICATION REQUIRED

                ## 1. SOURCE INVENTORY & HASH PROVENANCE
                [LIST DOCUMENT TITLES, PAGES, OCR STATUS, AND SHA-256 DIGESTS]

                ## 2. VERIFIED CHRONOLOGY
                [DATE | EVENT | SOURCE LOCATOR | REVIEW STATUS]

                ## 3. ZAR FINANCIAL SCHEDULE
                [DATE | DESCRIPTION | DEBIT/CREDIT (ZAR) | RECONCILIATION STATUS]

                ## 4. ADMISSIONS, DENIALS & PRIVILEGE FLAGS
                [CLASSIFICATION | STATEMENT | WITHOUT PREJUDICE FLAG | SOURCE]

                ## 5. CONTRADICTIONS & EVIDENTIAL GAPS
                [PROPOSITION A | PROPOSITION B | ALTERNATIVE EXPLANATION]
            """.trimIndent()
        ),
        LegalTemplateDescriptor(
            id = "chronology_schedule",
            title = "Trial Chronology & Discovery Index",
            category = "5. Evidence & Forensics",
            description = "Rule 35 discovery & trial bundle chronology index.",
            bodySkeleton = """
                # MATTER CHRONOLOGY & BUNDLE INDEX
                **Matter:** [INSERT MATTER NAME AND REFERENCE]

                | Item | Date | Event / Document Description | Bundle Page | Provenance |
                |---|---|---|---|---|
                | 1 | [YYYY-MM-DD] | [DESCRIPTION] | [PAGE] | [SOURCE FILE] |
            """.trimIndent()
        ),

        // 6. Family & Estates (Seed)
        LegalTemplateDescriptor(
            id = "rule_43_application",
            title = "Rule 43 Interim Relief Application (Seed — Unverified)",
            category = "6. Family Law (Seed)",
            description = "Interim maintenance, care/contact, and contribution towards costs pending divorce; practitioner must adapt to Rule 43(2) limits.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                IN THE HIGH COURT OF SOUTH AFRICA — CASE NO: [INSERT CASE NUMBER]
                # RULE 43 STATEMENT
                1. **MARRIAGE & PENDING ACTION:** [INSERT DETAILS].
                2. **MINOR CHILDREN:** [INSERT CARE, CONTACT & MAINTENANCE REQUIREMENTS].
                3. **FINANCIAL SUMMARY (ZAR):** [INCOME VS REASONABLE EXPENSES SCHEDULE].
                4. **INTERIM RELIEF SOUGHT:** [PRAYERS].
            """.trimIndent()
        ),

        // 7. Labour Law (Seed)
        LegalTemplateDescriptor(
            id = "ccma_statement_of_case",
            title = "Labour Court / CCMA Statement of Case (Seed — Unverified)",
            category = "7. Labour Law (Seed)",
            description = "Unfair dismissal / unfair labour practice statement scaffold under the Labour Relations Act 66 of 1995.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                # STATEMENT OF CASE (LABOUR RELATIONS ACT 66 OF 1995)
                1. **PARTIES & JURISDICTION:** [CCMA / BARGAINING COUNCIL / LABOUR COURT REFERENCE].
                2. **EMPLOYMENT & DISMISSAL TIMELINE:** [COMMENCEMENT, REMUNERATION (ZAR), DISMISSAL DATE, 30-DAY REFERRAL CHECK].
                3. **SUBSTANTIVE & PROCEDURAL FAIRNESS:** [GROUNDS UNDER SCHEDULE 8 CODE OF GOOD PRACTICE].
                4. **RELIEF:** Reinstatement / Re-employment / Compensation.
            """.trimIndent()
        ),

        // 8. Commercial & Corporate (Seed)
        LegalTemplateDescriptor(
            id = "service_level_agreement",
            title = "Service Level Agreement (Seed — Unverified)",
            category = "8. Commercial & Corporate (Seed)",
            description = "Migrated commercial template scaffold; requires practitioner legal review for POPIA, CPA, and client-specific terms.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                # SERVICE LEVEL AGREEMENT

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
        ),

        // 9. Property & Lease (Seed)
        LegalTemplateDescriptor(
            id = "commercial_lease_notice",
            title = "Notice of Breach & Cancellation of Lease (Seed — Unverified)",
            category = "9. Property & Lease (Seed)",
            description = "Lease breach demand checking lex commissoria, PIE Act applicability (if residential), and CPA s14 fixed-term rules.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                # NOTICE OF BREACH OF LEASE AGREEMENT
                Date: [INSERT DATE]
                1. **PREMISES & LEASE:** [ADDRESS AND DATE OF LEASE].
                2. **ARREARS / BREACH:** Arrear rental of R [AMOUNT] due on [DATE].
                3. **REMEDY PERIOD:** Remedy within [20 BUSINESS DAYS IF CPA APPLIES / CONTRACT PERIOD] days failing which Landlord reserves cancellation and eviction rights (check PIE Act 19 of 1998 if residential).
            """.trimIndent()
        ),

        // 10. Privacy & Compliance (Seed)
        LegalTemplateDescriptor(
            id = "popia_operator_addendum",
            title = "POPIA Section 21 Operator Data Processing Addendum (Seed — Unverified)",
            category = "10. Privacy & Compliance (Seed)",
            description = "POPIA Act 4 of 2013 s19-s22 operator safeguards addendum.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                # POPIA OPERATOR PROCESSING ADDENDUM (ACT 4 OF 2013)
                1. **AUTHORISATION (s20):** Operator processes personal information solely on Responsible Party's documented instructions.
                2. **SECURITY SAFEGUARDS (s19):** Technical & organisational measures to prevent unlawful access or loss.
                3. **SECURITY COMPROMISE NOTIFICATION (s22):** Immediate notification upon reasonable grounds to believe compromise occurred.
            """.trimIndent()
        ),

        // 11. Insolvency & Credit (Seed)
        LegalTemplateDescriptor(
            id = "nca_s129_notice",
            title = "National Credit Act s129(1)(a) Default Notice (Seed — Unverified)",
            category = "11. Credit & Insolvency (Seed)",
            description = "Statutory s129(1) notice drawing default to consumer's attention prior to debt enforcement.",
            isSeedUnverified = true,
            bodySkeleton = """
                UNVERIFIED SEED TEMPLATE — PRACTITIONER REVIEW REQUIRED
                # NOTICE IN TERMS OF SECTION 129(1)(a) OF THE NATIONAL CREDIT ACT 34 OF 2005
                1. **CREDIT AGREEMENT & ARREARS:** Account [REF], arrears R [AMOUNT].
                2. **RIGHTS OF CONSUMER:** Right to refer agreement to a debt counsellor, alternative dispute resolution agent, consumer court, or ombud with jurisdiction within 10 business days.
                3. **CONSEQUENCES:** Legal enforcement may follow if not resolved within statutory period.
            """.trimIndent()
        ),

        // 12. Costs & Taxation
        LegalTemplateDescriptor(
            id = "bill_of_costs_cover",
            title = "Bill of Costs Cover & Tariff Summary (Rule 70)",
            category = "12. Costs & Taxation",
            description = "Uniform Rule 70 / Magistrates' Court Rule 33 Party-and-Party or Attorney-and-Client bill cover sheet.",
            bodySkeleton = """
                IN THE [COURT] — CASE NO: [INSERT CASE NUMBER]
                # PARTY-AND-PARTY BILL OF COSTS (SCALE [A/B/C])
                - Costs Order Date: [INSERT ORDER DATE]
                - Summary of Fees (ZAR): R [FEES]
                - Summary of Disbursements (ZAR): R [DISBURSEMENTS]
                - VAT (if registered vendor): R [VAT]
                - Total Claimed: R [TOTAL]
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
                text = text.replace("[COURT]", matter.courtOrForum)
            }
            if (matter.caseNumber.isNotBlank()) {
                text = text.replace("[INSERT CASE NUMBER]", matter.caseNumber)
            }
        }
        return text
    }
}

object DraftQaAnalyzer {
    private const val MAX_OFFICE_EXPORT_CHARS = 1_500_000
    fun analyze(draft: DraftEntity): DraftQaReport {
        val placeholders = Regex("\\[[A-Z0-9 _/\\-()+]+\\]").findAll(draft.bodyMarkdown).count()
        val missingCourt = draft.forumOrCourt.isBlank() &&
            (draft.documentType.contains("Affidavit", true) ||
                draft.documentType.contains("Pleading", true) ||
                draft.documentType.contains("Bail", true) ||
                draft.documentType.contains("Heads", true) ||
                draft.documentType.contains("Motion", true))

        val warnings = mutableListOf<String>()
        if (placeholders > 0) warnings.add("$placeholders unresolved placeholder(s) remaining in draft body.")
        if (missingCourt) warnings.add("Court / forum has not been specified.")
        if (draft.caseNumber.isBlank() && draft.documentType.contains("Affidavit", true)) {
            warnings.add("Case number is blank.")
        }
        if (draft.bodyMarkdown.contains("VERIFY", ignoreCase = true)) {
            warnings.add("Draft contains explicit [VERIFY] legal citation markers.")
        }
        if (draft.bodyMarkdown.contains("UNVERIFIED SEED TEMPLATE", ignoreCase = true)) {
            warnings.add("Draft derives from an unverified legacy seed template; practitioner legal verification required.")
        }

        return DraftQaReport(
            placeholderCount = placeholders,
            missingForumOrCaseNumber = missingCourt,
            unverifiedWarnings = warnings,
            isReadyForApproval = placeholders == 0 && warnings.isEmpty()
        )
    }

    private fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch == '\'' -> append("&apos;")
                ch == '\t' || ch == '\n' || ch == '\r' -> append(ch)
                ch.code in 0x20..0xD7FF || ch.code in 0xE000..0xFFFD || ch.isHighSurrogate() || ch.isLowSurrogate() -> append(ch)
                else -> Unit
            }
        }
    }

    private fun officeExportLines(title: String, body: String, matter: MatterEntity?): List<String> {
        val matterLength = matter?.let { it.name.length.toLong() + it.reference.length + it.jurisdiction.length } ?: 0L
        require(title.length.toLong() + body.length + matterLength <= MAX_OFFICE_EXPORT_CHARS) {
            "Office export exceeds the bounded 1.5 million character safety limit."
        }
        return buildList {
            add(title)
            if (matter != null) add("Matter: ${matter.name} (${matter.reference}) | ${matter.jurisdiction}")
            add("Generated by AskDube — Practitioner Review Required")
            add("")
            addAll(stripMarkdown(body).lines())
        }.flatMap { line ->
            if (line.length <= 120) listOf(line)
            else line.chunked(120)
        }
    }

    private fun zipOpenXmlPackage(parts: List<Pair<String, String>>): ByteArray {
        val output = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            parts.forEach { (name, content) ->
                val entry = java.util.zip.ZipEntry(name).apply { time = 315532800000L }
                zip.putNextEntry(entry)
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun renderDocx(title: String, body: String, matter: MatterEntity?): ByteArray {
        val paragraphs = officeExportLines(title, body, matter).joinToString("") { line ->
            "<w:p><w:r><w:t xml:space=\"preserve\">${xmlEscape(line)}</w:t></w:r></w:p>"
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                $paragraphs
                <w:sectPr>
                  <w:pgSz w:w="12240" w:h="15840"/>
                  <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="720" w:footer="720" w:gutter="0"/>
                </w:sectPr>
              </w:body>
            </w:document>""".trimIndent()
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>""".trimIndent()
        val relationships = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>""".trimIndent()
        return zipOpenXmlPackage(
            listOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to relationships,
                "word/document.xml" to document
            )
        )
    }

    private fun renderXlsx(title: String, body: String, matter: MatterEntity?): ByteArray {
        val rows = officeExportLines(title, body, matter).mapIndexed { index, line ->
            val row = index + 1
            val values = listOf(row.toString(), title, line)
            val cells = values.mapIndexed { column, value ->
                val columnName = ('A'.code + column).toChar()
                """<c r="$columnName$row" t="inlineStr"><is><t xml:space="preserve">${xmlEscape(value)}</t></is></c>"""
            }.joinToString("")
            """<row r="$row">$cells</row>"""
        }.joinToString("")
        val worksheet = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetViews><sheetView workbookViewId="0"/></sheetViews>
              <sheetFormatPr defaultRowHeight="18"/>
              <cols>
                <col min="1" max="1" width="10" customWidth="1"/>
                <col min="2" max="2" width="34" customWidth="1"/>
                <col min="3" max="3" width="100" customWidth="1"/>
              </cols>
              <sheetData>$rows</sheetData>
            </worksheet>""".trimIndent()
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <bookViews><workbookView activeTab="0"/></bookViews>
              <sheets><sheet name="AskDube Export" sheetId="1" r:id="rId1"/></sheets>
            </workbook>""".trimIndent()
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            </Types>""".trimIndent()
        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>""".trimIndent()
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            </Relationships>""".trimIndent()
        return zipOpenXmlPackage(
            listOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to rootRels,
                "xl/workbook.xml" to workbook,
                "xl/_rels/workbook.xml.rels" to workbookRels,
                "xl/worksheets/sheet1.xml" to worksheet
            )
        )
    }

    private fun renderPptx(title: String, body: String, matter: MatterEntity?): ByteArray {
        val lines = officeExportLines(title, body, matter).ifEmpty { listOf(title) }
        val slideChunks = lines.chunked(18)
        val slideOverrides = slideChunks.indices.joinToString("") { index ->
            """<Override PartName="/ppt/slides/slide${index + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
        }
        val slideIds = slideChunks.indices.joinToString("") { index ->
            """<p:sldId id="${256 + index}" r:id="rId${index + 2}"/>"""
        }
        val slideRelationships = slideChunks.indices.joinToString("") { index ->
            """<Relationship Id="rId${index + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${index + 1}.xml"/>"""
        }
        val slideParts = slideChunks.mapIndexed { index, slideLines ->
            val paragraphs = slideLines.mapIndexed { lineIndex, line ->
                val size = if (index == 0 && lineIndex == 0) "2400" else "1600"
                """<a:p><a:pPr algn="l"><a:buNone/></a:pPr><a:r><a:rPr lang="en-US" sz="$size"/><a:t xml:space="preserve">${xmlEscape(line)}</a:t></a:r><a:endParaRPr lang="en-US" sz="$size"/></a:p>"""
            }.joinToString("")
            val slide = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                  <p:cSld><p:spTree>
                    <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                    <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
                    <p:sp>
                      <p:nvSpPr><p:cNvPr id="2" name="AskDube Content"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
                      <p:spPr><a:xfrm><a:off x="500000" y="300000"/><a:ext cx="8100000" cy="4500000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></p:spPr>
                      <p:txBody><a:bodyPr wrap="square" lIns="120000" tIns="90000" rIns="120000" bIns="90000"/><a:lstStyle/>$paragraphs<a:p><a:endParaRPr lang="en-US"/></a:p></p:txBody>
                    </p:sp>
                  </p:spTree></p:cSld>
                  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
                </p:sld>""".trimIndent()
            "ppt/slides/slide${index + 1}.xml" to slide
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
              <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
              <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
              <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
              $slideOverrides
            </Types>""".trimIndent()
        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
            </Relationships>""".trimIndent()
        val presentation = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
              <p:sldIdLst>$slideIds</p:sldIdLst>
              <p:sldSz cx="9144000" cy="5143500" type="screen16x9"/>
              <p:notesSz cx="6858000" cy="9144000"/>
            </p:presentation>""".trimIndent()
        val presentationRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
              $slideRelationships
            </Relationships>""".trimIndent()
        val master = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:cSld name="AskDube Master"><p:spTree>
                <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
              </p:spTree></p:cSld>
              <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
              <p:sldLayoutIdLst><p:sldLayoutId id="1" r:id="rId1"/></p:sldLayoutIdLst>
              <p:txStyles><p:titleStyle><a:lvl1pPr><a:defRPr sz="3000" b="1"/></a:lvl1pPr></p:titleStyle><p:bodyStyle><a:lvl1pPr><a:defRPr sz="1800"/></a:lvl1pPr></p:bodyStyle><p:otherStyle><a:lvl1pPr><a:defRPr sz="1600"/></a:lvl1pPr></p:otherStyle></p:txStyles>
            </p:sldMaster>""".trimIndent()
        val masterRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
            </Relationships>""".trimIndent()
        val layout = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1" matchingName="Blank">
              <p:cSld name="Blank"><p:spTree>
                <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
              </p:spTree></p:cSld>
              <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
            </p:sldLayout>""".trimIndent()
        val layoutRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
            </Relationships>""".trimIndent()
        val theme = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="AskDube">
              <a:themeElements>
                <a:clrScheme name="AskDube">
                  <a:dk1><a:srgbClr val="0A2351"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:dk2><a:srgbClr val="1A366A"/></a:dk2><a:lt2><a:srgbClr val="F5F6F8"/></a:lt2>
                  <a:accent1><a:srgbClr val="B89B65"/></a:accent1><a:accent2><a:srgbClr val="1A366A"/></a:accent2>
                  <a:accent3><a:srgbClr val="0A2351"/></a:accent3><a:accent4><a:srgbClr val="7A6A4B"/></a:accent4>
                  <a:accent5><a:srgbClr val="9AA6B2"/></a:accent5><a:accent6><a:srgbClr val="E8EAF0"/></a:accent6>
                  <a:hlink><a:srgbClr val="0563C1"/></a:hlink><a:folHlink><a:srgbClr val="954F72"/></a:folHlink>
                </a:clrScheme>
                <a:fontScheme name="AskDube"><a:majorFont><a:latin typeface="Aptos Display"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont><a:minorFont><a:latin typeface="Aptos"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont></a:fontScheme>
                <a:fmtScheme name="AskDube">
                  <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:alpha val="50000"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:alpha val="20000"/></a:schemeClr></a:solidFill></a:fillStyleLst>
                  <a:lnStyleLst><a:ln w="6350"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="12700"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="19050"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln></a:lnStyleLst>
                  <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
                  <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:alpha val="50000"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:alpha val="20000"/></a:schemeClr></a:solidFill></a:bgFillStyleLst>
                </a:fmtScheme>
              </a:themeElements>
              <a:objectDefaults/><a:extraClrSchemeLst/>
            </a:theme>""".trimIndent()
        return zipOpenXmlPackage(
            listOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to rootRels,
                "ppt/presentation.xml" to presentation,
                "ppt/_rels/presentation.xml.rels" to presentationRels,
                "ppt/slideMasters/slideMaster1.xml" to master,
                "ppt/slideMasters/_rels/slideMaster1.xml.rels" to masterRels,
                "ppt/slideLayouts/slideLayout1.xml" to layout,
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to layoutRels,
                "ppt/theme/theme1.xml" to theme
            ) + slideParts + slideChunks.indices.map { index ->
                "ppt/slides/_rels/slide${index + 1}.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
                    </Relationships>""".trimIndent()
            }
        )
    }

    fun renderExportBytes(
        title: String,
        body: String,
        format: ExportFormat,
        matter: MatterEntity? = null
    ): ExportResult {
        val header = buildString {
            appendLine(title)
            if (matter != null) {
                appendLine("Matter: ${matter.name} (${matter.reference}) | ${matter.jurisdiction}")
            }
            appendLine("Generated by AskDube — Practitioner Review Required")
            appendLine("=".repeat(60))
            appendLine()
        }
        val bytes = when (format) {
            ExportFormat.MARKDOWN -> (body).toByteArray(Charsets.UTF_8)
            ExportFormat.TXT -> (header + stripMarkdown(body)).toByteArray(Charsets.UTF_8)
            ExportFormat.HTML -> renderSafeHtml(title, body, matter).toByteArray(Charsets.UTF_8)
            ExportFormat.RTF -> renderRtf(title, body, matter).toByteArray(Charsets.US_ASCII)
            ExportFormat.CSV -> renderCsv(title, body).toByteArray(Charsets.UTF_8)
            ExportFormat.PDF -> renderPdfBytes(title, header + stripMarkdown(body))
            ExportFormat.DOCX -> renderDocx(title, body, matter)
            ExportFormat.XLSX -> renderXlsx(title, body, matter)
            ExportFormat.PPTX -> renderPptx(title, body, matter)
        }
        return ExportResult(
            bytes = bytes,
            sha256Hash = KeystoreCryptoManager.sha256(bytes),
            format = format
        )
    }

    fun exportToUri(context: Context, uri: Uri, content: String): Result<Unit> =
        exportBytesToUri(context, uri, content.toByteArray(Charsets.UTF_8))

    fun exportBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: error("Could not open export destination.")
    }

    private fun stripMarkdown(md: String): String = md
        .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace("**", "")

    private fun escapeHtml(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun renderSafeHtml(title: String, body: String, matter: MatterEntity?): String {
        val safeTitle = escapeHtml(title)
        val safeMatter = matter?.let { escapeHtml("${it.name} (${it.reference})") } ?: "Unassigned"
        val paragraphs = body.lines().joinToString("\n") { line ->
            val escaped = escapeHtml(line)
            when {
                line.startsWith("# ") -> "<h1>${escapeHtml(line.removePrefix("# "))}</h1>"
                line.startsWith("## ") -> "<h2>${escapeHtml(line.removePrefix("## "))}</h2>"
                line.startsWith("- ") -> "<p>&bull; ${escapeHtml(line.removePrefix("- "))}</p>"
                line.isBlank() -> "<br/>"
                else -> "<p>$escaped</p>"
            }
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <title>$safeTitle</title>
              <style>
                body { font-family: Georgia, serif; max-width: 780px; margin: 40px auto; line-height: 1.55; color: #161c24; padding: 0 20px; }
                .banner { background: #f4efe4; border-left: 4px solid #8a5a14; padding: 10px 14px; font-family: sans-serif; font-size: 13px; margin-bottom: 24px; }
                h1, h2 { color: #0f3d2e; }
              </style>
            </head>
            <body>
              <div class="banner"><strong>Matter:</strong> $safeMatter &mdash; AskDube Export (Practitioner Review Required)</div>
              $paragraphs
            </body>
            </html>
        """.trimIndent()
    }

    private fun renderRtf(title: String, body: String, matter: MatterEntity?): String {
        fun escapeRtf(input: String): String = buildString {
            for (c in input) {
                when (c) {
                    '\\' -> append("\\\\")
                    '{' -> append("\\{")
                    '}' -> append("\\}")
                    '\n' -> append("\\par\n")
                    else -> if (c.code in 32..126) append(c) else append("\\u${c.code}?")
                }
            }
        }
        val matterInfo = matter?.let { "${it.name} (${it.reference})" } ?: "Unassigned"
        return buildString {
            append("{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Times New Roman;}}\\fs24 ")
            append("\\b ${escapeRtf(title)}\\b0\\par ")
            append("\\i Matter: ${escapeRtf(matterInfo)} — AskDube Export\\i0\\par\\par ")
            append(escapeRtf(stripMarkdown(body)))
            append("}")
        }
    }

    private fun renderCsv(title: String, body: String): String {
        fun csvCell(value: String): String {
            // CSV quoting prevents delimiter/quote breakout but does not stop spreadsheet
            // formula evaluation. Prefix Excel-sensitive formulas with TAB (OWASP guidance).
            // A leading control character or locale-specific full-width operator is prefixed
            // with an apostrophe; spreadsheet applications do not share one universal policy.
            val firstMeaningfulIndex = value.indexOfFirst { !it.isWhitespace() && !it.isISOControl() }
            val firstMeaningful = value.getOrNull(firstMeaningfulIndex)
            val startsWithControl = value.firstOrNull()?.let { it == '\t' || it == '\r' || it == '\n' } == true
            val fullWidthFormulaPrefix = firstMeaningful in setOf('＝', '＋', '－', '＠')
            val formulaPrefix = firstMeaningful in setOf('=', '+', '-', '@')
            val safeValue = when {
                startsWithControl || fullWidthFormulaPrefix -> "'$value"
                formulaPrefix -> "\t$value"
                else -> value
            }
            return "\"" + safeValue.replace("\"", "\"\"") + "\""
        }

        return buildString {
            appendLine("LineNumber,DocumentTitle,Content")
            body.lines().forEachIndexed { idx, line ->
                if (line.isNotBlank()) {
                    appendLine((idx + 1).toString() + "," + csvCell(title) + "," + csvCell(line))
                }
            }
        }
    }

    private fun renderPdfBytes(title: String, fullText: String): ByteArray {
        return runCatching {
            val doc = PdfDocument()
            val pageWidth = 595 // A4 points
            val pageHeight = 842
            val margin = 48f
            val maxTextWidth = pageWidth - margin * 2
            val titlePaint = Paint().apply {
                color = Color.rgb(15, 61, 46)
                textSize = 14f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.BLACK
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                isAntiAlias = true
            }

            val wrappedLines = mutableListOf<String>()
            fullText.lines().forEach { rawLine ->
                if (rawLine.isBlank()) {
                    wrappedLines.add("")
                } else {
                    var remaining = rawLine
                    while (remaining.isNotEmpty()) {
                        val count = bodyPaint.breakText(remaining, true, maxTextWidth, null).coerceAtLeast(1)
                        val splitIndex = if (count < remaining.length) {
                            val lastSpace = remaining.lastIndexOf(' ', count)
                            if (lastSpace > 10) lastSpace else count
                        } else {
                            count
                        }
                        wrappedLines.add(remaining.substring(0, splitIndex).trimEnd())
                        remaining = remaining.substring(splitIndex).trimStart()
                    }
                }
            }

            val lineHeight = 15f
            val usableHeight = pageHeight - margin * 2 - 28f
            val linesPerPage = (usableHeight / lineHeight).toInt().coerceAtLeast(1)
            val chunks = wrappedLines.chunked(linesPerPage).ifEmpty { listOf(listOf(title)) }

            chunks.forEachIndexed { pageIdx, lines ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                var y = margin
                if (pageIdx == 0) {
                    canvas.drawText(title.take(72), margin, y, titlePaint)
                    y += 22f
                } else {
                    canvas.drawText("$title (Page ${pageIdx + 1})", margin, y, titlePaint)
                    y += 20f
                }
                lines.forEach { line ->
                    canvas.drawText(line, margin, y, bodyPaint)
                    y += lineHeight
                }
                doc.finishPage(page)
            }

            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }.getOrElse {
            renderPureKotlinPdfBytes(title, fullText)
        }
    }

    private fun renderPureKotlinPdfBytes(title: String, fullText: String): ByteArray {
        fun escPdf(s: String): String = s
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .filter { it.code in 32..126 }

        val lines = (listOf(title, "") + fullText.lines()).take(48)
        val contentStream = buildString {
            appendLine("BT")
            appendLine("/F1 11 Tf")
            appendLine("48 790 Td")
            appendLine("14 TL")
            lines.forEachIndexed { idx, line ->
                val safe = escPdf(line.take(92))
                if (idx == 0) appendLine("($safe) Tj")
                else appendLine("T* ($safe) Tj")
            }
            appendLine("ET")
        }

        val objs = listOf(
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
            "4 0 obj << /Length ${contentStream.toByteArray(Charsets.US_ASCII).size} >>\nstream\n${contentStream}endstream\nendobj\n",
            "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"
        )

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        val offsets = mutableListOf<Int>()
        objs.forEach { obj ->
            offsets.add(out.size())
            out.write(obj.toByteArray(Charsets.US_ASCII))
        }
        val xrefPos = out.size()
        out.write("xref\n0 ${objs.size + 1}\n".toByteArray(Charsets.US_ASCII))
        out.write("0000000000 65535 f \n".toByteArray(Charsets.US_ASCII))
        offsets.forEach { off ->
            out.write(String.format(java.util.Locale.US, "%010d 00000 n \n", off).toByteArray(Charsets.US_ASCII))
        }
        out.write("trailer << /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n".toByteArray(Charsets.US_ASCII))
        return out.toByteArray()
    }
}
