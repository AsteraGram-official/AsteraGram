import assert from "node:assert/strict";
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import worker from "../src/index.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("../migrations/0001_guilds.sql", import.meta.url), "utf8"));
const D1 = {
  prepare(sql) {
    const statement = db.prepare(sql);
    return { bind(...args) {
      return {
        async first() { return statement.get(...args) ?? null; },
        async all() { return {results:statement.all(...args)}; },
        async run() { return {meta:statement.run(...args)}; },
      };
    }};
  },
  async batch(statements) {
    db.exec("BEGIN");
    try {
      const results=[];
      for (const s of statements) results.push(await s.run());
      db.exec("COMMIT");
      return results;
    } catch (err) {
      db.exec("ROLLBACK"); throw err;
    }
  }
};
const env = {DB:D1,GUILDS_ENABLED:"1",GUILD_BOT_USERNAME:"test_guild_bot",GUILD_BOT_TOKEN:"123:fake",
  GUILD_BOT_WEBHOOK_SECRET:"abcdefghijklmnopqrstuvwxyz-0123456"};
const bot=[];
globalThis.fetch=async (url,init)=>{
  bot.push({method:new URL(url).pathname.split("/").pop(),payload:JSON.parse(init.body)});
  return Response.json({ok:true});
};
async function req(verb,path,body,token,webhook) {
  const headers={"cf-connecting-ip":"203.0.113.155"};
  if (token) headers.authorization="Bearer "+token;
  if (webhook) headers["x-telegram-bot-api-secret-token"]=env.GUILD_BOT_WEBHOOK_SECRET;
  const request=new Request("https://guilds.example/api/v1/guilds"+path,{method:verb,headers,body:body===undefined?undefined:JSON.stringify(body)});
  const response=await worker.fetch(request,env);
  return {status:response.status,body:await response.json()};
}
async function auth(uid) {
  const r=await req("POST","/auth/start",{telegramId:String(uid)});
  assert.equal(r.status,201,JSON.stringify(r));
  const token=r.body.token;
  const challenge=new URL(r.body.botUrl).searchParams.get("start");
  const check=()=>req("GET","/auth/session",undefined,token);
  assert.equal((await check()).body.state,"pending");
  assert.equal((await req("POST","",{name:"Fake"},token)).status,401);
  const msg={message:{text:"/start "+challenge,from:{id:uid},chat:{id:uid,type:"private"}}};
  assert.equal((await req("POST","/auth/telegram-webhook",msg)).status,401);
  assert.equal((await req("POST","/auth/telegram-webhook",msg,undefined,true)).status,200);
  assert.equal(bot.at(-1).method,"sendMessage");
  assert.match(bot.at(-1).payload.text,new RegExp(r.body.code));
  const approve=(id,chatId=id)=>({callback_query:{id:"confirm",data:challenge,from:{id},message:{chat:{id:chatId,type:"private"}}}});
  await req("POST","/auth/telegram-webhook",approve(uid+1000),undefined,true);
  await req("POST","/auth/telegram-webhook",approve(uid+1000,uid),undefined,true);
  assert.equal((await check()).body.state,"pending");
  await req("POST","/auth/telegram-webhook",approve(uid),undefined,true);
  assert.deepEqual((await check()).body,{state:"active",telegramId:String(uid)});
  await req("POST","/auth/telegram-webhook",approve(uid),undefined,true);
  assert.match(bot.at(-1).payload.text,/expired/);
  return token;
}

const owner=await auth(123), member=await auth(456), guest=await auth(789);
assert.equal((await req("POST","",{telegramId:"123"})).status,401);
const data={name:"North",tag:"NOVA",description:"Northern light",access:"request",emblem:9,groupUsername:"NorthernAsteraGroup"};
const g=await req("POST","",data,owner);
assert.equal(g.status,201,JSON.stringify(g));
const key="/"+g.body.guild.id;
assert.equal((await req("POST","",{...data,tag:"OTHER"},owner)).status,409);
assert.equal((await req("GET","?q=nova")).body.guilds[0].tag,"NOVA");
assert.equal((await req("GET",key)).body.guild.groupUsername,null);
assert.equal((await req("GET",key+"/members")).status,403);
assert.equal((await req("POST",key+"/join",{},member)).body.status,"requested");
assert.equal((await req("POST",key+"/requests/456",{decision:"approve"},guest)).status,403);
assert.equal((await req("GET",key+"/requests",undefined,owner)).body.requests[0].telegramId,"456");
assert.equal((await req("POST",key+"/requests/456",{decision:"approve"},owner)).status,200);
assert.equal((await req("GET","/me",undefined,member)).body.role,"member");
assert.equal((await req("GET","/profile/456")).body.guild.tag,"NOVA");
assert.equal((await req("PATCH","/me/profile",{showOnProfile:false},member)).status,200);
assert.equal((await req("GET","/profile/456")).body.guild,null);
assert.equal((await req("POST",key+"/members/123",{action:"remove"},member)).status,403);
assert.equal((await req("POST",key+"/members/456",{action:"promote"},owner)).status,200);
assert.equal((await req("GET","/me",undefined,member)).body.role,"moderator");
assert.equal((await req("POST",key+"/report",{reason:"Spam"},guest)).status,200);
assert.deepEqual(Object.keys((await req("GET",key+"/reports",undefined,owner)).body.reports[0]).sort(),["createdAt","reason"]);
assert.equal((await req("PATCH",key,{access:"invite",announcement:"HQ"},owner)).status,200);
assert.equal((await req("GET",key)).status,404);
assert.equal((await req("GET","/profile/123")).body.guild,null);
assert.equal((await req("GET","")).body.guilds.length,0);
assert.equal((await req("POST",key+"/join",{},guest)).status,404);
const invite=(await req("POST",key+"/invites",{},member)).body.invite.code;
assert.equal((await req("GET",key+"?invite="+invite)).body.guild.tag,"NOVA");
const landingUrl = "https://guilds.example/invite" + key + "/" + invite;
const landing = await worker.fetch(new Request(landingUrl),env);
assert.equal(landing.status,200);
assert.equal(landing.headers.get("referrer-policy"),"no-referrer");
assert.ok((await landing.text()).includes(invite) );
assert.equal((await req("POST",key+"/join",{inviteCode:invite},guest)).body.status,"joined");
assert.equal((await req("DELETE",key+"/invites/"+invite,undefined,member)).status,200);
assert.equal((await req("GET",key+"?invite="+invite)).status,404);
assert.equal((await worker.fetch(new Request(landingUrl),env)).status,404);
assert.equal((await req("POST",key+"/leave",{},owner)).status,409);
assert.equal((await req("POST",key+"/members/456",{action:"transfer"},owner)).status,200);
assert.equal((await req("DELETE",key,undefined,owner)).status,403);
assert.equal((await req("GET","/me",undefined,member)).body.role,"owner");
assert.equal((await req("DELETE",key,undefined,member)).status,200);
assert.equal((await req("GET","/me",undefined,guest)).body.guild,null);
assert.equal((await req("POST","/auth/logout",{},guest)).status,200);
assert.equal((await req("GET","/me",undefined,guest)).status,401);
assert.equal(db.prepare("SELECT count(*) AS n FROM guild_members").get().n,0);
assert.equal(db.prepare("SELECT count(*) AS n FROM guild_reports").get().n,0);
console.log("Guild access, real SQLite constraints, and fake Telegram auth tests passed.");
