const http = require("node:http");
const { initializeAccountStore, handleAccountRoute, accountSyncConfigured } = require("./account-sync");

const PORT = Number(process.env.PORT || 8080);
const ACCESS_TOKEN = process.env.JARVIS_ACCESS_TOKEN;
const AI_API_KEY = process.env.AI_API_KEY;
const AI_PROVIDER = (process.env.AI_PROVIDER || "gemini").toLowerCase();
const AI_MODEL = process.env.AI_MODEL || "gemini-3.5-flash-lite";
const AI_BASE_URL = process.env.AI_BASE_URL || "https://api.openai.com/v1/chat/completions";
const WINDOW_MS = 60_000;
const MAX_REQUESTS_PER_WINDOW = 30;
const rateBuckets = new Map();

function send(res, status, data) {
  res.writeHead(status, { "content-type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(data));
}

function normalizeHistory(history) {
  return Array.isArray(history) ? history.slice(-8).map(item => ({
    role: item.role === "assistant" ? "assistant" : "user",
    content: String(item.content || "").slice(0, 3000)
  })).filter(item => item.content.trim()) : [];
}

async function askGemini(message, history) {
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(AI_MODEL)}:generateContent`;
  const contents = [
    ...history.map(item => ({
      role: item.role === "assistant" ? "model" : "user",
      parts: [{ text: item.content }]
    })),
    { role: "user", parts: [{ text: message }] }
  ];

  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      "x-goog-api-key": AI_API_KEY,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      systemInstruction: {
        parts: [{ text: "Ты JARVIS — быстрый русскоязычный помощник. Отвечай на русском, сразу переходи к сути, обычно 1–5 коротких предложений. Не рассуждай вслух." }]
      },
      contents,
      generationConfig: { temperature: 0.5, maxOutputTokens: 600 }
    }),
    signal: AbortSignal.timeout(25000)
  });

  const result = await response.json().catch(() => ({}));
  if (!response.ok) {
    console.error("Gemini provider error:", response.status, result.error?.status || "unknown");
    throw new Error("AI provider request failed");
  }

  const reply = (result.candidates?.[0]?.content?.parts || [])
    .map(part => typeof part.text === "string" ? part.text : "")
    .join("")
    .trim();
  if (!reply) throw new Error("AI provider returned an empty response");
  return reply;
}

async function askOpenAICompatible(message, history) {
  const response = await fetch(AI_BASE_URL, {
    method: "POST",
    headers: {
      "Authorization": "Bearer " + AI_API_KEY,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      model: AI_MODEL,
      messages: [
        { role: "system", content: "Ты JARVIS — русскоязычный персональный помощник. Отвечай ясно, безопасно и по делу." },
        ...history,
        { role: "user", content: message }
      ],
      temperature: 0.6
    }),
    signal: AbortSignal.timeout(45000)
  });

  const result = await response.json().catch(() => ({}));
  if (!response.ok) {
    console.error("AI provider error:", response.status, result.error?.type || "unknown");
    throw new Error("AI provider request failed");
  }
  const reply = result.choices?.[0]?.message?.content;
  if (typeof reply !== "string" || !reply.trim()) throw new Error("AI provider returned an empty response");
  return reply.trim();
}

const server = http.createServer(async (req, res) => {
  const pathname = new URL(req.url, `http://${req.headers.host || "localhost"}`).pathname;
  if (req.method === "GET" && pathname === "/health") {
    return send(res, 200, { status: "ok", service: "JARVIS API", accountSync: accountSyncConfigured() });
  }
  if (await handleAccountRoute(req, res, pathname)) return;
  if (req.method !== "POST" || pathname !== "/api/chat") {
    return send(res, 404, { error: "Not found" });
  }

  const clientIp = req.socket.remoteAddress || "unknown";
  const now = Date.now();
  const bucket = rateBuckets.get(clientIp) || { start: now, count: 0 };
  if (now - bucket.start >= WINDOW_MS) { bucket.start = now; bucket.count = 0; }
  bucket.count += 1;
  rateBuckets.set(clientIp, bucket);
  if (bucket.count > MAX_REQUESTS_PER_WINDOW) {
    return send(res, 429, { error: "Rate limit exceeded. Try again later." });
  }

  if (!ACCESS_TOKEN || !AI_API_KEY) {
    return send(res, 503, { error: "Server is not configured. Set JARVIS_ACCESS_TOKEN and AI_API_KEY." });
  }
  if (AI_PROVIDER !== "gemini" && AI_PROVIDER !== "openai-compatible") {
    return send(res, 503, { error: "Unsupported AI_PROVIDER. Use gemini or openai-compatible." });
  }

  const auth = req.headers.authorization || "";
  if (auth !== "Bearer " + ACCESS_TOKEN) return send(res, 401, { error: "Unauthorized" });

  try {
    let raw = "";
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 100_000) return send(res, 413, { error: "Request too large" });
    }
    const input = JSON.parse(raw || "{}");
    const message = String(input.message || "").trim().slice(0, 8000);
    if (!message) return send(res, 400, { error: "message is required" });

    const history = normalizeHistory(input.history);
    const reply = AI_PROVIDER === "gemini"
      ? await askGemini(message, history)
      : await askOpenAICompatible(message, history);

    return send(res, 200, { reply });
  } catch (error) {
    console.error("Request failed:", error.message);
    const status = error.message === "AI provider request failed" || error.message === "AI provider returned an empty response" ? 502 : 400;
    return send(res, status, { error: status === 502 ? "AI provider request failed" : "Invalid request or upstream timeout" });
  }
});

initializeAccountStore().then(() => {
  server.listen(PORT, "0.0.0.0", () => console.log("JARVIS API listening on " + PORT));
}).catch(error => {
  console.error("Account database initialization failed:", error.message);
  process.exit(1);
});
