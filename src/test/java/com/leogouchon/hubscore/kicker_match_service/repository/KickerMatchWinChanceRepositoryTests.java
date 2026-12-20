package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@DataJpaTest(properties = "spring.config.location=classpath:/")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerMatchWinChanceRepositoryTests {
    private static final LocalDateTime PLAYED_AT = LocalDateTime.of(2026, 4, 1, 12, 0);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchWinChanceRepository repository;

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @BeforeEach
    void insertMatches() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List.of(a, b).forEach(player -> insertPlayer(jdbcTemplate, player));
        insertMatch(jdbcTemplate, first, PLAYED_AT, a, null, b, null, 10, 4);
        insertMatch(jdbcTemplate, second, PLAYED_AT.plusDays(1), b, null, a, null, 10, 8);
    }

    @Test
    void should_insert_and_read_win_chances() {
        repository.insertAll(List.of(new KickerMatchWinChances(first, 0.73), new KickerMatchWinChances(second, 0.01)));

        List<KickerMatchWinChances> rows = repository.findAllById(List.of(first, second));

        assertThat(rows)
                .extracting(KickerMatchWinChances::getMatchId, KickerMatchWinChances::getWinChanceTeamA)
                .containsExactlyInAnyOrder(
                        tuple(first, 0.73),
                        tuple(second, 0.01)
                );
    }

    @Test
    void should_reject_win_chance_out_of_bounds() {
        List<KickerMatchWinChances> rows = List.of(new KickerMatchWinChances(first, 0.995));

        assertThatThrownBy(() -> repository.insertAll(rows)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void should_delete_win_chance_with_its_match() {
        repository.insertAll(List.of(new KickerMatchWinChances(first, 0.6), new KickerMatchWinChances(second, 0.4)));

        jdbcTemplate.update("DELETE FROM kicker_matches WHERE id = ?", first);

        List<UUID> remaining = jdbcTemplate.queryForList("SELECT match_id FROM kicker_match_win_chances", UUID.class);
        assertThat(remaining).containsExactly(second);
    }
}
