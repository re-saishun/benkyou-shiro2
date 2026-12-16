import { createClient } from "@supabase/supabase-js";

// =========================================================================
// Supabase config. Override with PUBLIC_SUPABASE_URL / PUBLIC_SUPABASE_ANON_KEY
// (Vercel -> Settings -> Environment Variables). Only use the anon/publishable key.
// =========================================================================
const DEFAULT_SUPABASE_CONFIG = {
  url: import.meta.env.PUBLIC_SUPABASE_URL || "https://ngklhzsuzxehmqfopmoy.supabase.co",
  anonKey: import.meta.env.PUBLIC_SUPABASE_ANON_KEY || "sb_publishable_C0Om74g20eD_DZRLU9BAEA_-lAIxS0p"
};

const LS_CLIENT_ID = "shiro_live_web_client_id";
const LS_NICK = "shiro_live_web_nickname";

function getActiveConfig() {
  const url = DEFAULT_SUPABASE_CONFIG.url.trim().replace(/\/+$/, "");
  const anonKey = DEFAULT_SUPABASE_CONFIG.anonKey.trim();
  const configured = Boolean(
    url &&
    anonKey &&
    !url.includes("YOUR_PROJECT_REF") &&
    !anonKey.includes("YOUR_SUPABASE_ANON_KEY")
  );
  return { url, anonKey, configured };
}

function getOrCreateClientId() {
  let id = localStorage.getItem(LS_CLIENT_ID);
  if (!id) {
    const chars = "0123456789abcdef";
    let rand = "";
    for (let i = 0; i < 24; i++) rand += chars[Math.floor(Math.random() * chars.length)];
    id = "web-" + rand;
    localStorage.setItem(LS_CLIENT_ID, id);
  }
  return id;
}

// -------------------------------------------------------------------------
// App State
// -------------------------------------------------------------------------
let sb = null;
let realtimeChannel = null;
let reconnectTimer = null;
let pollTimer = null;
let clockTimer = null;
let isFetchingBundle = false;
let pendingRefetch = false;

const app = {
  clientId: getOrCreateClientId(),
  showJoin: false,
  room: null,
  participants: [],
  answers: [],
  myParticipant: null,
  trackedQuestionKey: "",
  hasObservedNonPlayingState: false,
  clockOffsetMs: null,
  serverTimeRpcUnsupported: false,
  activeCharIdx: 0,
  drawnStrokes: [],
  completedMistakes: [],
  isSubmitting: false,
  currentStrokePoints: null,
  lastRenderedChoiceKey: "",
  renderedScores: {},
  lastStandingsSignature: "",
  leaderboardEnteredKey: "",
  leaderboardEnteredMs: 0
};

const LEADERBOARD_AUTO_ADVANCE_SECONDS = 6;

const el = (id) => document.getElementById(id);

function showError(msg) {
  const box = el("globalError");
  if (!msg) {
    box.classList.add("hidden");
    box.textContent = "";
  } else {
    box.textContent = msg;
    box.classList.remove("hidden");
  }
}

function initSupabaseClient() {
  const cfg = getActiveConfig();
  if (!cfg.configured) {
    console.warn("Supabase credentials are not configured in DEFAULT_SUPABASE_CONFIG.");
    sb = null;
    return null;
  }
  sb = createClient(cfg.url, cfg.anonKey, {
    realtime: { params: { eventsPerSecond: 10 } }
  });
  return sb;
}

// -------------------------------------------------------------------------
// Server Clock Calibration (Prevents instant "Time expired" on skewed clocks)
// -------------------------------------------------------------------------
async function syncServerClock() {
  if (!sb || app.serverTimeRpcUnsupported) return;
  try {
    const t0 = Date.now();
    const { data, error } = await sb.rpc("get_live_server_now");
    const rtt = Date.now() - t0;
    if (error) {
      app.serverTimeRpcUnsupported = true;
      return;
    }
    if (data) {
      const serverMs = new Date(data).getTime();
      if (Number.isFinite(serverMs)) {
        app.clockOffsetMs = Math.round((Date.now() - rtt / 2) - serverMs);
      }
    }
  } catch (_e) {
    app.serverTimeRpcUnsupported = true;
  }
}

function effectiveNowMs() {
  return Date.now() - (app.clockOffsetMs ?? 0);
}

function calibrateClockOnRoomTransition(room, wasObservingRoom) {
  if (!room) return;
  if (room.status !== "playing") {
    app.hasObservedNonPlayingState = true;
    return;
  }
  if (!room.question_started_at) return;
  const startedMs = new Date(room.question_started_at).getTime();
  if (!Number.isFinite(startedMs)) return;

  const rawElapsedMs = Date.now() - startedMs;
  const limitMs = (room.timer_seconds || 0) * 1000;

  if (app.clockOffsetMs === null) {
    if (wasObservingRoom && (rawElapsedMs > 3500 || rawElapsedMs < -2000)) {
      app.clockOffsetMs = Math.round(rawElapsedMs);
    } else if (rawElapsedMs < -2000 || (limitMs > 0 && rawElapsedMs >= limitMs)) {
      app.clockOffsetMs = Math.round(rawElapsedMs);
    }
  } else {
    const adjustedElapsed = effectiveNowMs() - startedMs;
    if (adjustedElapsed < -2000) {
      app.clockOffsetMs = Math.round(app.clockOffsetMs + adjustedElapsed);
    }
  }
}

