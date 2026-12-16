package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Stage 1 Verification: Flyway V4 (Dynamic Sport Registration Schema) &
 * V5 (Seed 7 Sports + Safe Legacy V1-V3 Backfill).
 */
class V4V5MigrationIntegrationTest {

    private DriverManagerDataSource createFreshH2MySqlDataSource(String dbName) {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.h2.Driver");
        ds.setUrl("jdbc:h2:mem:" + dbName + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUsername("sa");
        ds.setPassword("");
        return ds;
    }

    @Test
    void emptyDatabase_migratesV1ThroughV5_seeds7SportsAndNoBackfillNoise() {
        DriverManagerDataSource ds = createFreshH2MySqlDataSource("tk_empty_" + UUID.randomUUID().toString().replace("-", ""));
        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .load();
        flyway.migrate();

        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // 1. Verify all 9 new tables exist and are queryable
        List<String> newTables = List.of(
                "sports",
                "sport_field_templates",
                "tournament_events",
                "tournament_registration_fields",
                "tournament_athletes",
                "registrations",
                "registration_entries",
                "registration_entry_participants",
                "registration_unique_claims"
        );
        for (String table : newTables) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
            assertThat(count).as("Table %s should exist", table).isNotNull();
        }

        // 2. Verify exactly 7 seeded sports
        List<String> sportCodes = jdbc.queryForList("SELECT code FROM sports ORDER BY code", String.class);
        assertThat(sportCodes).containsExactlyInAnyOrder(
                "FOOTBALL", "BASKETBALL", "VOLLEYBALL", "BADMINTON", "PICKLEBALL", "ESPORTS", "RUNNING"
        );

        // Verify flexible jersey rules & multi-event defaults
        Map<String, Object> football = jdbc.queryForMap(
                "SELECT uses_jersey_number, jersey_min, jersey_max, allow_multi_event_default FROM sports WHERE code = 'FOOTBALL'");
        assertThat(football.get("uses_jersey_number")).isEqualTo(true);
        assertThat(football.get("jersey_min")).isEqualTo(1);
        assertThat(football.get("jersey_max")).isEqualTo(99);
        assertThat(football.get("allow_multi_event_default")).isEqualTo(false);

        Map<String, Object> basketball = jdbc.queryForMap(
                "SELECT uses_jersey_number, jersey_min, jersey_max FROM sports WHERE code = 'BASKETBALL'");
        assertThat(basketball.get("uses_jersey_number")).isEqualTo(true);
        assertThat(basketball.get("jersey_min")).isEqualTo(0);
        assertThat(basketball.get("jersey_max")).isEqualTo(99);

        Map<String, Object> badminton = jdbc.queryForMap(
                "SELECT uses_jersey_number, jersey_min, jersey_max, allow_multi_event_default FROM sports WHERE code = 'BADMINTON'");
        assertThat(badminton.get("uses_jersey_number")).isEqualTo(false);
        assertThat(badminton.get("jersey_min")).isNull();
        assertThat(badminton.get("jersey_max")).isNull();
        assertThat(badminton.get("allow_multi_event_default")).isEqualTo(true);

        // Verify all 4 scopes exist in seeded templates
        List<String> scopes = jdbc.queryForList(
                "SELECT DISTINCT scope FROM sport_field_templates", String.class);
        assertThat(scopes).containsExactlyInAnyOrder("ATHLETE_PROFILE", "PARTICIPANT", "TEAM", "ENTRY");

        // 3. Empty DB -> zero backfilled tournament events or fields
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tournament_events", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tournament_registration_fields", Integer.class)).isZero();
    }

    @Test
    void preExistingV1ToV3Database_upgradesSafelyAndPreservesLegacyData() {
        DriverManagerDataSource ds = createFreshH2MySqlDataSource("tk_legacy_" + UUID.randomUUID().toString().replace("-", ""));

        // Step 1: Migrate ONLY up to V3
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("3")
                .load()
                .migrate();

        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // Step 2: Insert realistic legacy V1-V3 data
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, system_role, email_verified)
                VALUES ('org@test.vn', 'hash', 'BTC Legacy', 'USER', TRUE)
                """);
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'org@test.vn'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('legacy-football', 'TK-FB01', 'Giải Bóng Đá Cũ', 'Bóng đá', 'PUBLIC', 'GROUP_KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long fbTournamentId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'legacy-football'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('legacy-badminton', 'TK-BD01', 'Giải Cầu Lông Cũ', 'Cầu lông', 'PUBLIC', 'KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long bdTournamentId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'legacy-badminton'", Long.class);

        jdbc.update("""
                INSERT INTO tournaments (code, invite_code, title, sport, visibility, format, status, created_by)
                VALUES ('legacy-unknown', 'TK-UK01', 'Giải Bi-a Nội Bộ', 'Bi-a 9 bi', 'INTERNAL', 'KNOCKOUT', 'REGISTRATION', ?)
                """, userId);
        Long unknownTournamentId = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 'legacy-unknown'", Long.class);

        // Stage + Group + Legacy Teams + Members for Football tournament
        jdbc.update("INSERT INTO stages (tournament_id, name, stage_type, stage_order) VALUES (?, 'Vòng bảng', 'GROUP', 1)", fbTournamentId);
        Long stageId = jdbc.queryForObject("SELECT id FROM stages WHERE tournament_id = ?", Long.class, fbTournamentId);
        jdbc.update("INSERT INTO tournament_groups (tournament_id, stage_id, name, display_order) VALUES (?, ?, 'Bảng A', 1)", fbTournamentId, stageId);
        Long groupId = jdbc.queryForObject("SELECT id FROM tournament_groups WHERE tournament_id = ?", Long.class, fbTournamentId);

        jdbc.update("""
                INSERT INTO teams (tournament_id, name, captain_user_id, captain_name, captain_email, registration_status, seed_number, group_id)
                VALUES (?, 'FC Legacy 1', ?, 'Nguyễn Văn A', 'a@test.vn', 'APPROVED', 1, ?)
                """, fbTournamentId, userId, groupId);
        Long teamId = jdbc.queryForObject("SELECT id FROM teams WHERE name = 'FC Legacy 1'", Long.class);
        jdbc.update("""
                INSERT INTO team_members (team_id, full_name, jersey_number, position, is_captain)
                VALUES (?, 'Nguyễn Văn A', '10', 'Tiền đạo', TRUE)
                """, teamId);

        // Step 3: Run V4 & V5 on top of existing V1-V3 data
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .load()
                .migrate();

        // Step 4: Verify sport mapping (known mapped, unknown kept NULL)
        String fbSportCode = jdbc.queryForObject(
                "SELECT s.code FROM tournaments t JOIN sports s ON s.id = t.sport_id WHERE t.id = ?",
                String.class, fbTournamentId);
        assertThat(fbSportCode).isEqualTo("FOOTBALL");
        assertThat(jdbc.queryForObject(
                "SELECT allow_multi_event_registration FROM tournaments WHERE id = ?",
                Boolean.class, fbTournamentId)).isFalse();

        String bdSportCode = jdbc.queryForObject(
                "SELECT s.code FROM tournaments t JOIN sports s ON s.id = t.sport_id WHERE t.id = ?",
                String.class, bdTournamentId);
        assertThat(bdSportCode).isEqualTo("BADMINTON");
        assertThat(jdbc.queryForObject(
                "SELECT allow_multi_event_registration FROM tournaments WHERE id = ?",
                Boolean.class, bdTournamentId)).isTrue();

        Long unknownSportId = jdbc.queryForObject(
                "SELECT sport_id FROM tournaments WHERE id = ?", Long.class, unknownTournamentId);
        assertThat(unknownSportId).as("Unknown legacy sport must stay NULL, never misassigned").isNull();

        // Verify cloned fields exist for mapped tournaments and NOT for unknown sport
        Integer fbFields = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tournament_registration_fields WHERE tournament_id = ?",
                Integer.class, fbTournamentId);
        assertThat(fbFields).isEqualTo(6);

        Integer unknownFields = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tournament_registration_fields WHERE tournament_id = ?",
                Integer.class, unknownTournamentId);
        assertThat(unknownFields).isZero();

        // Verify legacy team preserved ALL original fields AND got event_id backfilled
        Long fbDefaultEventId = jdbc.queryForObject(
                "SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'DEFAULT'",
                Long.class, fbTournamentId);
        Map<String, Object> teamRow = jdbc.queryForMap(
                "SELECT name, captain_name, captain_email, registration_status, seed_number, group_id, event_id, entry_type FROM teams WHERE id = ?",
                teamId);
        assertThat(teamRow.get("name")).isEqualTo("FC Legacy 1");
        assertThat(teamRow.get("captain_name")).isEqualTo("Nguyễn Văn A");
        assertThat(teamRow.get("captain_email")).isEqualTo("a@test.vn");
        assertThat(teamRow.get("registration_status")).isEqualTo("APPROVED");
        assertThat(teamRow.get("seed_number")).isEqualTo(1);
        assertThat(((Number) teamRow.get("group_id")).longValue()).isEqualTo(groupId);
        assertThat(((Number) teamRow.get("event_id")).longValue()).isEqualTo(fbDefaultEventId);
        assertThat(teamRow.get("entry_type")).isEqualTo("TEAM");

        Integer memberCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM team_members WHERE team_id = ?", Integer.class, teamId);
        assertThat(memberCount).isEqualTo(1);
    }

    @Test
    void compositeForeignKeysAndUniqueConstraints_enforceIntegrityStrictly() {
        DriverManagerDataSource ds = createFreshH2MySqlDataSource("tk_fk_" + UUID.randomUUID().toString().replace("-", ""));
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.update("INSERT INTO users (email, password_hash, full_name) VALUES ('u@test.vn', 'h', 'User')");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'u@test.vn'", Long.class);

        // Create Tournament A and Tournament B
        jdbc.update("INSERT INTO tournaments (code, invite_code, title, sport, created_by) VALUES ('t-a', 'TK-A', 'Giải A', 'Cầu lông', ?)", userId);
        jdbc.update("INSERT INTO tournaments (code, invite_code, title, sport, created_by) VALUES ('t-b', 'TK-B', 'Giải B', 'Cầu lông', ?)", userId);
        Long tourneyA = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 't-a'", Long.class);
        Long tourneyB = jdbc.queryForObject("SELECT id FROM tournaments WHERE code = 't-b'", Long.class);

        // Events in Tournament A (MS, MD) and Tournament B (MS)
        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MS', 'Đơn nam', 'INDIVIDUAL')", tourneyA);
        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MD', 'Đôi nam', 'PAIR')", tourneyA);
        jdbc.update("INSERT INTO tournament_events (tournament_id, event_code, name, participation_type) VALUES (?, 'MS', 'Đơn nam B', 'INDIVIDUAL')", tourneyB);
        Long eventA1 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MS'", Long.class, tourneyA);
        Long eventA2 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MD'", Long.class, tourneyA);
        Long eventB1 = jdbc.queryForObject("SELECT id FROM tournament_events WHERE tournament_id = ? AND event_code = 'MS'", Long.class, tourneyB);

        // 1. Cross-tournament team -> event FK MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO teams (tournament_id, event_id, name, captain_name, captain_email)
                VALUES (?, ?, 'Wrong Event Team', 'Cap', 'cap@test.vn')
                """, tourneyA, eventB1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Valid team in Tournament A, Event A1
        jdbc.update("""
                INSERT INTO teams (tournament_id, event_id, name, captain_name, captain_email, entry_type)
                VALUES (?, ?, 'Competitor A1', 'Cap', 'cap@test.vn', 'INDIVIDUAL')
                """, tourneyA, eventA1);
        Long teamA1 = jdbc.queryForObject("SELECT id FROM teams WHERE name = 'Competitor A1'", Long.class);

        // Registration in Tournament A
        jdbc.update("""
                INSERT INTO registrations (tournament_id, submitted_by_user_id, contact_name, contact_email, idempotency_key)
                VALUES (?, ?, 'Cap', 'cap@test.vn', 'idem-1')
                """, tourneyA, userId);
        Long regA = jdbc.queryForObject("SELECT id FROM registrations WHERE idempotency_key = 'idem-1'", Long.class);

        // 2. Entry in Event A2 linking to Team from Event A1 (same tournament, wrong event!) MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Cross Event Entry')
                """, regA, tourneyA, eventA2, teamA1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Valid entry in Event A1 linked to Team A1
        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Competitor A1')
                """, regA, tourneyA, eventA1, teamA1);
        Long entryA1 = jdbc.queryForObject("SELECT id FROM registration_entries WHERE team_id = ?", Long.class, teamA1);

        // 3. Second entry pointing to SAME team_id MUST FAIL (uk_re_team_id)
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, ?, 'Duplicate Team Link')
                """, regA, tourneyA, eventA1, teamA1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Multiple entries with NULL team_id (pending INDIVIDUAL/PAIR) MUST SUCCEED
        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, NULL, 'Pending Pair 1')
                """, regA, tourneyA, eventA2);
        Long entryA2 = jdbc.queryForObject("SELECT id FROM registration_entries WHERE entry_name = 'Pending Pair 1'", Long.class);

        jdbc.update("""
                INSERT INTO registration_entries (registration_id, tournament_id, event_id, team_id, entry_name)
                VALUES (?, ?, ?, NULL, 'Pending Pair 2')
                """, regA, tourneyA, eventA2);

        // 4. Composite FK on registration_unique_claims: entryA1 (tourneyA) with tourneyB MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'player#1', 1)
                """, tourneyB, entryA1, tourneyB))
                .isInstanceOf(DataIntegrityViolationException.class);

        // 5. Unique claim active_guard: duplicate active fails, releasing guard (NULL) allows re-claim
        jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'player#1', 1)
                """, tourneyA, entryA1, tourneyA);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'player#1', 1)
                """, tourneyA, entryA2, tourneyA))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("UPDATE registration_unique_claims SET active_guard = NULL WHERE entry_id = ?", entryA1);
        jdbc.update("""
                INSERT INTO registration_unique_claims (tournament_id, entry_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
                VALUES (?, ?, 'TOURNAMENT', ?, 'game_uid', 'player#1', 1)
                """, tourneyA, entryA2, tourneyA);

        // 6. Athlete identity_type + active_guard anti-duplicate event + jersey_number NULLs
        jdbc.update("""
                INSERT INTO tournament_athletes (tournament_id, full_name, identity_type, normalized_identity, email)
                VALUES (?, 'VĐV 1', 'EMAIL', 'email:v1@test.vn', 'v1@test.vn')
                """, tourneyA);
        jdbc.update("""
                INSERT INTO tournament_athletes (tournament_id, full_name, identity_type, normalized_identity)
                VALUES (?, 'VĐV Ẩn Danh', 'ANONYMOUS', 'anon:0001')
                """, tourneyA);
        Long athlete1 = jdbc.queryForObject("SELECT id FROM tournament_athletes WHERE normalized_identity = 'email:v1@test.vn'", Long.class);
        Long athlete2 = jdbc.queryForObject("SELECT id FROM tournament_athletes WHERE normalized_identity = 'anon:0001'", Long.class);

        // Multiple NULL jersey_numbers in same entry (Badminton Pair) MUST SUCCEED
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1);
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PARTNER', NULL, '{"fullName":"VĐV Ẩn Danh"}', 1)
                """, entryA2, tourneyA, eventA2, athlete2);

        // Duplicate active athlete in same event MUST FAIL
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Releasing active_guard (REJECTED) allows re-registering same athlete in same event
        jdbc.update("UPDATE registration_entry_participants SET active_guard = NULL WHERE entry_id = ? AND athlete_id = ?", entryA2, athlete1);
        jdbc.update("""
                INSERT INTO registration_entry_participants
                (entry_id, tournament_id, event_id, athlete_id, role, jersey_number, athlete_snapshot_json, active_guard)
                VALUES (?, ?, ?, ?, 'PLAYER', NULL, '{"fullName":"VĐV 1"}', 1)
                """, entryA2, tourneyA, eventA2, athlete1);
    }
}
