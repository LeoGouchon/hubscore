package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchService;
import com.leogouchon.hubscore.testutil.TestWinChanceScenario.ScenarioMatch;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.A;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.B;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.C;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.D;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.E;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.F;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.MATCHES;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.scenarioMatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

// No @Transactional: the services commit their own transaction, as in production.
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerMatchServiceDefaultWinChanceTests {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchService matchService;

    @Autowired
    private KickerEloRecalculationService eloRecalculationService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, kicker_match_win_chances,
                         player_kicker_informations, players CASCADE
                """);
        List.of(A, B, C, D, E, F).forEach(player -> insertPlayer(jdbcTemplate, player));
        for (ScenarioMatch match : MATCHES) {
            insertMatch(jdbcTemplate, match.id(), match.playedAt(), match.teamA().getFirst(), second(match.teamA()),
                    match.teamB().getFirst(), second(match.teamB()), match.scoreA(), match.scoreB());
        }
    }

    @Test
    void should_store_reference_win_chances_when_recalculating() {
        matchService.recalculateElo();

        assertReferenceWinChances(winChances());
    }

    @Test
    void should_recalculate_following_matches_when_deleting_a_match() {
        matchService.recalculateElo();
        Map<UUID, Double> before = winChances();
        UUID deleted = scenarioMatch(4).id();

        matchService.deleteMatch(deleted);

        Map<UUID, Double> afterDeletion = winChances();
        assertThat(afterDeletion).doesNotContainKey(deleted).hasSize(9);
        for (int number = 1; number <= 3; number++) {
            UUID id = scenarioMatch(number).id();
            assertThat(afterDeletion.get(id)).isEqualTo(before.get(id));
        }
        // S8 (D against B) shares no player with S4 (A against C), yet the strengths are fitted together.
        for (int number : new int[]{5, 8}) {
            UUID id = scenarioMatch(number).id();
            assertThat(Math.abs(afterDeletion.get(id) - before.get(id))).isGreaterThan(1e-12);
        }

        matchService.recalculateElo();
        assertThat(winChances()).isEqualTo(afterDeletion);
    }

    @Test
    void should_store_same_chance_at_creation_as_after_recalculation() {
        matchService.recalculateElo();
        Map<UUID, Double> before = winChances();

        KickerMatches created = matchService.createMatch(A, null, B, null, 10, 5, null);

        Map<UUID, Double> afterCreation = winChances();
        assertThat(afterCreation).hasSize(11).containsAllEntriesOf(before);
        double atCreation = afterCreation.get(created.getId());

        matchService.recalculateElo();
        assertThat(winChances().get(created.getId())).isCloseTo(atCreation, within(1e-9));
    }

    @Test
    void should_return_stored_win_chance_in_created_match_response() {
        matchService.recalculateElo();
        KickerMatches created = matchService.createMatch(A, null, B, null, 10, 5, null);

        KickerMatchResponseDTO response = matchService.getMatchResponseDTO(created.getId()).orElseThrow();

        double stored = winChances().get(created.getId());
        assertThat(response.getWinChanceTeamA()).isEqualTo(stored);
        assertThat(response.getWinChanceTeamB()).isCloseTo(1 - stored, within(1e-12));
    }

    @Test
    void should_list_match_without_win_chance_row() {
        matchService.recalculateElo();
        Map<UUID, Double> stored = winChances();
        UUID withoutRow = scenarioMatch(3).id();
        jdbcTemplate.update("DELETE FROM kicker_match_win_chances WHERE match_id = ?", withoutRow);

        List<KickerMatchResponseDTO> listed = matchService.getMatches(0, 50, null, null, null, null).getContent();

        assertThat(listed).hasSize(MATCHES.size());
        for (KickerMatchResponseDTO match : listed) {
            if (match.getId().equals(withoutRow)) {
                assertThat(match.getWinChanceTeamA()).isNull();
                assertThat(match.getWinChanceTeamB()).isNull();
            } else {
                assertThat(match.getWinChanceTeamA()).isEqualTo(stored.get(match.getId()));
            }
        }
    }

    @Test
    void should_recalculate_only_win_chances_at_startup() {
        matchService.recalculateElo();
        List<Map<String, Object>> elo = eloRows();
        jdbcTemplate.update("DELETE FROM kicker_match_win_chances WHERE match_id = ?", scenarioMatch(2).id());
        jdbcTemplate.update("UPDATE kicker_match_win_chances SET win_chance_team_a = 0.42 WHERE match_id = ?",
                scenarioMatch(5).id());

        eloRecalculationService.recalculateWinChances();

        assertReferenceWinChances(winChances());
        assertThat(eloRows()).isEqualTo(elo);
    }

    @Test
    void should_lock_matches_table_until_commit_when_recalculating_win_chances() {
        List<String> lockModes = transactionTemplate.execute(status -> {
            eloRecalculationService.recalculateWinChances();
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

    @Test
    void should_lock_matches_table_until_commit_when_creating_a_match() {
        List<String> lockModes = transactionTemplate.execute(status -> {
            matchService.createMatch(A, null, B, null, 10, 5, null);
            // Same connection as the transaction: a concurrent creation waits for this commit before taking its date.
            List<String> modes = jdbcTemplate.queryForList("""
                    SELECT mode FROM pg_locks
                    WHERE relation = 'kicker_matches'::regclass AND pid = pg_backend_pid()
                    """, String.class);
            status.setRollbackOnly();
            return modes;
        });

        assertThat(lockModes).contains("ShareRowExclusiveLock");
    }

    private static void assertReferenceWinChances(Map<UUID, Double> winChances) {
        assertThat(winChances).hasSize(MATCHES.size());
        for (ScenarioMatch match : MATCHES) {
            assertThat(winChances.get(match.id()))
                    .as(match.id().toString())
                    .isCloseTo(Math.clamp(match.expectedWinChanceTeamA(), 0.01, 0.99), within(1e-6));
        }
    }

    private Map<UUID, Double> winChances() {
        Map<UUID, Double> winChances = new HashMap<>();
        jdbcTemplate.query("SELECT match_id, win_chance_team_a FROM kicker_match_win_chances", row -> {
            winChances.put(row.getObject("match_id", UUID.class), row.getDouble("win_chance_team_a"));
        });
        return winChances;
    }

    private List<Map<String, Object>> eloRows() {
        return jdbcTemplate.queryForList("SELECT * FROM kicker_elo ORDER BY match_id, player_id");
    }

    private static UUID second(List<UUID> team) {
        return team.size() > 1 ? team.get(1) : null;
    }
}
