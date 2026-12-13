package com.leogouchon.hubscore.kicker_match_service.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementLevelResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.testutil.SwitchableTestAchievementRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// No @Transactional: the services commit their own transaction, as in production (evaluation after the commit).
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureMockMvc
@Import(KickerMatchServiceDefaultAchievementTests.TestRuleConfig.class)
class KickerMatchServiceDefaultAchievementTests {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-00000000000d");
    private static final List<String> CATALOGUE = List.of("MATCHES_PLAYED", "WINS", "DISTINCT_PARTNERS", "ELO_PEAK",
            "SEASON_CHAMPION", "SEASON_TOP_TWO", "SEASON_TOP_THREE", SwitchableTestAchievementRule.CODE);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @TestConfiguration
    static class TestRuleConfig {
        @Bean
        SwitchableTestAchievementRule switchableTestAchievementRule() {
            return new SwitchableTestAchievementRule();
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchService matchService;

    @Autowired
    private KickerPlayerAchievementRepository achievementRepository;

    @Autowired
    private SwitchableTestAchievementRule testRule;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        testRule.setFailing(false);
        jdbcTemplate.execute("""
                TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, player_kicker_informations,
                         kicker_player_achievements, players CASCADE
                """);
        for (UUID player : List.of(A, B, C, D)) {
            insertPlayer(jdbcTemplate, player);
        }
    }