// -------------------------------------------------------------------------
// KanjiVG SVG Parser & Stroke Evaluator
// -------------------------------------------------------------------------
function parseSvgPathToPoints(d) {
  const tokens = d.match(/[a-zA-Z]|[-+]?(?:\d*\.\d+|\d+)(?:[eE][-+]?\d+)?/g) || [];
  let i = 0;
  let cmd = "";
  let cx = 0, cy = 0, sx = 0, sy = 0;
  let lastCpX = 0, lastCpY = 0;
  const pts = [];

  const nextNum = () => parseFloat(tokens[i++]);
  const addSeg = (x1, y1, x2, y2) => {
    if (pts.length === 0) pts.push({ x: x1, y: y1 });
    pts.push({ x: x2, y: y2 });
  };
  const addCubic = (x0, y0, x1, y1, x2, y2, x3, y3) => {
    const steps = 10;
    if (pts.length === 0) pts.push({ x: x0, y: y0 });
    for (let s = 1; s <= steps; s++) {
      const t = s / steps;
      const u = 1 - t;
      const x = u*u*u*x0 + 3*u*u*t*x1 + 3*u*t*t*x2 + t*t*t*x3;
      const y = u*u*u*y0 + 3*u*u*t*y1 + 3*u*t*t*y2 + t*t*t*y3;
      pts.push({ x, y });
    }
  };
  const addQuad = (x0, y0, x1, y1, x2, y2) => {
    const steps = 8;
    if (pts.length === 0) pts.push({ x: x0, y: y0 });
    for (let s = 1; s <= steps; s++) {
      const t = s / steps;
      const u = 1 - t;
      const x = u*u*x0 + 2*u*t*x1 + t*t*x2;
      const y = u*u*y0 + 2*u*t*y1 + t*t*y2;
      pts.push({ x, y });
    }
  };

  while (i < tokens.length) {
    if (/^[a-zA-Z]$/.test(tokens[i])) {
      cmd = tokens[i++];
      if (cmd === "Z" || cmd === "z") {
        addSeg(cx, cy, sx, sy);
        cx = sx; cy = sy;
        continue;
      }
    }
    const rel = cmd === cmd.toLowerCase();
    const op = cmd.toUpperCase();
    if (op === "M") {
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      cx = sx = x; cy = sy = y;
      pts.push({ x, y });
      cmd = rel ? "l" : "L";
    } else if (op === "L") {
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      addSeg(cx, cy, x, y);
      cx = x; cy = y;
    } else if (op === "H") {
      const x = nextNum() + (rel ? cx : 0);
      addSeg(cx, cy, x, cy);
      cx = x;
    } else if (op === "V") {
      const y = nextNum() + (rel ? cy : 0);
      addSeg(cx, cy, cx, y);
      cy = y;
    } else if (op === "C") {
      const x1 = nextNum() + (rel ? cx : 0);
      const y1 = nextNum() + (rel ? cy : 0);
      const x2 = nextNum() + (rel ? cx : 0);
      const y2 = nextNum() + (rel ? cy : 0);
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      addCubic(cx, cy, x1, y1, x2, y2, x, y);
      lastCpX = x2; lastCpY = y2;
      cx = x; cy = y;
    } else if (op === "S") {
      const x1 = 2 * cx - lastCpX;
      const y1 = 2 * cy - lastCpY;
      const x2 = nextNum() + (rel ? cx : 0);
      const y2 = nextNum() + (rel ? cy : 0);
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      addCubic(cx, cy, x1, y1, x2, y2, x, y);
      lastCpX = x2; lastCpY = y2;
      cx = x; cy = y;
    } else if (op === "Q") {
      const x1 = nextNum() + (rel ? cx : 0);
      const y1 = nextNum() + (rel ? cy : 0);
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      addQuad(cx, cy, x1, y1, x, y);
      lastCpX = x1; lastCpY = y1;
      cx = x; cy = y;
    } else if (op === "T") {
      const x1 = 2 * cx - lastCpX;
      const y1 = 2 * cy - lastCpY;
      const x = nextNum() + (rel ? cx : 0);
      const y = nextNum() + (rel ? cy : 0);
      addQuad(cx, cy, x1, y1, x, y);
      lastCpX = x1; lastCpY = y1;
      cx = x; cy = y;
    } else {
      i++;
    }
  }
  return pts;
}

function approximateEvenly(points, count = 22) {
  if (!points || points.length < 2) return null;
  let totalLen = 0;
  const segLens = [];
  for (let i = 1; i < points.length; i++) {
    const len = Math.hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y);
    segLens.push(len);
    totalLen += len;
  }
  if (totalLen < 1) return null;
  const out = [points[0]];
  const step = totalLen / (count - 1);
  let segIdx = 0;
  let accum = 0;
  for (let k = 1; k < count - 1; k++) {
    const target = k * step;
    while (segIdx < segLens.length - 1 && accum + segLens[segIdx] < target) {
      accum += segLens[segIdx];
      segIdx++;
    }
    const segLen = Math.max(0.0001, segLens[segIdx]);
    const t = (target - accum) / segLen;
    const p1 = points[segIdx];
    const p2 = points[segIdx + 1];
    out.push({ x: p1.x + (p2.x - p1.x) * t, y: p1.y + (p2.y - p1.y) * t });
  }
  out.push(points[points.length - 1]);
  return { points: out, length: totalLen };
}

