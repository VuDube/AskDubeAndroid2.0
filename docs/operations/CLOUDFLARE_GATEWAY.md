# Cloudflare Research, Passkey and Update Gateway

## Current security state

The Worker is a development implementation, not an accepted production gateway. Research endpoints fail closed by default. They return HTTP 503 unless `RESEARCH_GATEWAY_ENABLED=true`; even when the operator flag is true, the production Worker currently uses a default-deny authorizer and returns HTTP 401 because no authenticated client identity provider is integrated. The current Wrangler configuration deliberately does not set the flag.

**Do not enable remote research or deploy provider API keys until all of the following are implemented and accepted:**
- authenticated client identity and server-side authorisation;
- distributed rate limiting and abuse/quota controls (the current in-memory limiter is isolate-local only);
- comprehensive privacy/de-identification controls and explicit consent handling;
- security testing and provider-cost limits.

A static token embedded in the Android APK is not an acceptable substitute for client authentication.

## Endpoints

- `GET /health` — non-sensitive capability flags, including whether research is enabled and whether update distribution is configured.
- `POST /v1/research/search` — Brave, Exa and SAFLII research provider route. Returns HTTP 503 while `RESEARCH_GATEWAY_ENABLED` is unset and HTTP 401 for unauthenticated requests even if the operator flag is set. The current production authorizer denies all requests until a real identity provider is wired. If later enabled, the server-side PII guard is limited pattern detection, not comprehensive de-identification.
- `POST /v1/research/fetch` — HTTPS host-allowlisted source fetch. Upstream redirects are refused and response bodies are bounded by `MAX_FETCH_BYTES`.
- `POST /v1/auth/passkeys/register/challenge` and `/verify` — development challenge/verification routes. Verification deliberately returns HTTP 501 with `ok:false` and `verified:false` until a real WebAuthn relying party is implemented.
- `POST /v1/auth/passkeys/login/challenge` and `/verify` — development challenge/verification routes. Verification deliberately returns HTTP 501 until durable challenge storage, credential persistence, origin/RP-ID validation, signature verification and replay protection are implemented.
- `GET /v1/updates/latest` and `GET /v1/updates/apk` — release metadata and APK streaming routes. Public release repositories can be read without a token; private release repositories require a least-privilege GitHub read token stored only as a Worker secret. The update endpoint is a public download surface and must not be used for restricted distribution without an authenticated design.

## Configuration

Non-secret Worker variables in `wrangler.toml`:
- `ALLOWED_SA_HOSTS`
- `RATE_LIMIT_MAX_PER_MIN` (best-effort isolate-local guard only; not a global limit)
- `MAX_QUERY_CHARS`
- `MAX_FETCH_BYTES`
- `ASKDUBE_RELEASES_OWNER`
- `ASKDUBE_RELEASES_REPOSITORY`

Secrets, only when the corresponding feature has passed its activation gate:
- `BRAVE_API_KEY`
- `EXA_API_KEY`
- `PASSKEY_RP_ID`
- `PASSKEY_ORIGIN`
- `ASKDUBE_RELEASES_TOKEN` (only required for a private release repository)

Do not set `RESEARCH_GATEWAY_ENABLED=true` until authentication, distributed rate limiting and privacy controls have been completed and independently tested.

## Deployment status

The repository contains a GitHub Actions deployment workflow, but this audit did not verify Cloudflare credentials, an actual Worker deployment, production secrets, or a live endpoint. No production deployment is claimed.

The deployment workflow checks Cloudflare credentials and checks whether a GitHub release-read token is required by repository visibility. The repository is currently reported as public; confirm the intended visibility before production configuration.

## Local development

From `backend/research-gateway/`:
```bash
npm install
node --experimental-strip-types --test test/gateway.test.mjs
npx wrangler dev
```

A committed `package-lock.json` is present and CI installs the exact dependency graph with `npm ci --ignore-scripts --no-audit --no-fund`. This establishes locked dependency installation in CI; it does not prove that the Worker has been deployed or that a live production endpoint, provider secrets, authentication, rate limiting or legal-source operations are accepted. Do not treat a local development server or passing unit tests as production acceptance.
