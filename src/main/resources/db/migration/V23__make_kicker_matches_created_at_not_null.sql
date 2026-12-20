-- Every match is ordered by its date (ELO, win chance): a match without one breaks the calculations.
-- No backfill: a match without a date cannot be placed in the history, so the migration fails if one exists.
ALTER TABLE kicker_matches
    ALTER COLUMN created_at SET NOT NULL;