function areStrokesSimilar(svgD, userPoints) {
  const targetApprox = approximateEvenly(parseSvgPathToPoints(svgD));
  const userApprox = approximateEvenly(userPoints);
  if (!targetApprox || !userApprox) return false;

  const lengthErr = 20 * Math.abs(targetApprox.length - userApprox.length) / 109;
  const centerOf = (arr) => {
    let sx = 0, sy = 0;
    for (const p of arr) { sx += p.x; sy += p.y; }
    return { x: sx / arr.length, y: sy / arr.length };
  };
  const c1 = centerOf(targetApprox.points);
  const c2 = centerOf(userApprox.points);
  const centerErr = 2 * Math.hypot(c1.x - c2.x, c1.y - c2.y);

  const centered1 = targetApprox.points.map(p => ({ x: p.x - c1.x, y: p.y - c1.y }));
  const centered2 = userApprox.points.map(p => ({ x: p.x - c2.x, y: p.y - c2.y }));

  const boundsOf = (arr) => {
    let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
    for (const p of arr) {
      if (p.x < minX) minX = p.x;
      if (p.x > maxX) maxX = p.x;
      if (p.y < minY) minY = p.y;
      if (p.y > maxY) maxY = p.y;
    }
    return { w: Math.max(1, maxX - minX), h: Math.max(1, maxY - minY) };
  };

  const b1 = boundsOf(centered1);
  const b2 = boundsOf(centered2);
  const scaleErr = 5 * (Math.max(b1.w, b2.w) / Math.min(b1.w, b2.w) + Math.max(b1.h, b2.h) / Math.min(b1.h, b2.h));

  let distSum = 0;
  for (let i = 0; i < centered1.length; i++) {
    const sx = centered1[i].x * (b2.w / b1.w);
    const sy = centered1[i].y * (b2.h / b1.h);
    distSum += Math.hypot(sx - centered2[i].x, sy - centered2[i].y);
  }
  const distErr = 0.2 * distSum;

  return (lengthErr + centerErr + scaleErr + distErr) <= 105;
}

// -------------------------------------------------------------------------
// Writing Canvas Drawing + Undo + Auto-submit on Final Stroke
// -------------------------------------------------------------------------
const canvas = el("writeCanvas");
const ctx = canvas.getContext("2d");

function renderWritingCanvas() {
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);

  ctx.save();
  ctx.strokeStyle = "#2c2c2c";
  ctx.lineWidth = 3;
  ctx.setLineDash([12, 12]);
  ctx.beginPath();
  ctx.moveTo(w / 2, 0); ctx.lineTo(w / 2, h);
  ctx.moveTo(0, h / 2); ctx.lineTo(w, h / 2);
  ctx.stroke();
  ctx.restore();

  const drawStroke = (pts) => {
    if (!pts || pts.length < 2) return;
    ctx.save();
    ctx.strokeStyle = "#ededec";
    ctx.lineWidth = 16;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.beginPath();
    ctx.moveTo((pts[0].x / 109) * w, (pts[0].y / 109) * h);
    for (let i = 1; i < pts.length; i++) {
      ctx.lineTo((pts[i].x / 109) * w, (pts[i].y / 109) * h);
    }
    ctx.stroke();
    ctx.restore();
  };

  for (const s of app.drawnStrokes) drawStroke(s);
  if (app.currentStrokePoints) drawStroke(app.currentStrokePoints);
}

function canvasPointFromEvent(e) {
  const rect = canvas.getBoundingClientRect();
  const x = ((e.clientX - rect.left) / Math.max(1, rect.width)) * 109;
  const y = ((e.clientY - rect.top) / Math.max(1, rect.height)) * 109;
  return { x: Math.max(0, Math.min(109, x)), y: Math.max(0, Math.min(109, y)) };
}

function canDrawWritingNow() {
  if (!app.room || app.room.status !== "playing" || app.room.sub_mode !== "writing") return false;
  if (!app.myParticipant || app.isSubmitting) return false;
  const already = app.answers.some(a => a.participant_id === app.myParticipant.id && a.question_index === app.room.current_index);
  if (already) return false;
  if (isQuestionTimeUp()) return false;
  const q = app.room.questions?.[app.room.current_index];
  const charSpec = q?.writingChars?.[app.activeCharIdx];
  if (!charSpec) return false;
  return app.drawnStrokes.length < charSpec.strokeCount;
}

canvas.addEventListener("pointerdown", (e) => {
  if (!canDrawWritingNow()) return;
  try { canvas.setPointerCapture(e.pointerId); } catch (_err) {}
  app.currentStrokePoints = [canvasPointFromEvent(e)];
  renderWritingCanvas();
});

canvas.addEventListener("pointermove", (e) => {
  if (!app.currentStrokePoints) return;
  app.currentStrokePoints.push(canvasPointFromEvent(e));
  renderWritingCanvas();
});

async function handleStrokeFinished() {
  if (!app.currentStrokePoints) return;
  const stroke = app.currentStrokePoints;
  app.currentStrokePoints = null;
  if (stroke.length < 2) {
    renderWritingCanvas();
    return;
  }

  app.drawnStrokes.push(stroke);
  renderWritingCanvas();

  const q = app.room?.questions?.[app.room.current_index];
  const charSpec = q?.writingChars?.[app.activeCharIdx];
  if (!q || !charSpec) return;

  if (app.drawnStrokes.length < charSpec.strokeCount) {
    renderPlayState();
    return;
  }

  let mistakes = 0;
  const count = Math.max(charSpec.strokes.length, app.drawnStrokes.length);
  for (let i = 0; i < count; i++) {
    const expected = charSpec.strokes[i];
    const user = app.drawnStrokes[i];
    if (!expected || !user || !areStrokesSimilar(expected, user)) {
      mistakes++;
    }
  }
  app.completedMistakes.push(mistakes);

  if (app.activeCharIdx < q.writingChars.length - 1) {
    app.activeCharIdx += 1;
    app.drawnStrokes = [];
    renderWritingCanvas();
    renderPlayState();
  } else {
    const isCorrect = q.writingChars.every((cs, idx) => {
      const m = app.completedMistakes[idx] ?? 99;
      if (cs.strokeCount === 1) return m === 0;
      if (cs.strokeCount <= 3) return m < 2;
      return m <= 2;
    });
    await submitLiveAnswer(q.correctAnswer, isCorrect);
  }
}

