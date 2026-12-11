export interface GatewaySearchHit {
  title: string;
  url: string;
  publisher: string;
  sourceType: string;
  snippet: string;
  publishedDate: string;
  providerName: string;
  authorityStatus: string;
  currentnessStatus: string;
}

export async function searchBrave(
  query: string,
  apiKey: string,
  limit: number,
  fetchFn: typeof fetch = fetch
): Promise<GatewaySearchHit[]> {
  const endpoint = `https://api.search.brave.com/res/v1/web/search?q=${encodeURIComponent(
    `${query} site:saflii.org OR site:gov.za OR site:judiciary.org.za`
  )}&count=${Math.min(Math.max(limit, 1), 10)}`;

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 7500);
  try {
    const res = await fetchFn(endpoint, {
      method: "GET",
      headers: {
        Accept: "application/json",
        "X-Subscription-Token": apiKey,
      },
      signal: controller.signal,
    });
    if (!res.ok) {
      throw new Error(`Brave Search provider returned HTTP ${res.status}`);
    }
    const data = (await res.json()) as {
      web?: { results?: Array<{ title?: string; url?: string; description?: string; age?: string }> };
    };
    const items = data.web?.results ?? [];
    return items.map((item) => {
      const url = item.url ?? "";
      const publisher = inferPublisher(url);
      return {
        title: (item.title ?? "Untitled Search Result").slice(0, 180),
        url,
        publisher,
        sourceType: inferSourceType(url),
        snippet: (item.description ?? "").slice(0, 480),
        publishedDate: item.age ?? "",
        providerName: "brave",
        authorityStatus: "Search Result Candidate (Unverified)",
        currentnessStatus: "Currentness Unknown — Verify Subsequent Treatment",
      };
    });
  } finally {
    clearTimeout(timeout);
  }
}

function inferPublisher(url: string): string {
  const lower = url.toLowerCase();
  if (lower.includes("saflii.org")) return "SAFLII";
  if (lower.includes("judiciary.org.za")) return "Office of the Chief Justice";
  if (lower.includes("gov.za")) return "Government of South Africa";
  return "External Web Source";
}

function inferSourceType(url: string): string {
  const lower = url.toLowerCase();
  if (lower.includes("/acts/") || lower.includes("legislation")) return "legislation";
  if (lower.includes("/cases/") || lower.includes("judgment")) return "judgment";
  return "reference";
}
