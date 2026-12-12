async function call(env, method, data) {
  const r = await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/${method}`, {
    method: "POST", headers: {"content-type":"application/json"}, body: JSON.stringify(data)
  });
  const j = await r.json().catch(()=>null);
  if (!r.ok || !j?.ok) throw new Error("Telegram API failed");
  return j.result;
}
const menu = {inline_keyboard:[
  [{text:"Выдать бейдж",callback_data:"menu|issue"},{text:"Снять бейдж",callback_data:"menu|revoke"}],
  [{text:"Каталог бейджей",callback_data:"menu|catalog"}]
]};
async function say(env, chat, text, markup) {
  return call(env,"sendMessage",{chat_id:chat,text,disable_web_page_preview:true,...(markup?{reply_markup:markup}:{})});
}
async function admin(db,id) {
  return !!(await db.prepare("SELECT 1 FROM admins WHERE telegram_id=?").bind(String(id)).first());
}
async function session(db,id,action) {
  await db.prepare("INSERT INTO bot_sessions(admin_id,action,updated_at) VALUES(?,?,unixepoch()) ON CONFLICT(admin_id) DO UPDATE SET action=excluded.action,updated_at=unixepoch()")
    .bind(String(id),action).run();
}
async function clear(db,id) {
  await db.prepare("DELETE FROM bot_sessions WHERE admin_id=?").bind(String(id)).run();
}
async function pickUser(env,chat,adminId,target,action) {
  const u=await env.DB.prepare("SELECT telegram_id,username,first_name FROM users WHERE telegram_id=?").bind(target).first();
  await clear(env.DB,adminId);
  if(!u) return say(env,chat,"Пользователь не найден в базе. Он появится после первого запуска AsteraGram.");
  let rows;
  if(action==="issue") rows=await env.DB.prepare("SELECT badge_id,name FROM badges WHERE document_id IS NOT NULL ORDER BY name").all();
  else rows=await env.DB.prepare("SELECT b.badge_id,b.name FROM user_badges ub JOIN badges b ON b.badge_id=ub.badge_id WHERE ub.telegram_id=? AND b.document_id IS NOT NULL ORDER BY ub.issued_at DESC").bind(target).all();
  const kb=(rows.results||[]).map(b=>[{text:b.name,callback_data:`${action}|${target}|${b.badge_id}`}]);
  const who=u.username?"@"+u.username:(u.first_name||"Без имени");
  if(!kb.length) return say(env,chat,action==="revoke"?"У пользователя нет выданных бейджей.":"Каталог бейджей пуст.");
  return say(env,chat,`Пользователь: ${who}\nID: ${target}\n\n${action==="issue"?"Выберите бейдж для выдачи:":"Выберите бейдж для снятия:"}`,{inline_keyboard:kb});
}
async function applyBadge(env,chat,adminId,action,target,badgeId) {
  if(!/^\d{1,19}$/.test(target)||!/^[a-z0-9_]{1,32}$/.test(badgeId)) return say(env,chat,"Некорректные данные.");
  const [u,b]=await Promise.all([
    env.DB.prepare("SELECT telegram_id FROM users WHERE telegram_id=?").bind(target).first(),
    env.DB.prepare("SELECT badge_id,name,document_id FROM badges WHERE badge_id=? AND document_id IS NOT NULL").bind(badgeId).first()
  ]);
  if(!u) return say(env,chat,"Пользователь не найден в базе AsteraGram.");
  if(!b) return say(env,chat,"Бейдж не найден.");
  if(action==="issue") await env.DB.prepare("INSERT INTO user_badges(telegram_id,badge_id,issued_by) VALUES(?,?,?) ON CONFLICT(telegram_id,badge_id) DO NOTHING").bind(target,badgeId,String(adminId)).run();
  else await env.DB.prepare("DELETE FROM user_badges WHERE telegram_id=? AND badge_id=?").bind(target,badgeId).run();
  const latest=await env.DB.prepare("SELECT b.document_id FROM user_badges ub JOIN badges b ON b.badge_id=ub.badge_id WHERE ub.telegram_id=? AND b.document_id IS NOT NULL ORDER BY ub.issued_at DESC,ub.badge_id ASC LIMIT 1").bind(target).first();
  await env.DB.prepare("INSERT INTO profiles(id,type,status,badge_document_id,badge_text,updated_at) VALUES(?,'USER','DEFAULT',?,NULL,unixepoch()) ON CONFLICT(id) DO UPDATE SET badge_document_id=excluded.badge_document_id,badge_text=NULL,updated_at=unixepoch()").bind(target,latest?.document_id==null?null:String(latest.document_id)).run();
  return say(env,chat,action==="issue"?`Бейдж «${b.name}» выдан пользователю ${target}.`:`Бейдж «${b.name}» снят с пользователя ${target}.`,menu);
}
async function message(env,m) {
  const chat=m.chat.id, id=m.from.id, t=(m.text||"").trim();
  if(t==="/start"||t==="/menu") return say(env,chat,"Панель управления бейджами AsteraGram.\nВыберите действие:",menu);
  if(t==="/cancel"){await clear(env.DB,id);return say(env,chat,"Действие отменено.",menu);}
  const cmd=t.match(/^\/(give|revoke)(?:@\w+)?\s+(\d{1,19})$/);
  if(cmd) return pickUser(env,chat,id,cmd[2],cmd[1]==="give"?"issue":"revoke");
  const s=await env.DB.prepare("SELECT action FROM bot_sessions WHERE admin_id=?").bind(String(id)).first();
  if(s&&/^\d{1,19}$/.test(t)) return pickUser(env,chat,id,t,s.action);
  return say(env,chat,"Команды:\n/give TELEGRAM_ID — выдать бейдж\n/revoke TELEGRAM_ID — снять бейдж\n/cancel — отменить.",menu);
}
export async function handleTelegramUpdate(update,env) {
  if(!env.TELEGRAM_BOT_TOKEN||!env.TELEGRAM_WEBHOOK_SECRET||!env.DB) throw new Error("Bot not configured");
  if(update.callback_query){
    const q=update.callback_query, id=q.from?.id, chat=q.message?.chat?.id;
    if(!id||!chat||!(await admin(env.DB,id))){
      await call(env,"answerCallbackQuery",{callback_query_id:q.id,text:"Нет доступа",show_alert:true});return;
    }
    await call(env,"answerCallbackQuery",{callback_query_id:q.id});
    const d=String(q.data||"");
    if(d==="menu|issue"||d==="menu|revoke"){
      const a=d.endsWith("issue")?"issue":"revoke";await session(env.DB,id,a);
      return say(env,chat,"Отправьте Telegram ID пользователя. Для отмены: /cancel");
    }
    if(d==="menu|catalog"){
      const rs=await env.DB.prepare("SELECT name,badge_id FROM badges WHERE document_id IS NOT NULL ORDER BY name").all();
      const lines=(rs.results||[]).map((b,i)=>`${i+1}. ${b.name} — ${b.badge_id}`);
      return say(env,chat,lines.length?"Каталог бейджей:\n"+lines.join("\n"):"Каталог пуст.",menu);
    }
    const a=d.match(/^(issue|revoke)\|(\d{1,19})\|([a-z0-9_]{1,32})$/);
    if(a) return applyBadge(env,chat,id,a[1],a[2],a[3]);
    return;
  }
  if(update.message?.from?.id&&update.message?.chat?.id){
    const m=update.message;
    if(!(await admin(env.DB,m.from.id))){
      if(m.text==="/start") return say(env,m.chat.id,"Служебный бот управления бейджами AsteraGram. Доступ только администраторам.");
      return;
    }
    return message(env,m);
  }
}
