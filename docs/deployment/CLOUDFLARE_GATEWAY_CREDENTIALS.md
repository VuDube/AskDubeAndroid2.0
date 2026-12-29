# AskDube Cloudflare Research and Update Gateway — credential contract

This runbook describes only the existing `backend/research-gateway/` Worker named `askdube-research-gateway`. It does not authorise enabling remote legal research, passkey authentication, or cloud document storage.

## 1. GitHub Actions deployment credentials

Store these at **GitHub repository → Settings → Secrets and variables → Actions**.

| Name | GitHub storage | Required? | Purpose |
|---|---|---:|---|
| `CLOUDFLARE_API_TOKEN` | Repository **Secret** | Yes | Wrangler authentication for `npx wrangler deploy` and `wrangler secret put`. |
| `CLOUDFLARE_ACCOUNT_ID` | Repository **Variable** | Yes | Cloudflare account selector consumed by Wrangler. It is an identifier, not an authentication secret. |

The deploy workflow reads the token from `${{ secrets.CLOUDFLARE_API_TOKEN }}` and the account ID from `${{ vars.CLOUDFLARE_ACCOUNT_ID }}`. Never put the API token in a repository variable, `wrangler.toml`, source code, an issue, a chat message, or a committed `.env` file.

### Minimum Cloudflare token permissions

The configured Worker uses `workers_dev = true` and the current Wrangler file does not define a zone route or custom domain.

- If `askdube-research-gateway` already exists: grant the token **Workers → Editor** scoped to that specific Worker. This covers deployment of the existing Worker and management of its Worker secrets.
- If the Worker does not yet exist: Cloudflare currently requires **Workers → Admin** at the account's Workers product scope to create a new Worker. Use a temporary one-time provisioning token for the first creation, then revoke it and replace it with the per-Worker Editor token.
- Do not grant DNS, Workers Routes, KV, R2, D1, account-wide administrator, or user-level permissions for the current configuration. If a custom domain/route is intentionally introduced later, separately add Zone → Workers Routes → Write for that exact zone.

Cloudflare documents that deploying an existing Worker requires Editor, creating a new Worker requires product-level Admin, managing Worker secrets requires Editor, and changing routes/custom domains additionally requires Workers Routes Write. See the official permissions guide: https://developers.cloudflare.com/workers/authorization/workers/

## 2. Worker runtime secrets and variables

These are distinct from the credentials used by GitHub Actions to deploy the Worker. Store runtime secrets in **Cloudflare Dashboard → Workers & Pages → askdube-research-gateway → Settings → Variables and Secrets**, selecting Secret for sensitive values, or use `npx wrangler secret put NAME` from a trusted terminal.

| Name | Storage | Required now? | Current status |
|---|---|---:|---|
| `BRAVE_API_KEY` | Cloudflare Worker **Secret** | No | Optional external search provider; do not enable remote research until identity, privacy and rate-limiting controls are accepted. |
| `EXA_API_KEY` | Cloudflare Worker **Secret** | No | Optional secondary provider; same restriction. |
| `ASKDUBE_RELEASES_TOKEN` | Cloudflare Worker **Secret** | No for the currently public GitHub repository | Optional GitHub fine-grained token with read-only Contents access if the release repository becomes private or public unauthenticated API limits prove insufficient. The existing deploy workflow configures it only when supplied. |
| `PASSKEY_RP_ID` | Cloudflare Worker **Variable** | No | Relying-party domain identifier; verification endpoints currently fail closed with HTTP 501. Do not configure/enable passkeys until a complete WebAuthn verifier and durable credential/challenge store are implemented. |
| `PASSKEY_ORIGIN` | Cloudflare Worker **Variable** | No | Exact HTTPS origin; not a secret. Same passkey gate applies. |
| `RESEARCH_GATEWAY_ENABLED` | Cloudflare Worker **Variable** | Keep `false` | Research routes must remain disabled. The current code also default-denies unauthenticated access. |

The `ALLOWED_SA_HOSTS`, `RATE_LIMIT_MAX_PER_MIN`, `MAX_QUERY_CHARS`, `MAX_FETCH_BYTES`, `ASKDUBE_RELEASES_OWNER` and `ASKDUBE_RELEASES_REPOSITORY` values are non-secret configuration already declared in `wrangler.toml`.

Cloudflare's official documentation says secrets must be stored as Worker secrets, not plaintext `vars` or committed Wrangler configuration: https://developers.cloudflare.com/workers/configuration/environment-variables/

## 3. APK release workflow configuration (not Cloudflare deployment credentials)

The separate signed APK release workflow also expects these repository-level Actions values:

**Repository Secrets**
- `RELEASE_KEYSTORE_BASE64` — base64 encoding of the existing persistent production PKCS#12 keystore.
- `RELEASE_KEYSTORE_PASSWORD` — keystore password.
- `RELEASE_KEY_ALIAS` — exact alias in the keystore.
- `RELEASE_KEY_PASSWORD` — private-key password for that alias.

**Repository Variables**
- `ASKDUBE_RELEASE_CERT_SHA256` — owner-pinned SHA-256 certificate fingerprint, 64 hexadecimal characters (colons accepted by workflow).
- `ASKDUBE_UPDATE_MANIFEST_URL` — deployed HTTPS endpoint ending exactly in `/v1/updates/latest`.

The release workflow validates that the decoded keystore's certificate fingerprint equals `ASKDUBE_RELEASE_CERT_SHA256`. The repository integration can verify secret names are referenced and that the workflow fails when values are missing, but GitHub's Actions secret API does not reveal secret values to this audit. The owner must verify the exact existing key, alias, password and certificate match in the protected Actions configuration. Do not regenerate or replace the production key.

## 4. Current repository facts and safe activation order

- Worker name: `askdube-research-gateway`.
- Worker source/configuration: `backend/research-gateway/`.
- `workers_dev = true`; no custom domain or zone route is configured in the current Wrangler file.
- The GitHub repository is currently public; `ASKDUBE_RELEASES_TOKEN` is therefore not a mandatory deployment credential.
- The current Worker code deliberately disables research unless `RESEARCH_GATEWAY_ENABLED === "true"`; even then it requires an implemented authorizer. The current default authorizer denies requests.
- Passkey challenge endpoints exist, but verification endpoints return HTTP 501. Do not treat challenge generation as completed passkey authentication.
- The deployment workflow deploys the Worker but does not automatically configure Brave, Exa or passkey runtime secrets. Add only the values needed for a separately accepted capability.

Safe order: create a least-privilege Cloudflare token; save the token as the GitHub Actions repository secret and the account ID as a repository variable; validate and deploy the Worker with research disabled; verify `/health` and update-manifest endpoint behaviour; then separately implement and test identity, distributed rate limiting, PII controls and WebAuthn before any remote research enablement.
