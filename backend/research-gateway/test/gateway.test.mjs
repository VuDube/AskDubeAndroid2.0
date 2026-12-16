import test from "node:test";
import assert from "node:assert/strict";
import {
  clearRateLimitsForTesting,
  containsSensitivePayload,
  handleRequest,
} from "../src/index.ts";

const allowTestResearch = async () => true;

test("GET /health never exposes secret values and reports capabilities", async () => {
  clearRateLimitsForTesting();
  const res = await handleRequest(
    new Request("https://gateway.example.workers.dev/health"),
    { BRAVE_API_KEY: "secret-should-never-leak", PASSKEY_RP_ID: "askdube.legal" }
  );
  assert.equal(res.status, 200);
  const text = await res.text();
  assert.equal(text.includes("secret-should-never-leak"), false);
  const body = JSON.parse(text);
  assert.equal(body.ok, true);
  assert.equal(body.providersConfigured.brave, true);
  assert.equal(body.providersConfigured.exa, false);
});

test("research routes fail closed until the gateway is explicitly enabled", async () => {
  clearRateLimitsForTesting();
  const response = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "section 174 discharge" }),
    }),
    {}
  );
  assert.equal(response.status, 503);

  const unauthenticated = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "section 174 discharge" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    fetch,
    allowTestResearch
  );
  assert.equal(unauthenticated.status, 401);
});

test("POST /v1/research/search rejects SA 13-digit ID numbers and oversized document dumps", async () => {
  clearRateLimitsForTesting();
  const piiRes = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "bail application for 9001015009087" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    fetch,
    allowTestResearch
  );
  assert.equal(piiRes.status, 422);

  const longRes = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "a".repeat(400) }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    fetch,
    allowTestResearch
  );
  assert.equal(longRes.status, 400);
  assert.notEqual(containsSensitivePayload("9001015009087"), null);
});

test("POST /v1/research/search uses Brave when configured with mock fetch", async () => {
  clearRateLimitsForTesting();
  const mockFetch = async () =>
    new Response(
      JSON.stringify({
        web: {
          results: [
            {
              title: "S v Lubaxa 2001 (2) SACR 703 (SCA)",
              url: "https://www.saflii.org/za/cases/ZASCA/2001/100.html",
              description: "Section 174 discharge principles.",
            },
          ],
        },
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );

  const res = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "section 174 discharge Lubaxa" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true", BRAVE_API_KEY: "test-brave-key" },
    mockFetch,
    allowTestResearch
  );
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.providerUsed, "brave");
  assert.equal(data.results.length, 1);
  assert.equal(data.results[0].publisher, "SAFLII");
});

test("POST /v1/research/fetch blocks non-allowlisted arbitrary hosts and extracts SAFLII HTML", async () => {
  clearRateLimitsForTesting();
  const blocked = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/fetch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "http://169.254.169.254/latest/meta-data" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    fetch,
    allowTestResearch
  );
  assert.equal(blocked.status, 403);

  const allowedFetch = async () =>
    new Response("<html><head><title>Lubaxa</title></head><body><p>Judgment paragraph 1.</p></body></html>", {
      status: 200,
    });
  const okRes = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/fetch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://www.saflii.org/za/cases/ZASCA/2001/100.html" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    allowedFetch,
    allowTestResearch
  );
  assert.equal(okRes.status, 200);
  const okJson = await okRes.json();
  assert.equal(okJson.title, "Lubaxa");
  assert.match(okJson.extractedText, /Judgment paragraph 1/);
});

test("research fetch refuses redirects from allowlisted official hosts", async () => {
  clearRateLimitsForTesting();
  let fetchCalls = 0;
  const redirectFetch = async (_input, init = {}) => {
    fetchCalls += 1;
    assert.equal(init.redirect, "manual");
    return new Response("", {
      status: 302,
      headers: { Location: "http://169.254.169.254/latest/meta-data" },
    });
  };
  const response = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/fetch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://www.saflii.org/za/cases/ZASCA/2001/100.html" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true" },
    redirectFetch,
    allowTestResearch
  );
  assert.equal(response.status, 502);
  assert.equal(fetchCalls, 1, "gateway must not follow an upstream redirect");
});

test("research fetch enforces MAX_FETCH_BYTES while streaming the upstream body", async () => {
  clearRateLimitsForTesting();
  const oversizedFetch = async () => new Response(
    new ReadableStream({
      start(controller) {
        controller.enqueue(new TextEncoder().encode("0123456789"));
      },
    }),
    { status: 200 }
  );
  const response = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/fetch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://www.saflii.org/za/cases/ZASCA/2001/100.html" }),
    }),
    { RESEARCH_GATEWAY_ENABLED: "true", MAX_FETCH_BYTES: "5" },
    oversizedFetch,
    allowTestResearch
  );
  assert.equal(response.status, 502);
  assert.match((await response.json()).error, /size limit/i);
});

