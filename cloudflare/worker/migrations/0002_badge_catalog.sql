-- AsteraGram custom emoji badge catalog.
-- Run once against the existing asteragram-db D1 database.

ALTER TABLE badges ADD COLUMN document_id TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS idx_badges_document_id
  ON badges(document_id);

INSERT OR IGNORE INTO badges (badge_id, name, description, icon_url, document_id) VALUES
  ('tester', 'Тестер', 'Участник тестирования AsteraGram', NULL, '5253648561047910389'),
  ('moderator', 'Модератор', 'Модератор AsteraGram', NULL, '5255911776884664742'),
  ('technical_support', 'Техническая поддержка', 'Команда технической поддержки AsteraGram', NULL, '5253746061100492865'),
  ('supporter', 'Поддержка проекта', 'Поддержал разработку AsteraGram', NULL, '5253879175021898470'),
  ('official', 'Официальный источник', 'Официальный источник AsteraGram', NULL, '5255861147810181680'),
  ('developer', 'Разработчик', 'Разработчик AsteraGram', NULL, '5254000177135534807');
