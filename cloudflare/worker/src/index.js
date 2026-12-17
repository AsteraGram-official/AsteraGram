/**
 * AsteraGram API — Cloudflare Worker + D1
 * Public read endpoints are compatible with the existing Android ApiService.
 * Administrative writes require the ADMIN_TOKEN Worker secret.
 */

const API_PREFIX = "/api/v1";

function responseJson(data, status = 200, headers = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      "referrer-policy": "no-referrer",
      ...headers,
    },
  });
}

function errorResponse(status, message) {
  return responseJson({ error: message }, status);
}

function validInt64String(value) {
  return typeof value === "string" && /^[0-9]{1,19}$/.test(value) &&
    BigInt(value) > 0n && BigInt(value) <= 9223372036854775807n;
}

function profileJson(row) {
  const profile = {
    id: 0, type: row.type, status: row.status,
    badge: row.badge_document_id == null ? null : { documentId: 0, text: row.badge_text ?? null },
    nowPlaying: row.now_playing_service_type == null ? null : { serviceType: row.now_playing_service_type, username: row.now_playing_username ?? null },
    deleted: Boolean(row.deleted), canChangeBadge: Boolean(row.can_change_badge),
    number: row.number == null ? null : Number(row.number),
  };
  let json = JSON.stringify(profile).replace('"id":0', '"id":' + String(row.id));
  if (row.badge_document_id != null) json = json.replace('"documentId":0', '"documentId":' + String(row.badge_document_id));
  return json;
}
function responseRawJson(raw, status = 200, headers = {}) {
  return new Response(raw, { status, headers: {
    "content-type": "application/json; charset=utf-8", "cache-control": "no-store",
    "x-content-type-options": "nosniff", "referrer-policy": "no-referrer", ...headers,
  }});
}
function profilesResponse(rows, status = 200, headers = {}) {
  return responseRawJson("[" + rows.map(profileJson).join(",") + "]", status, headers);
}
function profileResponse(row, status = 200, headers = {}) {
  return responseRawJson(profileJson(row), status, headers);
}

async function getProfiles(db, where = "", binds = []) {
  const query = `
    SELECT CAST(id AS TEXT) AS id, type, status, CAST(badge_document_id AS TEXT) AS badge_document_id, badge_text,
           now_playing_service_type, now_playing_username,
           deleted, can_change_badge, number, updated_at
    FROM profiles ${where}
    ORDER BY id ASC
  `;
  const result = await db.prepare(query).bind(...binds).all();
  return result.results ?? [];
}

function makeEtag(rows, routeKey) {
  const stamp = rows.reduce((m, row) => Math.max(m, Number(row.updated_at || 0)), 0);
  return '"' + routeKey + "-" + rows.length + "-" + stamp + '"';
}

function syncTimestamp(rows) {
  const stamp = rows.reduce((m, row) => Math.max(m, Number(row.updated_at || 0)), 0);
  return new Date((stamp || Math.floor(Date.now() / 1000)) * 1000).toISOString();
}

function etagMatches(request, etag) {
  const incoming = request.headers.get("if-none-match");
  return incoming != null && incoming.split(",").map(v => v.trim()).includes(etag);
}

async function secureEquals(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  const enc = new TextEncoder();
  const [x, y] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(a)),
    crypto.subtle.digest("SHA-256", enc.encode(b)),
  ]);
  const aa = new Uint8Array(x);
  const bb = new Uint8Array(y);
  let diff = 0;
  for (let i = 0; i < aa.length; i++) diff |= aa[i] ^ bb[i];
  return diff === 0;
}

async function requireAdmin(request, env) {
  const configured = env.ADMIN_TOKEN;
  if (!configured) return { ok: false, status: 503, message: "Admin access is not configured" };
  const auth = request.headers.get("authorization") || "";
  if (!auth.startsWith("Bearer ")) return { ok: false, status: 401, message: "Unauthorized" };
  const supplied = auth.slice(7);
  if (!(await secureEquals(supplied, configured))) {
    return { ok: false, status: 401, message: "Unauthorized" };
  }
  return { ok: true };
}

async function readJson(request, maxBytes = 4096) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > maxBytes) throw new Error("Request body too large");
  const text = await request.text();
  if (new TextEncoder().encode(text).length > maxBytes) throw new Error("Request body too large");
  return JSON.parse(text);
}

