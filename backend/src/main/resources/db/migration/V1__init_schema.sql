-- =============================================================================
-- TourneyKit - Flyway V1 Initial Schema (MySQL 8.0, InnoDB, utf8mb4)
-- 14 core tables covering Auth/RBAC, Tournaments, Venues, Teams, Players,
-- Stages, Groups, Matches, Results, Ranking Rules, Draw History, Audit & AI.
-- Note: `tournament_groups` is used instead of `groups` (MySQL 8 reserved word).
-- =============================================================================

CREATE TABLE users (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(190) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    avatar_url      VARCHAR(500) NULL,
    system_role     VARCHAR(30)  NOT NULL DEFAULT 'USER',
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tournaments (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    code                    VARCHAR(80)  NOT NULL,
    invite_code             VARCHAR(40)  NOT NULL,
    title                   VARCHAR(200) NOT NULL,
    sport                   VARCHAR(60)  NOT NULL,
    description             TEXT         NULL,
    venue_address           VARCHAR(255) NULL,
    start_date              DATE         NULL,
    end_date                DATE         NULL,
    visibility              VARCHAR(20)  NOT NULL DEFAULT 'PUBLIC',
    format                  VARCHAR(30)  NOT NULL DEFAULT 'GROUP_KNOCKOUT',
    status                  VARCHAR(30)  NOT NULL DEFAULT 'DRAFT',
    time_window_start       TIME         NOT NULL DEFAULT '08:00:00',
    time_window_end         TIME         NOT NULL DEFAULT '18:00:00',
    match_duration_minutes  INT          NOT NULL DEFAULT 45,
    min_rest_minutes        INT          NOT NULL DEFAULT 30,
    max_matches_per_day     INT          NOT NULL DEFAULT 3,
    is_locked               BOOLEAN      NOT NULL DEFAULT FALSE,
    created_by              BIGINT       NOT NULL,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_tournaments_code UNIQUE (code),
    CONSTRAINT uk_tournaments_invite_code UNIQUE (invite_code),
    CONSTRAINT fk_tournaments_created_by FOREIGN KEY (created_by) REFERENCES users(id),
    INDEX idx_tournaments_public_filter (visibility, status, sport)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tournament_roles (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id   BIGINT      NOT NULL,
    user_id         BIGINT      NOT NULL,
    role            VARCHAR(30) NOT NULL,
    assigned_at     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_tournament_roles_pair UNIQUE (tournament_id, user_id),
    CONSTRAINT fk_tr_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_tr_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE venues (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id   BIGINT       NOT NULL,
    name            VARCHAR(120) NOT NULL,
    location_note   VARCHAR(255) NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_venues_tournament_name UNIQUE (tournament_id, name),
    CONSTRAINT fk_venues_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE stages (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id   BIGINT       NOT NULL,
    name            VARCHAR(120) NOT NULL,
    stage_type      VARCHAR(30)  NOT NULL,
    stage_order     INT          NOT NULL DEFAULT 1,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_stages_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tournament_groups (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id   BIGINT      NOT NULL,
    stage_id        BIGINT      NOT NULL,
    name            VARCHAR(60) NOT NULL,
    display_order   INT         NOT NULL DEFAULT 1,
    CONSTRAINT uk_groups_stage_name UNIQUE (stage_id, name),
    CONSTRAINT fk_groups_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_groups_stage FOREIGN KEY (stage_id) REFERENCES stages(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE teams (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id       BIGINT       NOT NULL,
    name                VARCHAR(150) NOT NULL,
    captain_user_id     BIGINT       NULL,
    captain_name        VARCHAR(150) NOT NULL,
    captain_email       VARCHAR(190) NOT NULL,
    registration_status VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    seed_number         INT          NULL,
    group_id            BIGINT       NULL,
    notes               VARCHAR(500) NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_teams_tournament_name UNIQUE (tournament_id, name),
    CONSTRAINT fk_teams_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_teams_captain FOREIGN KEY (captain_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_teams_group FOREIGN KEY (group_id) REFERENCES tournament_groups(id) ON DELETE SET NULL,
    INDEX idx_teams_tournament_status (tournament_id, registration_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE team_members (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    team_id         BIGINT       NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    jersey_number   VARCHAR(20)  NULL,
    position        VARCHAR(60)  NULL,
    is_captain      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_members_team FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE matches (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id        BIGINT      NOT NULL,
    stage_id             BIGINT      NOT NULL,
    group_id             BIGINT      NULL,
    match_code           VARCHAR(30) NOT NULL,
    round_number         INT         NOT NULL DEFAULT 1,
    match_order          INT         NOT NULL DEFAULT 1,
    team_a_id            BIGINT      NULL,
    team_b_id            BIGINT      NULL,
    venue_id             BIGINT      NULL,
    scheduled_date       DATE        NULL,
    scheduled_start_time TIME        NULL,
    scheduled_end_time   TIME        NULL,
    status               VARCHAR(30) NOT NULL DEFAULT 'UNSCHEDULED',
    next_match_id        BIGINT      NULL,
    next_match_slot      VARCHAR(10) NULL,
    is_bye               BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_matches_tournament_code UNIQUE (tournament_id, match_code),
    CONSTRAINT fk_matches_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_matches_stage FOREIGN KEY (stage_id) REFERENCES stages(id) ON DELETE CASCADE,
    CONSTRAINT fk_matches_group FOREIGN KEY (group_id) REFERENCES tournament_groups(id) ON DELETE SET NULL,
    CONSTRAINT fk_matches_team_a FOREIGN KEY (team_a_id) REFERENCES teams(id) ON DELETE SET NULL,
    CONSTRAINT fk_matches_team_b FOREIGN KEY (team_b_id) REFERENCES teams(id) ON DELETE SET NULL,
    CONSTRAINT fk_matches_venue FOREIGN KEY (venue_id) REFERENCES venues(id) ON DELETE SET NULL,
    CONSTRAINT fk_matches_next FOREIGN KEY (next_match_id) REFERENCES matches(id) ON DELETE SET NULL,
    INDEX idx_matches_schedule (tournament_id, scheduled_date, venue_id, scheduled_start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE results (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    match_id            BIGINT       NOT NULL,
    score_a             INT          NOT NULL DEFAULT 0,
    score_b             INT          NOT NULL DEFAULT 0,
    penalty_score_a     INT          NULL,
    penalty_score_b     INT          NULL,
    winner_team_id      BIGINT       NULL,
    outcome_type        VARCHAR(30)  NOT NULL DEFAULT 'NORMAL',
    note                VARCHAR(300) NULL,
    recorded_by         BIGINT       NULL,
    recorded_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_results_match UNIQUE (match_id),
    CONSTRAINT fk_results_match FOREIGN KEY (match_id) REFERENCES matches(id) ON DELETE CASCADE,
    CONSTRAINT fk_results_winner FOREIGN KEY (winner_team_id) REFERENCES teams(id) ON DELETE SET NULL,
    CONSTRAINT fk_results_recorder FOREIGN KEY (recorded_by) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ranking_rules (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id           BIGINT       NOT NULL,
    points_win              INT          NOT NULL DEFAULT 3,
    points_draw             INT          NOT NULL DEFAULT 1,
    points_loss             INT          NOT NULL DEFAULT 0,
    tie_breaker_order_json  VARCHAR(500) NOT NULL DEFAULT '["POINTS","GOAL_DIFF","GOALS_FOR","HEAD_TO_HEAD"]',
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_ranking_rules_tournament UNIQUE (tournament_id),
    CONSTRAINT fk_ranking_rules_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE draw_history (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id           BIGINT       NOT NULL,
    draw_type               VARCHAR(30)  NOT NULL DEFAULT 'INITIAL_DRAW',
    random_seed             VARCHAR(100) NOT NULL,
    input_snapshot_json     TEXT         NOT NULL,
    result_snapshot_json    TEXT         NOT NULL,
    drawn_by                BIGINT       NULL,
    drawn_at                TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    note                    VARCHAR(300) NULL,
    CONSTRAINT fk_draw_history_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_draw_history_user FOREIGN KEY (drawn_by) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_draw_history_tournament (tournament_id, drawn_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE audit_logs (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id   BIGINT       NULL,
    actor_user_id   BIGINT       NULL,
    actor_name      VARCHAR(150) NOT NULL,
    action          VARCHAR(200) NOT NULL,
    target_type     VARCHAR(60)  NULL,
    target_id       VARCHAR(60)  NULL,
    severity        VARCHAR(20)  NOT NULL DEFAULT 'INFO',
    details_json    TEXT         NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE CASCADE,
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_audit_tournament_time (tournament_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ai_usage (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    tournament_id       BIGINT      NULL,
    user_id             BIGINT      NULL,
    feature_type        VARCHAR(50) NOT NULL,
    request_hash        VARCHAR(64) NULL,
    prompt_tokens       INT         NOT NULL DEFAULT 0,
    completion_tokens   INT         NOT NULL DEFAULT 0,
    status              VARCHAR(30) NOT NULL DEFAULT 'SUCCESS',
    created_at          TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ai_usage_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE SET NULL,
    CONSTRAINT fk_ai_usage_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_ai_usage_limit (user_id, tournament_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
