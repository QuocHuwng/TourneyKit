-- =============================================================================
-- TourneyKit - Flyway V5: Seed 7 Initial Sports, Field Templates & Safe Backfill
-- Compatible with MySQL 8.0 and H2 (MODE=MySQL). Idempotent on empty or V1-V3 DB.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. SEED 7 INITIAL SPORTS
-- -----------------------------------------------------------------------------
INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'FOOTBALL', 'Bóng đá', '["TEAM"]', FALSE, TRUE, 1, 99,
       '[{"eventCode":"OPEN_TEAM","name":"Đội bóng đá","participationType":"TEAM","genderRule":"ANY","minParticipants":5,"maxParticipants":20}]',
       '{"requireContactForTeamMembers":false}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'FOOTBALL');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'BASKETBALL', 'Bóng rổ', '["TEAM"]', FALSE, TRUE, 0, 99,
       '[{"eventCode":"OPEN_TEAM","name":"Đội bóng rổ","participationType":"TEAM","genderRule":"ANY","minParticipants":3,"maxParticipants":15}]',
       '{"requireContactForTeamMembers":false}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'BASKETBALL');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'VOLLEYBALL', 'Bóng chuyền', '["TEAM"]', FALSE, TRUE, 1, 99,
       '[{"eventCode":"OPEN_TEAM","name":"Đội bóng chuyền","participationType":"TEAM","genderRule":"ANY","minParticipants":6,"maxParticipants":14}]',
       '{"requireContactForTeamMembers":false}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'VOLLEYBALL');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'BADMINTON', 'Cầu lông', '["INDIVIDUAL","PAIR"]', TRUE, FALSE, NULL, NULL,
       '[{"eventCode":"MS","name":"Đơn nam","participationType":"INDIVIDUAL","genderRule":"MALE_ONLY","minParticipants":1,"maxParticipants":1},{"eventCode":"WS","name":"Đơn nữ","participationType":"INDIVIDUAL","genderRule":"FEMALE_ONLY","minParticipants":1,"maxParticipants":1},{"eventCode":"MD","name":"Đôi nam","participationType":"PAIR","genderRule":"MALE_ONLY","minParticipants":2,"maxParticipants":2},{"eventCode":"WD","name":"Đôi nữ","participationType":"PAIR","genderRule":"FEMALE_ONLY","minParticipants":2,"maxParticipants":2},{"eventCode":"XD","name":"Đôi nam nữ","participationType":"PAIR","genderRule":"MIXED","minParticipants":2,"maxParticipants":2}]',
       '{"maxEventsPerAthleteDefault":3,"requireContactIdentity":true}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'BADMINTON');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'PICKLEBALL', 'Pickleball', '["INDIVIDUAL","PAIR"]', TRUE, FALSE, NULL, NULL,
       '[{"eventCode":"SINGLES","name":"Đơn","participationType":"INDIVIDUAL","genderRule":"ANY","minParticipants":1,"maxParticipants":1},{"eventCode":"MD","name":"Đôi nam","participationType":"PAIR","genderRule":"MALE_ONLY","minParticipants":2,"maxParticipants":2},{"eventCode":"WD","name":"Đôi nữ","participationType":"PAIR","genderRule":"FEMALE_ONLY","minParticipants":2,"maxParticipants":2},{"eventCode":"XD","name":"Đôi nam nữ","participationType":"PAIR","genderRule":"MIXED","minParticipants":2,"maxParticipants":2}]',
       '{"maxEventsPerAthleteDefault":3,"requireContactIdentity":true}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'PICKLEBALL');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'ESPORTS', 'eSports', '["TEAM","INDIVIDUAL"]', FALSE, FALSE, NULL, NULL,
       '[{"eventCode":"MAIN_TEAM","name":"Đội tuyển eSports","participationType":"TEAM","genderRule":"ANY","minParticipants":5,"maxParticipants":7}]',
       '{"requireContactForTeamMembers":false}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'ESPORTS');

