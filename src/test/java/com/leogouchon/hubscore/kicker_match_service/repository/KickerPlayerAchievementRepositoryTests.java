package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.AchievementLevelUnlockCountProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@DataJpaTest(properties = "spring.config.location=classpath:/")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerPlayerAchievementRepositoryTests {
    private static final Instant FIRST = Instant.parse("2025-03-04T12:31:00Z");
    private static final Instant SECOND = Instant.parse("2025-06-18T17:02:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private KickerPlayerAchievementRepository repository;

    @Test
    void should_reload_achievements_with_levels_and_null_value() {
        UUID player = insertPlayer();
        KickerPlayerAchievements wins = new KickerPlayerAchievements(player, "WINS");
        wins.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));
        KickerPlayerAchievements eloPeak = new KickerPlayerAchievements(player, "ELO_PEAK");
        eloPeak.applyEvaluation(null, Map.of());
        repository.saveAll(List.of(wins, eloPeak));
        entityManager.flush();
        entityManager.clear();

        Map<String, KickerPlayerAchievements> reloaded = repository.findAllByPlayerIdIn(List.of(player)).stream()
                .collect(Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity()));

        assertThat(reloaded).containsOnlyKeys("WINS", "ELO_PEAK");
        assertThat(reloaded.get("WINS").getCurrentValue()).isEqualTo(37);
        assertThat(reloaded.get("WINS").getUnlockedLevels())
                .containsExactlyInAnyOrderEntriesOf(Map.of(1, FIRST, 2, SECOND));
        assertThat(reloaded.get("ELO_PEAK").getCurrentValue()).isNull();
        assertThat(reloaded.get("ELO_PEAK").getUnlockedLevels()).isEmpty();
    }

    @Test
    void should_reject_second_achievement_with_same_code_for_player() {
        UUID player = insertPlayer();
        repository.saveAndFlush(new KickerPlayerAchievements(player, "WINS"));

        KickerPlayerAchievements duplicate = new KickerPlayerAchievements(player, "WINS");

        assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void should_delete_achievements_and_levels_when_player_is_deleted() {
        UUID player = insertPlayer();
        KickerPlayerAchievements wins = new KickerPlayerAchievements(player, "WINS");
        wins.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));
        repository.saveAndFlush(wins);

        jdbcTemplate.update("DELETE FROM players WHERE id = ?", player);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM kicker_player_achievements", Integer.class))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM kicker_player_achievement_levels", Integer.class))
                .isZero();
    }

    @Test
    void should_count_players_by_code_and_level() {
        UUID first = insertPlayer();
        UUID second = insertPlayer();
        UUID third = insertPlayer();
        KickerPlayerAchievements firstWins = new KickerPlayerAchievements(first, "WINS");
        firstWins.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));
        KickerPlayerAchievements secondWins = new KickerPlayerAchievements(second, "WINS");
        secondWins.applyEvaluation(12, Map.of(1, FIRST));
        KickerPlayerAchievements secondEloPeak = new KickerPlayerAchievements(second, "ELO_PEAK");
        secondEloPeak.applyEvaluation(null, Map.of());
        KickerPlayerAchievements thirdMatchesPlayed = new KickerPlayerAchievements(third, "MATCHES_PLAYED");
        thirdMatchesPlayed.applyEvaluation(10, Map.of(1, SECOND));
        repository.saveAllAndFlush(List.of(firstWins, secondWins, secondEloPeak, thirdMatchesPlayed));

        List<AchievementLevelUnlockCountProjection> counts = repository.countUnlockedPlayersByCodeAndLevel();

        assertThat(counts)
                .extracting(AchievementLevelUnlockCountProjection::getAchievementCode,
                        AchievementLevelUnlockCountProjection::getLevel,
                        AchievementLevelUnlockCountProjection::getPlayerCount)
                .containsExactlyInAnyOrder(
                        tuple("WINS", 1, 2L),
                        tuple("WINS", 2, 1L),
                        tuple("MATCHES_PLAYED", 1, 1L));
    }

    private UUID insertPlayer() {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO players (id, firstname, lastname) VALUES (?, ?, ?)", id, "Player", "Test");
        return id;
    }
}
