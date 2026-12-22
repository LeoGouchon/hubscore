package com.leogouchon.hubscore.testutil;

import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Inserts players, matches and ELO rows in SQL, for the tests that run on PostgreSQL.
 */
public final class TestKickerMatchRows {
    private TestKickerMatchRows() {
    }

    public static void insertPlayer(JdbcTemplate jdbcTemplate, UUID id) {
        jdbcTemplate.update("INSERT INTO players (id, firstname, lastname) VALUES (?, ?, ?)", id, "Player", "Test");
    }

    public static void insertMatch(
            JdbcTemplate jdbcTemplate,
            UUID matchId,
            LocalDateTime playedAt,
            UUID player1A,
            UUID player2A,
            UUID player1B,
            UUID player2B,
            int scoreA,
            int scoreB
    ) {
        jdbcTemplate.update("""
                INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at,
                                            player_one_team_a_id, player_two_team_a_id,
                                            player_one_team_b_id, player_two_team_b_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, matchId, scoreA, scoreB, playedAt, player1A, player2A, player1B, player2B);
    }

    /**
     * Inserts the global and seasonal ELO rows of a player for a match, the season being taken from {@code playedAt}.
     */
    public static void insertEloRows(
            JdbcTemplate jdbcTemplate,
            UUID matchId,
            LocalDateTime playedAt,
            UUID playerId,
            int globalEloAfter,
            int seasonalEloAfter
    ) {
        jdbcTemplate.update("""
                INSERT INTO kicker_elo (match_id, player_id, elo_before_match, elo_after_match, elo_change, created_at)
                VALUES (?, ?, ?, ?, 10, ?)
                """, matchId, playerId, globalEloAfter - 10, globalEloAfter, playedAt);
        jdbcTemplate.update("""
                INSERT INTO kicker_elo_seasonal (match_id, player_id, elo_before_match, elo_after_match, elo_change,
                                                 created_at, season_year, season_quarter)
                VALUES (?, ?, ?, ?, 10, ?, ?, ?)
                """, matchId, playerId, seasonalEloAfter - 10, seasonalEloAfter, playedAt, playedAt.getYear(),
                (playedAt.getMonthValue() - 1) / 3 + 1);
    }

    /**
     * Inserts {@code count} 10-5 wins of an existing player, one day apart and ending at {@code lastPlayedAt}, each
     * against a new opponent without ELO rows, so that only the player appears in the rankings.
     */
    public static void insertRankedMatches(
            JdbcTemplate jdbcTemplate,
            UUID playerId,
            int count,
            LocalDateTime lastPlayedAt,
            int eloAfterLast
    ) {
        for (int i = count - 1; i >= 0; i--) {
            LocalDateTime playedAt = lastPlayedAt.minusDays(i);
            UUID opponent = UUID.randomUUID();
            insertPlayer(jdbcTemplate, opponent);
            UUID match = UUID.randomUUID();
            insertMatch(jdbcTemplate, match, playedAt, playerId, null, opponent, null, 10, 5);
            insertEloRows(jdbcTemplate, match, playedAt, playerId, eloAfterLast, eloAfterLast);
        }
    }
}