canvas.addEventListener("pointerup", handleStrokeFinished);
canvas.addEventListener("pointercancel", () => {
  app.currentStrokePoints = null;
  renderWritingCanvas();
});

el("undoBtn").addEventListener("click", () => {
  const q = app.room?.questions?.[app.room.current_index];
  const charSpec = q?.writingChars?.[app.activeCharIdx];
  if (!charSpec || app.isSubmitting) return;
  if (app.drawnStrokes.length > 0 && app.drawnStrokes.length < charSpec.strokeCount) {
    app.drawnStrokes.pop();
    renderWritingCanvas();
    renderPlayState();
  }
});

// -------------------------------------------------------------------------
// Timer & Realtime Sync
// -------------------------------------------------------------------------
function computeRemainingSeconds() {
  if (!app.room || app.room.status !== "playing" || !app.room.timer_seconds || app.room.timer_seconds <= 0 || !app.room.question_started_at) {
    return null;
  }
  const started = new Date(app.room.question_started_at).getTime();
  if (!Number.isFinite(started)) return app.room.timer_seconds;
  const elapsedSec = Math.max(0, Math.floor((effectiveNowMs() - started) / 1000));
  return Math.max(0, app.room.timer_seconds - elapsedSec);
}

function isQuestionTimeUp() {
  const rem = computeRemainingSeconds();
  return rem !== null && rem <= 0;
}

function computeResponseMs() {
  if (!app.room?.question_started_at) return 0;
  const started = new Date(app.room.question_started_at).getTime();
  if (!Number.isFinite(started)) return 0;
  return Math.max(0, Math.round(effectiveNowMs() - started));
}

function applyRoomUpdate(nextRoom) {
  if (!nextRoom) return;
  const wasObservingRoom = Boolean(app.room) && (app.hasObservedNonPlayingState || app.room.status === "playing");
  app.room = nextRoom;

  const nextQKey = nextRoom.status === "playing"
    ? `${nextRoom.id}:${nextRoom.current_index}:${nextRoom.question_started_at || ""}`
    : "";

  if (nextRoom.status === "playing" && app.trackedQuestionKey !== nextQKey) {
    calibrateClockOnRoomTransition(nextRoom, wasObservingRoom);
    app.trackedQuestionKey = nextQKey;
    app.activeCharIdx = 0;
    app.drawnStrokes = [];
    app.completedMistakes = [];
    app.currentStrokePoints = null;
    app.lastRenderedChoiceKey = "";
    renderWritingCanvas();
  } else if (nextRoom.status !== "playing") {
    app.hasObservedNonPlayingState = true;
    app.trackedQuestionKey = "";
  }

  if (nextRoom.status === "leaderboard") {
    const lbKey = `${nextRoom.id}:${nextRoom.current_index}:lb`;
    if (app.leaderboardEnteredKey !== lbKey) {
      app.leaderboardEnteredKey = lbKey;
      app.leaderboardEnteredMs = effectiveNowMs();
    }
  } else {
    app.leaderboardEnteredKey = "";
    app.leaderboardEnteredMs = 0;
  }
}

async function fetchRoomBundle() {
  if (!sb || !app.room?.id) return;
  if (isFetchingBundle) {
    pendingRefetch = true;
    return;
  }
  isFetchingBundle = true;
  const roomId = app.room.id;
  try {
    const [rRes, pRes, aRes] = await Promise.all([
      sb.from("live_rooms").select("*").eq("id", roomId).single(),
      sb.from("live_participants").select("*").eq("room_id", roomId).order("score", { ascending: false }).order("joined_at", { ascending: true }),
      sb.from("live_answers").select("*").eq("room_id", roomId)
    ]);
    if (!app.room || app.room.id !== roomId) return;
    if (rRes.data) applyRoomUpdate(rRes.data);
    if (pRes.data) {
      app.participants = pRes.data;
      app.myParticipant = app.participants.find(p => p.client_id === app.clientId) || app.myParticipant;
    }
    if (aRes.data) app.answers = aRes.data;

    renderScreen();
  } catch (err) {
    console.error("Failed to sync room state:", err);
  } finally {
    isFetchingBundle = false;
    if (pendingRefetch) {
      pendingRefetch = false;
      fetchRoomBundle();
    }
  }
}