function validProfileInput(body) {
  if (!body || typeof body !== "object" || Array.isArray(body)) return false;
  const allowed = ["type", "status", "badge", "nowPlaying", "canChangeBadge", "number", "deleted"];
  if (Object.keys(body).some(k => !allowed.includes(k))) return false;
  if (body.type !== undefined && !["USER", "CHAT"].includes(body.type)) return false;
  if (body.status !== undefined && !["DEFAULT", "DEVELOPER", "SUPPORTER"].includes(body.status)) return false;
  if (body.nowPlaying !== undefined && body.nowPlaying !== null) {
    if (typeof body.nowPlaying !== "object" || Array.isArray(body.nowPlaying)) return false;
    if (!["NONE", "LAST_FM", "STATS_FM"].includes(body.nowPlaying.serviceType)) return false;
    if (body.nowPlaying.username !== undefined && body.nowPlaying.username !== null &&
        (typeof body.nowPlaying.username !== "string" || body.nowPlaying.username.length > 120)) return false;
    if (Object.keys(body.nowPlaying).some(k => !["serviceType", "username"].includes(k))) return false;
  }
  if (body.canChangeBadge !== undefined && typeof body.canChangeBadge !== "boolean") return false;
  if (body.deleted !== undefined && typeof body.deleted !== "boolean") return false;
  if (body.number !== undefined && body.number !== null &&
      (!Number.isInteger(body.number) || body.number < 0 || body.number > 2147483647)) return false;
  if (body.badge !== undefined && body.badge !== null) {
    if (typeof body.badge !== "object" || Array.isArray(body.badge)) return false;
    if (typeof body.badge.documentId !== "string" || !validInt64String(body.badge.documentId)) return false;
    if (body.badge.text !== undefined && body.badge.text !== null &&
        (typeof body.badge.text !== "string" || body.badge.text.length > 120)) return false;
    if (Object.keys(body.badge).some(k => !["documentId", "text"].includes(k))) return false;
  }
  return true;
}

