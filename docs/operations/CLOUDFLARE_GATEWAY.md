# Cloudflare Research & Passkey Gateway (`backend/research-gateway/`)

## Endpoints
- `GET /health` — Non-sensitive status & configured provider flags (`brave`, `exa`, `saOfficial`).
- `POST /v1/research/search` — De-identified query execution (`jurisdiction`, `sourceProfile`, `dateScope`) across Brave Search API, Exa Neural Search, and South African official repositories (`saflii.org`, `gov.za`, `judiciary.org.za`, `parliament.gov.za`, `justice.gov.za`) with strict domain trust tiering and per-IP rate limiting.
- `POST /v1/research/fetch` — Controlled domain-allowlisted text fetch.
- `POST /v1/auth/passkeys/register/challenge` & `verify` — WebAuthn registration options & verification aligned with `PasskeyCredentialManager.kt`.
- `POST /v1/auth/passkeys/login/challenge` & `verify` — WebAuthn assertion challenge & verification.

## Deployment
1. `cd backend/research-gateway && npm install`
2. Set Wrangler secrets (`wrangler secret put BRAVE_API_KEY`, `wrangler secret put EXA_API_KEY`) — optional; `saOfficial` requires no paid keys.
3. Configure `WEBAUTHN_RP_ID` & `WEBAUTHN_ORIGIN` in `wrangler.toml`.
4. `npx wrangler deploy` and paste the HTTPS `workers.dev` URL into **Settings > Research Gateway URL** inside AskDube.
