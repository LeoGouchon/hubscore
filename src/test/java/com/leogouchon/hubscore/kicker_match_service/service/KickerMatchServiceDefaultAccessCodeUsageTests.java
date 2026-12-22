package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertEloRows;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// No @Transactional: the services commit their own transaction, as in production.
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerMatchServiceDefaultAccessCodeUsageTests {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-00000000000d");
    private static final UUID UNKNOWN = UUID.fromString("00000000-0000-0000-0000-0000000000ff");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchService matchService;

    @Autowired
    private KickerMatchAccessCodeService accessCodeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private KickerPlayerAchievementRepository achievementRepository;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, player_kicker_informations,
                         kicker_player_achievements, kicker_match_access_codes, players, users CASCADE
                """);
        for (UUID player : List.of(A, B, C, D)) {
            insertPlayer(jdbcTemplate, player);
        }
        Users admin = userRepository.save(new Users("admin@mail.com"));
        accessCodeService.createCode("PUBLIC1", 8, null, admin);
    }

    @Test
    void should_count_usage_when_match_is_created_with_code() {
        KickerMatches match = matchService.createMatchWithCode("public1", request(A, B, C, D));

        Map<String, Object> code = accessCode();
        assertThat(code.get("usage_count")).isEqualTo(1);
        assertThat(code.get("last_used_at")).isEqualTo(createdAt(match));
        assertThat(count("SELECT COUNT(*) FROM kicker_elo WHERE match_id = ?", match.getId())).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM kicker_elo_seasonal WHERE match_id = ?", match.getId())).isEqualTo(4);
        for (UUID player : List.of(A, B, C, D)) {
            Integer globalElo = eloAfter("kicker_elo", match, player);
            assertThat(eloAfter("kicker_elo_seasonal", match, player)).isEqualTo(globalElo);
            Map<String, Object> info = jdbcTemplate.queryForMap("""
                    SELECT player_current_elo, player_current_seasonal_elo FROM player_kicker_informations
                    WHERE player_id = ?
                    """, player);
            assertThat(info.get("player_current_elo")).isEqualTo(globalElo);
            assertThat(info.get("player_current_seasonal_elo")).isEqualTo(globalElo);
            assertThat(matchesPlayedOf(player)).isEqualTo(1);
        }
    }

    @Test
    void should_count_two_usages_when_two_matches_use_the_same_code() {
        matchService.createMatchWithCode("public1", request(A, null, B, null));
        matchService.createMatchWithCode("public1", request(C, null, D, null));

        assertThat(accessCode().get("usage_count")).isEqualTo(2);
    }

    @Test
    void should_not_count_usage_when_match_creation_fails() {
        assertThatThrownBy(() -> matchService.createMatchWithCode("public1", request(UNKNOWN, null, B, null)))
                .isInstanceOf(IllegalArgumentException.class);

        Map<String, Object> code = accessCode();
        assertThat(code.get("usage_count")).isEqualTo(0);
        assertThat(code.get("last_used_at")).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM kicker_matches", Integer.class)).isZero();
    }

    @Test
    void should_keep_global_and_seasonal_elo_apart_when_players_have_history() {
        // a match of A in the previous season (seasons are cut in the JVM time zone, as KickerSeason does)
        LocalDateTime lastSeason = LocalDateTime.now().minusMonths(3).withDayOfMonth(15).withHour(12);
        UUID opponent = UUID.randomUUID();
        insertPlayer(jdbcTemplate, opponent);
        UUID pastMatch = UUID.randomUUID();
        insertMatch(jdbcTemplate, pastMatch, lastSeason, A, null, opponent, null, 10, 5);
        insertEloRows(jdbcTemplate, pastMatch, lastSeason, A, 1600, 1550);
        jdbcTemplate.update("""
                INSERT INTO player_kicker_informations (player_id, player_current_elo, player_current_seasonal_elo,
                                                        version)
                VALUES (?, 1600, 1550, 0)
                """, A);

        KickerMatches oneVsOne = matchService.createMatchWithCode("public1", request(A, null, B, null));
        KickerMatches twoVsTwo = matchService.createMatchWithCode("public1", request(A, B, C, D));

        assertThat(accessCode().get("usage_count")).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM player_kicker_informations", Integer.class))
                .isEqualTo(4);
        assertThat(eloBefore("kicker_elo", oneVsOne, A)).isEqualTo(1600);
        assertThat(eloBefore("kicker_elo_seasonal", oneVsOne, A)).isEqualTo(1500);
        for (UUID player : List.of(A, B, C, D)) {
            Map<String, Object> info = jdbcTemplate.queryForMap("""
                    SELECT player_current_elo, player_current_seasonal_elo FROM player_kicker_informations
                    WHERE player_id = ?
                    """, player);
            assertThat(info.get("player_current_elo")).isEqualTo(eloAfter("kicker_elo", twoVsTwo, player));
            assertThat(info.get("player_current_seasonal_elo"))
                    .isEqualTo(eloAfter("kicker_elo_seasonal", twoVsTwo, player));
        }
        Map<String, Object> infoA = jdbcTemplate.queryForMap("""
                SELECT player_current_elo, player_current_seasonal_elo FROM player_kicker_informations
                WHERE player_id = ?
                """, A);
        assertThat(infoA.get("player_current_elo")).isNotEqualTo(infoA.get("player_current_seasonal_elo"));
    }

    private KickerMatchRequestDTO request(UUID player1A, UUID player2A, UUID player1B, UUID player2B) {
        KickerMatchRequestDTO request = new KickerMatchRequestDTO();
        request.setPlayer1AId(player1A);
        request.setPlayer2AId(player2A);
        request.setPlayer1BId(player1B);
        request.setPlayer2BId(player2B);
        request.setScoreA(10);
        request.setScoreB(6);
        return request;
    }

    private Map<String, Object> accessCode() {
        return jdbcTemplate.queryForMap(
                "SELECT usage_count, last_used_at FROM kicker_match_access_codes WHERE code = 'PUBLIC1'");
    }

    private Timestamp createdAt(KickerMatches match) {
        return jdbcTemplate.queryForObject("SELECT created_at FROM kicker_matches WHERE id = ?", Timestamp.class,
                match.getId());
    }

    private Integer eloAfter(String table, KickerMatches match, UUID player) {
        return jdbcTemplate.queryForObject(
                "SELECT elo_after_match FROM " + table + " WHERE match_id = ? AND player_id = ?", Integer.class,
                match.getId(), player);
    }

    private Integer eloBefore(String table, KickerMatches match, UUID player) {
        return jdbcTemplate.queryForObject(
                "SELECT elo_before_match FROM " + table + " WHERE match_id = ? AND player_id = ?", Integer.class,
                match.getId(), player);
    }

    private Integer matchesPlayedOf(UUID player) {
        return achievementRepository.findAllByPlayerIdIn(List.of(player)).stream()
                .filter(achievement -> "MATCHES_PLAYED".equals(achievement.getAchievementCode()))
                .map(KickerPlayerAchievements::getCurrentValue)
                .findFirst()
                .orElseThrow();
    }

    private Integer count(String sql, UUID id) {
        return jdbcTemplate.queryForObject(sql, Integer.class, id);
    }
}
