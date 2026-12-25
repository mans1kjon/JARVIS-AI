const http = require("node:http");

const PORT = Number(process.env.PORT || 8080);
const ACCESS_TOKEN = process.env.JARVIS_ACCESS_TOKEN;
const AI_API_KEY = process.env.AI_API_KEY;
const AI_BASE_URL = process.env.AI_BASE_URL || "https://api.openai.com/v1/chat/completions";
const AI_MODEL = process.env.AI_MODEL || "gpt-4o-mini";
const WINDOW_MS = 60_000;
const MAX_REQUESTS_PER_WINDOW = 30;
const rateBuckets = new Map();

function send(res, status, data) {
  res.writeHead(status, { "content-type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(data));
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") return send(res, 200, { status: "ok", service: "JARVIS API" });
  if (req.method !== "POST" || req.url !== "/api/chat") return send(res, 404, { error: "Not found" });

  const clientIp = req.socket.remoteAddress || "unknown";
  const now = Date.now();
  const bucket = rateBuckets.get(clientIp) || { start: now, count: 0 };
  if (now - bucket.start >= WINDOW_MS) { bucket.start = now; bucket.count = 0; }
  bucket.count += 1;
  rateBuckets.set(clientIp, bucket);
  if (bucket.count > MAX_REQUESTS_PER_WINDOW) return send(res, 429, { error: "Rate limit exceeded. Try again later." });

  if (!ACCESS_TOKEN || !AI_API_KEY) return send(res, 503, { error: "Server is not configured. Set JARVIS_ACCESS_TOKEN and AI_API_KEY." });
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

    const history = Array.isArray(input.history) ? input.history.slice(-20).map(item => ({
      role: item.role === "assistant" ? "assistant" : "user",
      content: String(item.content || "").slice(0, 8000)
    })) : [];

    const upstream = await fetch(AI_BASE_URL, {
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
      signal: AbortSignal.timeout(30000)
    });

    const result = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      console.error("AI provider error:", upstream.status, result);
      return send(res, 502, { error: "AI provider request failed" });
    }
    const reply = result.choices?.[0]?.message?.content;
    if (typeof reply !== "string" || !reply.trim()) return send(res, 502, { error: "AI provider returned an empty response" });
    return send(res, 200, { reply: reply.trim() });
  } catch (error) {
    console.error("Request failed:", error.message);
    return send(res, 400, { error: "Invalid request or upstream timeout" });
  }
});

server.listen(PORT, "0.0.0.0", () => console.log("JARVIS API listening on " + PORT));
