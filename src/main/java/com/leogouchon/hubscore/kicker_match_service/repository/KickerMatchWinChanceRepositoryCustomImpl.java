package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

public class KickerMatchWinChanceRepositoryCustomImpl implements KickerMatchWinChanceRepositoryCustom {
    private static final String INSERT_SQL = """
            INSERT INTO kicker_match_win_chances (match_id, win_chance_team_a)
            VALUES (?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public KickerMatchWinChanceRepositoryCustomImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insertAll(List<KickerMatchWinChances> rows) {
        jdbcTemplate.batchUpdate(INSERT_SQL, rows, 500, (ps, row) -> {
            ps.setObject(1, row.getMatchId());
            ps.setDouble(2, row.getWinChanceTeamA());
        });
    }
}
