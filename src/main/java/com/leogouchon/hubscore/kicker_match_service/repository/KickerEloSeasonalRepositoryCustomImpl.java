package com.leogouchon.hubscore.kicker_match_service.repository;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

public class KickerEloSeasonalRepositoryCustomImpl implements KickerEloSeasonalRepositoryCustom {
    private static final String INSERT_SQL = """
            INSERT INTO kicker_elo_seasonal
                (match_id, player_id, elo_before_match, elo_after_match, elo_change, season_year, season_quarter)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public KickerEloSeasonalRepositoryCustomImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insertAll(List<KickerEloSeasonalRow> rows) {
        jdbcTemplate.batchUpdate(INSERT_SQL, rows, 500, (ps, row) -> {
            ps.setObject(1, row.matchId());
            ps.setObject(2, row.playerId());
            ps.setInt(3, row.eloBeforeMatch());
            ps.setInt(4, row.eloAfterMatch());
            ps.setInt(5, row.eloAfterMatch() - row.eloBeforeMatch());
            ps.setInt(6, row.seasonYear());
            ps.setInt(7, row.seasonQuarter());
        });
    }
}
