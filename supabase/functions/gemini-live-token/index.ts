import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const DEFAULT_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025";
const CONSTRAINED_WS_ENDPOINT =
  "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained";

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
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
      error: "Authentication required. Please sign in to start Live Voice Chat.",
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
    action?: unknown;
    systemPrompt?: unknown;
    voiceName?: unknown;
    text?: unknown;
    stylePrompt?: unknown;
  } = {};
  try {
    body = await req.json();
  } catch {
    body = {};
  }

  const rawVoice = typeof body.voiceName === "string" ? body.voiceName.trim() : "Leda";
  const voiceName = /^[A-Za-z0-9_-]{1,32}$/.test(rawVoice) ? rawVoice : "Leda";

  if (body.action === "tts") {
    const rawText = typeof body.text === "string" ? body.text.trim().slice(0, 1200) : "";
    const rawStyle = typeof body.stylePrompt === "string" ? body.stylePrompt.trim().slice(0, 1200) : "";
    if (!rawText) {
      return jsonResponse(400, { error: "Missing text for TTS." });
    }
    const ttsInput = rawStyle ? `${rawStyle}\n\n${rawText}` : rawText;
    const ttsRes = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=${encodeURIComponent(geminiApiKey)}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: ttsInput }] }],
          generationConfig: {
            responseModalities: ["AUDIO"],
            speechConfig: {
              voiceConfig: {
                prebuiltVoiceConfig: { voiceName },
              },
            },
          },
        }),
      }
    );
    const ttsJsonText = await ttsRes.text();
    if (!ttsRes.ok) {
      return jsonResponse(502, {
        error: `Gemini TTS error (${ttsRes.status})`,
        details: ttsJsonText,
      });
    }
    let parsedTts: {
      candidates?: Array<{
        content?: {
          parts?: Array<{ inlineData?: { data?: string; mimeType?: string } }>;
        };
      }>;
    } = {};
    try {
      parsedTts = JSON.parse(ttsJsonText);
    } catch {
      return jsonResponse(502, { error: "Invalid Gemini TTS JSON response." });
    }
    const inline = parsedTts.candidates?.[0]?.content?.parts?.find((p) => p.inlineData?.data)?.inlineData;
    if (!inline?.data) {
      return jsonResponse(502, { error: "Gemini TTS returned no audio." });
    }
    return jsonResponse(200, {
      audioBase64: inline.data,
      mimeType: inline.mimeType ?? "audio/L16;rate=24000",
    });
  }

  const rawPrompt = typeof body.systemPrompt === "string" ? body.systemPrompt.trim() : "";
  const systemPrompt = rawPrompt.slice(0, 4000);

  const configuredLimit = Number.parseInt(Deno.env.get("DAILY_LIVE_LIMIT") ?? "20", 10);
  const dailyLimit = Number.isFinite(configuredLimit) && configuredLimit > 0 ? configuredLimit : 20;

  const { data: quotaRows, error: quotaError } = await userClient.rpc("consume_ai_quota", {
    p_feature: "gemini_live",
    p_daily_limit: dailyLimit,
    p_increment: 1,
  });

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
      error: `Daily Live Voice limit reached (${used}/${limit}). Please try again tomorrow.`,
      quota,
    });
  }

  const model = Deno.env.get("GEMINI_LIVE_MODEL")?.trim() || DEFAULT_MODEL;
  const normalizedModel = model.startsWith("models/") ? model : `models/${model}`;
  const nowMs = Date.now();
  const expireTime = new Date(nowMs + 30 * 60 * 1000).toISOString();
  const newSessionExpireTime = new Date(nowMs + 2 * 60 * 1000).toISOString();

  const tokenPayload: Record<string, unknown> = {
    uses: 1,
    expireTime,
    newSessionExpireTime,
    bidiGenerateContentSetup: {
      model: normalizedModel,
      generationConfig: {
        responseModalities: ["AUDIO"],
        thinkingConfig: {
          thinkingBudget: 0,
        },
        speechConfig: {
          voiceConfig: {
            prebuiltVoiceConfig: { voiceName },
          },
        },
      },
      ...(systemPrompt
        ? {
            systemInstruction: {
              parts: [{ text: systemPrompt }],
            },
          }
        : {}),
    },
  };

  let tokenResponse = await fetch(
    "https://generativelanguage.googleapis.com/v1alpha/auth_tokens",
    {
      method: "POST",
      headers: {
        "x-goog-api-key": geminiApiKey,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(tokenPayload),
    }
  );

  // Fallback if upstream rejects bidiGenerateContentSetup constraint format
  if (tokenResponse.status === 400) {
    const firstErr = await tokenResponse.text();
    console.warn("auth_tokens primary payload returned 400, retrying minimal payload:", firstErr);
    tokenResponse = await fetch(
      "https://generativelanguage.googleapis.com/v1alpha/auth_tokens",
      {
        method: "POST",
        headers: {
          "x-goog-api-key": geminiApiKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          uses: 1,
          expireTime,
          newSessionExpireTime,
        }),
      }
    );
  }

  const tokenRaw = await tokenResponse.text();
  if (!tokenResponse.ok) {
    console.error("Gemini auth_tokens error:", tokenResponse.status, tokenRaw);
    return jsonResponse(502, {
      error: `Failed to mint live voice session token (${tokenResponse.status}).`,
      details: tokenRaw,
    });
  }

  let parsedToken: { name?: string };
  try {
    parsedToken = JSON.parse(tokenRaw);
  } catch {
    return jsonResponse(502, { error: "Invalid response from Gemini token service." });
  }

  if (!parsedToken.name) {
    return jsonResponse(502, { error: "Gemini token response did not include token name." });
  }

  return jsonResponse(200, {
    token: parsedToken.name,
    model: normalizedModel,
    endpoint: CONSTRAINED_WS_ENDPOINT,
    expiresAt: expireTime,
    quota,
  });
});
