package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.GlobalStatsResponseProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.SeasonPodiumProjection;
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
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertEloRows;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertRankedMatches;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@DataJpaTest(properties = "spring.config.location=classpath:/")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerEloSeasonalRepositoryTests {
    private static final LocalDateTime CURRENT_SEASON_START = LocalDateTime.of(2026, 4, 1, 0, 0);
    private static final LocalDateTime END_OF_Q1_2026 = LocalDateTime.of(2026, 3, 20, 12, 0);
    private static final int MIN_RANKED_MATCHES = 10;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerEloSeasonalRepository repository;

    @Test
    void should_find_same_podium_as_displayed_season_ranking() {
        UUID a = rankedPlayer(10, END_OF_Q1_2026, 1600);
        UUID b = rankedPlayer(10, END_OF_Q1_2026, 1600);
        UUID c = rankedPlayer(10, END_OF_Q1_2026, 1550);
        rankedPlayer(10, END_OF_Q1_2026, 1500);
        rankedPlayer(9, END_OF_Q1_2026, 1700);
        rankedPlayer(5, LocalDateTime.of(2025, 12, 10, 12, 0), 1650);
        jdbcTemplate.execute("REFRESH MATERIALIZED VIEW mv_player_match_facts");

        Map<UUID, Integer> podium = podium(2026, 1);

        assertThat(podium).isEqualTo(Map.of(a, 1, b, 1, c, 3));
        assertThat(podium).isEqualTo(displayedPodium(2026, 1));
        assertThat(podium(2025, 4)).isEmpty();
        assertThat(displayedPodium(2025, 4)).isEmpty();
    }

    @Test
    void should_share_second_place_and_skip_third_when_tied() {
        UUID first = rankedPlayer(10, END_OF_Q1_2026, 1600);
        UUID second = rankedPlayer(10, END_OF_Q1_2026, 1550);
        UUID otherSecond = rankedPlayer(10, END_OF_Q1_2026, 1550);
        rankedPlayer(10, END_OF_Q1_2026, 1500);
        jdbcTemplate.execute("REFRESH MATERIALIZED VIEW mv_player_match_facts");

        Map<UUID, Integer> podium = podium(2026, 1);

        assertThat(podium).isEqualTo(Map.of(first, 1, second, 2, otherSecond, 2));
        assertThat(podium).isEqualTo(displayedPodium(2026, 1));
    }

    @Test
    void should_award_only_existing_places_when_less_than_three_ranked() {
        UUID first = rankedPlayer(10, END_OF_Q1_2026, 1600);
        UUID second = rankedPlayer(10, END_OF_Q1_2026, 1550);
        jdbcTemplate.execute("REFRESH MATERIALIZED VIEW mv_player_match_facts");

        Map<UUID, Integer> podium = podium(2026, 1);

        assertThat(podium).isEqualTo(Map.of(first, 1, second, 2));
        assertThat(podium).isEqualTo(displayedPodium(2026, 1));
    }

    @Test
    void should_rank_by_elo_after_last_match_of_season() {
        UUID fallen = rankedPlayer(10, END_OF_Q1_2026.minusDays(5), 1700);
        insertSingleMatch(fallen, END_OF_Q1_2026, 1500);
        UUID steady = rankedPlayer(10, END_OF_Q1_2026, 1600);
        jdbcTemplate.execute("REFRESH MATERIALIZED VIEW mv_player_match_facts");

        Map<UUID, Integer> podium = podium(2026, 1);

        assertThat(podium).isEqualTo(Map.of(steady, 1, fallen, 2));
        assertThat(podium).isEqualTo(displayedPodium(2026, 1));
    }

    @Test
    void should_ignore_current_season() {
        rankedPlayer(10, CURRENT_SEASON_START.plusDays(20), 1600);
        UUID finished = rankedPlayer(10, END_OF_Q1_2026, 1500);

        assertThat(repository.findSeasonPodiums(CURRENT_SEASON_START, MIN_RANKED_MATCHES))
                .extracting(SeasonPodiumProjection::getPlayerId, SeasonPodiumProjection::getSeasonYear,
                        SeasonPodiumProjection::getSeasonQuarter, SeasonPodiumProjection::getPlace)
                .containsExactly(tuple(finished, 2026, 1, 1));
    }

    private UUID rankedPlayer(int matches, LocalDateTime lastPlayedAt, int seasonalEloAfterLast) {
        UUID player = UUID.randomUUID();
        insertPlayer(jdbcTemplate, player);
        insertRankedMatches(jdbcTemplate, player, matches, lastPlayedAt, seasonalEloAfterLast);
        return player;
    }

    private void insertSingleMatch(UUID player, LocalDateTime playedAt, int eloAfter) {
        UUID opponent = UUID.randomUUID();
        insertPlayer(jdbcTemplate, opponent);
        UUID match = UUID.randomUUID();
        insertMatch(jdbcTemplate, match, playedAt, player, null, opponent, null, 5, 10);
        insertEloRows(jdbcTemplate, match, playedAt, player, eloAfter, eloAfter);
    }

    private Map<UUID, Integer> podium(int year, int quarter) {
        return repository.findSeasonPodiums(CURRENT_SEASON_START, MIN_RANKED_MATCHES).stream()
                .filter(row -> row.getSeasonYear() == year && row.getSeasonQuarter() == quarter)
                .collect(Collectors.toMap(SeasonPodiumProjection::getPlayerId, SeasonPodiumProjection::getPlace));
    }

    private Map<UUID, Integer> displayedPodium(int year, int quarter) {
        return repository.getSeasonPlayerStats(year, quarter, MIN_RANKED_MATCHES).stream()
                .filter(row -> row.getRank() >= 1 && row.getRank() <= 3)
                .collect(Collectors.toMap(GlobalStatsResponseProjection::getPlayerId,
                        GlobalStatsResponseProjection::getRank));
    }
}
