# System Architecture

**Current development state — 2026-12-16.**

- Android: native Kotlin app; Jetpack Compose Material 3, adaptive navigation and Navigation Compose; AndroidX ViewModel/coroutines.
- Dependency construction uses application/service-locator code in `AskDubeApplication`; Hilt is not configured.
- Persistence: Room with SQLCipher open-helper configuration, DataStore preferences and a Room FTS4 index. The product brief specifies FTS5; this is a known deviation.
- Security: Android Keystore AES-256-GCM master key; AKD1 encrypted document objects; app-private cache for temporary parsing/OCR/preview.
- Background work: WorkManager document ingestion with persistable SAF grants and bounded transient-I/O retries. Cloud sync remains fail-closed.
- OCR: bundled ML Kit Latin recognizer for supported image/scanned-PDF pages.
- Cloudflare: TypeScript Worker contains research, official-source fetch, passkey-development and update routes. Research is disabled by default; passkey verification returns HTTP 501.
- AI: deterministic FTS4 retrieval and legal workflow rules. Cactus native inference and a validated Qwen model are not integrated.

No production Worker deployment, provider OAuth integration, MCP server, general plugin host or multi-agent runtime is established. See [AI runtime](AI_RUNTIME.md), [RAG](RAG_ARCHITECTURE.md) and [storage](STORAGE_ARCHITECTURE.md).
