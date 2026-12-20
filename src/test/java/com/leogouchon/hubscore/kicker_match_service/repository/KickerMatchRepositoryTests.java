package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.GlobalStatsResponseProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.LastKickerEloByDateProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.WinChanceMatchProjection;
import com.leogouchon.hubscore.testutil.TestKickerMatchRows;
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

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
class KickerMatchRepositoryTests {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 25, 12, 0);
    private static final LocalDateTime ACTIVE_SINCE = NOW.minusDays(90);
    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 11, 23, 0, 0);
    private static final int MIN_RANKED_MATCHES = 10;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchRepository repository;

    @Test
    void should_apply_flyway_migrations_when_postgres_starts() {
        Integer facts = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mv_player_match_facts", Integer.class);

        assertThat(facts).isZero();
    }

    @Test
    void should_refuse_match_without_date() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        TestKickerMatchRows.insertPlayer(jdbcTemplate, a);
        TestKickerMatchRows.insertPlayer(jdbcTemplate, b);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at,
                                            player_one_team_a_id, player_one_team_b_id)
                VALUES (?, 10, 5, NULL, ?, ?)
                """, UUID.randomUUID(), a, b))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("created_at");
    }

    @Test
    void should_rank_only_active_players_with_enough_matches() {
        BriefCases cases = insertBriefCases();
        refreshFacts();

        Map<UUID, GlobalStatsResponseProjection> stats = globalStats();

        assertThat(stats.get(cases.active()).getRank()).isEqualTo(1);
        assertThat(stats.get(cases.returning()).getRank()).isEqualTo(2);
        assertThat(stats.get(cases.justRanked()).getRank()).isEqualTo(3);
        assertThat(stats.get(cases.inactive()).getRank()).isZero();
        assertThat(stats.get(cases.inactive()).getCurrentElo()).isEqualTo(1700);
        assertThat(stats.get(cases.newbie()).getRank()).isZero();
        assertThat(stats.get(cases.newbie()).getCurrentElo()).isNull();
    }

    @Test
    void should_rank_player_when_last_match_is_exactly_at_active_since() {
        UUID player = insertPlayer("Edge", 1500);
        insertMatches(player, 10, ACTIVE_SINCE, 1500);
        refreshFacts();

        Map<UUID, GlobalStatsResponseProjection> stats = globalStats();

        assertThat(stats.get(player).getRank()).isEqualTo(1);
    }

    @Test
    void should_return_all_players_unranked_when_nobody_is_active() {
        UUID first = insertPlayer("First", 1600);
        insertMatches(first, 10, NOW.minusDays(100), 1600);
        UUID second = insertPlayer("Second", 1500);
        insertMatches(second, 10, NOW.minusDays(100), 1500);
        refreshFacts();

        Map<UUID, GlobalStatsResponseProjection> stats = globalStats();

        assertThat(stats).containsOnlyKeys(first, second);
        assertThat(stats.values()).allSatisfy(stat -> {
            assertThat(stat.getRank()).isZero();
            assertThat(stat.getCurrentElo()).isNotNull();
        });
    }

    @Test
    void should_rank_last_week_only_players_active_at_cutoff() {
        BriefCases cases = insertBriefCases();
        refreshFacts();

        Map<UUID, LastKickerEloByDateProjection> lastWeek = lastWeekStats();

        assertThat(lastWeek.get(cases.active()).getRank()).isEqualTo(1);
        assertThat(lastWeek.get(cases.active()).getElo()).isEqualTo(1590);
        assertThat(lastWeek.get(cases.inactive()).getRank()).isNull();
        assertThat(lastWeek.get(cases.inactive()).getElo()).isEqualTo(1700);
        assertThat(lastWeek.get(cases.returning()).getRank()).isNull();
        assertThat(lastWeek.get(cases.returning()).getElo()).isEqualTo(1540);
        assertThat(lastWeek).doesNotContainKeys(cases.newbie(), cases.justRanked());
    }

    @Test
    void should_rank_last_week_player_when_last_match_is_exactly_at_active_since() {
        UUID player = insertPlayer("Edge", 1500);
        insertMatches(player, 10, CUTOFF.minusDays(90), 1500);
        refreshFacts();

        Map<UUID, LastKickerEloByDateProjection> lastWeek = lastWeekStats();

        assertThat(lastWeek.get(player).getRank()).isEqualTo(1);
    }

    // Inserted in reverse order, so that the query has to sort; ids chosen so that UUID and text orders agree.
    @Test
    void should_read_all_matches_for_win_chance_in_chronological_order() {
        UUID a = insertPlayer("A", 1500);
        UUID b = insertPlayer("B", 1500);
        UUID c = insertPlayer("C", 1500);
        UUID d = insertPlayer("D", 1500);
        UUID doubles = UUID.fromString("00000000-0000-0000-0000-000000000004");
        UUID singles = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID sameInstantFirst = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID sameInstantSecond = UUID.fromString("00000000-0000-0000-0000-000000000002");
        LocalDateTime playedAt = LocalDateTime.of(2026, 4, 1, 12, 0);
        TestKickerMatchRows.insertMatch(jdbcTemplate, sameInstantSecond, playedAt.plusDays(2), b, null, c, null, 10, 9);
        TestKickerMatchRows.insertMatch(jdbcTemplate, sameInstantFirst, playedAt.plusDays(2), d, null, a, null, 10, 0);
        TestKickerMatchRows.insertMatch(jdbcTemplate, singles, playedAt.plusDays(1), c, null, a, null, 6, 10);
        TestKickerMatchRows.insertMatch(jdbcTemplate, doubles, playedAt, a, b, c, d, 10, -3);

        List<WinChanceMatchProjection> matches = repository.findAllForWinChance();

        assertThat(matches)
                .extracting(WinChanceMatchProjection::getMatchId, WinChanceMatchProjection::getPlayedAt,
                        WinChanceMatchProjection::getScoreA, WinChanceMatchProjection::getScoreB,
                        WinChanceMatchProjection::getPlayer1AId, WinChanceMatchProjection::getPlayer2AId,
                        WinChanceMatchProjection::getPlayer1BId, WinChanceMatchProjection::getPlayer2BId)
                .containsExactly(
                        tuple(doubles, instant(playedAt), 10, -3, a, b, c, d),
                        tuple(singles, instant(playedAt.plusDays(1)), 6, 10, c, null, a, null),
                        tuple(sameInstantFirst, instant(playedAt.plusDays(2)), 10, 0, d, null, a, null),
                        tuple(sameInstantSecond, instant(playedAt.plusDays(2)), 10, 9, b, null, c, null)
                );
    }

    // Inserted in reverse order: the same-instant matches must come out by id, whatever the insertion order.
    @Test
    void should_read_matches_for_elo_recalculation_by_date_then_id() {
        UUID a = insertPlayer("A", 1500);
        UUID b = insertPlayer("B", 1500);
        UUID earlier = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID sameInstantFirst = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID sameInstantSecond = UUID.fromString("00000000-0000-0000-0000-000000000002");
        LocalDateTime playedAt = LocalDateTime.of(2026, 4, 1, 12, 0);
        TestKickerMatchRows.insertMatch(jdbcTemplate, sameInstantSecond, playedAt.plusDays(1), a, null, b, null, 10, 9);
        TestKickerMatchRows.insertMatch(jdbcTemplate, sameInstantFirst, playedAt.plusDays(1), b, null, a, null, 10, 0);
        TestKickerMatchRows.insertMatch(jdbcTemplate, earlier, playedAt, a, null, b, null, 10, 5);

        assertThat(repository.getAllByOrderByCreatedAtAsc())
                .extracting(KickerMatches::getId)
                .containsExactly(earlier, sameInstantFirst, sameInstantSecond);
    }

    private static Instant instant(LocalDateTime dateTime) {
        return dateTime.atZone(ZoneId.systemDefault()).toInstant();
    }

    private Map<UUID, LastKickerEloByDateProjection> lastWeekStats() {
        List<LastKickerEloByDateProjection> stats = repository.getLatestKickerEloByDate(
                Timestamp.valueOf(CUTOFF),
                MIN_RANKED_MATCHES,
                CUTOFF.minusDays(90)
        );
        return stats.stream()
                .collect(Collectors.toMap(LastKickerEloByDateProjection::getPlayerId, Function.identity()));
    }

    private Map<UUID, GlobalStatsResponseProjection> globalStats() {
        List<GlobalStatsResponseProjection> stats =
                repository.getGlobalKickerStats(null, null, MIN_RANKED_MATCHES, ACTIVE_SINCE);
        return stats.stream()
                .collect(Collectors.toMap(GlobalStatsResponseProjection::getPlayerId, Function.identity()));
    }

    private BriefCases insertBriefCases() {
        UUID active = insertPlayer("Active", 1600);
        insertMatches(active, 11, NOW.minusDays(3), 1590);

        UUID inactive = insertPlayer("Inactive", 1700);
        insertMatches(inactive, 10, NOW.minusDays(120), 1700);

        UUID returning = insertPlayer("Returning", 1550);
        insertMatches(returning, 10, NOW.minusDays(180), 1540);
        insertMatch(returning, NOW.minusDays(1), 1550);

        UUID newbie = insertPlayer("Newbie", 1400);
        insertMatches(newbie, 6, NOW.minusDays(1), 1400);

        UUID justRanked = insertPlayer("JustRanked", 1500);
        insertMatches(justRanked, 9, NOW.minusDays(10), 1490);
        insertMatch(justRanked, NOW.minusDays(1), 1500);

        return new BriefCases(active, inactive, returning, newbie, justRanked);
    }

    private UUID insertPlayer(String firstname, int currentElo) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO players (id, firstname, lastname) VALUES (?, ?, ?)", id, firstname, "Test");
        jdbcTemplate.update(
                "INSERT INTO player_kicker_informations (player_id, player_current_elo) VALUES (?, ?)",
                id,
                currentElo
        );
        return id;
    }

    // Only the tracked player gets ELO rows, so the opponent stays out of mv_player_match_facts.
    private void insertMatch(UUID player, LocalDateTime playedAt, int eloAfter) {
        UUID opponent = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO players (id, firstname, lastname) VALUES (?, ?, ?)", opponent, "Opponent", "Test");

        UUID match = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at,
                                            player_one_team_a_id, player_one_team_b_id)
                VALUES (?, 10, 5, ?, ?, ?)
                """, match, playedAt, player, opponent);
        jdbcTemplate.update("""
                INSERT INTO kicker_elo (match_id, player_id, elo_before_match, elo_after_match, elo_change, created_at)
                VALUES (?, ?, ?, ?, 10, ?)
                """, match, player, eloAfter - 10, eloAfter, playedAt);
        jdbcTemplate.update("""
                INSERT INTO kicker_elo_seasonal (match_id, player_id, elo_before_match, elo_after_match, elo_change,
                                                 created_at, season_year, season_quarter)
                VALUES (?, ?, ?, ?, 10, ?, ?, ?)
                """, match, player, eloAfter - 10, eloAfter, playedAt, playedAt.getYear(),
                (playedAt.getMonthValue() - 1) / 3 + 1);
    }

    private void insertMatches(UUID player, int count, LocalDateTime lastPlayedAt, int eloAfterLast) {
        for (int i = count - 1; i >= 0; i--) {
            insertMatch(player, lastPlayedAt.minusDays(i), eloAfterLast);
        }
    }

    private void refreshFacts() {
        jdbcTemplate.execute("REFRESH MATERIALIZED VIEW mv_player_match_facts");
    }

    private record BriefCases(UUID active, UUID inactive, UUID returning, UUID newbie, UUID justRanked) {
    }
}
