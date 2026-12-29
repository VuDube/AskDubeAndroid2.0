import type { GatewaySearchHit } from "./brave.ts";

async function readHtmlLimited(response: Response, maxBytes: number): Promise<string> {
  const reader = response.body?.getReader();
  if (!reader) return "";
  const decoder = new TextDecoder("utf-8", { fatal: false });
  let receivedBytes = 0;
  let html = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      receivedBytes += value.byteLength;
      if (receivedBytes > maxBytes) {
        await reader.cancel("SAFLII search response size limit exceeded.");
        return "";
      }
      html += decoder.decode(value, { stream: true });
    }
    return html + decoder.decode();
  } finally {
    reader.releaseLock();
  }
}

export function isAllowedOfficialHost(rawUrl: string, allowListCsv: string): boolean {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== "https:") return false;
    const host = parsed.hostname.toLowerCase();
    const allowed = allowListCsv
      .split(",")
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean);
    return allowed.includes(host);
  } catch {
    return false;
  }
}

export async function searchSafliiPortal(
  query: string,
  limit: number,
  fetchFn: typeof fetch = fetch
): Promise<GatewaySearchHit[]> {
  const encoded = encodeURIComponent(query);
  const target = `https://www.saflii.org/cgi-bin/sinosrch.cgi?query=${encoded}`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 6500);
  try {
    const res = await fetchFn(target, {
      method: "GET",
      headers: { "User-Agent": "AskDube-Gateway/1.1" },
      redirect: "manual",
      signal: controller.signal,
    });
    if (!res.ok || (res.status >= 300 && res.status < 400)) return [];
    const declaredLength = Number(res.headers.get("Content-Length") ?? 0);
    if (Number.isFinite(declaredLength) && declaredLength > 40_000) return [];
    const html = await readHtmlLimited(res, 40_000);
    if (!html) return [];
    const hits: GatewaySearchHit[] = [];
    const linkRe = /<a[^>]+href="([^"]+)"[^>]*>([^<]{8,140})<\/a>/gi;
    let m: RegExpExecArray | null;
    while ((m = linkRe.exec(html)) !== null && hits.length < limit) {
      const href = m[1];
      const title = m[2].trim();
      if (!href.toLowerCase().includes("/za/cases/")) continue;
      const fullUrl = href.startsWith("http") ? href : `https://www.saflii.org${href}`;
      hits.push({
        title,
        url: fullUrl,
        publisher: "SAFLII",
        sourceType: "judgment",
        snippet: `Judgment index match on SAFLII for "${query}". Open URL to inspect ratio and subsequent treatment.`,
        publishedDate: "",
        providerName: "saflii_official",
        authorityStatus: "Primary Source Candidate (Unverified)",
        currentnessStatus: "Currentness Unknown — Verify Subsequent Treatment",
      });
    }
    return hits;
  } catch {
    return [];
  } finally {
    clearTimeout(timeout);
  }
}

export function stripHtmlToText(html: string): { title: string; text: string } {
  const titleMatch = /<title[^>]*>([\s\S]*?)<\/title>/i.exec(html);
  const title = titleMatch ? titleMatch[1].replace(/\s+/g, " ").trim().slice(0, 180) : "Retrieved Document";
  const withoutScripts = html
    .replace(/<script[\s\S]*?<\/script>/gi, " ")
    .replace(/<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  return { title, text: withoutScripts };
}
