# Automated Test Plan

## 1. Android JVM & Robolectric Suite (`./gradlew :app:testDebugUnitTest`)
- **Core PII Redaction & SA Drafting QA (`AskDubeCoreUnitTest`):** Verifies SA ID/email/phone/case redaction, `DraftQaAnalyzer` placeholder warnings, 19-template instantiation, ZAR formatting, and SHA-256 digests.
- **Database Migration & Matter Isolation (`DatabaseMigrationAndIsolationTest`):** Uses Robolectric + Room in-memory/file DB to test `MIGRATION_1_2` table creation, FTS4 retrieval (`LocalRagEngine`), and strict cross-matter isolation (Matter A documents never surface in Matter B queries).
- **Document Parsers, Prompt Injection & Multi-Format Export (`DocumentParsersAndExportTest`):** Tests CSV/HTML/RTF/DOCX/XLSX text extraction, `PromptInjectionSanitizer` detection, and all 6 `ExportFormat` renderers (`PDF`, `MARKDOWN`, `TXT`, `HTML` XSS escaping, `RTF`, `CSV`) with SHA-256 verification.
- **Forensics & Cryptography (`ForensicsAndCryptoTest`):** Tests 9-stage `ForensicAuditEngine` persistence (`WorkflowStepEntity`, ZAR `BigDecimal` totals, admissions `withoutPrejudiceFlag`, SA authority regex, cross-document contradiction flagging) and `KeystoreCryptoManager` / AWS SigV4 canonical request signing.
- **UI & Compose Navigation Smoke (`AskDubeUiRobolectricTest`):** Verifies Compose onboarding/theme rendering and screen smoke assertions via Robolectric (`@Config(sdk = [36])`).

## 2. Cloudflare Gateway Suite (`node --test backend/research-gateway/test/gateway.test.mjs`)
- Verifies `/health`, query validation, PII rejection/safe handling, domain allowlist verification, and WebAuthn register/login endpoints.
