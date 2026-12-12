/**
 * AsteraGram badge admin bot — standalone Cloudflare Worker.
 *
 * Runs as a separate Worker so the main API Worker (`api`) is not modified.
 * Uses the same D1 database `asteragram-db` (binding `DB`) and the existing
 * tables: admins, users, badges, user_badges, profiles, bot_sessions.
 * It never creates, drops or alters tables.
 *
 * Secrets (Worker → Settings → Variables and Secrets, type Secret):
 *   TELEGRAM_BOT_TOKEN       — token from BotFather
 *   TELEGRAM_WEBHOOK_SECRET  — random string, 32+ chars of A-Z a-z 0-9 _ -
 *
 * Routes:
 *   GET  /                  — health check (no secrets)
 *   GET  /setup             — registers this Worker as the bot webhook and sets the command menu
 *   POST /telegram/webhook  — Telegram updates (checked by secret header)
 */

const WEBHOOK_PATH = "/telegram/webhook";
const ID_RE = /^\d{1,19}$/;
const BADGE_RE = /^[a-z0-9_]{1,32}$/;
const SESSION_TTL_SECONDS = 600;

const BADGE_ORDER = `CASE badge_id
  WHEN 'tester' THEN 1 WHEN 'moderator' THEN 2 WHEN 'technical_support' THEN 3
  WHEN 'supporter' THEN 4 WHEN 'official' THEN 5 WHEN 'developer' THEN 6 ELSE 100 END`;

const MAIN_MENU = {
  inline_keyboard: [
    [{ text: "➕ Выдать бейдж", callback_data: "menu|issue" }, { text: "➖ Снять бейдж", callback_data: "menu|revoke" }],
    [{ text: "👤 Бейджи пользователя", callback_data: "menu|show" }],
    [{ text: "📋 Каталог бейджей", callback_data: "menu|catalog" }],
  ],
};

const HELP_TEXT =
  "Панель управления бейджами AsteraGram.\n\n" +
  "/give TELEGRAM_ID — выдать бейдж\n" +
  "/revoke TELEGRAM_ID — снять бейдж\n" +
  "/user TELEGRAM_ID — бейджи пользователя\n" +
  "/badges — каталог бейджей\n" +
  "/cancel — отменить действие\n\n" +
  "Или выберите действие кнопкой:";

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

async function secureEquals(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  const enc = new TextEncoder();
  const [x, y] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(a)),
    crypto.subtle.digest("SHA-256", enc.encode(b)),
  ]);
  const aa = new Uint8Array(x), bb = new Uint8Array(y);
  let diff = 0;
  for (let i = 0; i < aa.length; i++) diff |= aa[i] ^ bb[i];
  return diff === 0;
}

// ---------- Telegram API ----------

