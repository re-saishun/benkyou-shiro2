const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

type PackCatalogType = "grammar" | "general" | "culture" | "letters" | "vocab";
type PackSource = "general" | "sharing";

const MAX_SHARE_PAYLOAD_BYTES = 512 * 1024;
const ALLOWED_TYPES: ReadonlySet<string> = new Set([
  "grammar",
  "general",
  "culture",
  "letters",
  "vocab",
]);

interface CatalogConfig {
  packType: PackCatalogType;
  source: PackSource;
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
  const value = (raw ?? "").trim().toLowerCase();
  if (ALLOWED_TYPES.has(value)) return value as PackCatalogType;
  return "grammar";
}

function normalizeSource(raw: string | null): PackSource {
  const value = (raw ?? "").trim().toLowerCase();
  return value === "sharing" ? "sharing" : "general";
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

function resolveCatalogConfig(
  packType: PackCatalogType,
  source: PackSource
): CatalogConfig {
  const specificCatalogUrlEnv =
    packType === "letters"
      ? Deno.env.get("GITHUB_LETTERS_CATALOG_URL")?.trim() ?? ""
      : packType === "vocab"
      ? Deno.env.get("GITHUB_VOCAB_CATALOG_URL")?.trim() ?? ""
      : packType === "general"
      ? Deno.env.get("GITHUB_GENERAL_CATALOG_URL")?.trim() ?? ""
      : packType === "culture"
      ? Deno.env.get("GITHUB_CULTURE_CATALOG_URL")?.trim() ?? ""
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

  const sharedRoot = Deno.env.get("GITHUB_SHARED_ROOT")?.trim().replace(/^\/+|\/+$/g, "") || "shared";

  let candidateCatalogPaths: string[];
  if (source === "sharing") {
    candidateCatalogPaths = uniquePaths([
      `${sharedRoot}/${packType}/catalog.json`,
      `shared/${packType}/catalog.json`,
    ]);
  } else if (packType === "grammar") {
    candidateCatalogPaths = uniquePaths([
      grammarCatalogPath,
      `learn/grammar/catalog.json`,
      `grammar/catalog.json`,
    ]);
  } else if (packType === "general" || packType === "culture") {
    const envSpecificPath =
      packType === "general"
        ? Deno.env.get("GITHUB_GENERAL_CATALOG_PATH")?.trim() ?? ""
        : Deno.env.get("GITHUB_CULTURE_CATALOG_PATH")?.trim() ?? "";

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
    candidates.push(`learn/${packType}/catalog.json`);
    candidates.push(`${packType}/catalog.json`);
    candidates.push(`packs/${packType}/catalog.json`);
    candidateCatalogPaths = uniquePaths(candidates);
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
    source,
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
      throw new Error("Pack path outside allowed repository host.");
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
    config.source === "sharing" &&
    !candidate.startsWith("shared/")
  ) {
    return `${config.baseRawUrl}/${candidate}`;
  }
  if (
    catalogDir &&
    !candidate.startsWith(`${catalogDir}/`) &&
    config.packType !== "grammar" &&
    !candidate.startsWith(`${config.packType}/`) &&
    !candidate.startsWith(`learn/${config.packType}/`)
  ) {
    return `${config.baseRawUrl}/${candidate}`;
  }
  return `${config.repoRootRawUrl}/${candidate}`;
}

function sanitizeSlug(raw: string): string {
  const cleaned = raw
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[^a-z0-9\s-]/g, "")
    .trim()
    .replace(/[\s_-]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48);
  return cleaned || "shared-deck";
}

function sanitizeDisplayText(raw: unknown, maxLen: number): string {
  if (typeof raw !== "string") return "";
  return raw
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .trim()
    .slice(0, maxLen);
}

function utf8ToBase64(text: string): string {
  const bytes = new TextEncoder().encode(text);
  let binary = "";
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...chunk);
  }
  return btoa(binary);
}

