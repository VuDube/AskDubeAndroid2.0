import test from "node:test";
import assert from "node:assert/strict";
import {
  clearRateLimitsForTesting,
  containsSensitivePayload,
  handleRequest,
} from "../src/index.ts";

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

test("POST /v1/research/search rejects SA 13-digit ID numbers and oversized document dumps", async () => {
  clearRateLimitsForTesting();
  const piiRes = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "bail application for 9001015009087" }),
    }),
    {}
  );
  assert.equal(piiRes.status, 422);

  const longRes = await handleRequest(
    new Request("https://gateway.example.workers.dev/v1/research/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "a".repeat(400) }),
    }),
    {}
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
    { BRAVE_API_KEY: "test-brave-key" },
    mockFetch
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
    {}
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
    {},
    allowedFetch
  );
  assert.equal(okRes.status, 200);
  const okJson = await okRes.json();
  assert.equal(okJson.title, "Lubaxa");
  assert.match(okJson.extractedText, /Judgment paragraph 1/);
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
  const env = { RATE_LIMIT_MAX_PER_MIN: "2" };
  const r1 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }));
  const r2 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }));
  const r3 = await handleRequest(makeReq(), env, async () => new Response("ok", { status: 200 }));
  assert.equal(r1.status, 200);
  assert.equal(r2.status, 200);
  assert.equal(r3.status, 429);
});
