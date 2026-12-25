const crypto = require("node:crypto");
const { Pool } = require("pg");
const { OAuth2Client } = require("google-auth-library");

const clientId = process.env.GOOGLE_CLIENT_ID;
const sessionSecret = process.env.SESSION_SECRET;
const pool = process.env.DATABASE_URL ? new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.PGSSLMODE === "disable" ? false : { rejectUnauthorized: false },
  max: 5
}) : null;
const google = new OAuth2Client(clientId);

async function initializeAccountStore() {
  if (!pool) return;
  await pool.query("CREATE TABLE IF NOT EXISTS jarvis_user_data (user_id TEXT PRIMARY KEY, data JSONB NOT NULL DEFAULT '{}'::jsonb, updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW())");
}
function send(res, status, body) {
  res.writeHead(status, { "content-type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(body));
}
async function readJson(req, limit) {
  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > limit) throw new Error("Request too large");
  }
  return JSON.parse(raw || "{}");
}
function issueSession(userId) {
  const now = Math.floor(Date.now() / 1000);
  const payload = Buffer.from(JSON.stringify({ sub: userId, iat: now, exp: now + 2592000 })).toString("base64url");
  const unsigned = "v1." + payload;
  const signature = crypto.createHmac("sha256", sessionSecret).update(unsigned).digest("base64url");
  return unsigned + "." + signature;
}
function getUserId(req) {
  if (!sessionSecret) return null;
  const parts = String(req.headers.authorization || "").replace(/^Bearer\s+/i, "").split(".");
  if (parts.length !== 3 || parts[0] !== "v1") return null;
  const expected = crypto.createHmac("sha256", sessionSecret).update(parts[0] + "." + parts[1]).digest();
  const actual = Buffer.from(parts[2], "base64url");
  if (actual.length !== expected.length || !crypto.timingSafeEqual(actual, expected)) return null;
  try {
    const data = JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8"));
    return data.exp > Math.floor(Date.now() / 1000) ? String(data.sub || "") || null : null;
  } catch (_) { return null; }
}
async function handleAccountRoute(req, res, pathname) {
  if (req.method === "POST" && pathname === "/auth/google") {
    if (!pool || !clientId || !sessionSecret) {
      send(res, 503, { error: "Google sign-in is not configured on the server." });
      return true;
    }
    try {
      const input = await readJson(req, 20000);
      const idToken = String(input.idToken || "");
      if (!idToken || idToken.length > 12000) {
        send(res, 400, { error: "A Google ID token is required." });
        return true;
      }
      const ticket = await google.verifyIdToken({ idToken, audience: clientId });
      const payload = ticket.getPayload();
      if (!payload || !payload.sub || payload.email_verified !== true) {
        send(res, 401, { error: "Google account could not be verified." });
        return true;
      }
      await pool.query(
        "INSERT INTO jarvis_user_data (user_id, data) VALUES ($1, $2::jsonb) ON CONFLICT (user_id) DO NOTHING",
        [String(payload.sub), "{}"]
      );
      send(res, 200, { token: issueSession(String(payload.sub)), expiresIn: 2592000 });
    } catch (error) {
      console.error("Google authentication failed:", error.message);
      send(res, 401, { error: "Google sign-in failed. Please try again." });
    }
    return true;
  }
  if ((req.method === "GET" || req.method === "PUT") && pathname === "/sync") {
    if (!pool || !sessionSecret) {
      send(res, 503, { error: "Cloud sync is not configured." });
      return true;
    }
    const userId = getUserId(req);
    if (!userId) {
      send(res, 401, { error: "A valid JARVIS account session is required." });
      return true;
    }
    try {
      if (req.method === "GET") {
        const result = await pool.query("SELECT data, updated_at FROM jarvis_user_data WHERE user_id = $1", [userId]);
        send(res, 200, { data: result.rows[0] ? result.rows[0].data : {}, updatedAt: result.rows[0] ? result.rows[0].updated_at : null });
      } else {
        const input = await readJson(req, 500000);
        if (!input.data || typeof input.data !== "object" || Array.isArray(input.data)) {
          send(res, 400, { error: "data must be a JSON object." });
          return true;
        }
        const encoded = JSON.stringify(input.data);
        if (encoded.length > 450000) {
          send(res, 413, { error: "Account backup is too large." });
          return true;
        }
        const result = await pool.query(
          "INSERT INTO jarvis_user_data (user_id, data, updated_at) VALUES ($1, $2::jsonb, NOW()) ON CONFLICT (user_id) DO UPDATE SET data = EXCLUDED.data, updated_at = NOW() RETURNING updated_at",
          [userId, encoded]
        );
        send(res, 200, { saved: true, updatedAt: result.rows[0].updated_at });
      }
    } catch (error) {
      console.error("Cloud sync failed:", error.message);
      send(res, 500, { error: "Cloud sync failed." });
    }
    return true;
  }
  return false;
}
module.exports = {
  initializeAccountStore,
  handleAccountRoute,
  accountSyncConfigured: () => Boolean(pool && clientId && sessionSecret)
};
