import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const PRIMARY_MODEL = "gemini-2.5-flash";
const FALLBACK_MODEL = "gemini-2.5-flash-lite";

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function buildGeminiPayload(input: string, targetLanguageName: string) {
  const prompt = `Analyze the following Japanese text into morphological tokens and translate it naturally into ${targetLanguageName}.
Rules:
- Concatenating all token.text fields in order must reproduce the original input text accurately.
- For punctuation, spaces, newlines, or standalone symbols, set isPunctuation=true, kana=text, and glossaries=[].
- For Japanese words/particles, set isPunctuation=false, provide kana in hiragana/katakana (hiragana preferred), dictionaryForm (plain/dictionary form if conjugated, or same as text), dictionaryKana (kana of dictionaryForm), a JMdict-style POS tag in pos (one of: n, v1, v5r, v5s, vs, adj-i, adj-na, prt, aux-v, aux, cop, adv, conj, exp, ctr, int, pn, num, suf, pref, unc), and concise glossaries in ${targetLanguageName}.
- If the word is conjugated (e.g. past, te-form, polite -masu, negative), provide conjugationType (e.g. "Past", "Non-past", "Conjunctive (~te)", "Negative").

Input Japanese text:
${input}`;

  return {
    contents: [{ parts: [{ text: prompt }] }],
    generationConfig: {
      temperature: 0.1,
      responseMimeType: "application/json",
      responseSchema: {
        type: "OBJECT",
        properties: {
          translation: { type: "STRING" },
          tokens: {
            type: "ARRAY",
            items: {
              type: "OBJECT",
              properties: {
                text: { type: "STRING" },
                kana: { type: "STRING" },
                romaji: { type: "STRING" },
                dictionaryForm: { type: "STRING" },
                dictionaryKana: { type: "STRING" },
                pos: { type: "STRING" },
                conjugationType: { type: "STRING" },
                isPunctuation: { type: "BOOLEAN" },
                glossaries: {
                  type: "ARRAY",
                  items: { type: "STRING" },
                },
              },
              required: ["text", "kana", "isPunctuation", "glossaries"],
            },
          },
        },
        required: ["translation", "tokens"],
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
      error: "Authentication required. Please sign in to use Cloud Text Analysis.",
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

  let body: { text?: unknown; targetLanguage?: unknown };
  try {
    body = await req.json();
  } catch {
    return jsonResponse(400, { error: "Invalid JSON body." });
  }

  const text = typeof body.text === "string" ? body.text.trim() : "";
  if (!text) {
    return jsonResponse(400, { error: "Input text is empty." });
  }
  if (text.length > 500) {
    return jsonResponse(400, { error: "Input text exceeds 500 characters limit." });
  }

  const targetLanguage =
    body.targetLanguage === "Indonesian" ? "Indonesian" : "English";

  const configuredLimit = Number.parseInt(
    Deno.env.get("DAILY_ANALYSIS_LIMIT") ?? "40",
    10
  );
  const dailyLimit =
    Number.isFinite(configuredLimit) && configuredLimit > 0 ? configuredLimit : 40;

  const { data: quotaRows, error: quotaError } = await userClient.rpc(
    "consume_ai_quota",
    {
      p_feature: "text_analysis",
      p_daily_limit: dailyLimit,
      p_increment: 1,
    }
  );

  if (quotaError) {
    console.error("Quota RPC error:", quotaError.message);
    return jsonResponse(500, {
      error: `Failed to verify daily usage quota: ${quotaError.message}`,
    });
  }

  const quota = Array.isArray(quotaRows) ? quotaRows[0] : quotaRows;
  if (!quota || quota.allowed !== true) {
    const used = quota?.used_count ?? dailyLimit;
    const limit = quota?.daily_limit ?? dailyLimit;
    return jsonResponse(429, {
      error: `Daily Text Analysis limit reached (${used}/${limit}). Please try again tomorrow.`,
      quota,
    });
  }

  const payload = JSON.stringify(buildGeminiPayload(text, targetLanguage));
  const model = Deno.env.get("GEMINI_ANALYSIS_MODEL")?.trim() || PRIMARY_MODEL;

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
    return jsonResponse(502, { error: "Gemini API returned an empty analysis." });
  }

  return jsonResponse(200, {
    analysisJson: generatedText,
    quota,
  });
});
