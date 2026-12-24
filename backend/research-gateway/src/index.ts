import { searchBrave, type GatewaySearchHit } from "./providers/brave.ts";
import { searchExa } from "./providers/exa.ts";
import { isAllowedOfficialHost, searchSafliiPortal, stripHtmlToText } from "./providers/saOfficial.ts";
import { handlePasskeyEndpoint } from "./auth/passkeys.ts";

export interface Env {
  BRAVE_API_KEY?: string;
  RESEARCH_GATEWAY_ENABLED?: string;
  EXA_API_KEY?: string;
  PASSKEY_RP_ID?: string;
  PASSKEY_ORIGIN?: string;
  ALLOWED_SA_HOSTS?: string;
  RATE_LIMIT_MAX_PER_MIN?: string;
  MAX_QUERY_CHARS?: string;
  MAX_FETCH_BYTES?: string;
  ASKDUBE_RELEASES_TOKEN?: string;
  ASKDUBE_RELEASES_OWNER?: string;
  ASKDUBE_RELEASES_REPOSITORY?: string;
}

const DEFAULT_ALLOWED_HOSTS =
  "www.saflii.org,saflii.org,www.gov.za,gov.za,www.judiciary.org.za,judiciary.org.za,www.justice.gov.za,justice.gov.za";

const ipBuckets = new Map<string, number[]>();

class UpstreamBodyTooLargeError extends Error {
  constructor() {
    super("Upstream response exceeded the configured byte limit.");
    this.name = "UpstreamBodyTooLargeError";
  }
}

async function readUtf8BodyLimited(response: Response, maxBytes: number): Promise<string> {
  if (!Number.isSafeInteger(maxBytes) || maxBytes < 1) {
    throw new Error("Invalid upstream response size limit.");
  }
  const reader = response.body?.getReader();
  if (!reader) return "";
  const decoder = new TextDecoder("utf-8", { fatal: false });
  let receivedBytes = 0;
  let output = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      receivedBytes += value.byteLength;
      if (receivedBytes > maxBytes) {
        await reader.cancel("Upstream response size limit exceeded.");
        throw new UpstreamBodyTooLargeError();
      }
      output += decoder.decode(value, { stream: true });
    }
    output += decoder.decode();
    return output;
  } finally {
    reader.releaseLock();
  }
}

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

interface AskDubeReleaseAsset {
  id: number;
  name: string;
  size: number;
  digest?: string | null;
}

interface AskDubeRelease {
  tag_name: string;
  name?: string | null;
  body?: string | null;
  draft: boolean;
  prerelease: boolean;
  assets: AskDubeReleaseAsset[];
}

interface AskDubeReleaseManifest {
  versionName: string;
  versionCode: number;
  releaseNotes: string;
  apkSizeBytes: number;
  sha256: string;
  downloadUrl: string;
  releasePageUrl: string;
}

function releaseConfiguration(env: Env): { token?: string; owner: string; repository: string } | null {
  const token = env.ASKDUBE_RELEASES_TOKEN?.trim();
  const owner = env.ASKDUBE_RELEASES_OWNER?.trim();
  const repository = env.ASKDUBE_RELEASES_REPOSITORY?.trim();
  if (!owner || !repository) return null;
  if (!/^[A-Za-z0-9_.-]{1,100}$/.test(owner) || !/^[A-Za-z0-9_.-]{1,100}$/.test(repository)) return null;
  return { ...(token ? { token } : {}), owner, repository };
}

