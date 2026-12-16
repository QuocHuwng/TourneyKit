-- =============================================================================
-- TourneyKit - Flyway V6: Operations Event-Scope (Cluster B - Stage B1)
-- Adds nullable event_id + Composite FKs (event_id, tournament_id) + Indexes
-- to stages, tournament_groups, matches, and draw_history so Draw, Match,
-- Schedule, Results, and Standings support both single-event and multi-event
-- tournaments while remaining 100% backward-compatible with V1-V5.
-- =============================================================================

-- 1. stages
ALTER TABLE stages ADD COLUMN event_id BIGINT NULL;
ALTER TABLE stages
    ADD CONSTRAINT fk_stages_event_composite
    FOREIGN KEY (event_id, tournament_id) REFERENCES tournament_events(id, tournament_id);
CREATE INDEX idx_stages_tournament_event ON stages (tournament_id, event_id, stage_order);

-- 2. tournament_groups
ALTER TABLE tournament_groups ADD COLUMN event_id BIGINT NULL;
ALTER TABLE tournament_groups
    ADD CONSTRAINT fk_groups_event_composite
    FOREIGN KEY (event_id, tournament_id) REFERENCES tournament_events(id, tournament_id);
CREATE INDEX idx_groups_tournament_event ON tournament_groups (tournament_id, event_id, display_order);

-- 3. matches
ALTER TABLE matches ADD COLUMN event_id BIGINT NULL;
ALTER TABLE matches
    ADD CONSTRAINT fk_matches_event_composite
    FOREIGN KEY (event_id, tournament_id) REFERENCES tournament_events(id, tournament_id);
CREATE INDEX idx_matches_tournament_event ON matches (tournament_id, event_id, stage_id, round_number, match_order);

-- 4. draw_history
ALTER TABLE draw_history ADD COLUMN event_id BIGINT NULL;
ALTER TABLE draw_history
    ADD CONSTRAINT fk_draw_history_event_composite
    FOREIGN KEY (event_id, tournament_id) REFERENCES tournament_events(id, tournament_id);
CREATE INDEX idx_draw_history_tournament_event ON draw_history (tournament_id, event_id, drawn_at);

-- 5. Safe backfill for pre-existing V1-V5 rows (no-op on empty DB)
UPDATE stages s
SET event_id = (
    SELECT te.id FROM tournament_events te
    WHERE te.tournament_id = s.tournament_id AND te.event_code = 'DEFAULT'
)
WHERE s.event_id IS NULL
  AND EXISTS (
      SELECT 1 FROM tournament_events te
      WHERE te.tournament_id = s.tournament_id AND te.event_code = 'DEFAULT'
  );

UPDATE tournament_groups g
SET event_id = (
    SELECT te.id FROM tournament_events te
    WHERE te.tournament_id = g.tournament_id AND te.event_code = 'DEFAULT'
)
WHERE g.event_id IS NULL
  AND EXISTS (
      SELECT 1 FROM tournament_events te
      WHERE te.tournament_id = g.tournament_id AND te.event_code = 'DEFAULT'
  );

UPDATE matches m
SET event_id = (
    SELECT te.id FROM tournament_events te
    WHERE te.tournament_id = m.tournament_id AND te.event_code = 'DEFAULT'
)
WHERE m.event_id IS NULL
  AND EXISTS (
      SELECT 1 FROM tournament_events te
      WHERE te.tournament_id = m.tournament_id AND te.event_code = 'DEFAULT'
  );

UPDATE draw_history d
SET event_id = (
    SELECT te.id FROM tournament_events te
    WHERE te.tournament_id = d.tournament_id AND te.event_code = 'DEFAULT'
)
WHERE d.event_id IS NULL
  AND EXISTS (
      SELECT 1 FROM tournament_events te
      WHERE te.tournament_id = d.tournament_id AND te.event_code = 'DEFAULT'
  );