function subscribeRoom(roomId) {
  if (realtimeChannel && sb) {
    try { sb.removeChannel(realtimeChannel); } catch (_e) {}
  }
  if (reconnectTimer) {
    clearTimeout(reconnectTimer);
    reconnectTimer = null;
  }

  realtimeChannel = sb.channel("guest-room-" + roomId)
    .on("postgres_changes", { event: "*", schema: "public", table: "live_rooms", filter: `id=eq.${roomId}` }, (payload) => {
      if (payload?.new) {
        applyRoomUpdate(payload.new);
        renderScreen();
      }
      fetchRoomBundle();
    })
    .on("postgres_changes", { event: "*", schema: "public", table: "live_participants", filter: `room_id=eq.${roomId}` }, () => {
      fetchRoomBundle();
    })
    .on("postgres_changes", { event: "*", schema: "public", table: "live_answers", filter: `room_id=eq.${roomId}` }, () => {
      fetchRoomBundle();
    })
    .subscribe((status) => {
      if (status === "CHANNEL_ERROR" || status === "TIMED_OUT" || status === "CLOSED") {
        if (!app.room) return;
        if (!reconnectTimer) {
          reconnectTimer = setTimeout(() => {
            reconnectTimer = null;
            if (app.room?.id === roomId) {
              subscribeRoom(roomId);
              fetchRoomBundle();
            }
          }, 2500);
        }
      }
    });

  if (pollTimer) clearInterval(pollTimer);
  pollTimer = setInterval(fetchRoomBundle, 2000);

  if (clockTimer) clearInterval(clockTimer);
  let prevTimeUp = isQuestionTimeUp();
  clockTimer = setInterval(() => {
    if (app.room?.status === "playing") {
      updateTimerUI();
      const nowTimeUp = isQuestionTimeUp();
      if (nowTimeUp !== prevTimeUp) {
        prevTimeUp = nowTimeUp;
        renderPlayState();
      }
    } else if (app.room?.status === "leaderboard") {
      updateLeaderboardCountdownUI();
    }
  }, 250);
}

window.addEventListener("focus", () => {
  if (app.room?.id) fetchRoomBundle();
});
document.addEventListener("visibilitychange", () => {
  if (!document.hidden && app.room?.id) fetchRoomBundle();
});

async function submitLiveAnswer(answerText, isCorrect) {
  if (!sb || !app.room || !app.myParticipant || app.isSubmitting) return;
  app.isSubmitting = true;
  showError("");
  renderPlayState();
  try {
    const { error } = await sb.rpc("submit_live_answer", {
      p_room_id: app.room.id,
      p_participant_id: app.myParticipant.id,
      p_question_index: app.room.current_index,
      p_answer_payload: { answer: answerText },
      p_is_correct: isCorrect,
      p_response_ms: computeResponseMs()
    });
    if (error) {
      showError(error.message);
    } else {
      await fetchRoomBundle();
    }
  } catch (err) {
    showError(err?.message || "Failed to submit answer.");
  } finally {
    app.isSubmitting = false;
    renderPlayState();
  }
}

el("versusViewBtn").addEventListener("click", async () => {
  if (!sb || !app.room || !app.myParticipant) return;
  el("versusViewBtn").disabled = true;
  try {
    const { error } = await sb.rpc("versus_reveal_card", {
      p_room_id: app.room.id,
      p_participant_id: app.myParticipant.id
    });
    if (error) showError(error.message);
    else await fetchRoomBundle();
  } finally {
    el("versusViewBtn").disabled = false;
  }
});

async function rateVersus(rating) {
  if (!sb || !app.room || !app.myParticipant) return;
  const { error } = await sb.rpc("versus_grade_turn", {
    p_room_id: app.room.id,
    p_participant_id: app.myParticipant.id,
    p_rating: rating
  });
  if (error) showError(error.message);
  else await fetchRoomBundle();
}
el("rateAgainBtn").addEventListener("click", () => rateVersus("again"));
el("rateHardBtn").addEventListener("click", () => rateVersus("hard"));
el("rateEasyBtn").addEventListener("click", () => rateVersus("easy"));

// -------------------------------------------------------------------------
// Rendering
// -------------------------------------------------------------------------
function renderLobbyParticipants(targetEl) {
  targetEl.innerHTML = "";
  app.participants.forEach((p) => {
    const row = document.createElement("div");
    row.className = "list-item";

    const left = document.createElement("div");
    left.style.minWidth = "0";
    const isMe = app.myParticipant && p.id === app.myParticipant.id;
    left.innerHTML = `<div style="font-weight:${isMe ? "700" : "500"};overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${escapeHtml(p.nickname + (isMe ? " (You)" : ""))}</div>`;

    const right = document.createElement("div");
    right.className = "row";
    const platformLabel = p.platform === "web" ? "Web" : "Android";
    right.innerHTML = `<span class="pill">${platformLabel}</span>`;

    row.appendChild(left);
    row.appendChild(right);
    targetEl.appendChild(row);
  });
}

