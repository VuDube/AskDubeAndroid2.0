# AskDube Unified Cloud Connect — Implementation Specification

Status: Architecture baseline and implementation workstream.
Branch: codex/askdube-hybrid-cloud-storage.
Decision: Android system picker + direct provider APIs + encrypted-object abstraction + WorkManager automation.
Security classification: Confidential legal data.

## 1. Objective and reliability boundary

Deliver a non-technical connection experience while keeping the Android app local-first and ensuring cloud providers receive encrypted document envelopes only.

Universal guaranteed connectivity cannot be promised. Provider outages, account policies, network restrictions, consent revocation, API quotas, Android background scheduling and provider-specific limitations remain external constraints. The engineering target is reliable detection, recoverability, idempotent operations and honest user-visible state.

## 2. User experience

The storage screen offers Connect Google Drive, Connect OneDrive, Connect SharePoint, Connect Dropbox and Choose another cloud folder.

The guided sequence is: choose provider, authenticate at the provider, grant minimum requested permission, select/create the AskDube Vault location, run a connection test, then show verified account identity and capabilities.

Never ask end users for client IDs, client secrets, API keys, redirect URIs, access tokens or refresh tokens. These are developer-controlled configuration. Do not display Connected until a real provider identity and required operation have been verified.

## 3. Integration layers

### Android Storage Access Framework

Use ACTION_OPEN_DOCUMENT_TREE and persist read/write URI grants. SAF is the universal file/folder fallback for installed document providers. It provides user-selected folder access, not unrestricted account-level drive access. Provider capabilities vary. The initial concrete adapter is AndroidSafCloudObjectStore, which stores only opaque AKD1 envelope objects.

SAF limitations: no guaranteed resumable upload, no universal change feed, no account-level browsing, and access may fail if the provider is removed, the account is removed, permission is revoked or network is unavailable.

### Google Drive

Use supported Google Identity/Authorization APIs and Drive API v3. Register Android OAuth clients using exact package name and signing certificate(s) for debug and release distribution. Configure consent and scopes. Prefer the narrowest scope compatible with a dedicated AskDube folder; evaluate drive.file semantics. Do not request broad Drive access by default.

Operations: account identity, app-folder lookup/create, list/paginate, upload, download, metadata, delete and change tracking. Use resumable uploads for large files. Handle quota, rate limits, expired/revoked grants and HTTP 401/403/404/409/429/5xx distinctly.

### Microsoft OneDrive and SharePoint

Use MSAL Android and Microsoft Graph delegated permissions. Configure Entra application registration, supported account types, Android redirect signature/hash, broker settings where selected and least-privilege delegated permissions. Personal Microsoft accounts, work/school accounts and SharePoint have different availability and tenant-admin consent constraints; test separately.

Operations: account identity, drive discovery, dedicated vault folder, paginated children, upload sessions, content download, item deletion, delta queries and eTag/If-Match concurrency. Do not assume all tenants allow user consent.

### Dropbox

Use Dropbox OAuth Authorization Code with PKCE for native public clients. Request only required scopes. Request offline access/refresh-token capability only when background synchronisation is enabled and provider configuration supports it.

Operations: account identity, folder create/list, upload sessions for large files, download, delete, continuation cursor and change cursor. Handle revoked access, rate limits and account restrictions.

### Optional Nango

Nango is not mandatory. Evaluate only for OAuth lifecycle management after cost, data residency, security, POPIA, DPA, availability and vendor lock-in review. No plaintext legal document may transit Nango. Direct provider integrations remain the default.

## 4. Encrypted-object boundary

EncryptedCloudObjectStore accepts only an AKD1 envelope. Provider adapters must not accept plaintext document data or vault keys. Opaque object names must not reveal client, matter, document title, legal strategy or case number. Do not send plaintext metadata in filenames, descriptions or logs.

The existing AKD1 format wraps a random per-object DEK using a supplied KEK or a device Keystore master key. A device-only KEK is not portable to a replacement device. Therefore, cross-device cloud restore is blocked until a separate portable vault-key/recovery design is implemented, tested and approved. Never silently use a device-local key for a cross-device backup and claim it is restorable.

Required key design before cloud sync:
1. Generate a random 256-bit vault key on-device.
2. Keep device-specific wrapping keys in Android Keystore.
3. Provide an explicit user-controlled recovery method that can restore the same vault key on another authorised device.
4. Use a reviewed password KDF or high-entropy recovery secret with versioned parameters; do not invent a low-entropy shortcut.
5. Authenticate format/version and key metadata using AEAD associated data.
6. Provide recovery verification, rotation, device enrolment and revocation.
7. Never upload recovery secrets or plaintext vault keys.
8. Warn that loss of all recovery factors can make the encrypted archive unrecoverable.