async function getLatestAskDubeRelease(
  env: Env,
  requestUrl: URL,
  fetchFn: typeof fetch
): Promise<{ release: AskDubeRelease; manifest: AskDubeReleaseManifest; asset: AskDubeReleaseAsset } | Response> {
  const config = releaseConfiguration(env);
  if (!config) {
    return jsonResponse(503, { ok: false, error: "AskDube update distribution is not configured." });
  }

  const apiUrl = `https://api.github.com/repos/${config.owner}/${config.repository}/releases/latest`;
  let upstream: Response;
  try {
    upstream = await fetchFn(apiUrl, {
      method: "GET",
      headers: {
        Accept: "application/vnd.github+json",
        ...(config.token ? { Authorization: `Bearer ${config.token}` } : {}),
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "AskDube-Update-Gateway",
      },
    });
  } catch {
    return jsonResponse(502, { ok: false, error: "Unable to contact the GitHub release service." });
  }

  if (!upstream.ok) {
    return jsonResponse(upstream.status === 404 ? 404 : 502, {
      ok: false,
      error: upstream.status === 404
        ? "No published AskDube release is available."
        : "GitHub release lookup failed.",
    });
  }

  let release: AskDubeRelease;
  try {
    release = await upstream.json() as AskDubeRelease;
  } catch {
    return jsonResponse(502, { ok: false, error: "GitHub returned an invalid release response." });
  }

  if (release.draft || release.prerelease || !/^v\d+\.\d+\.\d+(?:[-+][0-9A-Za-z.-]+)?$/.test(release.tag_name)) {
    return jsonResponse(502, { ok: false, error: "Latest release is not a supported stable semantic version." });
  }

  const versionName = release.tag_name.slice(1);
  const expectedAssetName = `AskDube-${versionName}.apk`;
  const asset = Array.isArray(release.assets)
    ? release.assets.find((candidate) => candidate.name === expectedAssetName)
    : undefined;
  if (!asset || !Number.isSafeInteger(asset.id) || asset.id <= 0 || !Number.isSafeInteger(asset.size) || asset.size <= 0) {
    return jsonResponse(502, { ok: false, error: "The latest release does not contain the required direct-download APK asset." });
  }

  const digest = asset.digest ?? "";
  if (!/^sha256:[a-f0-9]{64}$/i.test(digest)) {
    return jsonResponse(502, { ok: false, error: "GitHub has not supplied a verified SHA-256 digest for the APK asset." });
  }

  const versionCodeMatch = (release.body ?? "").match(/Android versionCode:\s*(\d+)/i);
  const versionCode = versionCodeMatch ? Number(versionCodeMatch[1]) : NaN;
  if (!Number.isSafeInteger(versionCode) || versionCode < 1 || versionCode > 2100000000) {
    return jsonResponse(502, { ok: false, error: "The release notes do not contain a valid Android versionCode." });
  }

  const manifest: AskDubeReleaseManifest = {
    versionName,
    versionCode,
    releaseNotes: (release.body ?? "").slice(0, 12_000),
    apkSizeBytes: asset.size,
    sha256: digest.slice("sha256:".length).toLowerCase(),
    downloadUrl: new URL("/v1/updates/apk", requestUrl).toString(),
    releasePageUrl: `https://github.com/${config.owner}/${config.repository}/releases/tag/${encodeURIComponent(release.tag_name)}`,
  };
  return { release, manifest, asset };
}

async function handleAskDubeUpdateRequest(
  request: Request,
  env: Env,
  fetchFn: typeof fetch
): Promise<Response> {
  if (request.method !== "GET") {
    return jsonResponse(405, { ok: false, error: "Only GET is supported for AskDube updates." });
  }
  const url = new URL(request.url);
  const latest = await getLatestAskDubeRelease(env, url, fetchFn);
  if (latest instanceof Response) return latest;

  if (url.pathname === "/v1/updates/latest") {
    return new Response(JSON.stringify({ ok: true, ...latest.manifest }), {
      status: 200,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "public, max-age=300",
        "X-Content-Type-Options": "nosniff",
      },
    });
  }

  const config = releaseConfiguration(env);
  if (!config) return jsonResponse(503, { ok: false, error: "AskDube update distribution is not configured." });

  let assetResponse: Response;
  try {
    assetResponse = await fetchFn(
      `https://api.github.com/repos/${config.owner}/${config.repository}/releases/assets/${latest.asset.id}`,
      {
        method: "GET",
        redirect: "manual",
        headers: {
          Accept: "application/octet-stream",
          ...(config.token ? { Authorization: `Bearer ${config.token}` } : {}),
          "X-GitHub-Api-Version": "2022-11-28",
          "User-Agent": "AskDube-Update-Gateway",
        },
      }
    );
  } catch {
    return jsonResponse(502, { ok: false, error: "Unable to request the APK release asset from GitHub." });
  }

  if (assetResponse.status === 302 || assetResponse.status === 301) {
    const location = assetResponse.headers.get("Location");
    if (!location) return jsonResponse(502, { ok: false, error: "GitHub returned an invalid asset redirect." });
    let target: URL;
    try {
      target = new URL(location);
    } catch {
      return jsonResponse(502, { ok: false, error: "GitHub returned an invalid asset URL." });
    }
    if (target.protocol !== "https:" ||
        !["release-assets.githubusercontent.com", "objects.githubusercontent.com"].includes(target.hostname)) {
      return jsonResponse(502, { ok: false, error: "GitHub redirected the APK to an untrusted asset host." });
    }
    try {
      assetResponse = await fetchFn(target.toString(), { method: "GET", redirect: "follow" });
    } catch {
      return jsonResponse(502, { ok: false, error: "The APK download host could not be reached." });
    }
  }

  if (!assetResponse.ok || !assetResponse.body) {
    return jsonResponse(502, { ok: false, error: "The APK asset download failed." });
  }

  const headers = new Headers({
    "Content-Type": "application/vnd.android.package-archive",
    "Content-Disposition": `attachment; filename="AskDube-${latest.manifest.versionName}.apk"`,
    "Cache-Control": "private, no-store",
    "X-Content-Type-Options": "nosniff",
    "X-AskDube-SHA256": latest.manifest.sha256,
  });
  const contentLength = assetResponse.headers.get("Content-Length");
  if (contentLength && /^\d+$/.test(contentLength)) headers.set("Content-Length", contentLength);
  return new Response(assetResponse.body, { status: 200, headers });
}