export default {
  async fetch(request, env) {
    try {
      if (!env.DB) return errorResponse(503, "Database binding is not configured");

      const url = new URL(request.url);
      if (!url.pathname.startsWith(API_PREFIX + "/") && url.pathname !== API_PREFIX) {
  
      // Assign/revoke badges for Telegram bots. Bots are represented as USER profiles,
      // but do not need to exist in the users registration table.
      const botBadgeMatch = path.match(/^\/admin\/bots\/(\d+)\/badges\/([a-z0-9_]+)$/);
      if ((method === "POST" || method === "DELETE") && botBadgeMatch) {
        const auth = await requireAdmin(request, env);
        if (!auth.ok) return errorResponse(auth.status, auth.message);

        const botId = botBadgeMatch[1];
        const badgeId = botBadgeMatch[2];
        if (!validInt64String(botId)) return errorResponse(400, "Invalid bot id");

        const badge = await env.DB.prepare(
          "SELECT badge_id, CAST(document_id AS TEXT) AS document_id FROM badges WHERE badge_id = ?"
        ).bind(badgeId).first();
        if (!badge || badge.document_id == null) return errorResponse(404, "Badge not found");

        if (method === "POST") {
          await env.DB.prepare(`
            INSERT INTO profiles (id, type, status, badge_document_id, badge_text, deleted, updated_at)
            VALUES (?, 'USER', 'DEFAULT', ?, NULL, 0, unixepoch())
            ON CONFLICT(id) DO UPDATE SET
              type = 'USER',
              badge_document_id = excluded.badge_document_id,
              badge_text = NULL,
              deleted = 0,
              updated_at = unixepoch()
          `).bind(botId, String(badge.document_id)).run();

          return responseJson({ ok: true, botId, badgeId, documentId: String(badge.document_id) });
        }

        await env.DB.prepare(`
          UPDATE profiles
          SET badge_document_id = NULL, badge_text = NULL, updated_at = unixepoch()
          WHERE id = ? AND type = 'USER' AND badge_document_id = ?
        `).bind(botId, String(badge.document_id)).run();

        return responseJson({ ok: true, botId, badgeId, revoked: true });
      }

      // Assign/revoke badges for Telegram groups and channels.
      // Telegram chat IDs are negative signed 64-bit integers.
      const chatBadgeMatch = path.match(/^\/admin\/chats\/(\-\d+)\/badges\/([a-z0-9_]+)$/);
      if ((method === "POST" || method === "DELETE") && chatBadgeMatch) {
        const auth = await requireAdmin(request, env);
        if (!auth.ok) return errorResponse(auth.status, auth.message);

        const chatId = chatBadgeMatch[1];
        const badgeId = chatBadgeMatch[2];
        let numericChatId;
        try { numericChatId = BigInt(chatId); } catch { return errorResponse(400, "Invalid chat id"); }
        if (numericChatId >= 0n || numericChatId < -9223372036854775808n) {
          return errorResponse(400, "Invalid chat id");
        }

        const badge = await env.DB.prepare(
          "SELECT badge_id, CAST(document_id AS TEXT) AS document_id FROM badges WHERE badge_id = ?"
        ).bind(badgeId).first();
        if (!badge || badge.document_id == null) return errorResponse(404, "Badge not found");

        if (method === "POST") {
          await env.DB.prepare(`
            INSERT INTO profiles (id, type, status, badge_document_id, badge_text, deleted, updated_at)
            VALUES (?, 'CHAT', 'DEFAULT', ?, NULL, 0, unixepoch())
            ON CONFLICT(id) DO UPDATE SET
              type = 'CHAT',
              badge_document_id = excluded.badge_document_id,
              badge_text = NULL,
              deleted = 0,
              updated_at = unixepoch()
          `).bind(chatId, String(badge.document_id)).run();

          return responseJson({ ok: true, chatId, badgeId, documentId: String(badge.document_id) });
        }

        await env.DB.prepare(`
          UPDATE profiles
          SET badge_document_id = NULL, badge_text = NULL, updated_at = unixepoch()
          WHERE id = ? AND type = 'CHAT' AND badge_document_id = ?
        `).bind(chatId, String(badge.document_id)).run();

        return responseJson({ ok: true, chatId, badgeId, revoked: true });
      }

      return errorResponse(404, "Not found");
      }

      const path = url.pathname.slice(API_PREFIX.length) || "/";
      const method = request.method.toUpperCase();

      // Register the currently logged-in client account in the user directory.
      // The submitted Telegram ID is client-reported metadata, not proof of identity.
      if (method === "POST" && path === "/users/register") {
        let body;
        try { body = await readJson(request, 2048); }
        catch { return errorResponse(400, "Invalid or oversized JSON body"); }

        if (!body || typeof body !== "object" || Array.isArray(body) ||
            Object.keys(body).some(k => !["telegramId", "username", "firstName"].includes(k)) ||
            !validInt64String(body.telegramId)) {
          return errorResponse(400, "Invalid registration fields");
        }
        const username = body.username == null ? null : body.username;
        const firstName = body.firstName == null ? null : body.firstName;
        if ((username !== null && (typeof username !== "string" || username.length > 64)) ||
            (firstName !== null && (typeof firstName !== "string" || firstName.length > 128))) {
          return errorResponse(400, "Invalid registration fields");
        }

        await env.DB.batch([
          env.DB.prepare(`
            INSERT INTO users (telegram_id, username, first_name)
            VALUES (?, ?, ?)
            ON CONFLICT(telegram_id) DO UPDATE SET
              username = excluded.username,
              first_name = excluded.first_name
          `).bind(body.telegramId, username, firstName),
          env.DB.prepare(`
            INSERT INTO profiles (id, type, status, deleted, can_change_badge, updated_at)
            VALUES (?, 'USER', 'DEFAULT', 0, 0, unixepoch())
            ON CONFLICT(id) DO UPDATE SET
              deleted = 0,
              updated_at = unixepoch()
          `).bind(body.telegramId),
        ]);
        return responseJson({ ok: true, telegramId: body.telegramId });
      }

      if (method === "GET" && path === "/profiles") {
        const rows = await getProfiles(env.DB);
        const etag = makeEtag(rows, "profiles");
        const headers = { "etag": etag, "x-sync-timestamp": syncTimestamp(rows) };
        if (etagMatches(request, etag)) return new Response(null, { status: 304, headers });
        return profilesResponse(rows, 200, headers);
      }

      if (method === "GET" && path === "/profiles/updates") {
        const since = url.searchParams.get("since");
        const sinceMs = since ? Date.parse(since) : NaN;
        if (!Number.isFinite(sinceMs)) return errorResponse(400, "Invalid since timestamp");
        const sinceSeconds = Math.floor(sinceMs / 1000);
        const rows = await getProfiles(env.DB, "WHERE updated_at >= ?", [sinceSeconds]);
        const etag = makeEtag(rows, "updates-" + sinceSeconds);
        const headers = { "etag": etag, "x-sync-timestamp": new Date(Math.max(
          Math.floor(Date.now() / 1000),
          ...rows.map(r => Number(r.updated_at || 0))
        ) * 1000).toISOString() };
        if (etagMatches(request, etag)) return new Response(null, { status: 304, headers });
        return profilesResponse(rows, 200, headers);
      }

      const profileMatch = path.match(/^\/profiles\/(-?\d+)$/);
      if (method === "GET" && profileMatch) {
        const id = profileMatch[1];
        if (!validInt64String(id.replace(/^-/, ""))) return errorResponse(400, "Invalid profile id");
        const rows = await getProfiles(env.DB, "WHERE id = ?", [id]);
        const headers = { "x-asteragram-profile-lookup": "1" };
        if (!rows.length || rows[0].deleted) return responseJson({ error: "Profile not found" }, 404, headers);
        return profileResponse(rows[0], 200, headers);
      }

      const trackMatch = path.match(/^\/profiles\/(\d+)\/now-playing$/);
      if (method === "GET" && trackMatch) {
        const id = trackMatch[1];
        if (!validInt64String(id)) return errorResponse(400, "Invalid profile id");
        const row = await env.DB.prepare(`
          SELECT track_name, artists_json, album_name, cover_url, preview_url,
                 song_url, is_playing, device_name, platform, duration
          FROM now_playing_tracks WHERE profile_id = ?
        `).bind(id).first();
        if (!row) return errorResponse(404, "Now playing not found");
        let artists = null;
        try { artists = row.artists_json == null ? null : JSON.parse(row.artists_json); } catch {}
        return responseJson({
          trackName: row.track_name,
          artists,
          albumName: row.album_name,
          coverUrl: row.cover_url,
          previewUrl: row.preview_url,
          songUrl: row.song_url,
          isPlaying: Boolean(row.is_playing),
          deviceName: row.device_name,
          platform: row.platform,
          duration: row.duration == null ? null : Number(row.duration),
        });
      }

      const adminMatch = path.match(/^\/admin\/profiles\/(\d+)$/);
      if (method === "PUT" && adminMatch) {
        const auth = await requireAdmin(request, env);
        if (!auth.ok) return errorResponse(auth.status, auth.message);

        const id = adminMatch[1];
        if (!validInt64String(id)) return errorResponse(400, "Invalid profile id");

        let body;
        try { body = await readJson(request); }
        catch { return errorResponse(400, "Invalid or oversized JSON body"); }
        if (!validProfileInput(body)) return errorResponse(400, "Invalid profile fields");

        const current = await env.DB.prepare("SELECT * FROM profiles WHERE id = ?").bind(id).first();
        const merged = {
          type: body.type ?? current?.type ?? "USER",
          status: body.status ?? current?.status ?? "DEFAULT",
          badge_document_id: body.badge === undefined ? current?.badge_document_id ?? null : body.badge?.documentId ?? null,
          badge_text: body.badge === undefined ? current?.badge_text ?? null : body.badge?.text ?? null,
          now_playing_service_type: body.nowPlaying === undefined ? current?.now_playing_service_type ?? null : body.nowPlaying?.serviceType ?? null,
          now_playing_username: body.nowPlaying === undefined ? current?.now_playing_username ?? null : body.nowPlaying?.username ?? null,
          can_change_badge: body.canChangeBadge === undefined ? Number(current?.can_change_badge ?? 0) : Number(body.canChangeBadge),
          number: body.number === undefined ? current?.number ?? null : body.number,
          deleted: body.deleted === undefined ? Number(current?.deleted ?? 0) : Number(body.deleted),
        };

        await env.DB.prepare(`
          INSERT INTO profiles
            (id, type, status, badge_document_id, badge_text, now_playing_service_type, now_playing_username, can_change_badge, number, deleted, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, unixepoch())
          ON CONFLICT(id) DO UPDATE SET
            type=excluded.type, status=excluded.status,
            badge_document_id=excluded.badge_document_id, badge_text=excluded.badge_text,
            now_playing_service_type=excluded.now_playing_service_type, now_playing_username=excluded.now_playing_username,
            can_change_badge=excluded.can_change_badge, number=excluded.number,
            deleted=excluded.deleted, updated_at=unixepoch()
        `).bind(
          id, merged.type, merged.status, merged.badge_document_id, merged.badge_text,
          merged.now_playing_service_type, merged.now_playing_username,
          merged.can_change_badge, merged.number, merged.deleted
        ).run();

        const saved = await getProfiles(env.DB, "WHERE id = ?", [id]);
        return profileResponse(saved[0]);
      }

      // Public badge catalog used by AsteraGram clients.
      if (method === "GET" && path === "/badges") {
        const result = await env.DB.prepare(`
          SELECT badge_id, name, description, document_id
          FROM badges
          WHERE document_id IS NOT NULL
          ORDER BY CASE badge_id
            WHEN 'tester' THEN 1
            WHEN 'moderator' THEN 2
            WHEN 'technical_support' THEN 3
            WHEN 'supporter' THEN 4
            WHEN 'official' THEN 5
            WHEN 'developer' THEN 6
            ELSE 100
          END, name ASC
        `).all();
        return responseJson((result.results ?? []).map(row => ({
          id: row.badge_id,
          name: row.name,
          description: row.description,
          documentId: String(row.document_id),
        })));
      }

      // Protected assignment endpoint for the future Telegram admin bot.
      const userBadgeMatch = path.match(/^\/admin\/users\/(\d+)\/badges\/([a-z0-9_]+)$/);
      if ((method === "POST" || method === "DELETE") && userBadgeMatch) {
        const auth = await requireAdmin(request, env);
        if (!auth.ok) return errorResponse(auth.status, auth.message);

        const telegramId = userBadgeMatch[1];
        const badgeId = userBadgeMatch[2];
        if (!validInt64String(telegramId)) return errorResponse(400, "Invalid Telegram id");

        const badge = await env.DB.prepare(
          "SELECT badge_id, name, CAST(document_id AS TEXT) AS document_id FROM badges WHERE badge_id = ?"
        ).bind(badgeId).first();
        if (!badge || badge.document_id == null) return errorResponse(404, "Badge not found");

        const user = await env.DB.prepare(
          "SELECT telegram_id FROM users WHERE telegram_id = ?"
        ).bind(telegramId).first();
        if (!user) return errorResponse(404, "User is not registered yet");

        if (method === "POST") {
          // Both writes must succeed before the bot can report a successful assignment.
          await env.DB.batch([
            env.DB.prepare(`
              INSERT INTO user_badges (telegram_id, badge_id, issued_by)
              VALUES (?, ?, 'admin-api')
              ON CONFLICT(telegram_id, badge_id) DO NOTHING
            `).bind(telegramId, badgeId),
            env.DB.prepare(`
              INSERT INTO profiles (id, type, status, badge_document_id, badge_text, deleted, updated_at)
              VALUES (?, 'USER', 'DEFAULT', ?, NULL, 0, unixepoch())
              ON CONFLICT(id) DO UPDATE SET
                badge_document_id = excluded.badge_document_id,
                badge_text = NULL,
                deleted = 0,
                updated_at = unixepoch()
            `).bind(telegramId, String(badge.document_id)),
          ]);
          return responseJson({ ok: true, telegramId, badgeId, documentId: String(badge.document_id) });
        }

        await env.DB.batch([
          env.DB.prepare("DELETE FROM user_badges WHERE telegram_id = ? AND badge_id = ?")
            .bind(telegramId, badgeId),
          env.DB.prepare(`
            UPDATE profiles
            SET badge_document_id = (
              SELECT b.document_id
              FROM user_badges ub
              JOIN badges b ON b.badge_id = ub.badge_id
              WHERE ub.telegram_id = ? AND b.document_id IS NOT NULL
              ORDER BY ub.issued_at DESC, ub.badge_id ASC
              LIMIT 1
            ), badge_text = NULL, updated_at = unixepoch()
            WHERE id = ? AND badge_document_id = ?
          `).bind(telegramId, telegramId, String(badge.document_id)),
        ]);

        return responseJson({ ok: true, telegramId, badgeId, revoked: true });
      }

      return errorResponse(404, "Not found");
    } catch (error) {
      // Do not expose SQL, credentials, or stack traces to callers.
      return errorResponse(500, "Internal server error");
    }
  },
};
