# AsteraGram guild service

Standalone Worker. Do **not** deploy this code over the existing badge/profile Worker and do not attach the existing badge database.

## Cloudflare Dashboard
1. Create a new D1 database named `asteragram-guilds`. In its Console run `migrations/0001_guilds.sql`. The migration is additive and rerunnable.
2. Create a new Worker named `guilds` in the account with workers.dev subdomain `asteragram-admin`. Paste the entire self-contained `src/index.js` into its editor. Confirm its URL is `https://guilds.asteragram-admin.workers.dev`.
3. Add the D1 binding `DB` for **asteragram-guilds**. Add variable `GUILD_BOT_USERNAME` (without @), secret `GUILD_BOT_TOKEN` from a **new dedicated BotFather bot**, and secret `GUILD_BOT_WEBHOOK_SECRET` (at least 32 random letters, digits, hyphens, or underscores). Never put these secrets in GitHub, the APK, or chat. The existing badge bot and its secrets are not reused.
4. Register the [Telegram Bot API webhook](https://core.telegram.org/bots/api#setwebhook) using `url=https://guilds.asteragram-admin.workers.dev/api/v1/guilds/auth/telegram-webhook`, `secret_token` equal to the Worker webhook secret, and `allowed_updates=["message","callback_query"]`. Use an HTTPS POST from your own terminal, not a URL pasted into browser history. The command below prompts for secrets without echoing or putting them into shell command history.
5. Set text variable `GUILDS_ENABLED` to `1` and deploy. Verify the catalog returns `{"guilds":[]}` on a fresh database, then test authorizing and joining from two test accounts. Set `GUILDS_ENABLED` back to `0` to disable the service without changing the D1 contents.

Optional quick generation of a webhook secret in your own terminal: `python3 -c 'import secrets; print(secrets.token_urlsafe(32))'`.

```sh
python3 - <<'PY'
import getpass, json, urllib.request
token = getpass.getpass("Guild bot token: ")
secret = getpass.getpass("Guild webhook secret: ")
payload = {
    "url": "https://guilds.asteragram-admin.workers.dev/api/v1/guilds/auth/telegram-webhook",
    "secret_token": secret,
    "allowed_updates": ["message", "callback_query"]
}
try:
    request = urllib.request.Request("https://api.telegram.org/bot" + token + "/setWebhook",
        data=json.dumps(payload).encode(), headers={"Content-Type": "application/json"},
        method="POST")
    with urllib.request.urlopen(request, timeout=20) as response:
        result = json.load(response)
    if result.get("ok") is not True:
        raise ValueError()
    print("Guild bot webhook configured")
except Exception:
    raise SystemExit("Bot API could not configure the webhook; check the token and secret.")
PY
```

Auth tokens are random and stored as hashes only. A claimed account ID is not identity proof. Authorization needs the current device's challenge confirmed from that same verified Telegram account in the dedicated guild bot. The app's login code must match the bot's. Pending challenges expire after ten minutes, and active sessions after thirty days or explicit logout.

## Local tests
Run `node tests/guilds.test.mjs` with Node.js 24+ from this folder. The tests use real SQLite and a mock Telegram API. They don't create or deploy anything in Cloudflare or Telegram.
