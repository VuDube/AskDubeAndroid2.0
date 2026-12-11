import type { GatewaySearchHit } from "./brave.ts";

export async function searchExa(
  query: string,
  apiKey: string,
  limit: number,
  fetchFn: typeof fetch = fetch
): Promise<GatewaySearchHit[]> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try {
    const res = await fetchFn("https://api.exa.ai/search", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-api-key": apiKey,
      },
      body: JSON.stringify({
        query,
        numResults: Math.min(Math.max(limit, 1), 10),
        includeDomains: ["saflii.org", "gov.za", "judiciary.org.za", "justice.gov.za"],
        contents: { text: { maxCharacters: 450 } },
      }),
      signal: controller.signal,
    });
    if (!res.ok) {
      throw new Error(`Exa Search provider returned HTTP ${res.status}`);
    }
    const data = (await res.json()) as {
      results?: Array<{ title?: string; url?: string; text?: string; publishedDate?: string }>;
    };
    const items = data.results ?? [];
    return items.map((item) => ({
      title: (item.title ?? "Untitled Legal Result").slice(0, 180),
      url: item.url ?? "",
      publisher: item.url?.includes("saflii") ? "SAFLII (via Exa)" : "Primary Portal (via Exa)",
      sourceType: item.url?.includes("acts") ? "legislation" : "judgment",
      snippet: (item.text ?? "").slice(0, 480),
      publishedDate: item.publishedDate ?? "",
      providerName: "exa",
      authorityStatus: "Search Result Candidate (Unverified)",
      currentnessStatus: "Currentness Unknown — Verify Subsequent Treatment",
    }));
  } finally {
    clearTimeout(timeout);
  }
}
