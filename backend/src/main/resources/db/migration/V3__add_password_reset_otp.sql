-- =============================================================================
-- TourneyKit - Flyway V3: Forgot Password OTP Verification
-- =============================================================================

CREATE TABLE password_reset_otps (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    email       VARCHAR(190) NOT NULL,
    otp_code    VARCHAR(10)  NOT NULL,
    expires_at  TIMESTAMP    NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,
    used        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_pw_reset_lookup (email, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
