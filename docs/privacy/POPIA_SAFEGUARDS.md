# POPIA (Act 4 of 2013) Safeguards & Data Minimisation

AskDube aligns with South Africa's Protection of Personal Information Act (POPIA) 4 of 2013:
- **Purpose Specification & Matter Isolation:** Client records remain isolated inside user-selected matters (`matterId`). Deleting a matter deletes all local files, chunks, forensic registers, and parties (`deleteMatterCompletely`).
- **Offline-First & Offline-Only Toggle:** Settings includes a hard `Offline-Only Mode` switch blocking both research gateway calls and cloud sync jobs.
- **Query De-Identification (`LegalResearchService.inspectAndDeidentifyQuery`):** Redacts South African 13-digit ID numbers, phone numbers, email addresses, case numbers, and street/surname patterns before displaying the explicit `Privacy Confirmation` dialog.
- **Zero-Knowledge Cloud Vault:** Local Keystore encryption (`AKD1`) runs prior to upload; opaque object keys avoid client names in S3/HTTP logs.
- **Zero Hidden Telemetry:** No third-party analytics SDKs, crash telemetry uploaders, or advertising trackers are included.