test("Passkey routes require RP config and return WebAuthn challenge when configured", async () => {
  clearRateLimitsForTesting();
  const unconfigured = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/auth/passkeys/register/challenge", {
      method: "POST",
      body: "{}",
    }),
    {}
  );
  assert.equal(unconfigured.status, 503);

  const configured = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/auth/passkeys/register/challenge", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userName: "advocate@dube.za" }),
    }),
    { PASSKEY_RP_ID: "askdube.legal", PASSKEY_ORIGIN: "https://askdube.legal" }
  );
  assert.equal(configured.status, 200);
  const payload = await configured.json();
  assert.equal(payload.publicKeyCredentialCreationOptions.rp.id, "askdube.legal");
  assert.ok(payload.publicKeyCredentialCreationOptions.challenge.length > 20);
});


test("Passkey verification fails closed until a real WebAuthn relying party is deployed", async () => {
  clearRateLimitsForTesting();
  const env = { PASSKEY_RP_ID: "askdube.legal", PASSKEY_ORIGIN: "https://askdube.legal" };
  for (const route of [
    "/v1/auth/passkeys/register/verify",
    "/v1/auth/passkeys/login/verify",
  ]) {
    const res = await handleRequest(
      new Request(`https://gateway.example.workers.dev${route}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ credentialJson: JSON.stringify({ id: "untrusted", response: {} }) }),
      }),
      env
    );
    assert.equal(res.status, 501);
    const body = await res.json();
    assert.equal(body.ok, false);
    assert.equal(body.verified, false);
    assert.match(body.error, /cryptographic signature verification/i);
  }
});

test("Rate limiter enforces max requests per minute", async () => {
  clearRateLimitsForTesting();
  const makeReq = () =>
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "CF-Connecting-IP": "198.51.100.4", "Content-Type": "application/json" },
      body: JSON.stringify({ query: "prescription act" }),
    });
  const env = { RESEARCH_GATEWAY_ENABLED: "true", RATE_LIMIT_MAX_PER_MIN: "2" };
  const r1 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }), allowTestResearch);
  const r2 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }), allowTestResearch);
  const r3 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }), allowTestResearch);
  assert.equal(r1.status, 200);
  assert.equal(r2.status, 200);
  assert.equal(r3.status, 429);
});


test("GET /v1/updates/latest exposes only validated stable APK release metadata", async () => {
  clearRateLimitsForTesting();
  let requestHeaders;
  const mockFetch = async (input, init = {}) => {
    assert.equal(String(input), "https://api.github.com/repos/VuDube/AskDubeAndroid2.0/releases/latest");
    requestHeaders = new Headers(init.headers);
    return new Response(JSON.stringify({
      tag_name: "v1.4.2",
      name: "AskDube 1.4.2",
      body: "## What's new\n- Security and stability improvements.\n\nAndroid versionCode: 1042",
      draft: false,
      prerelease: false,
      assets: [{
        id: 77,
        name: "AskDube-1.4.2.apk",
        size: 987654,
        digest: "sha256:" + "a".repeat(64),
      }],
    }), { status: 200, headers: { "Content-Type": "application/json" } });
  };

  const response = await handleRequest(
    new Request("https://updates.example.workers.dev/v1/updates/latest"),
    {
      ASKDUBE_RELEASES_TOKEN: "server-only-token",
      ASKDUBE_RELEASES_OWNER: "VuDube",
      ASKDUBE_RELEASES_REPOSITORY: "AskDubeAndroid2.0",
    },
    mockFetch
  );

  assert.equal(response.status, 200);
  assert.equal(requestHeaders.get("Authorization"), "Bearer server-only-token");
  const manifest = await response.json();
  assert.equal(manifest.versionName, "1.4.2");
  assert.equal(manifest.versionCode, 1042);
  assert.equal(manifest.apkSizeBytes, 987654);
  assert.equal(manifest.sha256, "a".repeat(64));
  assert.equal(manifest.downloadUrl, "https://updates.example.workers.dev/v1/updates/apk");
  assert.equal(JSON.stringify(manifest).includes("server-only-token"), false);
});

test("GET /v1/updates/latest supports public repositories without a GitHub token", async () => {
  clearRateLimitsForTesting();
  let requestHeaders;
  const mockFetch = async (_input, init = {}) => {
    requestHeaders = new Headers(init.headers);
    return new Response(JSON.stringify({
      tag_name: "v1.4.2",
      body: "Android versionCode: 1042",
      draft: false,
      prerelease: false,
      assets: [{
        id: 77,
        name: "AskDube-1.4.2.apk",
        size: 987654,
        digest: "sha256:" + "c".repeat(64),
      }],
    }), { status: 200 });
  };
  const response = await handleRequest(
    new Request("https://updates.example.workers.dev/v1/updates/latest"),
    {
      ASKDUBE_RELEASES_OWNER: "VuDube",
      ASKDUBE_RELEASES_REPOSITORY: "AskDubeAndroid2.0",
    },
    mockFetch
  );
  assert.equal(response.status, 200);
  assert.equal(requestHeaders.has("Authorization"), false);
  assert.equal((await response.json()).sha256, "c".repeat(64));
});

test("GET /v1/updates/latest fails closed when release distribution is not configured", async () => {
  clearRateLimitsForTesting();
  const response = await handleRequest(
    new Request("https://updates.example.workers.dev/v1/updates/latest"),
    {}
  );
  assert.equal(response.status, 503);
  assert.equal((await response.json()).ok, false);
});

test("GET /v1/updates/apk streams the exact APK through a trusted GitHub asset redirect", async () => {
  clearRateLimitsForTesting();
  const calls = [];
  const mockFetch = async (input, init = {}) => {
    const url = String(input);
    calls.push({ url, init });
    if (url.endsWith("/releases/latest")) {
      return new Response(JSON.stringify({
        tag_name: "v1.4.2",
        body: "Android versionCode: 1042",
        draft: false,
        prerelease: false,
        assets: [{
          id: 77,
          name: "AskDube-1.4.2.apk",
          size: 4,
          digest: "sha256:" + "b".repeat(64),
        }],
      }), { status: 200 });
    }
    if (url.endsWith("/releases/assets/77")) {
      assert.equal(init.redirect, "manual");
      assert.equal(new Headers(init.headers).get("Authorization"), "Bearer server-only-token");
      return new Response(null, {
        status: 302,
        headers: { Location: "https://release-assets.githubusercontent.com/askdube/release.apk?token=temporary" },
      });
    }
    assert.equal(url, "https://release-assets.githubusercontent.com/askdube/release.apk?token=temporary");
    assert.equal(new Headers(init.headers).has("Authorization"), false);
    return new Response(new Uint8Array([0x50, 0x4b, 0x03, 0x04]), {
      status: 200,
      headers: { "Content-Length": "4" },
    });
  };

  const response = await handleRequest(
    new Request("https://updates.example.workers.dev/v1/updates/apk"),
    {
      ASKDUBE_RELEASES_TOKEN: "server-only-token",
      ASKDUBE_RELEASES_OWNER: "VuDube",
      ASKDUBE_RELEASES_REPOSITORY: "AskDubeAndroid2.0",
    },
    mockFetch
  );

  assert.equal(response.status, 200);
  assert.equal(response.headers.get("Content-Type"), "application/vnd.android.package-archive");
  assert.equal(response.headers.get("Content-Disposition"), 'attachment; filename="AskDube-1.4.2.apk"');
  assert.equal(response.headers.get("X-AskDube-SHA256"), "b".repeat(64));
  assert.deepEqual(Array.from(new Uint8Array(await response.arrayBuffer())), [0x50, 0x4b, 0x03, 0x04]);
  assert.equal(calls.length, 3);
});

test("GET /v1/updates/apk rejects untrusted asset redirects", async () => {
  clearRateLimitsForTesting();
  let assetFetches = 0;
  const mockFetch = async (input) => {
    const url = String(input);
    if (url.endsWith("/releases/latest")) {
      return new Response(JSON.stringify({
        tag_name: "v1.4.2",
        body: "Android versionCode: 1042",
        draft: false,
        prerelease: false,
        assets: [{
          id: 77,
          name: "AskDube-1.4.2.apk",
          size: 4,
          digest: "sha256:" + "c".repeat(64),
        }],
      }), { status: 200 });
    }
    assetFetches += 1;
    return new Response(null, {
      status: 302,
      headers: { Location: "https://attacker.example/evil.apk" },
    });
  };

  const response = await handleRequest(
    new Request("https://updates.example.workers.dev/v1/updates/apk"),
    {
      ASKDUBE_RELEASES_TOKEN: "server-only-token",
      ASKDUBE_RELEASES_OWNER: "VuDube",
      ASKDUBE_RELEASES_REPOSITORY: "AskDubeAndroid2.0",
    },
    mockFetch
  );
  assert.equal(response.status, 502);
  assert.equal(assetFetches, 1);
});
