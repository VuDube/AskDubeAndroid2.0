# Test Strategy

The repository contains 20 declared JUnit test methods across JVM/Robolectric and Android instrumentation sources. Coverage includes core legal workflow rules, database migration/isolation, document parsing/export, forensic/crypto logic and a small UI smoke suite. Gateway tests cover validation, limited PII patterns, rate limiting, allow-listed fetch, redirect refusal, response-size limits, passkey fail-closed behaviour and release metadata.

Required additional layers: full parser/OCR corpus; SQLCipher/AKD1 migration and interruption tests; Compose navigation/accessibility/destructive-action tests; gateway authentication, distributed quota and privacy tests; provider sandbox contract tests; recovery/restore drills; legal-quality benchmark with practitioner review; physical-device performance, memory, thermal, battery and offline tests.

The current suite does not cover all layers. Green automated tests are necessary, not sufficient, for production acceptance.