INSERT INTO sports (
    code, name, supported_participation_types_json, allow_multi_event_default,
    uses_jersey_number, jersey_min, jersey_max, default_events_json, rules_json, active
)
SELECT 'RUNNING', 'Chạy bộ', '["INDIVIDUAL"]', FALSE, FALSE, NULL, NULL,
       '[{"eventCode":"5KM","name":"Cự ly 5KM","participationType":"INDIVIDUAL","genderRule":"ANY","minParticipants":1,"maxParticipants":1},{"eventCode":"10KM","name":"Cự ly 10KM","participationType":"INDIVIDUAL","genderRule":"ANY","minParticipants":1,"maxParticipants":1},{"eventCode":"21KM","name":"Bán Marathon 21KM","participationType":"INDIVIDUAL","genderRule":"ANY","minParticipants":1,"maxParticipants":1},{"eventCode":"42KM","name":"Full Marathon 42KM","participationType":"INDIVIDUAL","genderRule":"ANY","minParticipants":1,"maxParticipants":1}]',
       '{"maxEventsPerAthleteDefault":1,"requireContactIdentity":true}', TRUE
FROM (SELECT 1) AS tmp
WHERE NOT EXISTS (SELECT 1 FROM sports WHERE code = 'RUNNING');

-- -----------------------------------------------------------------------------
-- 2. SEED SPORT FIELD TEMPLATES (4 scopes: ATHLETE_PROFILE, PARTICIPANT, TEAM, ENTRY)
-- -----------------------------------------------------------------------------

-- FOOTBALL
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'TEAM', 'home_kit_color', 'Màu áo sân nhà', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":50}', 10
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'TEAM' AND t.field_key = 'home_kit_color');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'jersey_number', 'Số áo', 'NUMBER', TRUE, 'TEAM', NULL, '{"min":1,"max":99}', 10
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'jersey_number');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'position', 'Vị trí thi đấu', 'SELECT', TRUE, 'NONE', '["Thủ môn","Hậu vệ","Tiền vệ","Tiền đạo"]', NULL, 20
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'position');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'preferred_foot', 'Chân thuận', 'RADIO', FALSE, 'NONE', '["Chân phải","Chân trái","Hai chân"]', NULL, 10
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'preferred_foot');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'height_cm', 'Chiều cao (cm)', 'NUMBER', FALSE, 'NONE', NULL, '{"min":100,"max":250}', 20
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'height_cm');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'weight_kg', 'Cân nặng (kg)', 'NUMBER', FALSE, 'NONE', NULL, '{"min":30,"max":180}', 30
FROM sports s WHERE s.code = 'FOOTBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'weight_kg');

-- BASKETBALL
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'TEAM', 'home_kit_color', 'Màu áo thi đấu', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":50}', 10
FROM sports s WHERE s.code = 'BASKETBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'TEAM' AND t.field_key = 'home_kit_color');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'jersey_number', 'Số áo', 'NUMBER', TRUE, 'TEAM', NULL, '{"min":0,"max":99}', 10
FROM sports s WHERE s.code = 'BASKETBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'jersey_number');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'position', 'Vị trí thi đấu', 'SELECT', TRUE, 'NONE', '["PG","SG","SF","PF","C"]', NULL, 20
FROM sports s WHERE s.code = 'BASKETBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'position');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'height_cm', 'Chiều cao (cm)', 'NUMBER', FALSE, 'NONE', NULL, '{"min":120,"max":250}', 10
FROM sports s WHERE s.code = 'BASKETBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'height_cm');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'weight_kg', 'Cân nặng (kg)', 'NUMBER', FALSE, 'NONE', NULL, '{"min":35,"max":180}', 20
FROM sports s WHERE s.code = 'BASKETBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'weight_kg');

-- VOLLEYBALL
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'TEAM', 'home_kit_color', 'Màu áo thi đấu', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":50}', 10
FROM sports s WHERE s.code = 'VOLLEYBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'TEAM' AND t.field_key = 'home_kit_color');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'jersey_number', 'Số áo', 'NUMBER', TRUE, 'TEAM', NULL, '{"min":1,"max":99}', 10
FROM sports s WHERE s.code = 'VOLLEYBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'jersey_number');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'position', 'Vị trí thi đấu', 'SELECT', TRUE, 'NONE', '["Chuyền hai","Chủ công","Phụ công","Đối chuyền","Libero"]', NULL, 20
FROM sports s WHERE s.code = 'VOLLEYBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'position');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'height_cm', 'Chiều cao (cm)', 'NUMBER', FALSE, 'NONE', NULL, '{"min":120,"max":250}', 10
FROM sports s WHERE s.code = 'VOLLEYBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'height_cm');

