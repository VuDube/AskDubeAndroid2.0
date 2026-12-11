import { searchBrave, type GatewaySearchHit } from "./providers/brave.ts";
import { searchExa } from "./providers/exa.ts";
import { isAllowedOfficialHost, searchSafliiPortal, stripHtmlToText } from "./providers/saOfficial.ts";
import { handlePasskeyEndpoint } from "./auth/passkeys.ts";

export interface Env {
  BRAVE_API_KEY?: string;
  EXA_API_KEY?: string;
  PASSKEY_RP_ID?: string;
  PASSKEY_ORIGIN?: string;
  ALLOWED_SA_HOSTS?: string;
  RATE_LIMIT_MAX_PER_MIN?: string;
  MAX_QUERY_CHARS?: string;
  MAX_FETCH_BYTES?: string;
}

const DEFAULT_ALLOWED_HOSTS =
  "www.saflii.org,saflii.org,www.gov.za,gov.za,www.judiciary.org.za,judiciary.org.za,www.justice.gov.za,justice.gov.za";

const ipBuckets = new Map<string, number[]>();

export function checkRateLimit(clientIp: string, maxPerMin: number, nowMs = Date.now()): boolean {
  const windowStart = nowMs - 60_000;
  const recent = (ipBuckets.get(clientIp) ?? []).filter((ts) => ts > windowStart);
  if (recent.length >= maxPerMin) {
    ipBuckets.set(clientIp, recent);
    return false;
  }
  recent.push(nowMs);
  ipBuckets.set(clientIp, recent);
  return true;
}

export function clearRateLimitsForTesting(): void {
  ipBuckets.clear();
}

export function containsSensitivePayload(text: string): string | null {
  if (/\b\d{13}\b/.test(text)) return "13-digit South African ID number detected; de-identify before remote search.";
  if (/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/.test(text)) return "Email address detected; de-identify before remote search.";
  if (/-----BEGIN [A-Z ]*PRIVATE KEY-----/.test(text)) return "Private cryptographic key rejected.";
  if (/(\+27|0)[6-8][0-9]{8}\b/.test(text)) return "Mobile number detected; de-identify before remote search.";
  return null;
}

function jsonResponse(status: number, body: Record<string, unknown>): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

export async function handleRequest(
  request: Request,
  env: Env,
  fetchFn: typeof fetch = fetch
): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname;

  if (path === "/health" && request.method === "GET") {
    return jsonResponse(200, {
      ok: true,
      service: "askdube-research-gateway",
      providersConfigured: {
        brave: Boolean(env.BRAVE_API_KEY),
        exa: Boolean(env.EXA_API_KEY),
        safliiOfficial: true,
        passkeysRpConfigured: Boolean(env.PASSKEY_RP_ID && env.PASSKEY_ORIGIN),
      },
    });
  }

  const clientIp = request.headers.get("CF-Connecting-IP") ?? "127.0.0.1";
  const maxPerMin = Number.parseInt(env.RATE_LIMIT_MAX_PER_MIN ?? "30", 10) || 30;
  if (!checkRateLimit(clientIp, maxPerMin)) {
    return jsonResponse(429, { ok: false, error: "Rate limit exceeded. Retry after 60 seconds." });
  }

  let body: Record<string, unknown> = {};
  if (request.method === "POST") {
    const raw = await request.text();
    if (raw.length > 32_768) {
      return jsonResponse(413, { ok: false, error: "Request payload exceeds 32 KB limit." });
    }
    try {
      body = raw ? (JSON.parse(raw) as Record<string, unknown>) : {};
    } catch {
      return jsonResponse(400, { ok: false, error: "Malformed JSON body." });
    }
  }

  if (path.startsWith("/v1/auth/passkeys/")) {
    const res = await handlePasskeyEndpoint(path, request.method, body, env);
    return jsonResponse(res.status, res.payload);
  }

  if (path === "/v1/research/search") {
    if (request.method !== "POST") {
      return jsonResponse(405, { ok: false, error: "Use POST /v1/research/search" });
    }
    const maxChars = Number.parseInt(env.MAX_QUERY_CHARS ?? "320", 10) || 320;
    const rawQuery = String(body.query ?? "").trim();
    if (!rawQuery || rawQuery.length > maxChars) {
      return jsonResponse(400, {
        ok: false,
        error: `Query must be between 1 and ${maxChars} characters (raw matter documents cannot be sent to search).`,
      });
    }
    const piiViolation = containsSensitivePayload(rawQuery);
    if (piiViolation) {
      return jsonResponse(422, { ok: false, error: piiViolation });
    }

    const limit = Math.min(Math.max(Number(body.limit ?? 8), 1), 10);
    let results: GatewaySearchHit[] = [];
    let providerUsed = "saflii_official";
    let warning: string | null = null;

    if (env.BRAVE_API_KEY) {
      try {
        results = await searchBrave(rawQuery, env.BRAVE_API_KEY, limit, fetchFn);
        providerUsed = "brave";
      } catch {
        warning = "Primary search provider unavailable; falling back.";
      }
    }
    if (results.length === 0 && env.EXA_API_KEY) {
      try {
        results = await searchExa(rawQuery, env.EXA_API_KEY, limit, fetchFn);
        providerUsed = "exa";
      } catch {
        warning = "Secondary search provider unavailable; falling back to SAFLII portal.";
      }
    }
    if (results.length === 0) {
      results = await searchSafliiPortal(rawQuery, limit, fetchFn);
      providerUsed = "saflii_official";
    }

    return jsonResponse(200, {
      ok: true,
      providerUsed,
      results,
      warning,
    });
  }

  if (path === "/v1/research/fetch") {
    if (request.method !== "POST") {
      return jsonResponse(405, { ok: false, error: "Use POST /v1/research/fetch" });
    }
    const targetUrl = String(body.url ?? "").trim();
    const allowList = env.ALLOWED_SA_HOSTS ?? DEFAULT_ALLOWED_HOSTS;
    if (!isAllowedOfficialHost(targetUrl, allowList)) {
      return jsonResponse(403, {
        ok: false,
        error: "Fetch restricted strictly to HTTPS South African primary legal repositories.",
      });
    }

    const maxBytes = Number.parseInt(env.MAX_FETCH_BYTES ?? "131072", 10) || 131_072;
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 8500);
    try {
      const upstream = await fetchFn(targetUrl, {
        method: "GET",
        headers: { "User-Agent": "AskDube-Gateway/1.1" },
        signal: controller.signal,
      });
      if (!upstream.ok) {
        return jsonResponse(502, { ok: false, error: `Upstream portal returned HTTP ${upstream.status}.` });
      }
      const html = (await upstream.text()).slice(0, maxBytes);
      const parsed = stripHtmlToText(html);
      return jsonResponse(200, {
        ok: true,
        url: targetUrl,
        title: parsed.title,
        extractedText: parsed.text.slice(0, 24_000),
        retrievedAtIso: new Date().toISOString(),
        warning: "Verify currentness, commencement, and subsequent appeals directly.",
      });
    } catch {
      return jsonResponse(504, { ok: false, error: "Upstream primary portal fetch timed out or failed." });
    } finally {
      clearTimeout(timeout);
    }
  }

  return jsonResponse(404, { ok: false, error: "Route not found." });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    return handleRequest(request, env);
  },
};
