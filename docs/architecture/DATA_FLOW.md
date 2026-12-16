# Data Flow

## Startup
`AskDubeApplication` prepares the Keystore key, opens/migrates the SQLCipher Room database, migrates legacy document files and cleans abandoned decrypted staging files. `MainActivity` waits for startup readiness before showing the workspace. Startup-time target measurements are not available.

## Document import
System document picker → persistable URI read grant → WorkManager `DocumentIngestionWorker` → stream source into AKD1 encrypted app-private object → temporary decrypted parser/OCR staging → chunks and metadata into Room FTS4 → audit event. Successful imports release the persisted source grant. Transient I/O errors have bounded WorkManager retries.

## Pasted text
Text is validated, hashed, encrypted as an AKD1 object and indexed in Room.

## Local legal analysis
Matter-scoped FTS4 retrieval and deterministic legal-structure rules build the current response. No Cactus/Qwen neural completion is invoked.

## Remote and cloud paths
Remote research routes return HTTP 503 unless `RESEARCH_GATEWAY_ENABLED=true`; do not enable before authentication, distributed quotas and privacy controls pass. Cloud sync returns a fail-closed result; no production cloud upload or restore is active.