function animateScoreText(node, fromVal, toVal) {
  if (fromVal === toVal) {
    node.textContent = `${toVal} pts`;
    return;
  }
  const duration = 680;
  const start = performance.now();
  const step = (now) => {
    const t = Math.min(1, (now - start) / duration);
    const eased = 1 - Math.pow(1 - t, 3);
    const current = Math.round(fromVal + (toVal - fromVal) * eased);
    node.textContent = `${current} pts`;
    if (t < 1) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

function renderAnimatedLeaderboard(targetEl, isFinal) {
  const sorted = [...app.participants].sort((a, b) => (b.score || 0) - (a.score || 0));
  const sig = `${isFinal}:${app.room?.current_index}:${sorted.map(p => `${p.id}:${p.score}:${p.streak}`).join("|")}`;
  if (sig === app.lastStandingsSignature) return;
  app.lastStandingsSignature = sig;

  const maxScore = Math.max(1, sorted[0]?.score || 0);
  targetEl.innerHTML = "";

  sorted.forEach((p, idx) => {
    const isMe = app.myParticipant && p.id === app.myParticipant.id;
    const scoreVal = p.score || 0;
    const prevScore = app.renderedScores[p.id] ?? 0;
    app.renderedScores[p.id] = scoreVal;

    const row = document.createElement("div");
    const podiumClass = idx === 0 ? " podium-1" : idx === 1 ? " podium-2" : idx === 2 ? " podium-3" : "";
    row.className = "lb-row" + (isMe ? " is-me" : "") + podiumClass;
    row.style.animationDelay = `${Math.min(idx * 55, 320)}ms`;

    const top = document.createElement("div");
    top.className = "lb-top";

    const left = document.createElement("div");
    left.className = "row";
    left.style.minWidth = "0";
    left.style.flex = "1";

    const rankSpan = document.createElement("span");
    const rankClass = idx === 0 ? " rank-1" : idx === 1 ? " rank-2" : idx === 2 ? " rank-3" : "";
    rankSpan.className = "lb-rank" + rankClass;
    rankSpan.textContent = `#${idx + 1}`;

    const nameCol = document.createElement("div");
    nameCol.style.minWidth = "0";
    nameCol.innerHTML = `<div style="font-weight:${isMe || idx === 0 ? "700" : "600"};overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${escapeHtml(p.nickname + (isMe ? " (You)" : ""))}</div>` +
      (p.streak > 1 ? `<div style="font-size:11px;color:var(--accent);font-weight:600;">${p.streak} streak</div>` : "");

    left.appendChild(rankSpan);
    left.appendChild(nameCol);

    const right = document.createElement("div");
    right.className = "row";
    const platformPill = document.createElement("span");
    platformPill.className = "pill";
    platformPill.textContent = p.platform === "web" ? "Web" : "Android";

    const ptsPill = document.createElement("span");
    ptsPill.className = "pill pill-accent tnum";
    animateScoreText(ptsPill, prevScore, scoreVal);

    right.appendChild(platformPill);
    right.appendChild(ptsPill);

    top.appendChild(left);
    top.appendChild(right);

    const barTrack = document.createElement("div");
    barTrack.className = "lb-bar-track";
    const barFill = document.createElement("div");
    barFill.className = "lb-bar-fill" + rankClass;
    const pct = scoreVal <= 0 ? 0 : Math.max(6, Math.round((scoreVal / maxScore) * 100));
    barTrack.appendChild(barFill);

    row.appendChild(top);
    row.appendChild(barTrack);
    targetEl.appendChild(row);

    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        barFill.style.width = `${pct}%`;
      });
    });
  });
}

function computeLeaderboardRemainingSeconds() {
  const r = app.room;
  if (!r || r.status !== "leaderboard") return LEADERBOARD_AUTO_ADVANCE_SECONDS;

  const lbKey = `${r.id}:${r.current_index}:lb`;
  if (app.leaderboardEnteredKey !== lbKey) {
    app.leaderboardEnteredKey = lbKey;
    app.leaderboardEnteredMs = effectiveNowMs();
  }

  const now = effectiveNowMs();
  let anchor = app.leaderboardEnteredMs || now;
  if (r.updated_at) {
    const updatedMs = new Date(r.updated_at).getTime();
    if (Number.isFinite(updatedMs)) {
      const diffSec = (now - updatedMs) / 1000;
      if (diffSec >= -2 && diffSec <= 60) {
        anchor = updatedMs;
      }
    }
  }
  const elapsedSec = Math.max(0, Math.floor((now - anchor) / 1000));
  return Math.max(0, Math.min(LEADERBOARD_AUTO_ADVANCE_SECONDS, LEADERBOARD_AUTO_ADVANCE_SECONDS - elapsedSec));
}

function updateLeaderboardCountdownUI() {
  const r = app.room;
  if (!r) return;
  const isFinal = r.status === "finished";
  const wrap = el("standingsCountdownWrap");
  const liveStatus = el("standingsLiveStatus");
  if (isFinal || r.status !== "leaderboard") {
    wrap.classList.add("hidden");
    liveStatus.classList.add("hidden");
    return;
  }
  wrap.classList.remove("hidden");
  liveStatus.classList.remove("hidden");

  const rem = computeLeaderboardRemainingSeconds();
  const hasNext = (r.current_index + 1) < (r.questions?.length || 0);
  el("standingsLiveText").textContent = `${rem}s`;
  el("standingsCountdownText").textContent = hasNext
    ? `Next question in ${rem}s`
    : `Final standings in ${rem}s`;
  const pct = Math.max(0, Math.min(100, (rem / LEADERBOARD_AUTO_ADVANCE_SECONDS) * 100));
  el("standingsCountdownFill").style.width = `${pct}%`;
}

function updateTimerUI() {
  const rem = computeRemainingSeconds();
  const pill = el("timerPill");
  const track = el("timerTrack");
  const fill = el("timerFill");
  if (rem === null) {
    pill.textContent = "No limit";
    pill.className = "pill tnum";
    track.classList.add("hidden");
  } else {
    pill.textContent = `${rem}s`;
    pill.className = rem <= 5 ? "pill pill-danger tnum" : "pill tnum";
    track.classList.remove("hidden");
    const pct = Math.max(0, Math.min(100, (rem / app.room.timer_seconds) * 100));
    fill.style.width = `${pct}%`;
    fill.style.background = rem <= 5 ? "var(--danger)" : "var(--accent)";
  }
}

