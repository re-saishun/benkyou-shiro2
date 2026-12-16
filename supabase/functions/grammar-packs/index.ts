const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

type PackCatalogType = "grammar" | "letters" | "vocab";

interface CatalogConfig {
  packType: PackCatalogType;
  catalogUrl: string;
  repoRootRawUrl: string;
  baseRawUrl: string;
  owner: string;
  repo: string;
  branch: string;
  catalogPath: string;
  candidateCatalogPaths: string[];
}

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function normalizePackType(raw: string | null): PackCatalogType {
  if (raw === "letters") return "letters";
  if (raw === "vocab") return "vocab";
  return "grammar";
}

function parseGithubRawOrBlobUrl(rawUrl: string): {
  owner: string;
  repo: string;
  branch: string;
  path: string;
} {
  const blobMatch = rawUrl.match(
    /^https:\/\/github\.com\/([^/]+)\/([^/]+)\/blob\/([^/]+)\/(.+)$/
  );
  const normalized = blobMatch
    ? `https://raw.githubusercontent.com/${blobMatch[1]}/${blobMatch[2]}/${blobMatch[3]}/${blobMatch[4]}`
    : rawUrl;

  const rawMatch = normalized.match(
    /^https:\/\/raw\.githubusercontent\.com\/([^/]+)\/([^/]+)\/([^/]+)\/(.+)$/
  );
  if (!rawMatch) {
    throw new Error(
      "Catalog URL must be a raw.githubusercontent.com or github.com blob HTTPS URL."
    );
  }
  return {
    owner: rawMatch[1],
    repo: rawMatch[2],
    branch: rawMatch[3],
    path: rawMatch[4].replace(/^\/+/, ""),
  };
}

function uniquePaths(paths: string[]): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const p of paths) {
    const clean = p.trim().replace(/^\/+/, "");
    if (clean && !seen.has(clean)) {
      seen.add(clean);
      result.push(clean);
    }
  }
  return result;
}

function withCatalogPath(config: CatalogConfig, catalogPath: string): CatalogConfig {
  const cleanPath = catalogPath.replace(/^\/+/, "");
  const dir = cleanPath.includes("/")
    ? cleanPath.slice(0, cleanPath.lastIndexOf("/"))
    : "";
  const baseRawUrl = dir ? `${config.repoRootRawUrl}/${dir}` : config.repoRootRawUrl;
  return {
    ...config,
    catalogPath: cleanPath,
    baseRawUrl,
    catalogUrl: `${config.repoRootRawUrl}/${cleanPath}`,
  };
}