export async function handleRequest(
  request: Request,
  env: Env,
  fetchFn: typeof fetch = fetch,
  authorizeResearchRequest: (request: Request, env: Env) => boolean | Promise<boolean> = async () => false
): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname;

  if (path === "/v1/research/search" || path === "/v1/research/fetch") {
    if (env.RESEARCH_GATEWAY_ENABLED !== "true") {
      return jsonResponse(503, {
        ok: false,
        error: "Remote legal research is disabled until authenticated access, distributed rate limiting and privacy controls have been accepted.",
      });
    }
    // The production Worker uses this default-deny authorizer until a real identity
    // provider is integrated. Setting the operator flag alone never authenticates a client.
    if (!(await authorizeResearchRequest(request, env))) {
      return jsonResponse(401, {
        ok: false,
        error: "Authenticated client access is not implemented for remote legal research.",
      });
    }
  }

  if (path === "/health" && request.method === "GET") {
    return jsonResponse(200, {
      ok: true,
      service: "askdube-research-gateway",
      providersConfigured: {
        brave: Boolean(env.BRAVE_API_KEY),
        exa: Boolean(env.EXA_API_KEY),
        safliiOfficial: true,
        passkeysRpConfigured: Boolean(env.PASSKEY_RP_ID && env.PASSKEY_ORIGIN),
        updatesConfigured: Boolean(releaseConfiguration(env)),
        researchEnabled: false,
        researchGateOpen: env.RESEARCH_GATEWAY_ENABLED === "true",
      },
    });
  }

  const clientIp = request.headers.get("CF-Connecting-IP") ?? "127.0.0.1";
  const maxPerMin = Number.parseInt(env.RATE_LIMIT_MAX_PER_MIN ?? "30", 10) || 30;
  if (!checkRateLimit(clientIp, maxPerMin)) {
    return jsonResponse(429, { ok: false, error: "Rate limit exceeded. Retry after 60 seconds." });
  }

  if (path === "/v1/updates/latest" || path === "/v1/updates/apk") {
    return handleAskDubeUpdateRequest(request, env, fetchFn);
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
        redirect: "manual",
        headers: { "User-Agent": "AskDube-Gateway/1.1" },
        signal: controller.signal,
      });
      if (upstream.status >= 300 && upstream.status < 400) {
        return jsonResponse(502, { ok: false, error: "Upstream redirects are not followed; submit the final allowlisted HTTPS source URL directly." });
      }
      if (!upstream.ok) {
        return jsonResponse(502, { ok: false, error: `Upstream portal returned HTTP ${upstream.status}.` });
      }
      const declaredLength = Number(upstream.headers.get("Content-Length") ?? 0);
      if (Number.isFinite(declaredLength) && declaredLength > maxBytes) {
        return jsonResponse(502, { ok: false, error: "Upstream portal response exceeds the configured size limit." });
      }
      const html = await readUtf8BodyLimited(upstream, maxBytes);
      const parsed = stripHtmlToText(html);
      return jsonResponse(200, {
        ok: true,
        url: targetUrl,
        title: parsed.title,
        extractedText: parsed.text.slice(0, 24_000),
        retrievedAtIso: new Date().toISOString(),
        warning: "Verify currentness, commencement, and subsequent appeals directly.",
      });
    } catch (error) {
      if (controller.signal.aborted) {
        return jsonResponse(504, { ok: false, error: "Upstream primary portal fetch timed out." });
      }
      if (error instanceof UpstreamBodyTooLargeError) {
        return jsonResponse(502, { ok: false, error: "Upstream portal response exceeds the configured size limit." });
      }
      return jsonResponse(502, { ok: false, error: "Upstream primary portal fetch failed." });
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
