package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.PlayerMatchHistoryProjection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertEloRows;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;

// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@DataJpaTest(properties = "spring.config.location=classpath:/")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerEloRepositoryTests {
    private static final LocalDateTime DOUBLES_PLAYED_AT = LocalDateTime.of(2026, 1, 5, 12, 0);
    private static final LocalDateTime SINGLES_PLAYED_AT = DOUBLES_PLAYED_AT.plusDays(1);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerEloRepository repository;

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final UUID doubles = UUID.randomUUID();
    private final UUID singles = UUID.randomUUID();

    // Inserted in reverse order, so that the query has to sort.
    @BeforeEach
    void insertMatches() {
        List.of(a, b, c, d).forEach(player -> insertPlayer(jdbcTemplate, player));
        insertMatch(jdbcTemplate, singles, SINGLES_PLAYED_AT, c, null, a, null, 6, 10);
        insertEloRows(jdbcTemplate, singles, SINGLES_PLAYED_AT, c, 1490, 1490);
        insertEloRows(jdbcTemplate, singles, SINGLES_PLAYED_AT, a, 1520, 1520);
        insertMatch(jdbcTemplate, doubles, DOUBLES_PLAYED_AT, a, b, c, d, 10, 7);
        insertEloRows(jdbcTemplate, doubles, DOUBLES_PLAYED_AT, a, 1510, 1510);
        insertEloRows(jdbcTemplate, doubles, DOUBLES_PLAYED_AT, b, 1510, 1510);
        insertEloRows(jdbcTemplate, doubles, DOUBLES_PLAYED_AT, c, 1490, 1490);
        insertEloRows(jdbcTemplate, doubles, DOUBLES_PLAYED_AT, d, 1490, 1490);
    }

    @Test
    void should_return_history_in_order_with_teams_scores_and_global_elo() {
        List<PlayerMatchHistoryProjection> history = repository.findMatchHistoryByPlayerIdIn(List.of(a));

        assertThat(history).hasSize(2);
        PlayerMatchHistoryProjection first = history.get(0);
        assertThat(first.getPlayerId()).isEqualTo(a);
        assertThat(first.getMatchId()).isEqualTo(doubles);
        assertThat(first.getPlayedAt()).isEqualTo(DOUBLES_PLAYED_AT.atZone(ZoneId.systemDefault()).toInstant());
        assertThat(first.getScoreA()).isEqualTo(10);
        assertThat(first.getScoreB()).isEqualTo(7);
        assertThat(first.getPlayer1AId()).isEqualTo(a);
        assertThat(first.getPlayer2AId()).isEqualTo(b);
        assertThat(first.getPlayer1BId()).isEqualTo(c);
        assertThat(first.getPlayer2BId()).isEqualTo(d);
        assertThat(first.getGlobalEloAfter()).isEqualTo(1510);

        PlayerMatchHistoryProjection second = history.get(1);
        assertThat(second.getMatchId()).isEqualTo(singles);
        assertThat(second.getScoreA()).isEqualTo(6);
        assertThat(second.getScoreB()).isEqualTo(10);
        assertThat(second.getPlayer1AId()).isEqualTo(c);
        assertThat(second.getPlayer2AId()).isNull();
        assertThat(second.getPlayer1BId()).isEqualTo(a);
        assertThat(second.getPlayer2BId()).isNull();
        assertThat(second.getGlobalEloAfter()).isEqualTo(1520);
    }

    @Test
    void should_return_only_given_players() {
        List<PlayerMatchHistoryProjection> history = repository.findMatchHistoryByPlayerIdIn(List.of(b, d));

        assertThat(history).extracting(PlayerMatchHistoryProjection::getPlayerId).containsExactlyInAnyOrder(b, d);
        assertThat(history).extracting(PlayerMatchHistoryProjection::getMatchId).containsOnly(doubles);
    }

    @Test
    void should_return_history_of_all_players() {
        List<PlayerMatchHistoryProjection> history = repository.findAllMatchHistory();

        assertThat(history).extracting(PlayerMatchHistoryProjection::getPlayerId)
                .containsExactlyInAnyOrder(a, b, c, d, a, c);
        assertThat(history).extracting(PlayerMatchHistoryProjection::getMatchId)
                .containsExactly(doubles, doubles, doubles, doubles, singles, singles);
    }

    @Test
    void should_count_players_with_at_least_one_match() {
        insertPlayer(jdbcTemplate, UUID.randomUUID());

        assertThat(repository.countPlayersWithMatch()).isEqualTo(4);
    }
}