function renderPlayState() {
  const r = app.room;
  const q = r?.questions?.[r.current_index];
  if (!q) return;

  el("questionCounter").textContent = `Question ${r.current_index + 1} of ${r.questions.length}`;
  updateTimerUI();

  const myAns = app.myParticipant
    ? app.answers.find(a => a.participant_id === app.myParticipant.id && a.question_index === r.current_index)
    : null;
  const timeUp = isQuestionTimeUp();

  el("choiceSection").classList.toggle("hidden", r.sub_mode !== "reading" && r.sub_mode !== "picker");
  el("writeSection").classList.toggle("hidden", r.sub_mode !== "writing");
  el("versusSection").classList.toggle("hidden", r.sub_mode !== "flashcard");

  if (r.sub_mode === "reading" || r.sub_mode === "picker") {
    el("choicePrompt").textContent = q.prompt || "";
    el("choiceSecondary").textContent = q.secondaryPrompt || "";

    const fb = el("choiceFeedback");
    if (myAns) {
      fb.classList.remove("hidden");
      fb.className = myAns.is_correct ? "banner banner-success" : "banner banner-error";
      fb.textContent = myAns.is_correct
        ? `Correct (+${myAns.points_awarded} pts) — Answer: ${q.correctAnswer}`
        : `Incorrect (+0 pts) — Correct: ${q.correctAnswer}`;
    } else if (timeUp) {
      fb.classList.remove("hidden");
      fb.className = "banner banner-error";
      fb.textContent = "Time expired";
    } else {
      fb.classList.add("hidden");
    }

    const locked = Boolean(myAns) || timeUp || app.isSubmitting;
    const choiceKey = `${r.id}:${r.current_index}:${locked}:${Boolean(myAns)}:${myAns?.is_correct}`;
    if (app.lastRenderedChoiceKey !== choiceKey) {
      app.lastRenderedChoiceKey = choiceKey;
      const optsEl = el("choiceOptions");
      optsEl.innerHTML = "";
      (q.options || []).forEach((optText, idx) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "choice-btn" + (myAns && optText === q.correctAnswer ? " correct" : "");
        btn.disabled = locked;
        btn.textContent = optText;
        btn.addEventListener("click", () => {
          const isCorrect = q.correctIndex != null ? idx === q.correctIndex : optText === q.correctAnswer;
          submitLiveAnswer(optText, isCorrect);
        });
        optsEl.appendChild(btn);
      });
    }
  } else if (r.sub_mode === "writing") {
    el("writePrompt").textContent = q.prompt || "";
    el("writeSecondary").textContent = q.secondaryPrompt || "";

    const chars = q.writingChars || [];
    const dotsEl = el("writeCharDots");
    if (chars.length > 1) {
      dotsEl.classList.remove("hidden");
      dotsEl.innerHTML = "";
      chars.forEach((_, idx) => {
        const d = document.createElement("div");
        d.className = "char-dot" + (myAns || idx < app.activeCharIdx ? " done" : idx === app.activeCharIdx ? " active" : "");
        dotsEl.appendChild(d);
      });
    } else {
      dotsEl.classList.add("hidden");
    }

    const fb = el("writeFeedback");
    const showBoard = !myAns && !timeUp;
    el("writeControls").classList.toggle("hidden", !showBoard);
    el("writeCanvasWrap").classList.toggle("hidden", !showBoard);

    if (myAns) {
      fb.classList.remove("hidden");
      fb.className = myAns.is_correct ? "banner banner-success" : "banner banner-error";
      fb.textContent = myAns.is_correct
        ? `Correct (+${myAns.points_awarded} pts) — Answer: ${q.correctAnswer}`
        : `Incorrect (+0 pts) — Correct: ${q.correctAnswer}`;
    } else if (timeUp) {
      fb.classList.remove("hidden");
      fb.className = "banner banner-error";
      fb.textContent = "Time expired";
    } else {
      fb.classList.add("hidden");
      const cs = chars[app.activeCharIdx];
      const expected = cs ? cs.strokeCount : 0;
      el("strokeCounter").textContent = `Strokes: ${app.drawnStrokes.length} / ${expected}`;
      el("undoBtn").disabled = app.drawnStrokes.length === 0 || app.drawnStrokes.length >= expected || app.isSubmitting;
      renderWritingCanvas();
    }
  } else if (r.sub_mode === "flashcard") {
    const vs = r.versus_state || {};
    const myId = app.myParticipant?.id;
    const isGuesser = myId === vs.guesserId;
    const isEvaluator = myId === vs.evaluatorId;

    el("versusRoundPill").textContent = `Round ${vs.roundNumber || 1}`;
    el("versusInstruction").textContent = isGuesser
      ? "Your turn to answer."
      : isEvaluator
      ? "Tap View Answer after guesser responds, then rate."
      : "Spectating active turn.";

    el("versusGuesserName").textContent = (vs.guesserName || "-") + (isGuesser ? " (You)" : "");
    el("versusEvaluatorName").textContent = (vs.evaluatorName || "-") + (isEvaluator ? " (You)" : "");
    el("versusGuesserBox").style.borderColor = isGuesser ? "var(--accent)" : "var(--border)";
    el("versusEvaluatorBox").style.borderColor = isEvaluator ? "var(--accent)" : "var(--border)";

    el("versusFront").textContent = q.prompt || "";
    el("versusFrontSub").textContent = q.secondaryPrompt || "";

    const revealed = Boolean(vs.answerRevealed);
    el("versusRevealBox").classList.toggle("hidden", !revealed);
    if (revealed) {
      el("versusReading").textContent = q.reading || "";
      el("versusRomaji").textContent = q.romaji || "";
      el("versusMeaning").textContent = q.meaning || "";
    }

    el("versusViewBtn").classList.toggle("hidden", !isEvaluator || revealed);
    el("versusRateRow").classList.toggle("hidden", !isEvaluator || !revealed);
  }
}

