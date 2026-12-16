# POPIA (Act 4 of 2013) Safeguards & Data Minimisation

This document records engineering safeguards intended to support privacy-by-design under South Africa's Protection of Personal Information Act (POPIA) 4 of 2013. It is not a legal compliance certification or substitute for the practice's Information Officer, operator, retention, cross-border transfer and professional-confidentiality review. The current app has not completed a POPIA compliance assessment:
- **Purpose Specification & Matter Isolation:** Client records remain isolated inside user-selected matters (`matterId`). Deleting a matter deletes all local files, chunks, forensic registers, and parties (`deleteMatterCompletely`).
- **Offline-First & Offline-Only Toggle:** Settings includes a hard `Offline-Only Mode` switch blocking both research gateway calls and cloud sync jobs.
- **Query De-Identification (`LegalResearchService.inspectAndDeidentifyQuery`):** Redacts South African 13-digit ID numbers, phone numbers, email addresses, case numbers, and street/surname patterns before displaying the explicit `Privacy Confirmation` dialog.
- **Encrypted cloud-object foundation:** Local Keystore encryption (`AKD1`) and opaque object keys are implemented for local objects. Cloud upload currently fails closed; no production cloud-vault or cross-device restore is enabled.
- **Zero Hidden Telemetry:** No third-party analytics SDKs, crash telemetry uploaders, or advertising trackers are included.
