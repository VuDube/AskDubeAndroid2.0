export interface PasskeyChallengeEnv {
  PASSKEY_RP_ID?: string;
  PASSKEY_ORIGIN?: string;
}

function randomBase64Url(byteLen = 32): string {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  let bin = "";
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export async function handlePasskeyEndpoint(
  pathname: string,
  method: string,
  body: Record<string, unknown>,
  env: PasskeyChallengeEnv
): Promise<{ status: number; payload: Record<string, unknown> }> {
  if (method !== "POST") {
    return { status: 405, payload: { ok: false, error: "Method not allowed" } };
  }

  const rpId = (env.PASSKEY_RP_ID ?? "").trim();
  const origin = (env.PASSKEY_ORIGIN ?? "").trim();
  if (!rpId || !origin) {
    return {
      status: 503,
      payload: {
        ok: false,
        error: "Passkey WebAuthn Relying Party (PASSKEY_RP_ID / PASSKEY_ORIGIN) is not configured on this gateway.",
      },
    };
  }

  if (pathname === "/v1/auth/passkeys/register/challenge") {
    const userName = String(body.userName ?? "practitioner@askdube.local").slice(0, 120);
    const displayName = String(body.displayName ?? "AskDube Practitioner").slice(0, 120);
    const challenge = randomBase64Url(32);
    const userId = randomBase64Url(16);
    return {
      status: 200,
      payload: {
        ok: true,
        publicKeyCredentialCreationOptions: {
          challenge,
          rp: { name: "AskDube Legal Workspace", id: rpId },
          user: { id: userId, name: userName, displayName },
          pubKeyCredParams: [
            { type: "public-key", alg: -7 },
            { type: "public-key", alg: -257 },
          ],
          timeout: 60000,
          attestation: "none",
          authenticatorSelection: {
            residentKey: "required",
            userVerification: "required",
          },
        },
      },
    };
  }

  if (pathname === "/v1/auth/passkeys/login/challenge") {
    return {
      status: 200,
      payload: {
        ok: true,
        publicKeyCredentialRequestOptions: {
          challenge: randomBase64Url(32),
          rpId,
          timeout: 60000,
          userVerification: "required",
        },
      },
    };
  }

  if (pathname === "/v1/auth/passkeys/register/verify" || pathname === "/v1/auth/passkeys/login/verify") {
    const credentialJson = body.credentialJson;
    if (typeof credentialJson !== "string" || credentialJson.length < 16 || credentialJson.length > 32_768) {
      return { status: 400, payload: { ok: false, error: "Invalid WebAuthn credential assertion payload." } };
    }
    let parsed: Record<string, unknown>;
    try {
      parsed = JSON.parse(credentialJson) as Record<string, unknown>;
    } catch {
      return { status: 400, payload: { ok: false, error: "Malformed WebAuthn credential JSON." } };
    }
    const credentialId = String(parsed.id ?? "");
    const responseObj = parsed.response as Record<string, unknown> | undefined;
    if (!credentialId || !responseObj || typeof responseObj.clientDataJSON !== "string") {
      return { status: 400, payload: { ok: false, error: "Missing required WebAuthn response fields (id/clientDataJSON)." } };
    }
    return {
      status: 200,
      payload: {
        ok: true,
        verified: false,
        credentialId,
        rpId,
        note: "Assertion structure validated; bind durable challenge store + COSE signature check in Cloudflare KV/D1 before production multi-user login.",
      },
    };
  }

  return { status: 404, payload: { ok: false, error: "Unknown passkey route." } };
}