## 5. Synchronisation lifecycle

Persist a transfer record before scheduling work. Each operation needs a stable operation ID and idempotency strategy. Use WorkManager with network constraints, exponential backoff, bounded retries and progress. Android controls actual execution timing; do not promise immediate background sync.

States: QUEUED, WAITING_FOR_NETWORK, RUNNING, VERIFYING, SUCCEEDED, RETRYABLE_FAILURE, PERMANENT_FAILURE, CANCELLED and CONFLICT.

Success requires provider confirmation, expected object size and integrity verification. ETags are not universally SHA-256; multipart ETags must not be treated as content hashes.

Never overwrite on conflict. Preserve both versions and require explicit user choice. Deletion is explicit, with clear local/cloud scope and provider confirmation. Prefer tombstones and retention policy where legal preservation duties may apply.

## 6. Performance

- Stream file content; avoid loading large documents fully into memory where APIs permit.
- Bound concurrent transfers (initial default: one transfer at a time on the 4 GB target device).
- Use resumable upload sessions where supported.
- Use pagination and change feeds; do not enumerate entire drives repeatedly.
- Respect Retry-After and provider quotas.
- Pause nonessential sync under low storage, low battery, thermal pressure or memory pressure.
- Preserve local access if provider is offline.
- Keep network requests off the main thread.
- Use WorkManager for durable work; foreground service only for justified user-visible long transfers.

## 7. Privacy and operational controls

- No plaintext document bytes, extracted text, previews, matter names or recovery secrets in cloud object names or application logs.
- No legal documents sent to external AI inference.
- No analytics containing client, matter, file, legal query or provider token data.
- Redact Authorization headers, OAuth callbacks and token responses.
- No third-party picker relay receiving plaintext.
- Provide disconnect, token deletion, provider revocation attempt and local-vault retention choice.
- Explain provider versioning, trash, backups and retention may prevent immediate permanent deletion.

## 8. Acceptance gates

### SAF
- Persisted tree permission survives process death/reboot when provider supports it.
- Revoked/unavailable provider produces Requires attention, never Connected.
- Upload accepts AKD1 only; download validates AKD1; deletion requires confirmation.
- Provider failures surface without losing local data.

### Each direct provider
- Real developer registration and signing identity configured.
- Personal/work account matrix tested as applicable.
- OAuth callback, state/nonce/PKCE and token refresh tested.
- Identity and permissions verified from provider.
- Create/list/upload/download/delete tested against real test account.
- Large upload interruption/resume tested.
- Pagination/change feed and concurrency tested.
- 401/403/404/409/429/5xx and revoked consent tested.
- No plaintext or credentials in network/log inspection.

### Sync
- Process death/reboot, network changes, duplicate scheduling, retry, cancellation, conflict and checksum mismatch tested.
- No false success state.
- Device migration restores documents only with validated recovery key.
- Physical Redmi 15C performance and battery tests completed.

A provider is production-ready only when its complete acceptance matrix passes. Build success alone is insufficient.

## 9. Current implementation boundary

The provider-neutral contracts and SAF encrypted-object adapter are the first code increment. They do not constitute Google Drive, Microsoft Graph or Dropbox integration. Direct adapters require provider registrations, dependencies, signing-identity configuration, OAuth callback configuration and real-account testing. Cloud upload must remain disabled for cross-device restore until portable vault-key recovery is implemented.

## 10. Release checklist

- [ ] Portable vault-key recovery design and implementation reviewed.
- [x] New document-import and pasted-text paths write authenticated AKD1 originals; encrypted integrity verification and temporary decrypted PDF preview are implemented.
- [ ] Existing plaintext-file migration, interruption/recovery behaviour, cache cleanup and encrypted import round-trip pass Android instrumentation and Redmi 15C device acceptance.
- [ ] SAF adapter unit/instrumentation tests pass on installed cloud providers.
- [ ] Google Drive real-account test matrix passes.
- [ ] OneDrive personal and work/school test matrices pass.
- [ ] SharePoint tenant consent and library tests pass.
- [ ] Dropbox real-account test matrix passes.
- [ ] WorkManager interruption/retry/conflict tests pass.
- [ ] POPIA/privacy and threat-model review passes.
- [ ] Redmi 15C physical-device tests pass.
- [ ] User-facing documentation and recovery warnings complete.