async function tg(env, method, data) {
  const r = await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/${method}`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(data),
  });
  const j = await r.json().catch(() => null);
  if (!r.ok || !j?.ok) throw new Error(`Telegram ${method} failed: ${j?.description || r.status}`);
  return j.result;
}

function say(env, chatId, text, markup) {
  return tg(env, "sendMessage", {
    chat_id: chatId,
    text,
    disable_web_page_preview: true,
    ...(markup ? { reply_markup: markup } : {}),
  });
}

// ---------- D1 helpers ----------

async function isAdmin(env, telegramId) {
  const row = await env.DB.prepare("SELECT 1 AS ok FROM admins WHERE telegram_id = ?")
    .bind(String(telegramId)).first();
  return !!row;
}

async function setSession(env, adminId, action) {
  await env.DB.prepare(`
    INSERT INTO bot_sessions (admin_id, action, updated_at) VALUES (?, ?, unixepoch())
    ON CONFLICT(admin_id) DO UPDATE SET action = excluded.action, updated_at = unixepoch()
  `).bind(String(adminId), action).run();
}

async function getSession(env, adminId) {
  return env.DB.prepare(
    "SELECT action FROM bot_sessions WHERE admin_id = ? AND updated_at >= unixepoch() - ?"
  ).bind(String(adminId), SESSION_TTL_SECONDS).first();
}

async function clearSession(env, adminId) {
  await env.DB.prepare("DELETE FROM bot_sessions WHERE admin_id = ?").bind(String(adminId)).run();
}

function getUser(env, telegramId) {
  return env.DB.prepare("SELECT telegram_id, username, first_name FROM users WHERE telegram_id = ?")
    .bind(telegramId).first();
}

async function catalog(env) {
  const rs = await env.DB.prepare(
    `SELECT badge_id, name FROM badges WHERE document_id IS NOT NULL ORDER BY ${BADGE_ORDER}, name`
  ).all();
  return rs.results || [];
}

async function userBadges(env, telegramId) {
  const rs = await env.DB.prepare(`
    SELECT b.badge_id, b.name FROM user_badges ub
    JOIN badges b ON b.badge_id = ub.badge_id
    WHERE ub.telegram_id = ? AND b.document_id IS NOT NULL
    ORDER BY ub.issued_at DESC
  `).bind(telegramId).all();
  return rs.results || [];
}

function who(u) {
  if (!u) return "";
  if (u.username) return "@" + u.username;
  return u.first_name || "Без имени";
}

// Same writes as the API routes POST/DELETE /api/v1/admin/users/{id}/badges/{badgeId}.
async function issueBadge(env, telegramId, badge, adminId) {
  await env.DB.prepare(`
    INSERT INTO user_badges (telegram_id, badge_id, issued_by) VALUES (?, ?, ?)
    ON CONFLICT(telegram_id, badge_id) DO NOTHING
  `).bind(telegramId, badge.badge_id, "bot:" + String(adminId)).run();
  await env.DB.prepare(`
    INSERT INTO profiles (id, type, status, badge_document_id, badge_text, updated_at)
    VALUES (?, 'USER', 'DEFAULT', ?, NULL, unixepoch())
    ON CONFLICT(id) DO UPDATE SET badge_document_id = excluded.badge_document_id,
      badge_text = NULL, updated_at = unixepoch()
  `).bind(telegramId, String(badge.document_id)).run();
}

async function revokeBadge(env, telegramId, badgeId) {
  await env.DB.prepare("DELETE FROM user_badges WHERE telegram_id = ? AND badge_id = ?")
    .bind(telegramId, badgeId).run();
  const remaining = await env.DB.prepare(`
    SELECT b.document_id FROM user_badges ub JOIN badges b ON b.badge_id = ub.badge_id
    WHERE ub.telegram_id = ? AND b.document_id IS NOT NULL
    ORDER BY ub.issued_at DESC LIMIT 1
  `).bind(telegramId).first();
  await env.DB.prepare(`
    UPDATE profiles SET badge_document_id = ?, badge_text = NULL, updated_at = unixepoch() WHERE id = ?
  `).bind(remaining?.document_id == null ? null : String(remaining.document_id), telegramId).run();
}

// ---------- Bot flows ----------

async function showCatalog(env, chatId) {
  const list = await catalog(env);
  if (!list.length) return say(env, chatId, "Каталог бейджей пуст.", MAIN_MENU);
  const lines = list.map((b, i) => `${i + 1}. ${b.name} — ${b.badge_id}`);
  return say(env, chatId, "Каталог бейджей:\n" + lines.join("\n"), MAIN_MENU);
}

async function showUser(env, chatId, target) {
  const u = await getUser(env, target);
  if (!u) return say(env, chatId, `Пользователь ${target} не найден в базе AsteraGram. Он появится после первого запуска приложения.`, MAIN_MENU);
  const list = await userBadges(env, target);
  const body = list.length ? list.map(b => `• ${b.name} (${b.badge_id})`).join("\n") : "Бейджей нет.";
  return say(env, chatId, `Пользователь: ${who(u)}\nID: ${target}\n\n${body}`, {
    inline_keyboard: [
      [{ text: "➕ Выдать", callback_data: `pick|issue|${target}` }, { text: "➖ Снять", callback_data: `pick|revoke|${target}` }],
      [{ text: "« Меню", callback_data: "menu|main" }],
    ],
  });
}

async function pickBadge(env, chatId, adminId, target, action) {
  await clearSession(env, adminId);
  const u = await getUser(env, target);
  if (!u) return say(env, chatId, `Пользователь ${target} не найден в базе AsteraGram. Он появится после первого запуска приложения.`, MAIN_MENU);

  let list;
  if (action === "issue") {
    const owned = new Set((await userBadges(env, target)).map(b => b.badge_id));
    list = (await catalog(env)).filter(b => !owned.has(b.badge_id));
    if (!list.length) return say(env, chatId, "У пользователя уже есть все бейджи из каталога.", MAIN_MENU);
  } else {
    list = await userBadges(env, target);
    if (!list.length) return say(env, chatId, "У пользователя нет выданных бейджей.", MAIN_MENU);
  }
  const kb = list.map(b => [{ text: b.name, callback_data: `${action}|${target}|${b.badge_id}` }]);
  kb.push([{ text: "✖ Отмена", callback_data: "menu|main" }]);
  const prompt = action === "issue" ? "Выберите бейдж для выдачи:" : "Выберите бейдж для снятия:";
  return say(env, chatId, `Пользователь: ${who(u)}\nID: ${target}\n\n${prompt}`, { inline_keyboard: kb });
}

async function applyBadge(env, chatId, adminId, action, target, badgeId) {
  if (!ID_RE.test(target) || !BADGE_RE.test(badgeId)) return say(env, chatId, "Некорректные данные.", MAIN_MENU);
  const [u, badge] = await Promise.all([
    getUser(env, target),
    env.DB.prepare("SELECT badge_id, name, document_id FROM badges WHERE badge_id = ? AND document_id IS NOT NULL")
      .bind(badgeId).first(),
  ]);
  if (!u) return say(env, chatId, "Пользователь не найден в базе AsteraGram.", MAIN_MENU);
  if (!badge) return say(env, chatId, "Бейдж не найден в каталоге.", MAIN_MENU);

  if (action === "issue") {
    await issueBadge(env, target, badge, adminId);
    return say(env, chatId, `✅ Бейдж «${badge.name}» выдан: ${who(u)} (${target}).`, MAIN_MENU);
  }
  await revokeBadge(env, target, badgeId);
  return say(env, chatId, `✅ Бейдж «${badge.name}» снят: ${who(u)} (${target}).`, MAIN_MENU);
}

async function onMessage(env, m) {
  const chatId = m.chat.id;
  const adminId = m.from.id;
  const text = (m.text || "").trim();
  const [cmdRaw, arg] = text.split(/\s+/, 2);
  const cmd = (cmdRaw || "").replace(/@\w+$/, "").toLowerCase();

  if (cmd === "/start" || cmd === "/menu" || cmd === "/help") {
    await clearSession(env, adminId);
    return say(env, chatId, HELP_TEXT, MAIN_MENU);
  }
  if (cmd === "/cancel") {
    await clearSession(env, adminId);
    return say(env, chatId, "Действие отменено.", MAIN_MENU);
  }
  if (cmd === "/badges") return showCatalog(env, chatId);
  if (cmd === "/give" || cmd === "/revoke" || cmd === "/user") {
    const action = cmd === "/give" ? "issue" : cmd === "/revoke" ? "revoke" : "show";
    if (!arg || !ID_RE.test(arg)) {
      if (action === "show") return say(env, chatId, "Формат: /user TELEGRAM_ID");
      await setSession(env, adminId, action);
      return say(env, chatId, "Отправьте Telegram ID пользователя (только цифры). Для отмены: /cancel");
    }
    return action === "show" ? showUser(env, chatId, arg) : pickBadge(env, chatId, adminId, arg, action);
  }

  const s = await getSession(env, adminId);
  if (s && ID_RE.test(text)) return pickBadge(env, chatId, adminId, text, s.action);
  if (s) return say(env, chatId, "Нужен Telegram ID — только цифры. Для отмены: /cancel");
  if (ID_RE.test(text)) return showUser(env, chatId, text);
  return say(env, chatId, HELP_TEXT, MAIN_MENU);
}

async function onCallback(env, q) {
  const adminId = q.from?.id;
  const chatId = q.message?.chat?.id;
  if (!adminId || !chatId || !(await isAdmin(env, adminId))) {
    await tg(env, "answerCallbackQuery", { callback_query_id: q.id, text: "Нет доступа", show_alert: true });
    return;
  }
  await tg(env, "answerCallbackQuery", { callback_query_id: q.id }).catch(() => {});
  const d = String(q.data || "");

  if (d === "menu|main") { await clearSession(env, adminId); return say(env, chatId, HELP_TEXT, MAIN_MENU); }
  if (d === "menu|catalog") return showCatalog(env, chatId);
  if (d === "menu|issue" || d === "menu|revoke") {
    await setSession(env, adminId, d.slice(5));
    return say(env, chatId, "Отправьте Telegram ID пользователя (только цифры). Для отмены: /cancel");
  }
  if (d === "menu|show") return say(env, chatId, "Отправьте Telegram ID пользователя — покажу его бейджи.");

  let m = d.match(/^pick\|(issue|revoke)\|(\d{1,19})$/);
  if (m) return pickBadge(env, chatId, adminId, m[2], m[1]);
  m = d.match(/^(issue|revoke)\|(\d{1,19})\|([a-z0-9_]{1,32})$/);
  if (m) return applyBadge(env, chatId, adminId, m[1], m[2], m[3]);
}

async function handleUpdate(env, update) {
  if (update.callback_query) return onCallback(env, update.callback_query);
  const m = update.message;
  if (!m?.from?.id || !m?.chat?.id || m.chat.type !== "private") return;
  if (!(await isAdmin(env, m.from.id))) {
    if ((m.text || "").startsWith("/start")) {
      return say(env, m.chat.id, "Служебный бот управления бейджами AsteraGram. Доступ только для администраторов.");
    }
    return;
  }
  return onMessage(env, m);
}

// ---------- Worker entry ----------

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const configured = !!(env.DB && env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_WEBHOOK_SECRET);

    if (request.method === "GET" && url.pathname === "/") {
      return json({
        ok: configured,
        service: "asteragram-badge-bot",
        db: !!env.DB,
        botToken: !!env.TELEGRAM_BOT_TOKEN,
        webhookSecret: !!env.TELEGRAM_WEBHOOK_SECRET,
      });
    }

    // Points the bot's webhook at this Worker. Safe to open in a browser:
    // it can only ever set the webhook to this Worker with its own secret.
    if (request.method === "GET" && url.pathname === "/setup") {
      if (!configured) return json({ ok: false, error: "DB binding or secrets are missing" }, 503);
      if (!/^[A-Za-z0-9_-]{1,256}$/.test(env.TELEGRAM_WEBHOOK_SECRET)) {
        return json({ ok: false, error: "TELEGRAM_WEBHOOK_SECRET may contain only A-Z a-z 0-9 _ -" }, 400);
      }
      try {
        const webhook = new URL(WEBHOOK_PATH, url.origin).toString();
        await tg(env, "setWebhook", {
          url: webhook,
          secret_token: env.TELEGRAM_WEBHOOK_SECRET,
          allowed_updates: ["message", "callback_query"],
          drop_pending_updates: true,
        });
        await tg(env, "setMyCommands", {
          commands: [
            { command: "menu", description: "Меню" },
            { command: "give", description: "Выдать бейдж: /give ID" },
            { command: "revoke", description: "Снять бейдж: /revoke ID" },
            { command: "user", description: "Бейджи пользователя: /user ID" },
            { command: "badges", description: "Каталог бейджей" },
            { command: "cancel", description: "Отменить действие" },
          ],
        });
        const me = await tg(env, "getMe", {});
        const info = await tg(env, "getWebhookInfo", {});
        return json({ ok: true, bot: "@" + me.username, webhook: info.url, pending: info.pending_update_count });
      } catch (e) {
        return json({ ok: false, error: String(e.message || e).replace(env.TELEGRAM_BOT_TOKEN, "***") }, 502);
      }
    }

    if (request.method === "POST" && url.pathname === WEBHOOK_PATH) {
      if (!configured) return json({ ok: false }, 503);
      const supplied = request.headers.get("x-telegram-bot-api-secret-token") || "";
      if (!(await secureEquals(supplied, env.TELEGRAM_WEBHOOK_SECRET))) return json({ ok: false }, 401);
      let update;
      try { update = await request.json(); } catch { return json({ ok: false }, 400); }
      try {
        await handleUpdate(env, update);
      } catch (e) {
        // Answer 200 anyway so Telegram does not resend the same update forever.
        console.error("update failed", String(e.message || e).replace(env.TELEGRAM_BOT_TOKEN, "***"));
      }
      return json({ ok: true });
    }

    return json({ ok: false, error: "Not found" }, 404);
  },
};
