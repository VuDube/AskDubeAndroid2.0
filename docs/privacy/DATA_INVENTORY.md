# Data Inventory

| Category | Examples | Known location/flow |
|---|---|---|
| Matter/party data | Matter title, reference, party names, roles, dates | Room; SQLCipher migration configured, acceptance pending |
| Original documents | PDF, DOCX, images, text | New imports stored as AKD1 encrypted app-private objects |
| Extracted content | Text previews, chunks, OCR text, page metadata | Room/FTS4 database |
| Legal work product | Drafts, chronologies, obligations, financials, admissions, contradictions | Room |
| Audit/workflow | Import events, verification and job state | Room |
| Preferences | Theme, onboarding, lock timeout, gateway URL | DataStore/app-private preferences |
| Cryptographic material | Keystore master key, wrapped DB passphrase | Android Keystore and app-private SharedPreferences |
| Temporary plaintext | Parser/OCR/PDF preview | App-private cache; cleanup is not forensic erasure |
| Remote research | User-approved legal query | Worker routes disabled by default; no production query transmission established |
| Cloud objects | Encrypted files | Provider foundations only; cloud sync fails closed |
| Update metadata | Version, APK metadata/checksum | GitHub/Worker only if update manifest is configured |

GitHub Actions and Cloudflare secret values were not accessible to this audit. No complete runtime network capture was performed; absence of a source-level analytics SDK is not a complete network audit.
