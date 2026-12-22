-- Measurement dataset for the elo-recalculation feature.
-- Run once on the local dev database only, never as a migration:
--   docker compose exec -T db psql -U hubscore -d hubscore < specs/elo-recalculation/measurement-dataset.sql
-- Adds ~900 fake matches (copies of the seed shifted 240 and 480 days back; the seed spans 223 days).

INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at,
                            player_one_team_a_id, player_two_team_a_id, player_one_team_b_id, player_two_team_b_id)
SELECT gen_random_uuid(),
       m.final_score_team_a,
       m.final_score_team_b,
       m.created_at - k * INTERVAL '240 days',
       m.player_one_team_a_id,
       m.player_two_team_a_id,
       m.player_one_team_b_id,
       m.player_two_team_b_id
FROM kicker_matches m
         CROSS JOIN generate_series(1, 2) AS k
ORDER BY k, m.created_at
LIMIT 900;

SELECT COUNT(*) AS kicker_matches FROM kicker_matches;
