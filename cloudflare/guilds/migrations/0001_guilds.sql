-- Additive migration: existing badge and profile tables are untouched.
CREATE TABLE IF NOT EXISTS guilds (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  tag TEXT NOT NULL UNIQUE COLLATE NOCASE,
  description TEXT NOT NULL DEFAULT '',
  access TEXT NOT NULL CHECK (access IN ('open','request','invite')),
  emblem INTEGER NOT NULL CHECK (emblem BETWEEN 0 AND 9),
  group_username TEXT,
  announcement TEXT,
  rules TEXT,
  created_at INTEGER NOT NULL DEFAULT (unixepoch())
);
CREATE TABLE IF NOT EXISTS guild_members (
  telegram_id TEXT PRIMARY KEY,
  guild_id TEXT NOT NULL REFERENCES guilds(id) ON DELETE CASCADE,
  role TEXT NOT NULL CHECK (role IN ('moderator','member')),
  show_on_profile INTEGER NOT NULL DEFAULT 1 CHECK (show_on_profile IN (0,1)),
  joined_at INTEGER NOT NULL DEFAULT (unixepoch())
);
CREATE INDEX IF NOT EXISTS guild_members_by_guild ON guild_members(guild_id,joined_at);
CREATE TABLE IF NOT EXISTS guild_requests (
  guild_id TEXT NOT NULL REFERENCES guilds(id) ON DELETE CASCADE,
  telegram_id TEXT NOT NULL,
  created_at INTEGER NOT NULL DEFAULT (unixepoch()),
  PRIMARY KEY (guild_id,telegram_id)
);
CREATE TABLE IF NOT EXISTS guild_invites (
  code TEXT PRIMARY KEY,
  guild_id TEXT NOT NULL REFERENCES guilds(id) ON DELETE CASCADE,
  created_at INTEGER NOT NULL DEFAULT (unixepoch()),
  expires_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS guild_invites_by_guild ON guild_invites(guild_id);
CREATE TABLE IF NOT EXISTS guild_reports (
  guild_id TEXT NOT NULL REFERENCES guilds(id) ON DELETE CASCADE,
  reporter_id TEXT NOT NULL,
  reason TEXT NOT NULL,
  created_at INTEGER NOT NULL DEFAULT (unixepoch()),
  PRIMARY KEY (guild_id,reporter_id)
);
CREATE TABLE IF NOT EXISTS guild_sessions (
  token_hash TEXT PRIMARY KEY,
  challenge_hash TEXT NOT NULL UNIQUE,
  telegram_id TEXT NOT NULL,
  origin_hash TEXT,
  state TEXT NOT NULL CHECK (state IN ('pending','active')),
  created_at INTEGER NOT NULL DEFAULT (unixepoch()),
  expires_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS guild_sessions_by_expiry ON guild_sessions(expires_at);
CREATE INDEX IF NOT EXISTS guild_sessions_by_origin ON guild_sessions(origin_hash,created_at);
