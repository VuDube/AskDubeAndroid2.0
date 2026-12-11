# AskDube Threat Model

## 1. Protected Assets
- Client litigation pleadings, affidavits, contracts, police dockets, financial records (`documents`, `document_chunks`, encrypted vault).
- Matter metadata, attorney instructions, contradictions, and settlement admissions (`withoutPrejudiceFlag`).
- Cloud storage S3/OAuth credentials (`CloudProviderEntity.encryptedConfigJson`).
- Application release signing key and update integrity (`com.aistudio.askdube.legalza`).

## 2. Primary Threats & Mitigations
| Threat | Mitigation |
|---|---|
| Confidential client files sent to external AI | No external AI inference calls exist; local FTS4 + on-device Qwen3-0.6B only. Online research requires explicit opt-in and runs regex PII redaction + privacy confirmation dialog. |
| Cross-matter data leakage in chat or audits | SQLite queries filter strictly by `matterId`; `setActiveMatter()` clears selected source IDs. |
| Malicious prompt injection inside adversary PDFs/DOCX | `PromptInjectionSanitizer` detects override imperatives and isolates chunk text as untrusted source evidence. |
| Shoulder surfing / unattended device access | `BiometricPrompt` lock + configurable `0/1/5/15` min background timeout (`ON_STOP` / `ON_START`). |
| Cloud bucket compromise exposing client files | Files encrypted client-side with `AKD1` AES-256-GCM before upload using opaque UUID keys. |
| Unverified AI citations or HTML export XSS | Only DB-backed chunk citations show verified status; HTML exports escape all entities. |
| Repository secret leaks / APK tampering | CI secret-leak scan + release key stored only in GitHub Secrets with SHA-256 checksum artifacts. |