function resolveCatalogConfig(packType: PackCatalogType): CatalogConfig {
  const specificCatalogUrlEnv =
    packType === "letters"
      ? Deno.env.get("GITHUB_LETTERS_CATALOG_URL")?.trim() ?? ""
      : packType === "vocab"
      ? Deno.env.get("GITHUB_VOCAB_CATALOG_URL")?.trim() ?? ""
      : "";
  const rawCatalogUrl =
    specificCatalogUrlEnv ||
    (Deno.env.get("GITHUB_GRAMMAR_CATALOG_URL")?.trim() ?? "");
  const rawRepo = Deno.env.get("GITHUB_REPO")?.trim() ?? "";

  let owner = "";
  let repo = "";
  let branch = Deno.env.get("GITHUB_BRANCH")?.trim() || "main";
  let grammarCatalogPath =
    Deno.env.get("GITHUB_GRAMMAR_CATALOG_PATH")?.trim().replace(/^\/+/, "") ||
    "catalog.json";
  let specificCatalogPathFromUrl = "";

  if (rawCatalogUrl) {
    const parsed = parseGithubRawOrBlobUrl(rawCatalogUrl);
    owner = parsed.owner;
    repo = parsed.repo;
    branch = parsed.branch;
    if (specificCatalogUrlEnv) {
      specificCatalogPathFromUrl = parsed.path;
    } else {
      grammarCatalogPath = parsed.path;
    }
  } else if (rawRepo) {
    const slug = rawRepo
      .replace(/^https?:\/\/github\.com\//, "")
      .replace(/^\/+|\/+$/g, "");
    const parts = slug.split("/");
    if (parts.length < 2) {
      throw new Error("GITHUB_REPO must be in 'owner/repo' format.");
    }
    [owner, repo] = parts;
  } else {
    throw new Error(
      "Neither GITHUB_GRAMMAR_CATALOG_URL nor GITHUB_REPO is configured in Supabase Secrets."
    );
  }

  const grammarDir = grammarCatalogPath.includes("/")
    ? grammarCatalogPath.slice(0, grammarCatalogPath.lastIndexOf("/"))
    : "";
  const grammarParentDir = grammarDir.includes("/")
    ? grammarDir.slice(0, grammarDir.lastIndexOf("/"))
    : "";

  let candidateCatalogPaths: string[];
  if (packType === "grammar") {
    candidateCatalogPaths = uniquePaths([grammarCatalogPath]);
  } else {
    const envSpecificPath =
      packType === "letters"
        ? Deno.env.get("GITHUB_LETTERS_CATALOG_PATH")?.trim() ?? ""
        : Deno.env.get("GITHUB_VOCAB_CATALOG_PATH")?.trim() ?? "";

    const candidates: string[] = [];
    if (specificCatalogPathFromUrl) candidates.push(specificCatalogPathFromUrl);
    if (envSpecificPath) candidates.push(envSpecificPath);
    if (grammarDir) {
      if (grammarDir === "grammar" || grammarDir.endsWith("/grammar")) {
        const siblingPrefix = grammarParentDir ? `${grammarParentDir}/` : "";
        candidates.push(`${siblingPrefix}${packType}/catalog.json`);
      }
      candidates.push(`${grammarDir}/${packType}/catalog.json`);
    }
    candidates.push(`${packType}/catalog.json`);
    candidates.push(`packs/${packType}/catalog.json`);
    candidateCatalogPaths = uniquePaths(candidates);
  }

  const catalogPath = candidateCatalogPaths[0];
  const repoRootRawUrl = `https://raw.githubusercontent.com/${owner}/${repo}/${branch}`;
  const baseConfig: CatalogConfig = {
    packType,
    catalogUrl: `${repoRootRawUrl}/${catalogPath}`,
    repoRootRawUrl,
    baseRawUrl: repoRootRawUrl,
    owner,
    repo,
    branch,
    catalogPath,
    candidateCatalogPaths,
  };
  return withCatalogPath(baseConfig, catalogPath);
}

function sanitizePackPath(rawPath: string, config: CatalogConfig): string {
  let candidate = rawPath.trim();
  if (!candidate) {
    throw new Error("Pack path is required.");
  }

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

  if (
    catalogDir &&
    !candidate.startsWith(`${catalogDir}/`) &&
    !candidate.includes("/")
  ) {
    return `${config.baseRawUrl}/${candidate}`;
  }
  if (
    catalogDir &&
    !candidate.startsWith(`${catalogDir}/`) &&
    config.packType !== "grammar" &&
    !candidate.startsWith(`${config.packType}/`)
  ) {
    return `${config.baseRawUrl}/${candidate}`;
  }
  return `${config.repoRootRawUrl}/${candidate}`;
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

  const url = new URL(req.url);
  let action = url.searchParams.get("action") ?? "catalog";
  let packPath = url.searchParams.get("path") ?? "";
  let rawType = url.searchParams.get("type");

  if (req.method === "POST") {
    try {
      const body = await req.json();
      if (typeof body.action === "string") action = body.action;
      if (typeof body.path === "string") packPath = body.path;
      if (typeof body.type === "string") rawType = body.type;
    } catch {
      // Optional POST body
    }
  }

  const packType = normalizePackType(rawType);

  let config: CatalogConfig;
  try {
    config = resolveCatalogConfig(packType);
  } catch (err) {
    return jsonResponse(500, {
      error: err instanceof Error ? err.message : "Packs catalog not configured.",
    });
  }

  const githubToken = Deno.env.get("GITHUB_TOKEN")?.trim() ?? "";

  if (action === "catalog") {
    let matchedConfig = config;
    let ghResponse: Response | null = null;
    let bodyText = "";

    for (const candidatePath of config.candidateCatalogPaths) {
      const attemptConfig = withCatalogPath(config, candidatePath);
      const attemptResponse = await fetchPrivateGithubFile(
        attemptConfig.catalogUrl,
        githubToken
      );
      const attemptText = await attemptResponse.text();
      if (attemptResponse.ok) {
        matchedConfig = attemptConfig;
        ghResponse = attemptResponse;
        bodyText = attemptText;
        break;
      }
      ghResponse = attemptResponse;
      bodyText = attemptText;
      if (attemptResponse.status !== 404) {
        break;
      }
    }

    if (!ghResponse || !ghResponse.ok) {
      const status = ghResponse?.status ?? 502;
      const checked = config.candidateCatalogPaths.join(", ");
      return jsonResponse(status === 404 ? 404 : 502, {
        error: `Failed to fetch ${config.packType} catalog (${status}). Checked: ${checked}`,
      });
    }

    try {
      const parsed = JSON.parse(bodyText);
      const packs = Array.isArray(parsed?.packs) ? parsed.packs : [];
      const repoPrefix = `${matchedConfig.repoRootRawUrl}/`;
      const sanitizedPacks = packs.map((pack: Record<string, unknown>) => {
        const rawUrl = typeof pack.url === "string" ? pack.url : "";
        let relativePath = rawUrl;
        try {
          const full = sanitizePackPath(rawUrl, matchedConfig);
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
    let targetUrls: string[];
    try {
      targetUrls = uniquePaths(
        config.candidateCatalogPaths.map((candidatePath) => {
          const attemptConfig = withCatalogPath(config, candidatePath);
          return sanitizePackPath(packPath, attemptConfig);
        })
      );
    } catch (err) {
      return jsonResponse(400, {
        error: err instanceof Error ? err.message : "Invalid pack path.",
      });
    }

    let ghResponse: Response | null = null;
    let bodyText = "";
    for (const targetUrl of targetUrls) {
      const attempt = await fetchPrivateGithubFile(targetUrl, githubToken);
      const text = await attempt.text();
      if (attempt.ok) {
        ghResponse = attempt;
        bodyText = text;
        break;
      }
      ghResponse = attempt;
      bodyText = text;
      if (attempt.status !== 404) {
        break;
      }
    }

    if (!ghResponse || !ghResponse.ok) {
      const status = ghResponse?.status ?? 502;
      return jsonResponse(status === 404 ? 404 : 502, {
        error: `Failed to download ${config.packType} pack (${status}).`,
      });
    }

    return new Response(bodyText, {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  return jsonResponse(400, { error: `Unknown action: ${action}` });
});