function renderScreen() {
  const r = app.room;
  const view = r
    ? (r.status === "waiting" ? "lobby" : r.status === "playing" ? "play" : "standings")
    : (app.showJoin ? "join" : "landing");
  el("appRoot").dataset.view = view;
  el("landingView").classList.toggle("hidden", view !== "landing");
  el("joinView").classList.toggle("hidden", view !== "join");
  el("lobbyView").classList.toggle("hidden", !r || r.status !== "waiting");
  el("playView").classList.toggle("hidden", !r || r.status !== "playing");
  el("standingsView").classList.toggle("hidden", !r || (r.status !== "leaderboard" && r.status !== "finished"));

  if (!r) {
    el("topTitle").textContent = "Shiro Live Test";
    el("topSubtitle").textContent = "GUEST CLIENT";
    el("scoreBadge").classList.add("hidden");
    return;
  }

  el("topTitle").textContent = r.room_name || "Live Room";
  el("topSubtitle").textContent = r.code;
  if (app.myParticipant) {
    el("scoreBadge").classList.remove("hidden");
    el("scoreBadge").textContent = `${app.myParticipant.score} pts`;
  }

  if (r.status === "waiting") {
    app.lastStandingsSignature = "";
    el("lobbyCode").textContent = r.code;
    el("lobbyCount").textContent = String(app.participants.length);
    renderLobbyParticipants(el("lobbyParticipants"));
  } else if (r.status === "playing") {
    app.lastStandingsSignature = "";
    renderPlayState();
  } else {
    const isFinal = r.status === "finished";
    el("standingsTitle").textContent = isFinal ? "Final Standings" : "Leaderboard";
    el("standingsQuestionLabel").textContent = isFinal
      ? ""
      : `Question ${(r.current_index || 0) + 1} of ${Math.max(1, r.questions?.length || 1)}`;
    el("standingsQuestionLabel").classList.toggle("hidden", isFinal);
    updateLeaderboardCountdownUI();
    renderAnimatedLeaderboard(el("standingsList"), isFinal);
    el("backToJoinBtn").classList.toggle("hidden", !isFinal);
  }
}

function escapeHtml(str) {
  return String(str).replace(/[&<>"']/g, s => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[s]));
}

// -------------------------------------------------------------------------
// Join Handlers
// -------------------------------------------------------------------------
el("joinForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  if (!sb) {
    initSupabaseClient();
    if (!sb) {
      showError("Live session service is currently unavailable.");
      return;
    }
  }
  const code = el("roomCodeInput").value.trim().toUpperCase();
  const nick = el("nicknameInput").value.trim();
  if (code.length !== 6) {
    showError("Room code must be 6 characters.");
    return;
  }
  if (!nick) {
    showError("Nickname is required.");
    return;
  }

  showError("");
  el("joinSubmitBtn").disabled = true;
  localStorage.setItem(LS_NICK, nick);

  try {
    await syncServerClock();
    const { data, error } = await sb.rpc("join_live_room", {
      p_code: code,
      p_client_id: app.clientId,
      p_nickname: nick,
      p_platform: "web"
    });

    if (error || !data?.room) {
      showError(error?.message || "Failed to join live room.");
      return;
    }

    app.hasObservedNonPlayingState = data.room.status !== "playing";
    app.trackedQuestionKey = "";
    app.renderedScores = {};
    app.lastStandingsSignature = "";
    app.myParticipant = data.participant;
    applyRoomUpdate(data.room);
    subscribeRoom(app.room.id);
    await fetchRoomBundle();
  } catch (err) {
    showError(err?.message || "Failed to join live room.");
  } finally {
    el("joinSubmitBtn").disabled = false;
  }
});

el("backToJoinBtn").addEventListener("click", () => {
  if (realtimeChannel && sb) sb.removeChannel(realtimeChannel);
  if (pollTimer) clearInterval(pollTimer);
  if (clockTimer) clearInterval(clockTimer);
  if (reconnectTimer) clearTimeout(reconnectTimer);
  app.room = null;
  app.showJoin = true;
  app.participants = [];
  app.answers = [];
  app.myParticipant = null;
  app.trackedQuestionKey = "";
  app.renderedScores = {};
  app.lastStandingsSignature = "";
  renderScreen();
});

// -------------------------------------------------------------------------
// Landing -> Join
// -------------------------------------------------------------------------
function openJoin() {
  app.showJoin = true;
  renderScreen();
  window.scrollTo(0, 0);
  setTimeout(() => {
    const target = el("roomCodeInput").value ? el("nicknameInput") : el("roomCodeInput");
    target.focus({ preventScroll: true });
  }, 120);
}

function closeJoin() {
  app.showJoin = false;
  showError("");
  renderScreen();
}

el("openJoinBtn").addEventListener("click", openJoin);
el("heroStage").addEventListener("click", openJoin);
el("joinBackBtn").addEventListener("click", closeJoin);

// Boot
(function boot() {
  const params = new URLSearchParams(window.location.search);
  const codeParam = (params.get("code") || "").trim().toUpperCase().slice(0, 6);
  if (codeParam) {
    el("roomCodeInput").value = codeParam;
    app.showJoin = true; // invite link: skip the landing screen
  }
  const savedNick = localStorage.getItem(LS_NICK) || "";
  if (savedNick) el("nicknameInput").value = savedNick;
  initSupabaseClient();
  syncServerClock();
  renderScreen();
})();
