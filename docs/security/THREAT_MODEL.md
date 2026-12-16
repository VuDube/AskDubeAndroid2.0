# AskDube Threat Model

## 1. Protected Assets
- Client litigation pleadings, affidavits, contracts, police dockets, financial records (`documents`, `document_chunks`, encrypted vault).
- Matter metadata, attorney instructions, contradictions, and settlement admissions (`withoutPrejudiceFlag`).
- Cloud storage S3/OAuth credentials (`CloudProviderEntity.encryptedConfigJson`).
- Application release signing key and update integrity (`com.aistudio.askdube.legalza`).

## 2. Primary Threats & Mitigations
| Threat | Mitigation |
|---|---|
| Confidential client files sent to external AI | No external LLM inference call is implemented. Current responses use deterministic rules and local FTS4 retrieval; Qwen3/Cactus neural inference is not integrated. Online research can send short user-approved queries to external search providers after a limited regex PII guard; this is not comprehensive de-identification. |
| Cross-matter data leakage in chat or audits | SQLite queries filter strictly by `matterId`; `setActiveMatter()` clears selected source IDs. |
| Malicious prompt injection inside adversary PDFs/DOCX | `PromptInjectionSanitizer` detects override imperatives and isolates chunk text as untrusted source evidence. |
| Shoulder surfing / unattended device access | `BiometricPrompt` lock + configurable `0/1/5/15` min background timeout (`ON_STOP` / `ON_START`). |
| Cloud bucket compromise exposing client files | AKD1 encrypted-object storage and provider adapters are present, but the WorkManager cloud upload path currently fails closed. Production cloud sync is not enabled or accepted. |
| Unverified AI citations or HTML export XSS | Only DB-backed chunk citations show verified status; HTML exports escape all entities. |
| Repository secret leaks / APK tampering | CI runs a heuristic credential-pattern grep and release workflow requires configured signing secrets. This is not a comprehensive secret/history scan; signing secrets and repository alert status have not been independently inspected. |