-- BADMINTON
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'dominant_hand', 'Tay thuận', 'RADIO', TRUE, 'NONE', '["Tay phải","Tay trái"]', NULL, 10
FROM sports s WHERE s.code = 'BADMINTON'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'dominant_hand');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'skill_level', 'Trình độ', 'SELECT', TRUE, 'NONE', '["Phong trào","Khá","Bán chuyên","Chuyên nghiệp"]', NULL, 20
FROM sports s WHERE s.code = 'BADMINTON'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'skill_level');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'club_name', 'Câu lạc bộ / Đơn vị', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":120}', 30
FROM sports s WHERE s.code = 'BADMINTON'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'club_name');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ENTRY', 'seed_note', 'Ghi chú xếp hạt giống', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":200}', 10
FROM sports s WHERE s.code = 'BADMINTON'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ENTRY' AND t.field_key = 'seed_note');

-- PICKLEBALL
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'dominant_hand', 'Tay thuận', 'RADIO', TRUE, 'NONE', '["Tay phải","Tay trái"]', NULL, 10
FROM sports s WHERE s.code = 'PICKLEBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'dominant_hand');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'skill_level', 'Trình độ (DUPR / Hạng)', 'SELECT', TRUE, 'NONE', '["2.5","3.0","3.5","4.0","4.5+"]', NULL, 20
FROM sports s WHERE s.code = 'PICKLEBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'skill_level');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'club_name', 'Câu lạc bộ', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":120}', 30
FROM sports s WHERE s.code = 'PICKLEBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'club_name');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ENTRY', 'seed_note', 'Ghi chú xếp hạng', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":200}', 10
FROM sports s WHERE s.code = 'PICKLEBALL'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ENTRY' AND t.field_key = 'seed_note');

-- ESPORTS
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'TEAM', 'team_tag', 'Tag đội (viết tắt)', 'TEXT', TRUE, 'TOURNAMENT', NULL, '{"maxLength":12}', 10
FROM sports s WHERE s.code = 'ESPORTS'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'TEAM' AND t.field_key = 'team_tag');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'ign', 'Tên ingame (IGN)', 'TEXT', TRUE, 'TOURNAMENT', NULL, '{"maxLength":60}', 10
FROM sports s WHERE s.code = 'ESPORTS'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'ign');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'game_uid', 'ID Game / Riot ID', 'TEXT', TRUE, 'TOURNAMENT', NULL, '{"maxLength":80}', 20
FROM sports s WHERE s.code = 'ESPORTS'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'game_uid');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'server_region', 'Máy chủ', 'SELECT', FALSE, 'NONE', '["VN","SEA","KR","JP","NA","EU"]', NULL, 30
FROM sports s WHERE s.code = 'ESPORTS'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'server_region');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'PARTICIPANT', 'in_game_role', 'Vai trò thi đấu', 'TEXT', TRUE, 'NONE', NULL, '{"maxLength":50}', 40
FROM sports s WHERE s.code = 'ESPORTS'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'PARTICIPANT' AND t.field_key = 'in_game_role');

-- RUNNING
INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'age_group', 'Nhóm tuổi', 'SELECT', TRUE, 'NONE', '["Dưới 18","18-29","30-39","40-49","50+"]', NULL, 10
FROM sports s WHERE s.code = 'RUNNING'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'age_group');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'personal_best', 'Thành tích cá nhân tốt nhất (PB)', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":40}', 20
FROM sports s WHERE s.code = 'RUNNING'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'personal_best');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'tshirt_size', 'Size áo giải chạy', 'SELECT', TRUE, 'NONE', '["XS","S","M","L","XL","XXL"]', NULL, 30
FROM sports s WHERE s.code = 'RUNNING'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'tshirt_size');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ATHLETE_PROFILE', 'emergency_contact', 'Liên hệ khẩn cấp', 'TEXT', TRUE, 'NONE', NULL, '{"maxLength":120}', 40
FROM sports s WHERE s.code = 'RUNNING'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ATHLETE_PROFILE' AND t.field_key = 'emergency_contact');

