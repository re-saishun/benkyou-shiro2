const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

const VALID_IDS = new Set(["megumi", "rai"]);

// Simple in-memory sliding-window rate limiter per instance
const rateLimitMap = new Map<string, { count: number; resetAt: number }>();
const RATE_LIMIT_MAX = 20;
const RATE_LIMIT_WINDOW_MS = 60_000;

function checkRateLimit(key: string): boolean {
  const now = Date.now();
  const entry = rateLimitMap.get(key);
  if (!entry || now > entry.resetAt) {
    rateLimitMap.set(key, { count: 1, resetAt: now + RATE_LIMIT_WINDOW_MS });
    return true;
  }
  if (entry.count >= RATE_LIMIT_MAX) {
    return false;
  }
  entry.count += 1;
  return true;
}

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function normalizeGithubUrl(rawUrl: string): string {
  const trimmed = rawUrl.trim();
  const blobMatch = trimmed.match(
    /^https:\/\/github\.com\/([^/]+)\/([^/]+)\/blob\/([^/]+)\/(.+)$/
  );
  if (blobMatch) {
    return `https://raw.githubusercontent.com/${blobMatch[1]}/${blobMatch[2]}/${blobMatch[3]}/${blobMatch[4]}`;
  }
  return trimmed;
}

function resolveVrmUrl(id: string): string {
  const specificKey = id === "megumi" ? "VRM_MEGUMI_URL" : "VRM_RAI_URL";
  const specificUrl = Deno.env.get(specificKey)?.trim() ?? "";
  if (specificUrl) {
    return normalizeGithubUrl(specificUrl);
  }

  const vrmBaseUrl = Deno.env.get("VRM_REPO_URL")?.trim() ?? "";
  if (vrmBaseUrl) {
    const cleanBase = normalizeGithubUrl(vrmBaseUrl).replace(/\/+$/, "");
    return `${cleanBase}/${id}.vrm`;
  }

  const rawRepo = Deno.env.get("GITHUB_REPO")?.trim() ?? "";
  if (rawRepo) {
    const slug = rawRepo
      .replace(/^https?:\/\/github\.com\//, "")
      .replace(/^\/+|\/+$/g, "");
    const parts = slug.split("/");
    if (parts.length < 2) {
      throw new Error("GITHUB_REPO must be in 'owner/repo' format.");
    }
    const [owner, repo] = parts;
    const branch = Deno.env.get("GITHUB_BRANCH")?.trim() || "main";
    const folder = Deno.env.get("VRM_FOLDER")?.trim().replace(/^\/+|\/+$/g, "") || "vrm";
    return `https://raw.githubusercontent.com/${owner}/${repo}/${branch}/${folder}/${id}.vrm`;
  }

  throw new Error(
    "Neither VRM_MEGUMI_URL/VRM_RAI_URL, VRM_REPO_URL, nor GITHUB_REPO is configured in Supabase Secrets."
  );
}

async function fetchGithubVrm(url: string, token: string, method: "GET" | "HEAD"): Promise<Response> {
  const headers: Record<string, string> = {
    Accept: "application/octet-stream",
    "User-Agent": "Benkyou-Shiro-Edge/1.0",
  };
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }
  return await fetch(url, { method, headers });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "GET" && req.method !== "POST") {
    return jsonResponse(405, { error: "Method not allowed" });
  }

  const clientIp = req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() || "unknown";
  if (!checkRateLimit(clientIp)) {
    return jsonResponse(429, { error: "Too many VRM requests. Please wait a moment." });
  }

  const url = new URL(req.url);
  let id = (url.searchParams.get("id") ?? "").trim().toLowerCase();
  let action = (url.searchParams.get("action") ?? "download").trim().toLowerCase();

  if (req.method === "POST") {
    try {
      const body = await req.json();
      if (typeof body.id === "string") id = body.id.trim().toLowerCase();
      if (typeof body.action === "string") action = body.action.trim().toLowerCase();
    } catch {
      // ignore empty body
    }
  }

  if (!VALID_IDS.has(id)) {
    return jsonResponse(400, { error: "Invalid character id. Allowed: megumi, rai." });
  }

  let targetUrl: string;
  try {
    targetUrl = resolveVrmUrl(id);
  } catch (err) {
    return jsonResponse(500, {
      error: err instanceof Error ? err.message : "VRM repository is not configured.",
    });
  }

  const githubToken = Deno.env.get("GITHUB_TOKEN")?.trim() ?? "";

  if (action === "check") {
    const headResp = await fetchGithubVrm(targetUrl, githubToken, "HEAD");
    if (!headResp.ok) {
      return jsonResponse(headResp.status === 404 ? 404 : 502, {
        available: false,
        id,
        error: `VRM file unavailable (HTTP ${headResp.status}).`,
      });
    }
    const contentLength = Number.parseInt(headResp.headers.get("content-length") ?? "0", 10) || 0;
    const etag = headResp.headers.get("etag") ?? "";
    return jsonResponse(200, {
      available: true,
      id,
      size: contentLength,
      version: etag.replace(/"/g, ""),
    });
  }

  // Stream VRM binary directly without exposing private repo URLs or GITHUB_TOKEN
  const ghResponse = await fetchGithubVrm(targetUrl, githubToken, "GET");
  if (!ghResponse.ok || !ghResponse.body) {
    return jsonResponse(ghResponse.status === 404 ? 404 : 502, {
      error: `Failed to fetch VRM model (${ghResponse.status}).`,
    });
  }

  const headers = new Headers(corsHeaders);
  headers.set("Content-Type", "model/gltf-binary");
  const contentLength = ghResponse.headers.get("content-length");
  if (contentLength) {
    headers.set("Content-Length", contentLength);
  }
  const etag = ghResponse.headers.get("etag");
  if (etag) {
    headers.set("ETag", etag);
  }
  headers.set("Cache-Control", "public, max-age=3600");

  return new Response(ghResponse.body, {
    status: 200,
    headers,
  });
});
