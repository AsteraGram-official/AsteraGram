# AsteraGram Cloudflare API

This folder contains the Worker API and additive D1 schema for the existing Android `ApiService`.

## Important safety notes

- Never put `ADMIN_TOKEN`, a Telegram bot token, API hash, or keystore password in the APK or Git repository.
- Set `ADMIN_TOKEN` in Cloudflare Worker Settings → Variables and Secrets as a **Secret**, not a plain variable.
- The admin route rejects requests when the secret is missing and requires `Authorization: Bearer <token>`.
- Public GET routes only expose the profile fields already consumed by the app. Do not store private data in those fields.
- Do not enable writes from the app until the admin token and server-side authorization flow are ready.
- Keep the existing app's local cache: a server outage should not erase local profile data.

## Deploy through the existing Cloudflare dashboard

1. Open the existing Worker that serves `https://api.asteragram-admin.workers.dev/`.
2. Confirm Settings → Bindings contains D1 binding `DB` connected to `asteragram-db`.
3. In the Worker editor, replace the test Hello World source with `src/index.js`, then save and deploy.
4. In the D1 database `asteragram-db` → Console, run the SQL in `migrations/0001_api_schema.sql`. It only creates new tables and indexes; it does not drop the tables created earlier.
5. In Worker Settings → Variables and Secrets, create `ADMIN_TOKEN` as a Secret. Generate a long random value privately; never send it in chat or commit it to GitHub.
6. Deploy again if Cloudflare asks you to apply changed settings.

## Read-only compatibility endpoints

- `GET /api/v1/profiles`
- `GET /api/v1/profiles/updates?since=<ISO-8601>`
- `GET /api/v1/profiles/{telegramId}`
- `GET /api/v1/profiles/{telegramId}/now-playing`
- `GET /api/v1/boosty-subscribers`

The admin profile update endpoint is `PUT /api/v1/admin/profiles/{telegramId}` and requires the secret header. It is not intended to be called directly from an APK.

## Current limitations

This foundation does not yet import Boosty subscriber data, populate track details, connect a Telegram admin bot, or change the Android app's API base URL. Those steps must be completed and tested separately. The current public read endpoints return empty lists / 404 for records that have not been added yet.
