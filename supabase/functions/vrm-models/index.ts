const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

const VALID_IDS = new Set(["megumi", "rai"]);

const rateLimitMap = new Map<string, { count: number; resetAt: number }>();
const RATE_LIMIT_MAX = 40;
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
  const match = trimmed.match(
    /^https:\/\/github\.com\/([^/]+)\/([^/]+)\/(?:blob|raw|tree)\/([^/]+)\/(.+)$/i
  );
  if (match) {
    return `https://raw.githubusercontent.com/${match[1]}/${match[2]}/${match[3]}/${match[4]}`;
  }
  return trimmed;
}

function extractCoordsFromUrl(url: string): { owner: string; repo: string; branch: string; folder: string } | null {
  const match = url.trim().match(
    /^https:\/\/(?:github\.com|raw\.githubusercontent\.com)\/([^/]+)\/([^/]+)\/(?:blob\/|raw\/|tree\/)?([^/]+)\/(.+)\/[^/]+\.vrm$/i
  );
  if (match) {
    return { owner: match[1], repo: match[2], branch: match[3], folder: match[4] };
  }
  return null;
}

function getRepoCoordinates(): { owner: string; repo: string; branch: string; folder?: string } | null {
  const rawRepo = Deno.env.get("GITHUB_REPO")?.trim() ?? "";
  if (rawRepo) {
    const slug = rawRepo
      .replace(/^https?:\/\/github\.com\//, "")
      .replace(/^\/+|\/+$/g, "");
    const parts = slug.split("/");
    if (parts.length >= 2) {
      const branch = Deno.env.get("GITHUB_BRANCH")?.trim() || "main";
      return { owner: parts[0], repo: parts[1], branch };
    }
  }

  // Auto-deduce from VRM_RAI_URL or VRM_MEGUMI_URL if GITHUB_REPO not set
  const anyUrl = Deno.env.get("VRM_RAI_URL")?.trim() || Deno.env.get("VRM_MEGUMI_URL")?.trim() || Deno.env.get("VRM_REPO_URL")?.trim() || "";
  if (anyUrl) {
    const extracted = extractCoordsFromUrl(anyUrl);
    if (extracted) {
      return extracted;
    }
  }

  return null;
}

function buildCandidateUrls(id: string): string[] {
  const candidates: string[] = [];
  const capitalized = id.charAt(0).toUpperCase() + id.slice(1);
  const fileNames = id === "megumi"
    ? ["megumi.vrm", "Megumi.vrm", "megumicchi.vrm", "Megumicchi.vrm"]
    : ["rai.vrm", "Rai.vrm"];

  const specificKey = id === "megumi" ? "VRM_MEGUMI_URL" : "VRM_RAI_URL";
  let specificVal = Deno.env.get(specificKey)?.trim() ?? "";

  // Auto-deduce Megumi from Rai or Rai from Megumi if only one was provided
  if (!specificVal) {
    const otherKey = id === "megumi" ? "VRM_RAI_URL" : "VRM_MEGUMI_URL";
    const otherVal = Deno.env.get(otherKey)?.trim() ?? "";
    if (otherVal) {
      if (id === "megumi") {
        specificVal = otherVal.replace(/rai\.vrm/i, "megumi.vrm");
      } else {
        specificVal = otherVal.replace(/megumi(?:cchi)?\.vrm/i, "rai.vrm");
      }
    }
  }

  if (specificVal) {
    if (specificVal.startsWith("http://") || specificVal.startsWith("https://")) {
      const normalized = normalizeGithubUrl(specificVal);
      if (!candidates.includes(normalized)) candidates.push(normalized);
      for (const fn of fileNames) {
        const alt = normalized.replace(/[^/]+\.vrm$/i, fn);
        if (!candidates.includes(alt)) candidates.push(alt);
      }
    } else {
      const coords = getRepoCoordinates();
      if (coords) {
        const cleanPath = specificVal.replace(/^\/+/, "");
        const base = `https://raw.githubusercontent.com/${coords.owner}/${coords.repo}/${coords.branch}`;
        const full = `${base}/${cleanPath}`;
        if (!candidates.includes(full)) candidates.push(full);
        for (const fn of fileNames) {
          const alt = full.replace(/[^/]+\.vrm$/i, fn);
          if (!candidates.includes(alt)) candidates.push(alt);
        }
      }
    }
  }

  const vrmBaseUrl = Deno.env.get("VRM_REPO_URL")?.trim() ?? "";
  if (vrmBaseUrl) {
    const cleanBase = normalizeGithubUrl(vrmBaseUrl).replace(/\/+$/, "");
    for (const fn of fileNames) {
      const direct = `${cleanBase}/${fn}`;
      if (!candidates.includes(direct)) candidates.push(direct);
      const withDataVrm = `${cleanBase}/Data/Vrm/${fn}`;
      if (!candidates.includes(withDataVrm)) candidates.push(withDataVrm);
      const withVrm = `${cleanBase}/vrm/${fn}`;
      if (!candidates.includes(withVrm)) candidates.push(withVrm);
    }
  }

  const coords = getRepoCoordinates();
  if (coords) {
    const customFolder = Deno.env.get("VRM_FOLDER")?.trim().replace(/^\/+|\/+$/g, "");
    const foldersToTry = [
      ...(customFolder ? [customFolder] : []),
      ...(coords.folder ? [coords.folder] : []),
      "Data/Vrm",
      "data/vrm",
      "Data/VRM",
      "vrm",
      "VRM",
      "models/vrm",
      ""
    ];

    for (const folder of foldersToTry) {
      for (const fn of fileNames) {
        const pathPart = folder ? `${folder}/${fn}` : fn;
        const candidate = `https://raw.githubusercontent.com/${coords.owner}/${coords.repo}/${coords.branch}/${pathPart}`;
        if (!candidates.includes(candidate)) {
          candidates.push(candidate);
        }
      }
    }
  }

  return candidates;
}

function isGithubHost(rawUrl: string): boolean {
  try {
    const host = new URL(rawUrl).hostname.toLowerCase();
    return host === "github.com" || host === "raw.githubusercontent.com" || host === "api.github.com";
  } catch {
    return false;
  }
}

function isPreSignedStorageUrl(rawUrl: string): boolean {
  try {
    const parsed = new URL(rawUrl);
    return parsed.pathname.includes("/storage/v1/object/sign/") && parsed.searchParams.has("token");
  } catch {
    return false;
  }
}

async function fetchCandidate(url: string, token: string, method: "GET" | "HEAD"): Promise<Response> {
  const cleanToken = isGithubHost(url) ? token.trim() : "";
  const authHeaders: (string | null)[] = cleanToken
    ? [
        cleanToken.startsWith("token ") || cleanToken.startsWith("Bearer ")
          ? cleanToken
          : `token ${cleanToken}`,
        cleanToken.startsWith("Bearer ") ? cleanToken : `Bearer ${cleanToken}`
      ]
    : [null];

  for (const authHeader of authHeaders) {
    const headers: Record<string, string> = {
      Accept: "application/octet-stream",
      "User-Agent": "Benkyou-Shiro-Edge/1.0",
    };
    if (authHeader) {
      headers["Authorization"] = authHeader;
    }
    try {
      const resp = await fetch(url, { method, headers });
      if (resp.ok) {
        return resp;
      }
      if (resp.status !== 404 && resp.status !== 401) {
        return resp;
      }
    } catch {
      // continue to next auth/candidate
    }
  }

  return new Response(null, { status: 404 });
}

async function tryCreateStorageSignedUrl(id: string): Promise<string | null> {
  const supabaseUrl = Deno.env.get("SUPABASE_URL")?.trim()?.replace(/\/+$/, "") ?? "";
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")?.trim() ?? "";
  if (!supabaseUrl || !serviceKey) return null;

  const bucket = Deno.env.get("VRM_STORAGE_BUCKET")?.trim() || "vrm";
  const capitalized = id.charAt(0).toUpperCase() + id.slice(1);
  const objectNames = id === "megumi"
    ? ["megumi.vrm", "Megumi.vrm", "Data/Vrm/megumi.vrm"]
    : ["rai.vrm", "Rai.vrm", "Data/Vrm/rai.vrm"];

  for (const objectName of objectNames) {
    try {
      const signEndpoint = `${supabaseUrl}/storage/v1/object/sign/${bucket}/${objectName}`;
      const resp = await fetch(signEndpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "apikey": serviceKey,
          "Authorization": `Bearer ${serviceKey}`,
        },
        body: JSON.stringify({ expiresIn: 600 }),
      });
      if (resp.ok) {
        const data = await resp.json();
        const signedPath = typeof data.signedURL === "string"
          ? data.signedURL
          : (typeof data.signedUrl === "string" ? data.signedUrl : null);
        if (signedPath) {
          if (signedPath.startsWith("http")) return signedPath;
          const prefix = signedPath.startsWith("/storage/v1") ? "" : "/storage/v1";
          return `${supabaseUrl}${prefix}${signedPath.startsWith("/") ? "" : "/"}${signedPath}`;
        }
      }
    } catch {
      // try next objectName
    }
  }
  return null;
}

