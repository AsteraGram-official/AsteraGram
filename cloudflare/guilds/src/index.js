// AsteraGram guilds. The existing badge-directory registration is not authentication.
const MAX_MEMBERS = 100;
const SESSION_SECONDS = 30 * 24 * 60 * 60;
const encoder = new TextEncoder();
const gid = /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/;
const secretShape = /^[a-zA-Z0-9_-]{32,256}$/;
const loginTokenShape = /^[a-f0-9]{64}$/;
const challengeShape = /^[a-f0-9]{32}$/;
const inviteShape = /^[a-f0-9]{32}$/;

class GuildError extends Error {
  constructor(status, code) { super(code); this.status = status; }
}
function fail(status, code) { throw new GuildError(status, code); }
function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status, headers: {
      "content-type": "application/json; charset=utf-8", "cache-control": "no-store",
      "x-content-type-options": "nosniff", "referrer-policy": "no-referrer"
    },
  });
}
function id(value) {
  const s = String(value ?? "");
  return /^[1-9]\d{0,15}$/.test(s) && BigInt(s) <= 9007199254740991n ? s : null;
}
function validActor(value) { const actor = id(value); if (!actor) fail(400, "invalid_telegram_id"); return actor; }
function hex(bytes) { return Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2,"0")).join(""); }
function randomHex(size) { return hex(crypto.getRandomValues(new Uint8Array(size))); }
async function hash(s) { return hex(await crypto.subtle.digest("SHA-256", encoder.encode(s))); }
async function hmac(secret, s) {
  const key = await crypto.subtle.importKey("raw", encoder.encode(secret), {name:"HMAC",hash:"SHA-256"}, false, ["sign"]);
  return hex(await crypto.subtle.sign("HMAC", key, encoder.encode(s)));
}
function same(a,b) {
  if (!a || a.length !== b.length) return false;
  let diff = 0;
  for (let i=0; i<a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
function query(db, sql, ...args) { return db.prepare(sql).bind(...args); }
async function readMany(statement) { return (await statement.all()).results; }
function changed(result) { return result.meta.changes > 0; }

async function input(request) {
  const limit = 8192;
  if (Number(request.headers.get("content-length")) > limit) fail(413, "request_too_large");
  if (!request.body) return {};
  const reader = request.body.getReader();
  const decoder = new TextDecoder("utf-8", {fatal:true});
  let count = 0, text = "";
  try {
    for (;;) {
      const step = await reader.read();
      if (step.done) break;
      count += step.value.byteLength;
      if (count > limit) {
        await reader.cancel();
        fail(413,"request_too_large");
      }
      text += decoder.decode(step.value,{stream:true});
    }
    text += decoder.decode();
    const data = JSON.parse(text);
    if (!data || Array.isArray(data) || typeof data !== "object") fail(400, "invalid_request");
    return data;
  } catch (err) {
    if (err instanceof GuildError) throw err;
    fail(400,"invalid_request");
  }
}

function setup(env) {
  if (!/^[A-Za-z0-9_]{5,32}$/.test(env.GUILD_BOT_USERNAME ?? "") ||
      !/^\d+:[A-Za-z0-9_-]+$/.test(env.GUILD_BOT_TOKEN ?? "") ||
      !secretShape.test(env.GUILD_BOT_WEBHOOK_SECRET ?? "")) {
    fail(503, "guild_auth_unavailable");
  }
}
async function session(db, request, required = true, allowPending = false) {
  const raw = request.headers.get("authorization");
  if (!raw && !required) return null;
  if (!raw?.startsWith("Bearer ") || !loginTokenShape.test(raw.slice(7))) fail(401,"sign_in_required");
  const row = await query(db, "SELECT telegram_id, state FROM guild_sessions WHERE token_hash=? AND expires_at>unixepoch()", await hash(raw.slice(7))).first();
  if (!row) fail(401,"sign_in_required");
  if (row.state !== "active" && !allowPending) fail(401,"sign_in_pending");
  return row;
}
async function start(request,env) {
  setup(env);
  const expected = validActor((await input(request)).telegramId);
  // Rate-limit by the network address from Cloudflare, hashed with a server secret.
  const address = request.headers.get("cf-connecting-ip");
  if (!address) fail(503,"guild_auth_unavailable");
  const origin = await hmac(env.GUILD_BOT_WEBHOOK_SECRET,address);
  const token = randomHex(32), challenge = randomHex(16), db = env.DB;
  const result = await query(db, "INSERT INTO guild_sessions(token_hash,challenge_hash,telegram_id,origin_hash,state,expires_at) SELECT ?,?,?,?,'pending',unixepoch()+600 WHERE (SELECT count(*) FROM guild_sessions WHERE origin_hash=? AND created_at>unixepoch()-600)<20", await hash(token), await hash(challenge), expected, origin, origin).run();
  if (!changed(result)) fail(429,"too_many_attempts");
  await query(db, "DELETE FROM guild_sessions WHERE expires_at<=unixepoch()").run();
  return json({token, botUrl:"https://t.me/" + env.GUILD_BOT_USERNAME + "?start=g_" + challenge, code:challenge.slice(-6).toUpperCase()},201);
}
async function botCall(env, method, payload) {
  const result = await fetch("https://api.telegram.org/bot" + env.GUILD_BOT_TOKEN + "/" + method, {
    method:"POST", redirect:"error", headers:{"content-type":"application/json"}, body:JSON.stringify(payload)
  });
  if (!result.ok || (await result.json()).ok !== true) fail(502,"telegram_bot_error");
}
async function webhook(request,env) {
  setup(env);
  if (!same(request.headers.get("x-telegram-bot-api-secret-token"), env.GUILD_BOT_WEBHOOK_SECRET)) fail(401,"unauthorized");
  const update = await input(request), db = env.DB, msg = update.message, callback = update.callback_query;
  if (msg?.chat?.type === "private" && !msg.from?.is_bot) {
    const actor = id(msg.from?.id);
    const m = /^\/start(?:@[A-Za-z0-9_]+)? g_([a-f0-9]{32})$/.exec(msg.text ?? "");
    if (actor && actor === id(msg.chat.id) && m) {
      const row = await query(db, "SELECT telegram_id FROM guild_sessions WHERE challenge_hash=? AND state='pending' AND expires_at>unixepoch()", await hash(m[1])).first();
      if (row?.telegram_id === actor) {
        await botCall(env,"sendMessage",{chat_id:actor, text:"AsteraGram Guilds / Гильдии AsteraGram\n\nCode / Код: "+m[1].slice(-6).toUpperCase()+"\n\nПодтверждай только если ты сам открыл вход в гильдии в AsteraGram и код совпадает.\nOnly confirm if you started sign-in in AsteraGram and the code matches.", reply_markup:{inline_keyboard:[[{text:"Подтвердить / Confirm",callback_data:"g_"+m[1]}]]}});
      }
    }
  }
  if (callback?.message?.chat?.type === "private" && !callback.from?.is_bot && typeof callback.id === "string") {
    const actor = id(callback.from?.id), challenge = String(callback.data ?? "").slice(2);
    if (actor && actor === id(callback.message.chat.id) && callback.data?.startsWith("g_") && challengeShape.test(challenge)) {
      const result = await query(db,"UPDATE guild_sessions SET state='active', expires_at=unixepoch()+?, origin_hash=NULL WHERE challenge_hash=? AND telegram_id=? AND state='pending' AND expires_at>unixepoch()",SESSION_SECONDS,await hash(challenge),actor).run();
      await botCall(env,"answerCallbackQuery",{callback_query_id:callback.id,text:changed(result) ? "Готово. Вернись в AsteraGram. / Return to AsteraGram." : "Код истёк или уже использован. / Code expired or used."});
    }
  }
  return json({ok:true});
}
const guildSelect = "SELECT g.*, (SELECT count(*) FROM guild_members m WHERE m.guild_id=g.id) AS count, CASE WHEN m.telegram_id=g.owner_id THEN 'owner' ELSE m.role END AS actor_role FROM guilds g LEFT JOIN guild_members m ON m.guild_id=g.id AND m.telegram_id=?";
function publicGuild(row, member = false) {
  return {id:row.id, name:row.name, tag:row.tag, description:row.description,
    access:row.access, emblem:row.emblem, memberCount:row.count, rules:row.rules,
    groupUsername: member || row.access === "open" ? row.group_username : null,
    announcement: member || row.access === "open" ? row.announcement : null};
}
const guildAt = (db,key,actor) => query(db,guildSelect+" WHERE g.id=?",actor,key).first();
const staffRole = role => role === "owner" || role === "moderator";
function cleanText(value,max,field) {
  if (typeof value !== "string" || /[\x00-\x08\x0B-\x1F\x7F\u202A-\u202E\u2066-\u2069]/.test(value)) fail(400, "invalid_"+field);
  const trimmed = value.trim();
  if (trimmed.length > max) fail(400,"invalid_"+field);
  return trimmed;
}
function guildValues(data, row = {}) {
  const nm = cleanText(data.name ?? row.name ?? "",40,"name");
  const tag = cleanText(data.tag ?? row.tag ?? "",5,"tag").toUpperCase();
  const description = cleanText(data.description ?? row.description ?? "",400,"description");
  const access = data.access ?? row.access;
  const emblem = data.emblem ?? row.emblem;
  const rawGroup = data.groupUsername !== undefined ? data.groupUsername : row.group_username;
  const group = rawGroup == null ? null : cleanText(rawGroup,33,"group").replace(/^@/,"") || null;
  const override = (name,max,prior) => data[name] === null ? null : cleanText(data[name] ?? prior ?? "",max,name) || null;
  if (!nm || /\n/.test(nm)) fail(400,"invalid_name");
  if (!/^[A-Z0-9]{3,5}$/.test(tag)) fail(400,"invalid_tag");
  if (!["open","request","invite"].includes(access)) fail(400,"invalid_access");
  if (!Number.isInteger(emblem) || emblem<0 || emblem>9) fail(400,"invalid_emblem");
  if (group && !/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(group)) fail(400,"invalid_group");
  return [nm,tag,description,access,emblem,group,override("announcement",400,row.announcement),override("rules",800,row.rules)];
}
async function join(db,row,actor,code) {
  if (row.actor_role) return json({status:"joined"});
  const invite = typeof code === "string" && inviteShape.test(code) ?
    await query(db,"SELECT code FROM guild_invites WHERE code=? AND guild_id=? AND expires_at>unixepoch()",code,row.id).first() : null;
  if (row.access === "invite" && !invite) fail(404,"guild_not_found");
  if (await query(db,"SELECT 1 FROM guild_members WHERE telegram_id=?",actor).first()) fail(409,"already_in_guild");
  if (row.count >= MAX_MEMBERS) fail(409,"guild_full");
  if (row.access === "request" && !invite) {
    const res = await query(db,"INSERT OR IGNORE INTO guild_requests(guild_id,telegram_id) SELECT id,? FROM guilds WHERE id=? AND access='request' AND NOT EXISTS(SELECT 1 FROM guild_members WHERE telegram_id=?) AND (SELECT count(*) FROM guild_requests WHERE guild_id=?)<100 AND (SELECT count(*) FROM guild_requests WHERE telegram_id=?)<10",actor,row.id,actor,row.id,actor).run();
    if (!changed(res) && !(await query(db,"SELECT 1 FROM guild_requests WHERE telegram_id=? AND guild_id=?",actor,row.id).first())) fail(409,"too_many_requests");
    return json({status:"requested"});
  }
  const result = await query(db,"INSERT OR IGNORE INTO guild_members(telegram_id,guild_id,role,show_on_profile) SELECT ?,id,'member',CASE WHEN access='invite' THEN 0 ELSE 1 END FROM guilds WHERE id=? AND (access='open' OR EXISTS(SELECT 1 FROM guild_invites WHERE guild_id=guilds.id AND code=? AND expires_at>unixepoch())) AND (SELECT count(*) FROM guild_members WHERE guild_id=?)<?",actor,row.id,invite?.code ?? "",row.id,MAX_MEMBERS).run();
  if (!changed(result)) fail(409,"join_conflict");
  await query(db,"DELETE FROM guild_requests WHERE telegram_id=?",actor).run();
  return json({status:"joined"});
}
const staffSql = "EXISTS(SELECT 1 FROM guilds g JOIN guild_members m ON m.guild_id=g.id AND m.telegram_id=? WHERE g.id=? AND (g.owner_id=m.telegram_id OR m.role='moderator'))";

export async function handleGuilds(request, env, url, path) {
  const db=env.DB, verb=request.method, rest=path.slice("/guilds".length);
  try {
    if (verb==="POST" && rest==="/auth/start") return await start(request,env);
    if (verb==="POST" && rest==="/auth/telegram-webhook") return await webhook(request,env);
    if (verb==="GET" && rest==="/auth/session") {
      const row=await session(db,request,true,true);
      return json({state:row.state,telegramId:row.telegram_id});
    }
    if (verb==="POST" && rest==="/auth/logout") {
      await session(db,request,true,true);
      await query(db,"DELETE FROM guild_sessions WHERE token_hash=?",await hash(request.headers.get("authorization").slice(7))).run();
      return json({ok:true});
    }
    const actor=(await session(db,request,verb!=="GET" || rest.startsWith("/me")))?.telegram_id ?? null;
    if (verb==="GET" && (rest==="" || rest==="/")) {
      const q=cleanText(url.searchParams.get("q") ?? "",50,"query");
      const rows=await readMany(query(db,guildSelect+" WHERE g.access<>'invite' AND (instr(lower(g.name),lower(?))>0 OR instr(lower(g.tag),lower(?))>0 OR ?='') ORDER BY count DESC, g.created_at DESC, g.id ASC LIMIT 50",actor,q,q,q));
      return json({guilds:rows.map(r=>publicGuild(r,Boolean(r.actor_role)))});
    }
    if (verb==="POST" && (rest==="" || rest==="/")) {
      const data=await input(request), key=crypto.randomUUID(), v=guildValues(data);
      try {
        await db.batch([
          query(db,"INSERT INTO guilds(id,owner_id,name,tag,description,access,emblem,group_username,announcement,rules) VALUES(?,?,?,?,?,?,?,?,?,?)",key,actor,...v),
          query(db,"INSERT INTO guild_members(telegram_id,guild_id,role,show_on_profile) VALUES(?,?,'moderator',?)",actor,key,v[3]==="invite"?0:1)
        ]);
      } catch (err) {
        if (/UNIQUE constraint failed/.test(String(err))) fail(409,"tag_or_membership_conflict");
        throw err;
      }
      await query(db,"DELETE FROM guild_requests WHERE telegram_id=?",actor).run();
      return json({guild:publicGuild(await guildAt(db,key,actor),true)},201);
    }
    if (verb==="GET" && rest==="/me") {
      const row=await query(db,guildSelect+" WHERE m.telegram_id=?",actor,actor).first();
      if (!row) return json({guild:null,role:null,showOnProfile:false});
      const setting=await query(db,"SELECT show_on_profile FROM guild_members WHERE telegram_id=?",actor).first();
      return json({guild:publicGuild(row,true),role:row.actor_role,showOnProfile:row.access!=="invite" && !!setting?.show_on_profile});
    }
    if (verb==="PATCH" && rest==="/me/profile") {
      const flag=(await input(request)).showOnProfile;
      if (typeof flag!=="boolean") fail(400,"invalid_visibility");
      const res=await query(db,"UPDATE guild_members SET show_on_profile=? WHERE telegram_id=? AND (?=0 OR (SELECT access FROM guilds WHERE id=guild_members.guild_id)<>'invite')",+flag,actor,+flag).run();
      if (!changed(res)) fail(409,"profile_visibility_unavailable");
      return json({ok:true});
    }
    if (verb==="GET" && rest.startsWith("/profile/")) {
      const uid=validActor(rest.slice(9));
      const row=await query(db,guildSelect+" WHERE m.telegram_id=? AND m.show_on_profile=1 AND g.access<>'invite'",uid,uid).first();
      return json({guild:row?publicGuild(row):null,role:row?.actor_role??null});
    }
    const [key, action, target, ...extra]=rest.slice(1).split("/");
    if (!gid.test(key) || extra.length) fail(404,"not_found");
    const row=await guildAt(db,key,actor);
    if (!row) fail(404,"guild_not_found");
    const role=row.actor_role, owner=role==="owner", staff=staffRole(role);
    const code=url.searchParams.get("invite") ?? "";
    if (row.access==="invite" && !role && !(verb==="POST" && action==="join" && !target)) {
      const invite=inviteShape.test(code) && await query(db,"SELECT 1 FROM guild_invites WHERE guild_id=? AND code=? AND expires_at>unixepoch()",key,code).first();
      if (!invite || verb!=="GET" || action) fail(404,"guild_not_found");
    }
    if (!action && verb==="GET") return json({guild:publicGuild(row,Boolean(role)),role,canJoin:!role && row.count<MAX_MEMBERS});
    if (!action && verb==="PATCH") {
      if (!owner) fail(403,"owner_required");
      try {
        const data=guildValues(await input(request),row);
        const result=await query(db,"UPDATE guilds SET name=?,tag=?,description=?,access=?,emblem=?,group_username=?,announcement=?,rules=? WHERE id=? AND owner_id=?",...data,key,actor).run();
        if (!changed(result)) fail(403,"owner_required");
      } catch (err) {
        if (/UNIQUE constraint failed/.test(String(err))) fail(409,"tag_taken");
        throw err;
      }
      return json({guild:publicGuild(await guildAt(db,key,actor),true)});
    }
    if (!action && verb==="DELETE") {
      if (!owner) fail(403,"owner_required");
      if (!changed(await query(db,"DELETE FROM guilds WHERE id=? AND owner_id=?",key,actor).run())) fail(403,"owner_required");
      return json({ok:true});
    }
    if (action==="join" && !target && verb==="POST") return await join(db,row,actor,(await input(request)).inviteCode);
    if (action==="leave" && !target && verb==="POST") {
      if (owner) fail(409,"transfer_ownership_first");
      if (!changed(await query(db,"DELETE FROM guild_members WHERE guild_id=? AND telegram_id=? AND NOT EXISTS(SELECT 1 FROM guilds WHERE id=? AND owner_id=?)",key,actor,key,actor).run())) fail(409,"not_member");
      return json({ok:true});
    }
    if (action==="members" && !target && verb==="GET") {
      if (!role && row.access!=="open") fail(403,"membership_required");
      const members=await readMany(query(db,"SELECT telegram_id AS telegramId, CASE WHEN telegram_id=? THEN 'owner' ELSE role END AS role FROM guild_members WHERE guild_id=? AND (? OR show_on_profile=1) ORDER BY CASE WHEN telegram_id=? THEN 0 WHEN role='moderator' THEN 1 ELSE 2 END, joined_at,telegram_id",row.owner_id,key,+Boolean(role),row.owner_id));
      return json({members});
    }
    if (action==="members" && target && verb==="POST") {
      if (!staff) fail(403,"moderator_required");
      const uid=validActor(target), op=(await input(request)).action;
      if (uid===actor || uid===row.owner_id) fail(409,"invalid_member_action");
      let res;
      if (op==="transfer") {
        if (!owner) fail(403,"owner_required");
        res=await query(db,"UPDATE guilds SET owner_id=? WHERE id=? AND owner_id=? AND EXISTS(SELECT 1 FROM guild_members WHERE guild_id=? AND telegram_id=?)",uid,key,actor,key,uid).run();
      } else if (op==="promote" || op==="demote") {
        if (!owner) fail(403,"owner_required");
        res=await query(db,"UPDATE guild_members SET role=? WHERE guild_id=? AND telegram_id=? AND EXISTS(SELECT 1 FROM guilds WHERE id=? AND owner_id=?)",op==="promote"?"moderator":"member",key,uid,key,actor).run();
      } else if (op==="remove") {
        res=await query(db,"DELETE FROM guild_members WHERE guild_id=? AND telegram_id=? AND EXISTS(SELECT 1 FROM guilds WHERE id=? AND owner_id<>? AND (owner_id=? OR guild_members.role='member')) AND "+staffSql,key,uid,key,uid,actor,actor,key).run();
      } else fail(400,"invalid_member_action");
      if (!changed(res)) fail(409,"member_action_conflict");
      return json({ok:true});
    }
    if (action==="requests") {
      if (!staff) fail(403,"moderator_required");
      if (verb==="GET" && !target) {
        return json({requests:await readMany(query(db,"SELECT telegram_id AS telegramId,created_at AS createdAt FROM guild_requests WHERE guild_id=? AND "+staffSql+" ORDER BY created_at, telegram_id LIMIT 100",key,actor,key))});
      }
      if (verb==="POST" && target) {
        const uid=validActor(target), decision=(await input(request)).decision;
        if (!["approve","reject"].includes(decision)) fail(400,"invalid_decision");
        if (decision==="approve") {
          const result=await query(db,"INSERT OR IGNORE INTO guild_members(telegram_id,guild_id,role,show_on_profile) SELECT r.telegram_id,r.guild_id,'member',CASE WHEN g.access='invite' THEN 0 ELSE 1 END FROM guild_requests r JOIN guilds g ON g.id=r.guild_id WHERE r.guild_id=? AND r.telegram_id=? AND (SELECT count(*) FROM guild_members WHERE guild_id=?)<? AND "+staffSql,key,uid,key,MAX_MEMBERS,actor,key).run();
          if (!changed(result)) fail(409,"approval_conflict");
          await query(db,"DELETE FROM guild_requests WHERE telegram_id=?",uid).run();
        } else {
          const result=await query(db,"DELETE FROM guild_requests WHERE guild_id=? AND telegram_id=? AND "+staffSql,key,uid,actor,key).run();
          if (!changed(result)) fail(404,"request_not_found");
        }
        return json({ok:true});
      }
    }
    if (action==="invites") {
      if (!staff) fail(403,"moderator_required");
      if (verb==="GET" && !target) return json({invites:await readMany(query(db,"SELECT code,created_at AS createdAt,expires_at AS expiresAt FROM guild_invites WHERE guild_id=? AND expires_at>unixepoch() AND "+staffSql+" ORDER BY created_at DESC",key,actor,key))});
      if (verb==="POST" && !target) {
        await query(db,"DELETE FROM guild_invites WHERE guild_id=? AND expires_at<=unixepoch()",key).run();
        const value=randomHex(16), result=await query(db,"INSERT INTO guild_invites(code,guild_id,expires_at) SELECT ?,?,unixepoch()+1209600 WHERE (SELECT count(*) FROM guild_invites WHERE guild_id=?)<20 AND "+staffSql,value,key,key,actor,key).run();
        if (!changed(result)) fail(409,"invite_limit");
        return json({invite:await query(db,"SELECT code,created_at AS createdAt,expires_at AS expiresAt FROM guild_invites WHERE code=?",value).first()},201);
      }
      if (verb==="DELETE" && inviteShape.test(target ?? "")) {
        if (!changed(await query(db,"DELETE FROM guild_invites WHERE guild_id=? AND code=? AND "+staffSql,key,target,actor,key).run())) fail(404,"invite_not_found");
        return json({ok:true});
      }
    }
    if (verb==="GET" && action==="reports" && !target) {
      if (!staff) fail(403,"moderator_required");
      return json({reports:await readMany(query(db,"SELECT reason,created_at AS createdAt FROM guild_reports WHERE guild_id=? AND "+staffSql+" ORDER BY created_at DESC,reporter_id LIMIT 50",key,actor,key))});
    }
    if (verb==="POST" && action==="report" && !target) {
      const reason=cleanText((await input(request)).reason ?? "",400,"reason");
      if (!reason) fail(400,"invalid_reason");
      await query(db,"INSERT OR IGNORE INTO guild_reports(guild_id,reporter_id,reason) VALUES(?,?,?)",key,actor,reason).run();
      return json({ok:true});
    }
    fail(404,"not_found");
  } catch (err) {
    if (err instanceof GuildError) return json({error:err.message},err.status);
    // Errors can contain internal request URLs with credentials; never log or reflect them.
    return json({error:"guild_service_unavailable"},503);
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const prefix = "/api/v1";
    const path = url.pathname.slice(prefix.length);
    if (!env.DB || env.GUILDS_ENABLED !== "1") return json({error:"guild_service_unavailable"},503);
    if (request.method === "GET" && url.pathname.startsWith("/invite/")) {
      const [, section, guild, code, ...extra] = url.pathname.split("/");
      if (section !== "invite" || !gid.test(guild ?? "") || !inviteShape.test(code ?? "") || extra.length) {
        return json({error:"not_found"},404);
      }
      try {
        const invite = await query(env.DB,
          "SELECT 1 FROM guild_invites WHERE guild_id=? AND code=? AND expires_at>unixepoch()", guild, code).first();
        if (!invite) return json({error:"invite_not_found"},404);
      } catch {
        return json({error:"guild_service_unavailable"},503);
      }
      // No script, third-party requests, tracking, or embedded user/guild data.
      return new Response(`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>AsteraGram — приглашение</title><h1>Приглашение в гильдию AsteraGram</h1><p>Откройте эту ссылку в чате AsteraGram. Или скопируйте код и вставьте его в «Гильдии → Ввести приглашение».</p><p><code>${guild}:${code}</code></p></html>`, {
        headers: {"content-type":"text/html; charset=utf-8","cache-control":"no-store","referrer-policy":"no-referrer","content-security-policy":"default-src 'none'; base-uri 'none'; frame-ancestors 'none'"}
      });
    }
    if (!url.pathname.startsWith(prefix + "/") || (path !== "/guilds" && !path.startsWith("/guilds/"))) return json({error:"not_found"},404);
    return handleGuilds(request,env,url,path);
  }
};
