package com.leogouchon.hubscore.kicker_match_service.service;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// No @Transactional: the services commit their own transaction, as in production (view refreshed after commit).
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerMatchServiceDefaultEloRecalculationTests {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    // Only plays in Q1: his current seasonal ELO comes from a past season.
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-00000000000d");
    // Stale record and no match: back to the initial ELO.
    private static final UUID E = UUID.fromString("00000000-0000-0000-0000-00000000000e");
    // Matches but no record: the record is created.
    private static final UUID F = UUID.fromString("00000000-0000-0000-0000-00000000000f");
    private static final UUID X = UUID.fromString("00000000-0000-0000-0000-000000000099");

    private static final UUID M1 = UUID.fromString("00000000-0000-0000-0001-000000000001");
    private static final UUID M2 = UUID.fromString("00000000-0000-0000-0001-000000000002");
    private static final UUID M3 = UUID.fromString("00000000-0000-0000-0001-000000000003");
    private static final UUID M4 = UUID.fromString("00000000-0000-0000-0001-000000000004");
    private static final UUID M5 = UUID.fromString("00000000-0000-0000-0001-000000000005");
    // X's last match (X vs A), followed by matches of A: deleting it changes later rows.
    private static final UUID M_X = UUID.fromString("00000000-0000-0000-0001-000000000006");
    private static final UUID M7 = UUID.fromString("00000000-0000-0000-0001-000000000007");
    private static final UUID M8 = UUID.fromString("00000000-0000-0000-0001-000000000008");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchService matchService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute(
                "TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, player_kicker_informations, players CASCADE");

        for (UUID player : List.of(A, B, C, D, E, F, X)) {
            jdbcTemplate.update("INSERT INTO players (id, firstname, lastname) VALUES (?, ?, ?)", player, "Player", "Test");
        }
        for (UUID player : List.of(A, B, C, D, X)) {
            insertRecord(player, 999);
        }
        insertRecord(E, 1234);

        insertMatch(M1, LocalDateTime.of(2026, 3, 2, 12, 0), A, null, D, null, 10, 4);
        insertMatch(M2, LocalDateTime.of(2026, 3, 9, 12, 0), A, B, D, F, 10, 7);
        insertMatch(M3, LocalDateTime.of(2026, 3, 16, 12, 0), X, null, C, null, 10, 6);
        insertMatch(M4, LocalDateTime.of(2026, 3, 23, 12, 0), D, X, B, C, 8, 10);
        insertMatch(M5, LocalDateTime.of(2026, 4, 6, 12, 0), X, F, A, C, 10, 8);
        insertMatch(M_X, LocalDateTime.of(2026, 4, 13, 12, 0), X, null, A, null, 10, 3);
        insertMatch(M7, LocalDateTime.of(2026, 4, 20, 12, 0), A, null, B, null, 10, 9);
        insertMatch(M8, LocalDateTime.of(2026, 4, 27, 12, 0), A, F, B, C, 6, 10);
    }

    @Test
    void should_match_reference_elos_when_recalculating_all_matches() {
        matchService.recalculateElo();

        Snapshot snapshot = snapshot();
        assertThat(snapshot.global()).containsExactlyInAnyOrder(
                tuple(M1, A, 1500, 1514, 14),
                tuple(M1, D, 1500, 1486, -14),
                tuple(M2, A, 1514, 1524, 10),
                tuple(M2, B, 1500, 1510, 10),
                tuple(M2, D, 1486, 1476, -10),
                tuple(M2, F, 1500, 1490, -10),
                tuple(M3, C, 1500, 1489, -11),
                tuple(M3, X, 1500, 1511, 11),
                tuple(M4, B, 1510, 1517, 7),
                tuple(M4, C, 1489, 1496, 7),
                tuple(M4, D, 1476, 1469, -7),
                tuple(M4, X, 1511, 1504, -7),
                tuple(M5, A, 1524, 1517, -7),
                tuple(M5, C, 1496, 1489, -7),
                tuple(M5, F, 1490, 1497, 7),
                tuple(M5, X, 1504, 1511, 7),
                tuple(M_X, A, 1517, 1502, -15),
                tuple(M_X, X, 1511, 1526, 15),
                tuple(M7, A, 1502, 1507, 5),
                tuple(M7, B, 1517, 1512, -5),
                tuple(M8, A, 1507, 1496, -11),
                tuple(M8, B, 1512, 1523, 11),
                tuple(M8, C, 1489, 1500, 11),
                tuple(M8, F, 1497, 1486, -11)
        );
        assertThat(snapshot.seasonal()).containsExactlyInAnyOrder(
                tuple(M1, A, 1500, 1514, 14, 2026, 1),
                tuple(M1, D, 1500, 1486, -14, 2026, 1),
                tuple(M2, A, 1514, 1524, 10, 2026, 1),
                tuple(M2, B, 1500, 1510, 10, 2026, 1),
                tuple(M2, D, 1486, 1476, -10, 2026, 1),
                tuple(M2, F, 1500, 1490, -10, 2026, 1),
                tuple(M3, C, 1500, 1489, -11, 2026, 1),
                tuple(M3, X, 1500, 1511, 11, 2026, 1),
                tuple(M4, B, 1510, 1517, 7, 2026, 1),
                tuple(M4, C, 1489, 1496, 7, 2026, 1),
                tuple(M4, D, 1476, 1469, -7, 2026, 1),
                tuple(M4, X, 1511, 1504, -7, 2026, 1),
                tuple(M5, A, 1500, 1493, -7, 2026, 2),
                tuple(M5, C, 1500, 1493, -7, 2026, 2),
                tuple(M5, F, 1500, 1507, 7, 2026, 2),
                tuple(M5, X, 1500, 1507, 7, 2026, 2),
                tuple(M_X, A, 1493, 1478, -15, 2026, 2),
                tuple(M_X, X, 1507, 1522, 15, 2026, 2),
                tuple(M7, A, 1478, 1483, 5, 2026, 2),
                tuple(M7, B, 1500, 1495, -5, 2026, 2),
                tuple(M8, A, 1483, 1472, -11, 2026, 2),
                tuple(M8, B, 1495, 1506, 11, 2026, 2),
                tuple(M8, C, 1493, 1504, 11, 2026, 2),
                tuple(M8, F, 1507, 1496, -11, 2026, 2)
        );
        assertThat(snapshot.current()).containsExactlyInAnyOrder(
                tuple(A, 1496, 1472),
                tuple(B, 1523, 1506),
                tuple(C, 1500, 1504),
                tuple(D, 1469, 1469),
                tuple(E, 1500, 1500),
                tuple(F, 1486, 1496),
                tuple(X, 1526, 1522)
        );
    }

    @Test
    void should_recalculate_following_matches_when_deleting_a_match() {
        matchService.recalculateElo();

        matchService.deleteMatch(M_X);

        Snapshot afterDeletion = snapshot();
        assertThat(afterDeletion.global()).noneMatch(row -> M_X.equals(row.toList().get(0)));
        assertThat(afterDeletion.seasonal()).noneMatch(row -> M_X.equals(row.toList().get(0)));
        // A lost M_X: his next match starts from another ELO than in the reference.
        assertThat(afterDeletion.global())
                .filteredOn(row -> M7.equals(row.toList().get(0)) && A.equals(row.toList().get(1)))
                .singleElement()
                .isNotEqualTo(tuple(M7, A, 1502, 1507, 5));
        // X's last match is now M5.
        assertThat(afterDeletion.current()).contains(tuple(X, 1511, 1507));

        matchService.recalculateElo();
        assertThat(snapshot()).isEqualTo(afterDeletion);
    }

    @Test
    void should_lock_matches_table_until_commit_when_recalculating_elo() {
        List<String> lockModes = transactionTemplate.execute(status -> {
            matchService.recalculateElo();
            // Same connection as the transaction: the locks it still holds before the commit.
            List<String> modes = jdbcTemplate.queryForList("""
                    SELECT mode FROM pg_locks
                    WHERE relation = 'kicker_matches'::regclass AND pid = pg_backend_pid()
                    """, String.class);
            status.setRollbackOnly();
            return modes;
        });

        assertThat(lockModes).contains("ShareRowExclusiveLock");
    }

    private void insertRecord(UUID player, int elo) {
        jdbcTemplate.update("""
                INSERT INTO player_kicker_informations (player_id, player_current_elo, player_current_seasonal_elo)
                VALUES (?, ?, ?)
                """, player, elo, elo);
    }

    private void insertMatch(UUID match, LocalDateTime playedAt, UUID playerOneA, UUID playerTwoA,
                             UUID playerOneB, UUID playerTwoB, int scoreA, int scoreB) {
        jdbcTemplate.update("""
                INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at, player_one_team_a_id,
                                            player_two_team_a_id, player_one_team_b_id, player_two_team_b_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, match, scoreA, scoreB, playedAt, playerOneA, playerTwoA, playerOneB, playerTwoB);
    }

    private Snapshot snapshot() {
        return new Snapshot(
                rows("""
                        SELECT match_id, player_id, elo_before_match, elo_after_match, elo_change
                        FROM kicker_elo ORDER BY match_id, player_id
                        """),
                rows("""
                        SELECT match_id, player_id, elo_before_match, elo_after_match, elo_change, season_year,
                               season_quarter
                        FROM kicker_elo_seasonal ORDER BY match_id, player_id
                        """),
                rows("""
                        SELECT player_id, player_current_elo, player_current_seasonal_elo
                        FROM player_kicker_informations ORDER BY player_id
                        """)
        );
    }

    private List<Tuple> rows(String sql) {
        return jdbcTemplate.queryForList(sql).stream().map(row -> tuple(row.values().toArray())).toList();
    }

    private record Snapshot(List<Tuple> global, List<Tuple> seasonal, List<Tuple> current) {
    }
}