Deno.serve(async (req: Request) => {
  try {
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

    const candidateUrls = buildCandidateUrls(id);
    const githubToken = Deno.env.get("GITHUB_TOKEN")?.trim() ?? "";

    if (action === "check") {
      // 1. Check Supabase Storage bucket ('vrm') first if file exists there
      const storageSigned = await tryCreateStorageSignedUrl(id);
      if (storageSigned) {
        const headResp = await fetchCandidate(storageSigned, "", "HEAD");
        if (headResp.ok) {
          const contentLength = Number.parseInt(headResp.headers.get("content-length") ?? "0", 10) || 0;
          const etag = headResp.headers.get("etag") ?? "";
          return jsonResponse(200, {
            available: true,
            id,
            size: contentLength,
            version: etag.replace(/"/g, ""),
          });
        }
      }

      // 2. Check configured URL / GitHub candidates
      for (const targetUrl of candidateUrls) {
        const headResp = await fetchCandidate(targetUrl, githubToken, "HEAD");
        if (headResp.ok) {
          const contentLength = Number.parseInt(headResp.headers.get("content-length") ?? "0", 10) || 0;
          const etag = headResp.headers.get("etag") ?? "";
          return jsonResponse(200, {
            available: true,
            id,
            size: contentLength,
            version: etag.replace(/"/g, ""),
          });
        }
      }

      return jsonResponse(404, {
        available: false,
        id,
        error: `Model '${id}' tidak ditemukan di Storage bucket 'vrm' maupun repositori GitHub.`,
      });
    }

    // 1. Prefer fresh short-lived signed URL from Supabase Storage bucket ('vrm') if present
    const storageSigned = await tryCreateStorageSignedUrl(id);
    if (storageSigned) {
      return jsonResponse(200, { signedUrl: storageSigned });
    }

    // 2. Try configured URL / GitHub candidates
    for (const targetUrl of candidateUrls) {
      if (isPreSignedStorageUrl(targetUrl)) {
        return jsonResponse(200, { signedUrl: targetUrl });
      }
      const ghResponse = await fetchCandidate(targetUrl, githubToken, "GET");
      if (ghResponse.ok && ghResponse.body) {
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
      }
    }

    return jsonResponse(404, {
      error: `Model '${id}' tidak ditemukan. Pastikan file ada di Supabase Storage bucket 'vrm' atau repositori GitHub.`,
    });
  } catch (err) {
    return jsonResponse(500, {
      error: err instanceof Error ? err.message : "Terjadi kesalahan internal pada Edge Function.",
    });
  }
});
