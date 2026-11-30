const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

interface CatalogConfig {
  catalogUrl: string;
  baseRawUrl: string;
  owner: string;
  repo: string;
  branch: string;
  catalogPath: string;
}

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function resolveCatalogConfig(): CatalogConfig {
  const rawCatalogUrl = Deno.env.get("GITHUB_GRAMMAR_CATALOG_URL")?.trim() ?? "";
  const rawRepo = Deno.env.get("GITHUB_REPO")?.trim() ?? "";

  if (rawCatalogUrl) {
    // Normalize github.com/owner/repo/blob/branch/path -> raw.githubusercontent.com
    const blobMatch = rawCatalogUrl.match(
      /^https:\/\/github\.com\/([^/]+)\/([^/]+)\/blob\/([^/]+)\/(.+)$/
    );
    const normalized = blobMatch
      ? `https://raw.githubusercontent.com/${blobMatch[1]}/${blobMatch[2]}/${blobMatch[3]}/${blobMatch[4]}`
      : rawCatalogUrl;

    const rawMatch = normalized.match(
      /^https:\/\/raw\.githubusercontent\.com\/([^/]+)\/([^/]+)\/([^/]+)\/(.+)$/
    );
    if (rawMatch) {
      const [, owner, repo, branch, catalogPath] = rawMatch;
      const dir = catalogPath.includes("/")
        ? catalogPath.slice(0, catalogPath.lastIndexOf("/"))
        : "";
      const baseRawUrl = dir
        ? `https://raw.githubusercontent.com/${owner}/${repo}/${branch}/${dir}`
        : `https://raw.githubusercontent.com/${owner}/${repo}/${branch}`;
      return { catalogUrl: normalized, baseRawUrl, owner, repo, branch, catalogPath };
    }

    throw new Error(
      "GITHUB_GRAMMAR_CATALOG_URL must be a raw.githubusercontent.com or github.com blob HTTPS URL."
    );
  }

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
    const catalogPath =
      Deno.env.get("GITHUB_GRAMMAR_CATALOG_PATH")?.trim().replace(/^\/+/, "") ||
      "catalog.json";
    const baseRawUrl = `https://raw.githubusercontent.com/${owner}/${repo}/${branch}`;
    const catalogUrl = `${baseRawUrl}/${catalogPath}`;
    return { catalogUrl, baseRawUrl, owner, repo, branch, catalogPath };
  }

  throw new Error(
    "Neither GITHUB_GRAMMAR_CATALOG_URL nor GITHUB_REPO is configured in Supabase Secrets."
  );
}

function sanitizePackPath(rawPath: string, config: CatalogConfig): string {
  let candidate = rawPath.trim();
  if (!candidate) {
    throw new Error("Pack path is required.");
  }

  // Allow relative paths or full URLs belonging strictly to the configured owner/repo
  if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
    let parsed: URL;
    try {
      parsed = new URL(candidate);
    } catch {
      throw new Error("Invalid pack path URL.");
    }
    if (
      parsed.protocol !== "https:" ||
      parsed.hostname !== "raw.githubusercontent.com"
    ) {
      throw new Error("Pack path outside allowed private repository host.");
    }
    const prefix = `/${config.owner}/${config.repo}/`;
    if (!parsed.pathname.startsWith(prefix)) {
      throw new Error("Pack path outside configured repository.");
    }
    // Extract path after /{owner}/{repo}/{branch}/
    const rest = parsed.pathname.slice(prefix.length);
    const branchSep = rest.indexOf("/");
    if (branchSep <= 0) {
      throw new Error("Invalid repository file path.");
    }
    candidate = rest.slice(branchSep + 1);
  }

  if (
    candidate.includes("..") ||
    candidate.includes("\\") ||
    candidate.includes("@") ||
    candidate.includes("://") ||
    candidate.startsWith("/")
  ) {
    throw new Error("Invalid pack path.");
  }

  if (!/^[A-Za-z0-9._/-]+\.json$/i.test(candidate)) {
    throw new Error("Pack path must point to a .json file inside the repository.");
  }

  const catalogDir = config.catalogPath.includes("/")
    ? config.catalogPath.slice(0, config.catalogPath.lastIndexOf("/"))
    : "";

  // Check if path already starts cleanly from repo root or is relative to catalog directory
  if (catalogDir && !candidate.startsWith(`${catalogDir}/`)) {
    return `${config.baseRawUrl}/${candidate}`;
  }
  return `https://raw.githubusercontent.com/${config.owner}/${config.repo}/${config.branch}/${candidate}`;
}

