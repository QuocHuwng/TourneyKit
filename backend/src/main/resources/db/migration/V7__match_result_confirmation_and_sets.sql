-- =============================================================================
-- TourneyKit - Flyway V7: Match Result Confirmation Lifecycle & Set Scores (Stage B4)
-- Extends results table with result_status (DRAFT | CONFIRMED), set_scores_json,
-- confirmed_by, and confirmed_at to support two-step result confirmation,
-- multi-set sports, and strict Standings/Knockout calculation on confirmed results.
-- Compatible with both MySQL 8.0+ and H2 (MySQL mode).
-- =============================================================================

ALTER TABLE results ADD COLUMN result_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT';
ALTER TABLE results ADD COLUMN set_scores_json TEXT NULL;
ALTER TABLE results ADD COLUMN confirmed_by BIGINT NULL;
ALTER TABLE results ADD COLUMN confirmed_at TIMESTAMP NULL;

ALTER TABLE results
    ADD CONSTRAINT fk_results_confirmer
    FOREIGN KEY (confirmed_by) REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX idx_results_status ON results (result_status);

-- Safe backfill for any pre-existing results whose match is already COMPLETED (no-op on empty DB)
UPDATE results r
SET result_status = 'CONFIRMED',
    confirmed_at = r.updated_at
WHERE EXISTS (
    SELECT 1 FROM matches m WHERE m.id = r.match_id AND m.status = 'COMPLETED'
);
