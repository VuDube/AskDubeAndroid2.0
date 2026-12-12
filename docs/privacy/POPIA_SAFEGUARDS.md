# POPIA Safeguards — Design Intent, Data Handling and Limitations

AskDube is designed with the Protection of Personal Information Act 4 of 2013 in mind. This document records technical measures and known gaps; it does **not** establish that the application or any operator is POPIA-compliant. The responsible party must determine lawful basis, purpose, notices, retention, operator arrangements, cross-border transfers and data-subject procedures for its actual use.

## Implemented or partially implemented measures

- **Matter association:** Documents, chunks and structured workflow records carry matter identifiers, and retrieval filters can scope queries to a selected matter. This requires additional negative tests before being treated as a complete access-control boundary.
- **Offline-first design:** Local matters and document indexing do not require a cloud database. The offline-only preference is intended to block online research and sync operations.
- **Research-query minimisation:** `LegalResearchService.inspectAndDeidentifyQuery` currently detects and replaces South African 13-digit ID numbers, common email addresses, South African mobile numbers and case-number patterns. This is pattern-based detection only; it is not comprehensive anonymisation and does not reliably identify names, addresses, organisations, unusual phone formats or contextual identifiers.
- **Online research consent:** The research UI provides a privacy inspection/confirmation step before a minimised query is sent to the configured gateway.
- **Cloud object protection:** The S3-compatible path encrypts the uploaded object payload before transfer and uses opaque object identifiers. This does not encrypt local imported originals or Room content.
- **No analytics SDKs:** No third-party advertising or analytics SDK is included in the current dependency catalog.

## Material limitations and prohibited use pending remediation

- Imported original files are currently written as plaintext files in app-private storage.
- Extracted previews and FTS4 document chunks are stored in the Room database without application-level database encryption.
- The local BiometricPrompt is a local UI reauthentication feature, not account authentication or proof of identity to a remote service.
- Passkey registration/sign-in is disabled because the gateway does not yet implement cryptographic WebAuthn verification.
- Cloud-drive OAuth providers are not fully operational.
- Offline OCR is unavailable; do not send confidential images to external OCR services as a workaround.
- Pattern-based query redaction can miss personal or privileged information. Review the exact outgoing query before authorising remote search.

Do not use the current build to store privileged or highly confidential client information until the local file/database encryption and security acceptance tests have passed.