function base64ToUtf8(b64: string): string {
  const clean = b64.replace(/\s+/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return new TextDecoder().decode(bytes);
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

async function githubGetContent(
  config: CatalogConfig,
  repoPath: string,
  token: string
): Promise<{ exists: boolean; sha?: string; contentText?: string }> {
  const apiUrl = `https://api.github.com/repos/${config.owner}/${config.repo}/contents/${repoPath}?ref=${encodeURIComponent(config.branch)}`;
  const resp = await fetch(apiUrl, {
    headers: {
      Accept: "application/vnd.github+json",
      Authorization: `Bearer ${token}`,
      "User-Agent": "Benkyou-Shiro-Edge/1.0",
    },
  });
  if (resp.status === 404) {
    return { exists: false };
  }
  if (!resp.ok) {
    throw new Error(`GitHub read failed (${resp.status}).`);
  }
  const data = await resp.json();
  const contentText = typeof data?.content === "string" ? base64ToUtf8(data.content) : "";
  return {
    exists: true,
    sha: typeof data?.sha === "string" ? data.sha : undefined,
    contentText,
  };
}

async function githubPutContent(
  config: CatalogConfig,
  repoPath: string,
  contentText: string,
  commitMessage: string,
  token: string,
  sha?: string
): Promise<Response> {
  const apiUrl = `https://api.github.com/repos/${config.owner}/${config.repo}/contents/${repoPath}`;
  const body: Record<string, unknown> = {
    message: commitMessage,
    content: utf8ToBase64(contentText),
    branch: config.branch,
  };
  if (sha) {
    body.sha = sha;
  }
  return await fetch(apiUrl, {
    method: "PUT",
    headers: {
      Accept: "application/vnd.github+json",
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      "User-Agent": "Benkyou-Shiro-Edge/1.0",
    },
    body: JSON.stringify(body),
  });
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
  let rawSource = url.searchParams.get("source");
  let requestBody: Record<string, unknown> = {};

  if (req.method === "POST") {
    try {
      const parsed = await req.json();
      if (parsed && typeof parsed === "object") {
        requestBody = parsed as Record<string, unknown>;
      }
      if (typeof requestBody.action === "string") action = requestBody.action;
      if (typeof requestBody.path === "string") packPath = requestBody.path;
      if (typeof requestBody.type === "string") rawType = requestBody.type;
      if (typeof requestBody.source === "string") rawSource = requestBody.source;
    } catch {
      // Optional POST body
    }
  }

  const packType = normalizePackType(rawType);
  const source = normalizeSource(rawSource);

  let config: CatalogConfig;
  try {
    config = resolveCatalogConfig(packType, source);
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
      // Empty catalog gracefully for sharing tabs that haven't received submissions yet
      if (source === "sharing" && ghResponse?.status === 404) {
        return jsonResponse(200, { packs: [] });
      }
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

  if (action === "share") {
    if (req.method !== "POST") {
      return jsonResponse(405, { error: "POST method is required for share." });
    }
    if (!githubToken) {
      return jsonResponse(500, {
        error: "Server is missing GITHUB_TOKEN secret with repository write permission.",
      });
    }

    const title = sanitizeDisplayText(requestBody.title, 80);
    const creator = sanitizeDisplayText(requestBody.creator, 48);
    const description = sanitizeDisplayText(requestBody.description, 240);
    const level = sanitizeDisplayText(requestBody.level, 32);
    const isGroup = Boolean(requestBody.isGroup);
    const itemCount =
      typeof requestBody.itemCount === "number" && Number.isFinite(requestBody.itemCount)
        ? Math.max(0, Math.floor(requestBody.itemCount))
        : 0;
    const rawPayload = requestBody.payload;

    if (!title) {
      return jsonResponse(400, { error: "Deck title is required." });
    }
    if (!creator) {
      return jsonResponse(400, { error: "Creator name is required." });
    }
    if (!rawPayload || typeof rawPayload !== "object") {
      return jsonResponse(400, { error: "Valid JSON payload object is required." });
    }

    const payloadJson = JSON.stringify(rawPayload, null, 2);
    if (new TextEncoder().encode(payloadJson).byteLength > MAX_SHARE_PAYLOAD_BYTES) {
      return jsonResponse(413, { error: "Shared deck payload exceeds 512 KB limit." });
    }

    const sharedRoot = Deno.env.get("GITHUB_SHARED_ROOT")?.trim().replace(/^\/+|\/+$/g, "") || "shared";
    const sharingConfig = resolveCatalogConfig(packType, "sharing");
    const shortId = `${sanitizeSlug(title)}-${Date.now().toString(36)}`;
    const deckRepoPath = `${sharedRoot}/${packType}/${shortId}.json`;
    const catalogRepoPath = `${sharedRoot}/${packType}/catalog.json`;

    const enrichedPayload = {
      ...(rawPayload as Record<string, unknown>),
      id: shortId,
      title,
      creator,
      isShared: true,
      isGroup,
      contentType: packType,
      sharedAt: new Date().toISOString(),
    };
    const finalDeckContent = JSON.stringify(enrichedPayload, null, 2);

    try {
      const writeDeckResp = await githubPutContent(
        sharingConfig,
        deckRepoPath,
        finalDeckContent,
        `Share ${packType} deck: ${shortId}`,
        githubToken
      );
      if (!writeDeckResp.ok) {
        return jsonResponse(502, {
          error: `Failed to save shared deck to repository (${writeDeckResp.status}).`,
        });
      }

      // Upsert catalog entry (retry once on SHA conflict)
      const newEntry = {
        id: shortId,
        title,
        level: level || (packType === "general" || packType === "culture" ? "Good to Know" : ""),
        description,
        version: 1,
        url: deckRepoPath,
        itemCount,
        pointCount: itemCount,
        creator,
        contentType: packType,
        isGroup,
        isShared: true,
      };

      for (let attempt = 0; attempt < 2; attempt++) {
        const existingCatalog = await githubGetContent(
          sharingConfig,
          catalogRepoPath,
          githubToken
        );
        let packs: Record<string, unknown>[] = [];
        if (existingCatalog.exists && existingCatalog.contentText) {
          try {
            const parsed = JSON.parse(existingCatalog.contentText);
            if (Array.isArray(parsed?.packs)) {
              packs = parsed.packs.filter(
                (p: Record<string, unknown>) => p?.id !== shortId
              );
            }
          } catch {
            packs = [];
          }
        }
        packs.unshift(newEntry);
        const updatedCatalogJson = JSON.stringify({ packs }, null, 2);
        const putCatalogResp = await githubPutContent(
          sharingConfig,
          catalogRepoPath,
          updatedCatalogJson,
          `Update shared ${packType} catalog for ${shortId}`,
          githubToken,
          existingCatalog.sha
        );
        if (putCatalogResp.ok) {
          return jsonResponse(200, {
            ok: true,
            id: shortId,
            path: deckRepoPath,
            entry: newEntry,
          });
        }
        if (putCatalogResp.status !== 409) {
          return jsonResponse(502, {
            error: `Shared deck uploaded, but failed to update catalog (${putCatalogResp.status}).`,
          });
        }
      }

      return jsonResponse(409, {
        error: "Catalog was modified concurrently. Please try again.",
      });
    } catch (err) {
      return jsonResponse(502, {
        error: err instanceof Error ? err.message : "Failed to publish shared deck.",
      });
    }
  }

  return jsonResponse(400, { error: `Unknown action: ${action}` });
});