    @Test
    void should_unlock_level_dated_from_tenth_match_when_match_is_created() {
        for (int i = 0; i < 9; i++) {
            matchService.createMatch(A, null, B, null, 10, 5, null);
        }
        assertThat(achievementsOf(A).get("ELO_PEAK").getCurrentValue()).isNull();
        assertThat(achievementsOf(A).get("MATCHES_PLAYED").getUnlockedLevels()).isEmpty();

        KickerMatches tenth = matchService.createMatch(A, null, B, null, 10, 5, null);

        Map<String, KickerPlayerAchievements> playerA = achievementsOf(A);
        assertThat(playerA.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(10);
        assertThat(playerA.get("MATCHES_PLAYED").getUnlockedLevels()).isEqualTo(Map.of(1, createdAt(tenth)));
        assertThat(playerA.get("WINS").getCurrentValue()).isEqualTo(10);
        assertThat(playerA.get("WINS").getUnlockedLevels()).isEqualTo(Map.of(1, createdAt(tenth)));
        assertThat(playerA.get("ELO_PEAK").getCurrentValue()).isGreaterThan(1500);
        Map<String, KickerPlayerAchievements> playerB = achievementsOf(B);
        assertThat(playerB.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(10);
        assertThat(playerB.get("WINS").getCurrentValue()).isZero();
        assertThat(playerB.get("WINS").getUnlockedLevels()).isEmpty();
    }

    @Test
    void should_realign_every_player_when_match_is_deleted() {
        KickerMatches firstOfA = matchService.createMatch(A, null, B, null, 10, 5, null);
        for (int i = 0; i < 9; i++) {
            matchService.createMatch(A, null, B, null, 10, 5, null);
        }
        for (int i = 0; i < 3; i++) {
            matchService.createMatch(C, null, D, null, 10, 7, null);
        }
        falsifyMatchesPlayedOf(C);

        matchService.deleteMatch(firstOfA.getId());

        Map<String, KickerPlayerAchievements> playerA = achievementsOf(A);
        assertThat(playerA.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(9);
        assertThat(playerA.get("MATCHES_PLAYED").getUnlockedLevels()).isEmpty();
        assertThat(playerA.get("ELO_PEAK").getCurrentValue()).isNull();
        Map<String, KickerPlayerAchievements> playerC = achievementsOf(C);
        assertThat(playerC.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(3);
        assertThat(playerC.get("MATCHES_PLAYED").getUnlockedLevels()).isEmpty();
    }

    // Codes of the first catalogue, replaced by SEASON_TOP_TWO and SEASON_TOP_THREE: a database may still hold them.
    @Test
    void should_remove_former_season_codes_when_elo_is_recalculated() {
        matchService.createMatch(A, null, B, null, 10, 5, null);
        List<UUID> formerAchievements = List.of(
                insertAchievementWithLevel(A, "SEASON_RUNNER_UP"),
                insertAchievementWithLevel(A, "SEASON_THIRD")
        );

        matchService.recalculateElo();

        assertThat(achievementsOf(A)).containsOnlyKeys(CATALOGUE);
        for (UUID achievementId : formerAchievements) {
            assertThat(count("""
                    SELECT COUNT(*) FROM kicker_player_achievement_levels WHERE player_achievement_id = ?
                    """, achievementId)).isZero();
        }
    }

    @Test
    void should_keep_match_and_elo_when_evaluation_fails_after_creation() {
        testRule.setFailing(true);

        KickerMatches match = matchService.createMatch(A, null, B, null, 10, 5, null);

        assertThat(match.getId()).isNotNull();
        assertThat(count("SELECT COUNT(*) FROM kicker_matches WHERE id = ?", match.getId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM kicker_elo WHERE match_id = ?", match.getId())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM kicker_elo_seasonal WHERE match_id = ?", match.getId())).isEqualTo(2);
        assertThat(achievementRepository.findAllByPlayerIdIn(List.of(A, B))).isEmpty();
    }

    @Test
    void should_repair_achievements_at_next_match_after_failed_evaluation() {
        testRule.setFailing(true);
        KickerMatches first = matchService.createMatch(A, null, B, null, 10, 5, null);
        testRule.setFailing(false);

        KickerMatches second = matchService.createMatch(A, null, B, null, 10, 5, null);

        Map<String, KickerPlayerAchievements> playerA = achievementsOf(A);
        assertThat(playerA.get(SwitchableTestAchievementRule.CODE).getUnlockedLevels())
                .isEqualTo(Map.of(1, createdAt(first), 2, createdAt(second)));
        assertThat(playerA.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(2);
    }

    @Test
    void should_keep_match_when_evaluation_fails_during_deletion() {
        KickerMatches first = matchService.createMatch(A, null, B, null, 10, 5, null);
        matchService.createMatch(A, null, B, null, 10, 5, null);
        testRule.setFailing(true);

        assertThatThrownBy(() -> matchService.deleteMatch(first.getId()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(count("SELECT COUNT(*) FROM kicker_matches WHERE id = ?", first.getId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM kicker_elo WHERE match_id = ?", first.getId())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM kicker_elo_seasonal WHERE match_id = ?", first.getId())).isEqualTo(2);
    }

    @Test
    void should_compute_same_elo_at_creation_as_full_recalculation() {
        matchService.createMatch(A, B, C, D, 10, 6, null);
        matchService.createMatch(A, null, C, null, 10, 8, null);
        matchService.createMatch(B, D, A, C, 10, 9, null);
        matchService.createMatch(C, null, D, null, 4, 10, null);
        Map<String, List<Map<String, Object>>> atCreation = eloSnapshot();

        matchService.recalculateElo();

        assertThat(eloSnapshot()).isEqualTo(atCreation);
        assertThat(atCreation.get("global")).hasSize(12);
        assertThat(atCreation.get("seasonal")).hasSize(12);
    }

    // A rule known only to this test: added without migration, evaluated, stored and read like the others.
    @Test
    void should_evaluate_store_and_return_rule_added_only_in_test() throws Exception {
        KickerMatches first = matchService.createMatch(A, null, B, null, 10, 5, null);
        KickerMatches second = matchService.createMatch(A, null, B, null, 10, 5, null);

        String body = mockMvc.perform(get("/api/v1/kicker/players/{playerId}/achievements", A))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<KickerAchievementResponseDTO> achievements = objectMapper.readValue(body, new TypeReference<>() {
        });
        assertThat(achievements).extracting(KickerAchievementResponseDTO::code).containsExactlyElementsOf(CATALOGUE);
        KickerAchievementResponseDTO testAchievement = achievements.get(7);
        assertThat(testAchievement.level()).isEqualTo(2);
        assertThat(testAchievement.currentValue()).isEqualTo(2);
        assertThat(testAchievement.levels()).extracting(KickerAchievementLevelResponseDTO::unlockedAt)
                .containsExactly(createdAt(first), createdAt(second));
        assertThat(count("""
                SELECT COUNT(*) FROM kicker_player_achievements WHERE player_id = ? AND achievement_code = 'TEST_ACHIEVEMENT'
                """, A)).isEqualTo(1);
    }

    // A, B and C have a match, D has none: D counts for no level but sees the same shares as A.
    @Test
    void should_return_share_of_players_with_match_for_each_level() throws Exception {
        matchService.createMatch(A, null, B, null, 10, 5, null);
        matchService.createMatch(A, null, B, null, 10, 5, null);
        matchService.createMatch(A, null, C, null, 10, 5, null);

        for (UUID player : List.of(D, A)) {
            Map<String, KickerAchievementResponseDTO> achievements = achievementsFromEndpoint(player);
            assertThat(achievements.get(SwitchableTestAchievementRule.CODE).levels())
                    .extracting(KickerAchievementLevelResponseDTO::unlockedRatio)
                    .containsExactly(1.0, 2d / 3);
            assertThat(achievements.get("MATCHES_PLAYED").levels().get(0).unlockedRatio()).isZero();
        }
    }

    private Map<String, KickerPlayerAchievements> achievementsOf(UUID player) {
        return achievementRepository.findAllByPlayerIdIn(List.of(player)).stream()
                .collect(Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity()));
    }

    private Map<String, KickerAchievementResponseDTO> achievementsFromEndpoint(UUID player) throws Exception {
        String body = mockMvc.perform(get("/api/v1/kicker/players/{playerId}/achievements", player))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<KickerAchievementResponseDTO> achievements = objectMapper.readValue(body, new TypeReference<>() {
        });
        return achievements.stream()
                .collect(Collectors.toMap(KickerAchievementResponseDTO::code, Function.identity()));
    }

    private Instant createdAt(KickerMatches match) {
        return jdbcTemplate.queryForObject("SELECT created_at FROM kicker_matches WHERE id = ?", Timestamp.class,
                match.getId()).toInstant();
    }

    // A stale value and three levels that the history does not justify.
    private void falsifyMatchesPlayedOf(UUID player) {
        UUID achievementId = jdbcTemplate.queryForObject("""
                SELECT id FROM kicker_player_achievements WHERE player_id = ? AND achievement_code = 'MATCHES_PLAYED'
                """, UUID.class, player);
        jdbcTemplate.update("UPDATE kicker_player_achievements SET current_value = 99 WHERE id = ?", achievementId);
        for (int level = 1; level <= 3; level++) {
            jdbcTemplate.update("""
                    INSERT INTO kicker_player_achievement_levels (player_achievement_id, level, unlocked_at)
                    VALUES (?, ?, NOW())
                    """, achievementId, level);
        }
    }

    private UUID insertAchievementWithLevel(UUID player, String code) {
        UUID achievementId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO kicker_player_achievements (id, player_id, achievement_code, current_value, version)
                VALUES (?, ?, ?, 1, 0)
                """, achievementId, player, code);
        jdbcTemplate.update("""
                INSERT INTO kicker_player_achievement_levels (player_achievement_id, level, unlocked_at)
                VALUES (?, 1, NOW())
                """, achievementId);
        return achievementId;
    }

    private Integer count(String sql, UUID id) {
        return jdbcTemplate.queryForObject(sql, Integer.class, id);
    }

    private Map<String, List<Map<String, Object>>> eloSnapshot() {
        return Map.of(
                "global", jdbcTemplate.queryForList("""
                        SELECT match_id, player_id, elo_before_match, elo_after_match, elo_change
                        FROM kicker_elo ORDER BY match_id, player_id
                        """),
                "seasonal", jdbcTemplate.queryForList("""
                        SELECT match_id, player_id, elo_before_match, elo_after_match, elo_change, season_year,
                               season_quarter
                        FROM kicker_elo_seasonal ORDER BY match_id, player_id
                        """)
        );
    }
}
