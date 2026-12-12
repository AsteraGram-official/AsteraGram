# AsteraGram — Telegram-бот бейджей

Отдельный Cloudflare Worker `asteragram-bot`. Основной API Worker `api` не изменяется:
бот работает напрямую с той же D1 `asteragram-db` и делает те же записи, что и маршруты
`POST/DELETE /api/v1/admin/users/{id}/badges/{badgeId}`.

Весь код — один файл `worker.js` (вставляется целиком в редактор Cloudflare).

## Что нужно в Cloudflare

| Что | Значение |
|---|---|
| Привязка D1 | имя переменной `DB` → база `asteragram-db` |
| Секрет `TELEGRAM_BOT_TOKEN` | токен бота от BotFather |
| Секрет `TELEGRAM_WEBHOOK_SECRET` | случайная строка от 32 символов: `A-Z a-z 0-9 _ -` |

`ADMIN_TOKEN` боту не нужен. Таблица `bot_sessions` уже создана в D1; бот не создаёт и не удаляет таблицы.

## Маршруты

- `GET /` — проверка: подключена ли D1 и заданы ли секреты (значения не показываются).
- `GET /setup` — регистрирует webhook бота на этот Worker и меню команд. Можно просто открыть в браузере.
- `POST /telegram/webhook` — апдейты Telegram, проверяются заголовком `X-Telegram-Bot-Api-Secret-Token`.

## Команды (только для `telegram_id` из таблицы `admins`, только в личных сообщениях)

- `/start`, `/menu` — меню с кнопками
- `/give ID` — выдать бейдж (показывает только ещё не выданные)
- `/revoke ID` — снять бейдж (показывает только выданные)
- `/user ID` — бейджи пользователя
- `/badges` — каталог
- `/cancel` — отмена

Пользователь должен быть в таблице `users` (появляется после первого запуска AsteraGram).
При выдаче в `profiles.badge_document_id` ставится выданный бейдж; при снятии — последний из оставшихся или `NULL`.

## Установка через панель Cloudflare (с телефона)

1. Workers & Pages → Create → Worker → имя `asteragram-bot` → Deploy.
2. Edit code → заменить весь текст на `worker.js` → Deploy.
3. Settings → Bindings → Add → D1 database: `DB` → `asteragram-db`.
4. Settings → Variables and Secrets: добавить два Secret (см. таблицу).
5. Открыть `https://asteragram-bot.<поддомен>.workers.dev/` — все поля `true`.
6. Открыть `https://asteragram-bot.<поддомен>.workers.dev/setup` — ответ `{"ok":true, ...}`.
7. Написать боту `/start`.

Если раньше webhook был зарегистрирован на `api` Worker, `/setup` перенастроит его на `asteragram-bot`.

## Проверка

Код проверен локально на копии схемы D1: выдача/снятие, обновление `profiles`, отказ не-админам,
отказ запросам без секрета, `/cancel`, неизвестный пользователь, некорректные данные.
