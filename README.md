# AskDube — Native Android Legal Intelligence & Litigation Workspace

AskDube is a privacy-first, offline-first native Android application built with Kotlin, Jetpack Compose, Material 3, Room/SQLite FTS4, Android Keystore, and AndroidX BiometricPrompt for South African criminal and civil litigation practice.

## Implemented Capabilities
- **Adaptive 5-Destination Shell:** Home, Chat, Matters, Library, and More using Material 3 `NavigationSuiteScaffold` (`NavigationBar` on compact phones, `NavigationRail` on wider displays) plus native `SplashScreen` API launch.
- **Matters & Litigation Workspace:** Create, filter, archive, and delete isolated legal matters with Parties, Instructions, Documents, Chronology, Evidence, Obligations, decimal-safe ZAR Financial Reconciliation, Contradictions, Drafts, and Audit Log.
- **Unified Document Library & Ingestion:** Android SAF multi-file import and direct text entry, SHA-256 integrity hashing and verification, DOCX OpenXML & streaming text extraction, Android `PdfRenderer` inspection, and SQLite FTS4 full-text chunk indexing.
- **Chat & Deterministic Local RAG:** Four operating modes (Legal Research, Forensic Investigation, Legal Drafting, General Matter Analysis), matter-scoped source selection, verified local citation inspection, and truthful local model lifecycle reporting (`Qwen3-0.6B` / Cactus runtime status).
- **Forensic Audit & Drafting Studio:** Deterministic extraction of dates, ZAR amounts, obligations, and contradiction candidates; South African legal drafting templates with QA placeholder warnings, explicit practitioner approval, and SAF `.md` export.
- **Legal Research & Security:** De-identified query privacy preview (SA ID/phone/email/case redaction), SAFLII / gov.za / Judiciary portals, Keystore AES-256-GCM configuration encryption, Biometric/device-credential lock, and live device RAM/storage diagnostics.