INSERT INTO sport_field_templates (sport_id, scope, field_key, label, data_type, is_required, unique_scope, options_json, validation_rules_json, display_order)
SELECT s.id, 'ENTRY', 'estimated_finish_time', 'Thời gian dự kiến hoàn thành', 'TEXT', FALSE, 'NONE', NULL, '{"maxLength":30}', 10
FROM sports s WHERE s.code = 'RUNNING'
  AND NOT EXISTS (SELECT 1 FROM sport_field_templates t WHERE t.sport_id = s.id AND t.scope = 'ENTRY' AND t.field_key = 'estimated_finish_time');

-- -----------------------------------------------------------------------------
-- 3. SAFE BACKFILL FOR PRE-EXISTING V1-V3 DATA (No-op on empty DB)
-- -----------------------------------------------------------------------------

-- 3a. Map known legacy tournaments.sport text -> sports.id (unknown sports stay NULL!)
UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'FOOTBALL')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('bóng đá', 'bong da', 'football', 'soccer');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'BASKETBALL')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('bóng rổ', 'bong ro', 'basketball');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'VOLLEYBALL')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('bóng chuyền', 'bong chuyen', 'volleyball');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'BADMINTON')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('cầu lông', 'cau long', 'badminton');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'PICKLEBALL')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('pickleball');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'ESPORTS')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('esports', 'esport', 'e-sports');

UPDATE tournaments
SET sport_id = (SELECT id FROM sports WHERE code = 'RUNNING')
WHERE sport_id IS NULL
  AND LOWER(TRIM(sport)) IN ('chạy bộ', 'chay bo', 'running');

-- 3b. Sync allow_multi_event_registration from mapped sport default
UPDATE tournaments t
SET allow_multi_event_registration = (
    SELECT s.allow_multi_event_default FROM sports s WHERE s.id = t.sport_id
)
WHERE t.sport_id IS NOT NULL;

-- 3c. Create 1 default event for every pre-existing tournament that has no events yet
INSERT INTO tournament_events (
    tournament_id, event_code, name, participation_type, gender_rule,
    min_participants, max_participants, display_order, active
)
SELECT
    t.id,
    'DEFAULT',
    CONCAT('Nội dung chính - ', t.sport),
    CASE
        WHEN s.code = 'RUNNING' THEN 'INDIVIDUAL'
        ELSE 'TEAM'
    END,
    'ANY',
    1,
    CASE
        WHEN s.code = 'RUNNING' THEN 1
        ELSE 20
    END,
    1,
    TRUE
FROM tournaments t
LEFT JOIN sports s ON s.id = t.sport_id
WHERE NOT EXISTS (
    SELECT 1 FROM tournament_events te WHERE te.tournament_id = t.id
);

-- 3d. Clone default field templates into tournament_registration_fields for mapped legacy tournaments
INSERT INTO tournament_registration_fields (
    tournament_id, source_template_id, scope, field_key, label, data_type,
    is_required, is_enabled, is_system_locked, unique_scope,
    options_json, validation_rules_json, display_order, is_archived
)
SELECT
    t.id,
    sft.id,
    sft.scope,
    sft.field_key,
    sft.label,
    sft.data_type,
    sft.is_required,
    TRUE,
    FALSE,
    sft.unique_scope,
    sft.options_json,
    sft.validation_rules_json,
    sft.display_order,
    FALSE
FROM tournaments t
JOIN sport_field_templates sft ON sft.sport_id = t.sport_id AND sft.active = TRUE
WHERE t.sport_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM tournament_registration_fields trf
      WHERE trf.tournament_id = t.id
        AND trf.scope = sft.scope
        AND trf.field_key = sft.field_key
  );

-- 3e. Backfill legacy teams.event_id to their tournament's DEFAULT event
UPDATE teams tm
SET event_id = (
    SELECT te.id
    FROM tournament_events te
    WHERE te.tournament_id = tm.tournament_id
      AND te.event_code = 'DEFAULT'
)
WHERE tm.event_id IS NULL
  AND EXISTS (
      SELECT 1
      FROM tournament_events te
      WHERE te.tournament_id = tm.tournament_id
        AND te.event_code = 'DEFAULT'
  );
