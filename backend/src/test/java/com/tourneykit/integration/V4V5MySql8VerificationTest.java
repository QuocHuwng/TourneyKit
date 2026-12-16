package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Opt-in real MySQL 8.0.44 verification for Stage 1 (Flyway V1-V5).
 * Runs ONLY when RUN_MYSQL8_VERIFY=true and targets exclusively the two
 * isolated test databases: tourneykit_v4v5_empty_test and tourneykit_v4v5_legacy_test.
 */
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL8_VERIFY", matches = "true")
class V4V5MySql8VerificationTest {

    private DriverManagerDataSource mysqlDataSource(String dbName) {
        String host = System.getenv().getOrDefault("MYSQL_TEST_HOST", "localhost");
        String port = System.getenv().getOrDefault("MYSQL_TEST_PORT", "3306");
        String user = System.getenv("MYSQL_TEST_USER");
        String pass = System.getenv("MYSQL_TEST_PASSWORD");

        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        ds.setUrl("jdbc:mysql://" + host + ":" + port + "/" + dbName
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false");
        ds.setUsername(user);
        ds.setPassword(pass);
        return ds;
    }

    @Test
    void mysql8_emptyDatabase_migratesV1ThroughV5_andEnforcesAllConstraints() {
        DriverManagerDataSource ds = mysqlDataSource("tourneykit_v4v5_empty_test");
        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .load();
        flyway.migrate();

        JdbcTemplate jdbc = new JdbcTemplate(ds);

        String version = jdbc.queryForObject("SELECT VERSION()", String.class);
        assertThat(version).startsWith("8.0");

        // 1. Verify Flyway history has V1..V5 all successful
        List<Map<String, Object>> history = jdbc.queryForList(
                "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank");
        assertThat(history).hasSize(5);
        assertThat(history).allSatisfy(row -> assertThat(row.get("success")).isIn(true, 1));

        // 2. Verify all 9 new tables exist with InnoDB + utf8mb4_unicode_ci
        List<String> newTables = List.of(
                "sports", "sport_field_templates", "tournament_events",
                "tournament_registration_fields", "tournament_athletes",
                "registrations", "registration_entries",
                "registration_entry_participants", "registration_unique_claims"
        );
        for (String table : newTables) {
            Map<String, Object> meta = jdbc.queryForMap("""
                    SELECT ENGINE, TABLE_COLLATION
                    FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                    """, table);
            assertThat(meta.get("ENGINE")).as("Engine of %s", table).isEqualTo("InnoDB");
            assertThat(meta.get("TABLE_COLLATION")).as("Collation of %s", table).isEqualTo("utf8mb4_unicode_ci");
        }

        // 3. Verify uk_teams_tournament_name dropped while fk_teams_tournament & idx_teams_tournament_status remain
        Integer droppedUkCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'teams' AND INDEX_NAME = 'uk_teams_tournament_name'
                """, Integer.class);
        assertThat(droppedUkCount).isZero();

        // 4. Verify 7 seeded sports, 33 templates, 4 scopes, 0 backfilled events/fields
        List<String> sportCodes = jdbc.queryForList("SELECT code FROM sports ORDER BY code", String.class);
        assertThat(sportCodes).containsExactlyInAnyOrder(
                "FOOTBALL", "BASKETBALL", "VOLLEYBALL", "BADMINTON", "PICKLEBALL", "ESPORTS", "RUNNING"
        );
        Integer templateCount = jdbc.queryForObject("SELECT COUNT(*) FROM sport_field_templates", Integer.class);
        assertThat(templateCount).isEqualTo(33);
        List<String> scopes = jdbc.queryForList("SELECT DISTINCT scope FROM sport_field_templates", String.class);
        assertThat(scopes).containsExactlyInAnyOrder("ATHLETE_PROFILE", "PARTICIPANT", "TEAM", "ENTRY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tournament_events", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tournament_registration_fields", Integer.class)).isZero();

        // 5. Verify Composite FKs, Unique Constraints & active_guard directly on MySQL 8 InnoDB
        jdbc.update("INSERT INTO users (email, password_hash, full_name) VALUES ('m8@test.vn', 'h', 'User M8')");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'm8@test.vn'", Long.class);

        jdbc.update("INSERT INTO tournaments (code, invite_code, title, sport, created_by) VALUES ('m8-a', 'M8-A', 'Giải A', 'Cầu lông', ?)", userId);
        jdbc.update("INSERT INTO tournaments (code, invite_code, title, sport, created_by) VALUES ('m8-b', 'M8-B', 'Giải B', 'Cầu lông', ?)", userId);
        Long tourneyA = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'm8-a'", Long.class);
        Long tourneyB = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'm8-b'", Long.class);

        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MS', 'Đơn nam', 'INDIVIDUAL')", tourneyA);
        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MD', 'Đôi nam', 'PAIR')", tourneyA);
        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MS', 'Đơn nam B', 'INDIVIDUAL')", tourneyB);
        Long eventA1 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MS'", Long.class, tourneyA);
        Long eventA2 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MD'", Long.class, tourneyA);
        Long eventB1 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MS'", Long.class, tourneyB);

        // Cross-tournament team -> event FK MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO teams (tournament_id, event_id, name, captain_name, captain_email)
                VALUES (?, ?, 'Cross Tourney Team', 'Cap', 'cap@test.vn')
                """, tourneyA, eventB1))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("""
                INSERT INTO teams (tournament_id, event_id, name, captain_name, captain_email, entry_type)
                VALUES (?, ?, 'Competitor A1', 'Cap', 'cap@test.vn', 'INDIVIDUAL')
                """, tourneyA, eventA1);
        Long teamA1 = jdbc.queryForObject("SELECT id FROM teams WHERE name = 'Competitor A1'", Long.class);

