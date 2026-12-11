-- Additive schema for the AsteraGram API.
-- Existing tables (users, badges, user_badges, subscriptions, news, app_settings, admins)
-- are intentionally preserved.

CREATE TABLE IF NOT EXISTS profiles (
  id INTEGER PRIMARY KEY,
  type TEXT NOT NULL DEFAULT 'USER' CHECK (type IN ('USER', 'CHAT')),
  status TEXT NOT NULL DEFAULT 'DEFAULT' CHECK (status IN ('DEFAULT', 'DEVELOPER', 'SUPPORTER')),
  badge_document_id INTEGER,
  badge_text TEXT,
  now_playing_service_type TEXT CHECK (
    now_playing_service_type IS NULL OR now_playing_service_type IN ('NONE', 'LAST_FM', 'STATS_FM')
  ),
  now_playing_username TEXT,
  deleted INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
  can_change_badge INTEGER NOT NULL DEFAULT 0 CHECK (can_change_badge IN (0, 1)),
  number INTEGER,
  updated_at INTEGER NOT NULL DEFAULT (unixepoch())
);

CREATE INDEX IF NOT EXISTS idx_profiles_updated_at ON profiles(updated_at);
CREATE INDEX IF NOT EXISTS idx_profiles_status ON profiles(status);

CREATE TABLE IF NOT EXISTS now_playing_tracks (
  profile_id INTEGER PRIMARY KEY,
  track_name TEXT NOT NULL,
  artists_json TEXT,
  album_name TEXT,
  cover_url TEXT,
  preview_url TEXT,
  song_url TEXT,
  is_playing INTEGER NOT NULL DEFAULT 0 CHECK (is_playing IN (0, 1)),
  device_name TEXT,
  platform TEXT,
  duration INTEGER,
  updated_at INTEGER NOT NULL DEFAULT (unixepoch())
);

CREATE TABLE IF NOT EXISTS boosty_subscribers (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  total_amount_rub REAL NOT NULL DEFAULT 0,
  total_amount_usd REAL NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL DEFAULT (unixepoch())
);
