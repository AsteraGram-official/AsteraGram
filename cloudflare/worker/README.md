# AsteraGram Cloudflare API

This folder contains the Cloudflare Worker API and D1 schema for the Android client.

## Security

- Keep `ADMIN_TOKEN` as a Cloudflare Worker **Secret**. Never put it in the APK, GitHub, or chat.
- The admin endpoint requires `Authorization: Bearer <token>`.
- Public profile endpoints expose only the fields used by the app. Do not place private information in them.
- The app should retain its local cache so a temporary API outage does not erase locally cached profile data.
- The Android app must never receive the administrator token.

## Existing Cloudflare setup

Worker URL: `https://api.asteragram-admin.workers.dev/`

Required D1 binding:
- Variable name: `DB`
- Database: `asteragram-db`

Required Worker secret:
- `ADMIN_TOKEN`

## Deploy

1. Open the existing Worker in Cloudflare Dashboard → Workers & Pages.
2. Confirm Settings → Bindings has the D1 binding `DB` connected to `asteragram-db`.
3. Open the Worker editor and replace the test source with the complete contents of `src/index.js`.
4. Save and deploy.
5. Confirm the Worker has the `ADMIN_TOKEN` secret configured. Do not reveal its value.

The D1 tables and the two profile columns required by this Worker have already been created in the current database. **Do not rerun the full migration against that database**; it is a reference schema and contains `CREATE TABLE` statements for initial setup.

## API endpoints

Public endpoints:\n- `POST /api/v1/users/register` — registers/updates the current client-reported Telegram ID and creates its default profile row. This is a directory record, not identity verification.\n\nPublic read endpoints:
- `GET /api/v1/profiles`
- `GET /api/v1/profiles/updates?since=<ISO-8601>`
- `GET /api/v1/profiles/{telegramId}`
- `GET /api/v1/profiles/{telegramId}/now-playing`

Administrator endpoint:
- `PUT /api/v1/admin/profiles/{telegramId}`

The administrator endpoint is intended for a trusted server-side admin tool or bot. Never call it from the APK with the secret embedded in the app.

## Current scope

This version handles profile reads and protected profile updates, plus read access to now-playing track records. It does not yet provide a Telegram admin bot, badge catalog management endpoints, or automatic track ingestion. Boosty integration is intentionally excluded.

## Badge catalog (new)

Before deploying the updated Worker, run `migrations/0002_badge_catalog.sql` once in
Cloudflare Dashboard → D1 → `asteragram-db` → Console. This is an additive migration:
it adds `badges.document_id` and inserts the six AsteraGram custom emoji badges.
Do not run it a second time because SQLite does not support adding the same column twice.

New public endpoint:
- `GET /api/v1/badges` — returns the badge catalog with `id`, `name`,
  `description`, and `documentId`.

Protected endpoints for the future Telegram admin bot (send
`Authorization: Bearer <ADMIN_TOKEN>` from the bot server only):
- `POST /api/v1/admin/users/{telegramId}/badges/{badgeId}` — issue a badge.
- `DELETE /api/v1/admin/users/{telegramId}/badges/{badgeId}` — revoke a badge.

The bot must run server-side and must never put `ADMIN_TOKEN` in the Android app. Badge issue requires the target Telegram ID to exist in `users`; normal AsteraGram startup now creates that directory entry automatically.\n\nThe registration endpoint intentionally accepts only the client-reported ID and public profile fields. Do not treat it as proof that the caller owns that Telegram account; it exists to maintain the badge directory, while badge writes remain protected by `ADMIN_TOKEN`.


## Telegram badge administration bot

The Worker now includes a webhook-based Telegram admin bot in `src/telegram-bot.js`.
It uses the existing D1 tables `admins`, `users`, `badges`, `user_badges`, and `profiles`.
The administrator ID already present in the database is `6455623432`.

### One-time setup

1. In Cloudflare → Workers & Pages → the `api` Worker → Settings → Variables and Secrets, add these as **Secrets**:
   - `TELEGRAM_BOT_TOKEN` — token from the bot's BotFather setup.
   - `TELEGRAM_WEBHOOK_SECRET` — a private random string containing only letters, numbers, underscores, and hyphens (at least 32 characters is recommended).
2. In D1 → `asteragram-db` → Console, run `migrations/0003_telegram_bot_sessions.sql` once. It creates only the bot's temporary conversation-state table.
3. Deploy the updated Worker source (`src/index.js` and `src/telegram-bot.js`).
4. Register Telegram's webhook by sending a POST request to `/api/v1/admin/telegram/set-webhook` with header `Authorization: Bearer <ADMIN_TOKEN>`. This endpoint registers `/telegram/webhook` and configures Telegram's secret-token header.

Do not put either Telegram secret in GitHub, the APK, or chat. Do not send the bot token to the assistant.

### Bot controls

- `/start` or `/menu` — open the admin menu.
- `/give TELEGRAM_ID` — choose and issue a badge.
- `/revoke TELEGRAM_ID` — choose and remove a badge.
- `/cancel` — cancel an in-progress action.

The inline menu provides the same issue/revoke actions and the badge catalog. Only Telegram accounts listed in D1 `admins` can use it. A target user must already exist in `users`; the AsteraGram app registers a client-reported account ID on startup.

### Archive inspection

The uploaded `badge.zip` was inspected through the repository's Actions artifact. It contains six animations (`early.webm`, `moderator.webm`, `support.webm`, `supporter.webm`, `official.webm`, `developer.webm`) and five WebP preview images. The Telegram bot selects badges from the D1 catalog; the app renders the custom Telegram emoji using the existing document IDs, so the bot does not need to upload these archive files to Telegram.

Webhook registration request (run from Termux after setting the Worker secrets; keep the token value in your own shell, never paste it into chat):

```bash
curl -X POST "https://api.asteragram-admin.workers.dev/api/v1/admin/telegram/set-webhook" \
  -H "Authorization: Bearer $ADMIN_TOKEN"
```

The request body is empty. A successful response contains `{"ok":true,...}`.
