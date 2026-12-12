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
