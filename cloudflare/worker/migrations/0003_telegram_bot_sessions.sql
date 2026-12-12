-- Temporary conversation state for the Telegram badge admin bot.
CREATE TABLE IF NOT EXISTS bot_sessions (
  admin_id TEXT PRIMARY KEY,
  action TEXT NOT NULL CHECK (action IN ('issue', 'revoke')),
  updated_at INTEGER NOT NULL DEFAULT (unixepoch())
);