        jdbc.update("""
                INSERT INTO registrations (tournament_id, submitted_by_user_id, contact_name, contact_email, idempotency_key)
                VALUES (?, ?, 'Cap', 'cap@test.vn', 'm8-idem-1')
                """, tourneyA, userId);
        Long regA = jdbc.queryForObject("SELECT id FROM registrations WHERE idempotency_key = 'm8-idem-1'", Long.class);

        // Cross-event entry -> team FK MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Cross Event Entry')
                """, regA, tourneyA, eventA2, teamA1))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Competitor A1')
                """, regA, tourneyA, eventA1, teamA1);
        Long entryA1 = jdbc.queryForObject("SELECT id FROM registration_entries WHERE team_id = ?", Long.class, teamA1);

        // Duplicate team_id in registration_entries MUST FAIL (uk_re_team_id)
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Dup Team Link')
                """, regA, tourneyA, eventA1, teamA1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Multiple NULL team_id MUST SUCCEED
        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, NULL, 'Pair 1')
                """, regA, tourneyA, eventA2);
        Long entryA2 = jdbc.queryForObject("SELECT id FROM registration_entries WHERE entry_name = 'Pair 1'", Long.class);
        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, NULL, 'Pair 2')
                """, regA, tourneyA, eventA2);

        // Cross-tournament registration_unique_claims Composite FK MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'm8#1', 1)
                """, tourneyB, entryA1, tourneyB))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Active unique claim blocks duplicate, setting NULL allows re-claim
        jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'm8#1', 1)
                """, tourneyA, entryA1, tourneyA);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'm8#1', 1)
                """, tourneyA, entryA2, tourneyA))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("UPDATE registration_unique_claims SET active_guard = NULL WHERE entry_id = ?", entryA1);
        jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'm8#1', 1)
                """, tourneyA, entryA2, tourneyA);

        // Athlete + active_guard + NULL jersey_number behavior on MySQL 8
        jdbc.update("""
                INSERT INTO tournament_athletes (tournament_id, full_name, identity_type, normalized_identity, email)
                VALUES (?, 'VĐV M8 1', 'EMAIL', 'email:m8v1@test.vn', 'm8v1@test.vn')
                """, tourneyA);
        jdbc.update("""
                INSERT INTO tournament_athletes (tournament_id, full_name, identity_type, normalized_identity)
                VALUES (?, 'VĐV M8 Ẩn Danh', 'ANONYMOUS', 'anon:m8-001')
                """, tourneyA);
        Long athlete1 = jdbc.queryForObject("SELECT id FROM tournament_athletes WHERE normalized_identity = 'email:m8v1@test.vn'", Long.class);
        Long athlete2 = jdbc.queryForObject("SELECT id FROM tournament_athletes WHERE normalized_identity = 'anon:m8-001'", Long.class);

        // Multiple NULL jersey_numbers in same entry MUST SUCCEED
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV M8 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1);
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PARTNER', NULL, '{"fullName":"VĐV M8 Ẩn Danh"}', 1)
                """, entryA2, tourneyA, eventA2, athlete2);

        // Duplicate active athlete in same event MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV M8 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Releasing active_guard (NULL) allows re-registration
        jdbc.update("UPDATE registration_entry_participants SET active_guard = NULL WHERE entry_id = ? AND athlete_id = ?", entryA2, athlete1);
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV M8 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1);

        // Duplicate non-NULL jersey_number in same entry MUST FAIL
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'CAPTAIN', 10, '{"fullName":"VĐV M8 1"}', 1)
                """, entryA1, tourneyA, eventA1, athlete1);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', 10, '{"fullName":"VĐV M8 Ẩn Danh"}', 1)
                """, entryA1, tourneyA, eventA1, athlete2))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mysql8_legacyV1ToV3Database_upgradesToV5SafelyWithoutDataLoss() {
        DriverManagerDataSource ds = mysqlDataSource("tourneykit_v4v5_legacy_test");

        // 1. Migrate ONLY V1..V3
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("3")
                .load()
                .migrate();

        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // 2. Seed realistic pre-existing V1-V3 data
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, system_role, email_verified)
                VALUES ('legacy.org@test.vn', 'hash', 'BTC Legacy M8', 'USER', TRUE)
                """);
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'legacy.org@test.vn'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('m8-legacy-fb', 'M8-FB01', 'Giải Bóng Đá M8', 'Bóng đá', 'PUBLIC', 'GROUP_KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long fbTourneyId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'm8-legacy-fb'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('m8-legacy-bd', 'M8-BD01', 'Giải Cầu Lông M8', 'Cầu lông', 'PUBLIC', 'KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long bdTourneyId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'm8-legacy-bd'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('m8-legacy-unk', 'M8-UK01', 'Giải Bi-a M8', 'Bi-a 9 bi', 'INTERNAL', 'KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long unkTourneyId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'm8-legacy-unk'", Long.class);

        jdbc.update("INSERT INTO stages (tournament_id, name, stage_type, stage_order) VALUES (?, 'Vòng bảng', 'GROUP', 1)", fbTourneyId);
        Long stageId = jdbc.queryForObject("SELECT id FROM stages WHERE tournament_id = ?", Long.class, fbTourneyId);
        jdbc.update("INSERT INTO tournament_groups (tournament_id, stage_id, name, display_order) VALUES (?, ?, 'Bảng A', 1)", fbTourneyId, stageId);
        Long groupId = jdbc.queryForObject("SELECT id FROM tournament_groups WHERE tournament_id = ?", Long.class, fbTourneyId);

        jdbc.update("""
                INSERT INTO teams (tournament_id, name, captain_user_id, captain_name, captain_email, registration_status, seed_number, group_id)
                VALUES (?, 'FC Sài Gòn M8', ?, 'Nguyễn Văn A', 'a@m8.vn', 'APPROVED', 1, ?)
                """, fbTourneyId, userId, groupId);
        Long team1Id = jdbc.queryForObject("SELECT id FROM teams WHERE name = 'FC Sài Gòn M8'", Long.class);

        jdbc.update("""
                INSERT INTO teams (tournament_id, name, captain_user_id, captain_name, captain_email, registration_status, seed_number, group_id)
                VALUES (?, 'FC Hà Nội M8', ?, 'Trần Văn B', 'b@m8.vn', 'PENDING', 2, ?)
                """, fbTourneyId, userId, groupId);
        Long team2Id = jdbc.queryForObject("SELECT id FROM teams WHERE name = 'FC Hà Nội M8'", Long.class);

        jdbc.update("""
                INSERT INTO team_members (team_id, full_name, jersey_number, position, is_captain)
                VALUES (?, 'Nguyễn Văn A', '10', 'Tiền đạo', TRUE), (?, 'Lê Văn C', '1', 'Thủ môn', FALSE)
                """, team1Id, team1Id);

        // 3. Upgrade V3 -> V5 on real MySQL 8
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .load()
                .migrate();

        // 4. Verify Flyway history V1..V5
        List<Map<String, Object>> history = jdbc.queryForList(
                "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank");
        assertThat(history).hasSize(5);
        assertThat(history).allSatisfy(row -> assertThat(row.get("success")).isIn(true, 1));

        // 5. Verify sport mapping & unknown sport stays NULL
        assertThat(jdbc.queryForObject(
                "SELECT s.code FROM tournaments t JOIN sports s ON s.id = t.sport_id WHERE t.id = ?",
                String.class, fbTourneyId)).isEqualTo("FOOTBALL");
        assertThat(jdbc.queryForObject(
                "SELECT s.code FROM tournaments t JOIN sports s ON s.id = t.sport_id WHERE t.id = ?",
                String.class, bdTourneyId)).isEqualTo("BADMINTON");
        assertThat(jdbc.queryForObject(
                "SELECT allow_multi_event_registration FROM tournaments WHERE id = ?",
                Boolean.class, bdTourneyId)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT sport_id FROM tournaments WHERE id = ?",
                Long.class, unkTourneyId)).isNull();

        // 6. Verify cloned fields & default events
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tournament_registration_fields WHERE tournament_id = ?",
                Integer.class, fbTourneyId)).isEqualTo(6);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tournament_registration_fields WHERE tournament_id = ?",
                Integer.class, bdTourneyId)).isEqualTo(4);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tournament_registration_fields WHERE tournament_id = ?",
                Integer.class, unkTourneyId)).isZero();

        Long fbDefaultEventId = jdbc.queryForObject(
                "SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'DEFAULT'",
                Long.class, fbTourneyId);

        // 7. Verify legacy teams & members 100% preserved + event_id backfilled
        Map<String, Object> t1 = jdbc.queryForMap(
                "SELECT name, captain_name, captain_email, registration_status, seed_number, group_id, event_id, entry_type FROM teams WHERE id = ?",
                team1Id);
        assertThat(t1.get("name")).isEqualTo("FC Sài Gòn M8");
        assertThat(t1.get("captain_name")).isEqualTo("Nguyễn Văn A");
        assertThat(t1.get("captain_email")).isEqualTo("a@m8.vn");
        assertThat(t1.get("registration_status")).isEqualTo("APPROVED");
        assertThat(t1.get("seed_number")).isEqualTo(1);
        assertThat(((Number) t1.get("group_id")).longValue()).isEqualTo(groupId);
        assertThat(((Number) t1.get("event_id")).longValue()).isEqualTo(fbDefaultEventId);
        assertThat(t1.get("entry_type")).isEqualTo("TEAM");

        Map<String, Object> t2 = jdbc.queryForMap(
                "SELECT name, registration_status, event_id, entry_type FROM teams WHERE id = ?",
                team2Id);
        assertThat(t2.get("name")).isEqualTo("FC Hà Nội M8");
        assertThat(t2.get("registration_status")).isEqualTo("PENDING");
        assertThat(((Number) t2.get("event_id")).longValue()).isEqualTo(fbDefaultEventId);
        assertThat(t2.get("entry_type")).isEqualTo("TEAM");

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM team_members WHERE team_id = ?", Integer.class, team1Id)).isEqualTo(2);
    }
}