async function fetchPrivateGithubFile(url: string, token: string): Promise<Response> {
  const headers: Record<string, string> = {
    Accept: "application/vnd.github.raw+json, application/json",
    "User-Agent": "Benkyou-Shiro-Edge/1.0",
  };
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }
  return await fetch(url, { headers });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "GET" && req.method !== "POST") {
    return jsonResponse(405, { error: "Method not allowed" });
  }

  let config: CatalogConfig;
  try {
    config = resolveCatalogConfig();
  } catch (err) {
    return jsonResponse(500, {
      error: err instanceof Error ? err.message : "Grammar catalog not configured.",
    });
  }

  const githubToken = Deno.env.get("GITHUB_TOKEN")?.trim() ?? "";

  const url = new URL(req.url);
  let action = url.searchParams.get("action") ?? "catalog";
  let packPath = url.searchParams.get("path") ?? "";

  if (req.method === "POST") {
    try {
      const body = await req.json();
      if (typeof body.action === "string") action = body.action;
      if (typeof body.path === "string") packPath = body.path;
    } catch {
      // Optional POST body
    }
  }

  if (action === "catalog") {
    const ghResponse = await fetchPrivateGithubFile(config.catalogUrl, githubToken);
    const bodyText = await ghResponse.text();
    if (!ghResponse.ok) {
      return jsonResponse(ghResponse.status === 404 ? 404 : 502, {
        error: `Failed to fetch grammar catalog (${ghResponse.status}).`,
      });
    }

    try {
      const parsed = JSON.parse(bodyText);
      const packs = Array.isArray(parsed?.packs) ? parsed.packs : [];
      // Strip any full private repo URLs down to safe relative paths inside the repo
      const sanitizedPacks = packs.map((pack: Record<string, unknown>) => {
        const rawUrl = typeof pack.url === "string" ? pack.url : "";
        let relativePath = rawUrl;
        try {
          const full = sanitizePackPath(rawUrl, config);
          const repoPrefix = `https://raw.githubusercontent.com/${config.owner}/${config.repo}/${config.branch}/`;
          if (full.startsWith(repoPrefix)) {
            relativePath = full.slice(repoPrefix.length);
          }
        } catch {
          // Keep original string if malformed; sanitized again on download
        }
        return {
          ...pack,
          url: relativePath,
        };
      });

      return new Response(JSON.stringify({ packs: sanitizedPacks }), {
        status: 200,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    } catch {
      return jsonResponse(502, { error: "Catalog JSON from repository is invalid." });
    }
  }

  if (action === "pack") {
    let targetUrl: string;
    try {
      targetUrl = sanitizePackPath(packPath, config);
    } catch (err) {
      return jsonResponse(400, {
        error: err instanceof Error ? err.message : "Invalid pack path.",
      });
    }

    const ghResponse = await fetchPrivateGithubFile(targetUrl, githubToken);
    const bodyText = await ghResponse.text();
    if (!ghResponse.ok) {
      return jsonResponse(ghResponse.status === 404 ? 404 : 502, {
        error: `Failed to download grammar pack (${ghResponse.status}).`,
      });
    }

    return new Response(bodyText, {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  return jsonResponse(400, { error: `Unknown action: ${action}` });
});
