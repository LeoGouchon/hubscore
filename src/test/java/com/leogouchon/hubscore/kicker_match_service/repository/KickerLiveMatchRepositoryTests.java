package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEvent;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEventType;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
// ddl-auto=validate, as in production: the context does not start if the entities do not match the migrations.
@DataJpaTest(properties = {"spring.config.location=classpath:/", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerLiveMatchRepositoryTests {
    private static final LocalDateTime PLAYED_AT = LocalDateTime.of(2026, 4, 1, 12, 0);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerLiveMatchRepository repository;

    @Autowired
    private KickerMatchRepository matchRepository;

    private final UUID attackerA = UUID.randomUUID();
    private final UUID defenderA = UUID.randomUUID();
    private final UUID attackerB = UUID.randomUUID();
    private final UUID defenderB = UUID.randomUUID();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final UUID liveId = UUID.randomUUID();

    @BeforeEach
    void insertMatches() {
        List.of(attackerA, defenderA, attackerB, defenderB).forEach(player -> insertPlayer(jdbcTemplate, player));
        insertMatch(jdbcTemplate, first, PLAYED_AT, attackerA, defenderA, attackerB, defenderB, 10, 4);
        insertMatch(jdbcTemplate, second, PLAYED_AT.plusDays(1), attackerA, defenderA, attackerB, defenderB, 10, 8);
    }

    @Test
    void should_store_live_match_and_events_in_order() {
        KickerLiveMatches stored = store(first, liveId);

        Map<String, Object> liveMatch = jdbcTemplate.queryForMap("SELECT * FROM kicker_live_matches");
        assertThat(liveMatch)
                .containsEntry("id", stored.getId())
                .containsEntry("match_id", first)
                .containsEntry("submission_id", liveId)
                .containsEntry("starting_attacker_a_id", attackerA)
                .containsEntry("starting_attacker_b_id", attackerB);
        List<Map<String, Object>> events =
                jdbcTemplate.queryForList("SELECT * FROM kicker_live_match_events ORDER BY event_index");
        assertThat(events).hasSize(3);
        assertEvent(events.get(0), 0, "GOAL", "A", attackerA, "ATTACKER", 1000);
        assertEvent(events.get(1), 1, "OWN_GOAL", "A", defenderB, "DEFENDER", 2000);
        assertEvent(events.get(2), 2, "POSITION_SWAP", "B", null, null, 2000);
    }

    @Test
    void should_find_live_match_by_submission_id() {
        store(first, liveId);

        assertThat(repository.existsBySubmissionId(liveId)).isTrue();
        assertThat(repository.existsBySubmissionId(UUID.randomUUID())).isFalse();
    }

    @Test
    void should_reject_duplicate_submission_id() {
        store(first, liveId);

        assertThatThrownBy(() -> store(second, liveId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_kicker_live_matches_submission_id");
    }

    @Test
    void should_reject_second_live_match_for_the_same_match() {
        store(first, liveId);

        assertThatThrownBy(() -> store(first, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_kicker_live_matches_match_id");
    }

    @ParameterizedTest
    @CsvSource({
            "PENALTY,       A, false, ,         0,  event_type",
            "GOAL,          C, false, ,         0,  team",
            "OWN_GOAL,      A, false, ,         0,  player",
            "POSITION_SWAP, A, true,  ,         0,  player",
            "GOAL,          A, false, ATTACKER, 0,  player_position",
            "GOAL,          A, true,  ATTACKER, -1, elapsed_ms"
    })
    void should_reject_invalid_event_rows(String type, String team, boolean withPlayer, String position,
                                          int elapsedMs, String constraint) {
        UUID liveMatchId = store(first, liveId).getId();
        UUID playerId = withPlayer ? attackerA : null;

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO kicker_live_match_events (live_match_id, event_index, event_type, team, player_id,
                                                      player_position, elapsed_ms)
                VALUES (?, 10, ?, ?, ?, ?, ?)
                """, liveMatchId, type, team, playerId, position, elapsedMs))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("\"chk_kicker_live_match_events_" + constraint + "\"");
    }

    @Test
    void should_delete_live_match_and_events_with_the_match() {
        store(first, liveId);

        jdbcTemplate.update("DELETE FROM kicker_matches WHERE id = ?", first);

        assertThat(count("kicker_live_matches")).isZero();
        assertThat(count("kicker_live_match_events")).isZero();
    }

    private KickerLiveMatches store(UUID matchId, UUID submissionId) {
        return repository.saveAndFlush(new KickerLiveMatches(
                matchRepository.getReferenceById(matchId), submissionId, attackerA, attackerB, List.of(
                new KickerLiveMatchEvent(KickerLiveMatchEventType.GOAL, KickerTeam.A, attackerA,
                        KickerPosition.ATTACKER, 1000),
                new KickerLiveMatchEvent(KickerLiveMatchEventType.OWN_GOAL, KickerTeam.A, defenderB,
                        KickerPosition.DEFENDER, 2000),
                new KickerLiveMatchEvent(KickerLiveMatchEventType.POSITION_SWAP, KickerTeam.B, null, null, 2000)
        )));
    }

    private static void assertEvent(Map<String, Object> row, int index, String type, String team, UUID playerId,
                                    String position, int elapsedMs) {
        assertThat(row)
                .containsEntry("event_index", index)
                .containsEntry("event_type", type)
                .containsEntry("team", team)
                .containsEntry("player_id", playerId)
                .containsEntry("player_position", position)
                .containsEntry("elapsed_ms", elapsedMs);
    }

    private Integer count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
