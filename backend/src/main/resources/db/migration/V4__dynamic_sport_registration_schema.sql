-- =============================================================================
-- TourneyKit - Flyway V4: Dynamic Sport Registration Schema (MySQL 8.0 + H2)
-- Creates 9 new tables and extends 2 existing tables (tournaments, teams).
-- Enforces 4 scopes (ATHLETE_PROFILE, PARTICIPANT, TEAM, ENTRY),
-- unique_scope (NONE, TEAM, EVENT, TOURNAMENT), Composite FKs, active_guard,
-- and athlete snapshot history.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. MASTER SPORT CATALOG (2 tables)
-- -----------------------------------------------------------------------------
CREATE TABLE sports (
    id                                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    code                                VARCHAR(40)  NOT NULL,
    name                                VARCHAR(100) NOT NULL,
    supported_participation_types_json  VARCHAR(120) NOT NULL,
    allow_multi_event_default           BOOLEAN      NOT NULL DEFAULT FALSE,
    uses_jersey_number                  BOOLEAN      NOT NULL DEFAULT FALSE,
    jersey_min                          INT          NULL,
    jersey_max                          INT          NULL,
    default_events_json                 TEXT         NOT NULL,
    rules_json                          TEXT         NULL,
    active                              BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at                          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_sports_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sport_field_templates (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    sport_id                BIGINT       NOT NULL,
    scope                   VARCHAR(24)  NOT NULL,
    field_key               VARCHAR(64)  NOT NULL,
    label                   VARCHAR(120) NOT NULL,
    data_type               VARCHAR(20)  NOT NULL,
    is_required             BOOLEAN      NOT NULL DEFAULT FALSE,
    unique_scope            VARCHAR(20)  NOT NULL DEFAULT 'NONE',
    options_json            TEXT         NULL,
    validation_rules_json   TEXT         NULL,
    display_order           INT          NOT NULL DEFAULT 0,
    active                  BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_sft_sport FOREIGN KEY (sport_id) REFERENCES sports(id) ON DELETE CASCADE,
    CONSTRAINT uk_sft_sport_scope_key UNIQUE (sport_id, scope, field_key),
    INDEX idx_sft_sport_order (sport_id, scope, display_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- -----------------------------------------------------------------------------
-- 2. EXTEND EXISTING TABLES: tournaments & teams
-- -----------------------------------------------------------------------------
ALTER TABLE tournaments ADD COLUMN sport_id BIGINT NULL;
ALTER TABLE tournaments ADD COLUMN allow_multi_event_registration BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tournaments ADD COLUMN max_events_per_athlete INT NOT NULL DEFAULT 3;
ALTER TABLE tournaments
    ADD CONSTRAINT fk_tournaments_sport FOREIGN KEY (sport_id) REFERENCES sports(id);

ALTER TABLE teams ADD COLUMN event_id BIGINT NULL;
ALTER TABLE teams ADD COLUMN entry_type VARCHAR(20) NOT NULL DEFAULT 'TEAM';
ALTER TABLE teams ADD COLUMN attributes_json TEXT NULL;
ALTER TABLE teams ADD CONSTRAINT uk_teams_id_tournament UNIQUE (id, tournament_id);
ALTER TABLE teams ADD CONSTRAINT uk_teams_id_tourney_event UNIQUE (id, tournament_id, event_id);
-- Safe to drop: idx_teams_tournament_status(tournament_id, registration_status) already indexes fk_teams_tournament
ALTER TABLE teams DROP INDEX uk_teams_tournament_name;

-- -----------------------------------------------------------------------------
-- 3. TOURNAMENT-SCOPED CONFIGURATION (2 tables)
-- -----------------------------------------------------------------------------
CREATE TABLE tournament_events (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id       BIGINT       NOT NULL,
    event_code          VARCHAR(40)  NOT NULL,
    name                VARCHAR(120) NOT NULL,
    participation_type  VARCHAR(20)  NOT NULL,
    gender_rule         VARCHAR(20)  NOT NULL DEFAULT 'ANY',
    min_participants    INT          NOT NULL DEFAULT 1,
    max_participants    INT          NOT NULL DEFAULT 1,
    max_entries         INT          NULL,
    display_order       INT          NOT NULL DEFAULT 0,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_te_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT uk_te_tournament_code UNIQUE (tournament_id, event_code),
    CONSTRAINT uk_te_id_tournament UNIQUE (id, tournament_id),
    INDEX idx_te_tournament_active (tournament_id, active, display_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Composite FK ensuring a team can only attach to an event in the SAME tournament
ALTER TABLE teams
    ADD CONSTRAINT fk_teams_event_composite
    FOREIGN KEY (event_id, tournament_id) REFERENCES tournament_events(id, tournament_id);

CREATE TABLE tournament_registration_fields (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id           BIGINT       NOT NULL,
    source_template_id      BIGINT       NULL,
    scope                   VARCHAR(24)  NOT NULL,
    field_key               VARCHAR(64)  NOT NULL,
    label                   VARCHAR(120) NOT NULL,
    data_type               VARCHAR(20)  NOT NULL,
    is_required             BOOLEAN      NOT NULL DEFAULT FALSE,
    is_enabled              BOOLEAN      NOT NULL DEFAULT TRUE,
    is_system_locked        BOOLEAN      NOT NULL DEFAULT FALSE,
    unique_scope            VARCHAR(20)  NOT NULL DEFAULT 'NONE',
    options_json            TEXT         NULL,
    validation_rules_json   TEXT         NULL,
    display_order           INT          NOT NULL DEFAULT 0,
    is_archived             BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_trf_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_trf_template FOREIGN KEY (source_template_id) REFERENCES sport_field_templates(id) ON DELETE SET NULL,
    CONSTRAINT uk_trf_tournament_scope_key UNIQUE (tournament_id, scope, field_key),
    INDEX idx_trf_tournament_enabled (tournament_id, is_archived, is_enabled, display_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- -----------------------------------------------------------------------------
-- 4. ATHLETES, REGISTRATIONS, ENTRIES, PARTICIPANTS & UNIQUE CLAIMS (5 tables)
-- -----------------------------------------------------------------------------
CREATE TABLE tournament_athletes (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id           BIGINT       NOT NULL,
    user_id                 BIGINT       NULL,
    full_name               VARCHAR(150) NOT NULL,
    identity_type           VARCHAR(16)  NOT NULL DEFAULT 'EMAIL',
    normalized_identity     VARCHAR(190) NOT NULL,
    email                   VARCHAR(190) NULL,
    phone                   VARCHAR(30)  NULL,
    gender                  VARCHAR(16)  NULL,
    date_of_birth           DATE         NULL,
    profile_attributes_json TEXT         NULL,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_ta_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_ta_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT uk_ta_tournament_identity UNIQUE (tournament_id, normalized_identity),
    CONSTRAINT uk_ta_id_tournament UNIQUE (id, tournament_id),
    INDEX idx_ta_tournament_user (tournament_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE registrations (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id           BIGINT       NOT NULL,
    submitted_by_user_id    BIGINT       NULL,
    contact_name            VARCHAR(150) NOT NULL,
    contact_email           VARCHAR(190) NOT NULL,
    contact_phone           VARCHAR(30)  NULL,
    status                  VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    idempotency_key         VARCHAR(80)  NULL,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_reg_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_reg_user FOREIGN KEY (submitted_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT uk_reg_idempotency UNIQUE (tournament_id, idempotency_key),
    CONSTRAINT uk_reg_id_tournament UNIQUE (id, tournament_id),
    INDEX idx_reg_tournament_status (tournament_id, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE registration_entries (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    registration_id     BIGINT       NOT NULL,
    tournament_id       BIGINT       NOT NULL,
    event_id            BIGINT       NOT NULL,
    team_id             BIGINT       NULL,
    entry_name          VARCHAR(160) NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attributes_json     TEXT         NULL,
    review_note         VARCHAR(500) NULL,
    reviewed_by         BIGINT       NULL,
    reviewed_at         TIMESTAMP    NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_re_team_id UNIQUE (team_id),
    CONSTRAINT uk_re_id_tournament UNIQUE (id, tournament_id),
    CONSTRAINT uk_re_id_tourney_event UNIQUE (id, tournament_id, event_id),
    CONSTRAINT fk_re_registration_composite
        FOREIGN KEY (registration_id, tournament_id)
        REFERENCES registrations(id, tournament_id) ON DELETE CASCADE,
    CONSTRAINT fk_re_event_composite
        FOREIGN KEY (event_id, tournament_id)
        REFERENCES tournament_events(id, tournament_id) ON DELETE CASCADE,
    -- Composite FK ensuring linked team belongs to the EXACT same tournament AND event
    CONSTRAINT fk_re_team_composite
        FOREIGN KEY (team_id, tournament_id, event_id)
        REFERENCES teams(id, tournament_id, event_id),
    CONSTRAINT fk_re_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_re_tournament_event_status (tournament_id, event_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE registration_entry_participants (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    entry_id                    BIGINT       NOT NULL,
    tournament_id               BIGINT       NOT NULL,
    event_id                    BIGINT       NOT NULL,
    athlete_id                  BIGINT       NOT NULL,
    role                        VARCHAR(20)  NOT NULL DEFAULT 'PLAYER',
    jersey_number               INT          NULL,
    participant_attributes_json TEXT         NULL,
    athlete_snapshot_json       TEXT         NOT NULL,
    snapshot_locked_at          TIMESTAMP    NULL,
    active_guard                TINYINT      NULL DEFAULT 1,
    created_at                  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rep_entry_composite
        FOREIGN KEY (entry_id, tournament_id, event_id)
        REFERENCES registration_entries(id, tournament_id, event_id) ON DELETE CASCADE,
    CONSTRAINT fk_rep_athlete_composite
        FOREIGN KEY (athlete_id, tournament_id)
        REFERENCES tournament_athletes(id, tournament_id) ON DELETE CASCADE,
    -- Prevents duplicate active athlete in the same event (NULL != NULL on MySQL 8 & H2)
    CONSTRAINT uk_rep_active_athlete_event UNIQUE (tournament_id, event_id, athlete_id, active_guard),
    -- Prevents duplicate jersey numbers within the same entry/team (multiple NULLs allowed)
    CONSTRAINT uk_rep_entry_jersey UNIQUE (entry_id, jersey_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE registration_unique_claims (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id       BIGINT       NOT NULL,
    entry_id            BIGINT       NOT NULL,
    unique_scope        VARCHAR(20)  NOT NULL,
    scope_ref_id        BIGINT       NOT NULL,
    field_key           VARCHAR(64)  NOT NULL,
    normalized_value    VARCHAR(190) NOT NULL,
    active_guard        TINYINT      NULL DEFAULT 1,
    -- Single Composite FK ensuring entry_id and tournament_id belong to the same tournament
    CONSTRAINT fk_ruc_entry_composite
        FOREIGN KEY (entry_id, tournament_id)
        REFERENCES registration_entries(id, tournament_id) ON DELETE CASCADE,
    CONSTRAINT uk_ruc_active_claim
        UNIQUE (tournament_id, unique_scope, scope_ref_id, field_key, normalized_value, active_guard)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
