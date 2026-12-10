package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertRankedMatches;
import static org.assertj.core.api.Assertions.assertThat;

// No @Transactional: the service commits its own transaction, as in production.
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerAchievementEvaluationServiceDefaultCatchUpTests {
    private static final Instant NOW = Instant.parse("2026-04-15T12:00:00Z");
    private static final LocalDateTime LAST_MATCH_OF_Q1 = LocalDateTime.of(2026, 3, 20, 12, 0);
    private static final KickerSeason Q1_2026 = new KickerSeason(2026, 1);

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerAchievementEvaluationService evaluationService;

    @Autowired
    private KickerPlayerAchievementRepository achievementRepository;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, player_kicker_informations,
                         kicker_player_achievements, players CASCADE
                """);
        for (UUID player : List.of(A, B, C)) {
            insertPlayer(jdbcTemplate, player);
        }
    }

    @Test
    void should_award_historical_levels_when_catching_up() {
        insertRankedMatches(jdbcTemplate, A, 10, LAST_MATCH_OF_Q1, 1600);

        evaluationService.evaluateAllPlayers();

        Map<String, KickerPlayerAchievements> achievements = achievementsOf(A);
        assertThat(achievements.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(10);
        assertThat(achievements.get("MATCHES_PLAYED").getUnlockedLevels())
                .isEqualTo(Map.of(1, LAST_MATCH_OF_Q1.atZone(ZoneId.systemDefault()).toInstant()));
        assertThat(achievements.get("SEASON_CHAMPION").getCurrentValue()).isEqualTo(1);
        assertThat(achievements.get("SEASON_CHAMPION").getUnlockedLevels()).isEqualTo(Map.of(1, Q1_2026.end()));
        assertThat(achievements.get("ELO_PEAK").getCurrentValue()).isEqualTo(1600);
        assertThat(achievements.get("ELO_PEAK").getUnlockedLevels()).containsOnlyKeys(1, 2);
        // The opponents of A have no ELO row: they are not evaluated.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT player_id) FROM kicker_player_achievements", Integer.class)).isEqualTo(1);
    }

    @Test
    void should_change_nothing_when_catching_up_twice() {
        insertRankedMatches(jdbcTemplate, A, 10, LAST_MATCH_OF_Q1, 1600);
        insertRankedMatches(jdbcTemplate, B, 12, LAST_MATCH_OF_Q1, 1550);
        evaluationService.evaluateAllPlayers();
        Snapshot first = snapshot();

        evaluationService.evaluateAllPlayers();

        assertThat(snapshot()).isEqualTo(first);
        assertThat(first.achievements()).isNotEmpty();
        assertThat(first.levels()).isNotEmpty();
    }

    @Test
    void should_award_last_finished_season_podium() {
        insertRankedMatches(jdbcTemplate, A, 10, LAST_MATCH_OF_Q1, 1600);
        insertRankedMatches(jdbcTemplate, B, 10, LAST_MATCH_OF_Q1, 1550);
        insertRankedMatches(jdbcTemplate, C, 9, LAST_MATCH_OF_Q1, 1700);

        evaluationService.evaluateLastFinishedSeasonPodium();

        assertThat(achievementsOf(A).get("SEASON_CHAMPION").getUnlockedLevels()).isEqualTo(Map.of(1, Q1_2026.end()));
        assertThat(achievementsOf(B).get("SEASON_RUNNER_UP").getUnlockedLevels()).isEqualTo(Map.of(1, Q1_2026.end()));
        assertThat(achievementsOf(C)).isEmpty();
        Snapshot first = snapshot();

        evaluationService.evaluateLastFinishedSeasonPodium();

        assertThat(snapshot()).isEqualTo(first);
    }

    private Map<String, KickerPlayerAchievements> achievementsOf(UUID player) {
        return achievementRepository.findAllByPlayerIdIn(List.of(player)).stream()
                .collect(Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity()));
    }

    private Snapshot snapshot() {
        return new Snapshot(
                jdbcTemplate.queryForList("""
                        SELECT id, player_id, achievement_code, current_value, version
                        FROM kicker_player_achievements ORDER BY player_id, achievement_code
                        """),
                jdbcTemplate.queryForList("""
                        SELECT player_achievement_id, level, unlocked_at
                        FROM kicker_player_achievement_levels ORDER BY player_achievement_id, level
                        """)
        );
    }

    private record Snapshot(List<Map<String, Object>> achievements, List<Map<String, Object>> levels) {
    }
}
