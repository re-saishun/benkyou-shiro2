import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const PRIMARY_MODEL = "gemini-2.5-flash";
const FALLBACK_MODEL = "gemini-2.5-flash-lite";

interface PointStatInput {
  pointKey: string;
  title: string;
  contentType?: string;
  structure: string;
  meaning: string;
  nuance?: string;
  read?: string;
  clue?: string;
  situation?: string;
  dos?: string[];
  donts?: string[];
  note?: string;
  reference?: string;
  examples?: Array<{ japanese?: string; reading?: string; translation?: string }>;
  totalAttempts: number;
  mistakes: number;
  lapses: number;
  accuracyPercent: number;
}

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function stripLearnMeta(raw: string): string {
  const idx = raw.indexOf("LEARN_META::");
  return (idx >= 0 ? raw.slice(0, idx) : raw).trim();
}

function buildGeminiPayload(
  deckTitle: string,
  contentType: string,
  targetLanguage: string,
  questionCount: number,
  points: PointStatInput[]
) {
  const orderedStats = [...points].sort(
    (a, b) => a.accuracyPercent - b.accuracyPercent || b.mistakes - a.mistakes
  );

  const summaryLines = orderedStats.map((p, idx) => {
    const exampleStr = (p.examples ?? [])
      .slice(0, 2)
      .map((ex) => `${ex.japanese ?? ""} (${ex.translation ?? ""})`)
      .filter((s) => s.trim().length > 3)
      .join(" | ");
    const refLine = p.reference ? `   reference: ${p.reference}` : "";
    if (contentType === "general") {
      return [
        `${idx + 1}. key="${p.pointKey}" | title="${p.title}"`,
        p.read ? `   read: ${p.read}` : "",
        p.clue ? `   clue: ${p.clue}` : "",
        refLine,
        `   quiz_stats: attempts=${p.totalAttempts}, mistakes=${p.mistakes}, lapses=${p.lapses}, accuracy=${p.accuracyPercent}%`,
      ]
        .filter(Boolean)
        .join("\n");
    }
    if (contentType === "culture") {
      return [
        `${idx + 1}. key="${p.pointKey}" | title="${p.title}"`,
        p.situation ? `   situation: ${p.situation}` : "",
        p.dos && p.dos.length > 0 ? `   do: ${p.dos.join(" ; ")}` : "",
        p.donts && p.donts.length > 0 ? `   dont: ${p.donts.join(" ; ")}` : "",
        p.note ? `   note: ${p.note}` : "",
        exampleStr ? `   examples: ${exampleStr}` : "",
        refLine,
        `   quiz_stats: attempts=${p.totalAttempts}, mistakes=${p.mistakes}, lapses=${p.lapses}, accuracy=${p.accuracyPercent}%`,
      ]
        .filter(Boolean)
        .join("\n");
    }
    const cleanNuance = stripLearnMeta(p.nuance ?? "");
    return [
      `${idx + 1}. key="${p.pointKey}" | title="${p.title}" | structure="${p.structure}" | meaning="${p.meaning}"`,
      cleanNuance ? `   nuance: ${cleanNuance}` : "",
      exampleStr ? `   examples: ${exampleStr}` : "",
      refLine,
      `   quiz_stats: attempts=${p.totalAttempts}, mistakes=${p.mistakes}, lapses=${p.lapses}, accuracy=${p.accuracyPercent}%`,
    ]
      .filter(Boolean)
      .join("\n");
  });

  const roleSection =
    contentType === "general"
      ? `You are a Japanese reading & practical knowledge exam author. Generate an adaptive multiple-choice final chapter test for "${deckTitle}" (Category: General).\nTarget explanation and question language: ${targetLanguage}.\n- Focus ONLY on General format (Read & Clue): reading comprehension, matching passages to clues, and key concept recall.\n- Use focusArea tags like "Read", "Clue", "Recall", "Weak Area".`
      : contentType === "culture"
      ? `You are a Japanese culture & etiquette exam author. Generate an adaptive multiple-choice final chapter test for "${deckTitle}" (Category: Culture).\nTarget explanation and question language: ${targetLanguage}.\n- Focus ONLY on Culture format (Situation, Do's & Don'ts, Note, Examples): scenario choices, what to DO vs DON'T, and cultural notes.\n- Use focusArea tags like "Situation", "Do & Don't", "Note", "Weak Area".`
      : `You are a Japanese grammar exam author. Generate an adaptive multiple-choice final chapter test for "${deckTitle}" (Category: Grammar).\nTarget explanation and question language: ${targetLanguage}.\n- Mix question types: fill-in-the-blank Japanese sentences, choosing the correct structure/usage, meaning in context, and nuance distinctions.\n- Use focusArea tags like "Weak Area", "Structure", "Nuance", "Context".`;

  const prompt = `${roleSection}

Rules:
- Return exactly ${questionCount} multiple-choice questions (or fewer only if impossible, minimum 5).
- Prioritize items where the student had lower quiz accuracy, more mistakes, or more lapses, while still covering the chapter thoroughly.
- Every question MUST have exactly 4 distinct options, a valid 0-based correctIndex (0..3), a concise explanation in ${targetLanguage}, the matching pointKey, and a short focusArea tag.
- IMPORTANT FURIGANA RULE: Whenever ANY Japanese kanji word appears in "question", "options", or "explanation", ALWAYS include inline furigana using the exact format 漢字[かんじ] (e.g., 食[た]べる, 日本語[にほんご]). Preserve existing furigana annotations from the source material and add them if missing. Do NOT add furigana to pure hiragana or katakana.
- NEVER include raw metadata tags like LEARN_META:: or JSON fragments in questions or explanations.
- Do NOT include markdown fences or extra text outside the JSON schema.

Chapter items and student quiz statistics:
${summaryLines.join("\n\n")}`;

  return {
    contents: [{ parts: [{ text: prompt }] }],
    generationConfig: {
      temperature: 0.4,
      responseMimeType: "application/json",
      responseSchema: {
        type: "OBJECT",
        properties: {
          questions: {
            type: "ARRAY",
            items: {
              type: "OBJECT",
              properties: {
                question: { type: "STRING" },
                options: {
                  type: "ARRAY",
                  items: { type: "STRING" },
                },
                correctIndex: { type: "INTEGER" },
                explanation: { type: "STRING" },
                pointKey: { type: "STRING" },
                focusArea: { type: "STRING" },
              },
              required: [
                "question",
                "options",
                "correctIndex",
                "explanation",
                "pointKey",
                "focusArea",
              ],
            },
          },
        },
        required: ["questions"],
      },
    },
  };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse(405, { error: "Method not allowed" });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const geminiApiKey = Deno.env.get("GEMINI_API_KEY")?.trim() ?? "";

  if (!supabaseUrl || !supabaseAnonKey) {
    return jsonResponse(500, { error: "Supabase runtime environment is incomplete." });
  }
  if (!geminiApiKey) {
    return jsonResponse(500, {
      error: "GEMINI_API_KEY is not configured in Supabase Secrets.",
    });
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  const bearerMatch = authHeader.match(/^Bearer\s+(.+)$/i);
  const jwt = bearerMatch?.[1]?.trim();
  if (!jwt) {
    return jsonResponse(401, {
      error: "Authentication required. Sign in or set a Gemini API key in Grammar Settings.",
    });
  }

  const userClient = createClient(supabaseUrl, supabaseAnonKey, {
    global: { headers: { Authorization: `Bearer ${jwt}` } },
    auth: { persistSession: false },
  });

  const { data: userData, error: userError } = await userClient.auth.getUser(jwt);
  if (userError || !userData?.user) {
    return jsonResponse(401, {
      error: "Invalid or expired user session. Please sign in again.",
    });
  }

  let body: {
    deckTitle?: unknown;
    contentType?: unknown;
    targetLanguage?: unknown;
    questionCount?: unknown;
    points?: unknown;
  };
  try {
    body = await req.json();
  } catch {
    return jsonResponse(400, { error: "Invalid JSON body." });
  }

  const deckTitle = typeof body.deckTitle === "string" ? body.deckTitle.trim().slice(0, 120) : "";
  if (!deckTitle) {
    return jsonResponse(400, { error: "deckTitle is required." });
  }

  const rawContentType = typeof body.contentType === "string" ? body.contentType.trim().toLowerCase() : "grammar";
  const contentType = rawContentType === "general" || rawContentType === "culture" ? rawContentType : "grammar";
  const targetLanguage = body.targetLanguage === "Indonesian" ? "Indonesian" : "English";
  const rawCount = typeof body.questionCount === "number" ? Math.round(body.questionCount) : 15;
  const questionCount = Math.min(20, Math.max(5, rawCount));

  if (!Array.isArray(body.points) || body.points.length === 0) {
    return jsonResponse(400, { error: "points array must be non-empty." });
  }

  const points: PointStatInput[] = body.points.slice(0, 40).map((item) => {
    const obj = (item ?? {}) as Record<string, unknown>;
    return {
      pointKey: String(obj.pointKey ?? "").slice(0, 160),
      title: String(obj.title ?? "").slice(0, 160),
      contentType: typeof obj.contentType === "string" ? obj.contentType : contentType,
      structure: String(obj.structure ?? "").slice(0, 200),
      meaning: String(obj.meaning ?? "").slice(0, 300),
      nuance: typeof obj.nuance === "string" ? stripLearnMeta(obj.nuance).slice(0, 300) : "",
      read: typeof obj.read === "string" ? obj.read.slice(0, 600) : "",
      clue: typeof obj.clue === "string" ? obj.clue.slice(0, 600) : "",
      situation: typeof obj.situation === "string" ? obj.situation.slice(0, 400) : "",
      dos: Array.isArray(obj.dos) ? obj.dos.slice(0, 5).map((v) => String(v ?? "").slice(0, 200)) : [],
      donts: Array.isArray(obj.donts) ? obj.donts.slice(0, 5).map((v) => String(v ?? "").slice(0, 200)) : [],
      note: typeof obj.note === "string" ? obj.note.slice(0, 400) : "",
      reference: typeof obj.reference === "string" ? obj.reference.slice(0, 300) : "",
      examples: Array.isArray(obj.examples) ? obj.examples.slice(0, 2) : [],
      totalAttempts: Number.isFinite(Number(obj.totalAttempts)) ? Number(obj.totalAttempts) : 0,
      mistakes: Number.isFinite(Number(obj.mistakes)) ? Number(obj.mistakes) : 0,
      lapses: Number.isFinite(Number(obj.lapses)) ? Number(obj.lapses) : 0,
      accuracyPercent: Number.isFinite(Number(obj.accuracyPercent))
        ? Math.min(100, Math.max(0, Math.round(Number(obj.accuracyPercent))))
        : 0,
    };
  });

  const payload = JSON.stringify(
    buildGeminiPayload(deckTitle, contentType, targetLanguage, questionCount, points)
  );
  const model = Deno.env.get("GEMINI_GRAMMAR_MODEL")?.trim() || PRIMARY_MODEL;

  let response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`,
    {
      method: "POST",
      headers: {
        "x-goog-api-key": geminiApiKey,
        "Content-Type": "application/json",
      },
      body: payload,
    }
  );

  if (response.status === 404 && model !== FALLBACK_MODEL) {
    response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${FALLBACK_MODEL}:generateContent`,
      {
        method: "POST",
        headers: {
          "x-goog-api-key": geminiApiKey,
          "Content-Type": "application/json",
        },
        body: payload,
      }
    );
  }

  const rawText = await response.text();
  if (!response.ok) {
    return jsonResponse(502, {
      error: `Gemini API error (${response.status}).`,
      details: rawText,
    });
  }

  let parsedRoot: {
    candidates?: Array<{
      content?: { parts?: Array<{ text?: string; thought?: boolean }> };
    }>;
  };
  try {
    parsedRoot = JSON.parse(rawText);
  } catch {
    return jsonResponse(502, { error: "Invalid JSON returned by Gemini API." });
  }

  const parts = parsedRoot.candidates?.[0]?.content?.parts ?? [];
  const generatedText = parts
    .filter((p) => !p.thought && typeof p.text === "string")
    .map((p) => p.text ?? "")
    .join("")
    .trim();

  if (!generatedText) {
    return jsonResponse(502, { error: "Gemini API returned empty grammar test questions." });
  }

  return jsonResponse(200, {
    questionsJson: generatedText,
    generatedBy: "system",
  });
});
