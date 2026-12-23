package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchEventRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.A;
import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.B;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.goal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.liveRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.ownGoal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.request;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.singlesRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.swap;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

// No @Transactional: the services commit their own transaction, as in production.
// Ignore a local ./config/application.yml (dev profile, seed data) so the test runs as in CI.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class KickerMatchServiceDefaultLiveMatchPersistenceTests {
    private static final UUID A1 = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID A2 = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID B1 = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID B2 = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final UUID LIVE_ID = UUID.fromString("00000000-0000-0000-0001-000000000001");
    private static final List<String> MATCH_TABLES = List.of("kicker_matches", "kicker_live_matches",
            "kicker_live_match_events", "kicker_elo", "kicker_elo_seasonal", "kicker_match_win_chances");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KickerMatchService matchService;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private KickerWinChanceService winChanceService;

    private Users author;

    @BeforeEach
    void setUp() {
        resetDatabase();
        author = userRepository.save(new Users("author@mail.com"));
    }

    @Test
    void should_store_doubles_live_match() {
        List<KickerLiveMatchEventRequestDTO> events = new ArrayList<>(List.of(
                goal(A, A1, 1000), swap(A, 2000), goal(A, A1, 3000), goal(B, null, 4000), swap(B, 5000),
                ownGoal(A, B2, 6000)));
        events.addAll(Collections.nCopies(7, goal(A, A2, 7000)));

        KickerMatches match = matchService.createLiveMatch(doublesRequest(10, 1, events), author);

        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kicker_matches"))
                .containsEntry("id", match.getId())
                .containsEntry("final_score_team_a", 10)
                .containsEntry("final_score_team_b", 1)
                .containsEntry("created_by", author.getId());
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kicker_live_matches"))
                .containsEntry("match_id", match.getId())
                .containsEntry("submission_id", LIVE_ID)
                .containsEntry("starting_attacker_a_id", A1)
                .containsEntry("starting_attacker_b_id", B1);
        List<Tuple> stored = storedEvents();
        assertThat(stored).hasSize(13).startsWith(
                tuple(0, "GOAL", "A", A1, "ATTACKER", 1000),
                tuple(1, "POSITION_SWAP", "A", null, null, 2000),
                tuple(2, "GOAL", "A", A1, "DEFENDER", 3000),
                tuple(3, "GOAL", "B", null, null, 4000),
                tuple(4, "POSITION_SWAP", "B", null, null, 5000),
                tuple(5, "OWN_GOAL", "A", B2, "ATTACKER", 6000));
        for (int index = 6; index < 13; index++) {
            assertThat(stored.get(index)).isEqualTo(tuple(index, "GOAL", "A", A2, "ATTACKER", 7000));
        }
    }

    @Test
    void should_store_singles_live_match_without_position() {
        matchService.createLiveMatch(singlesLiveRequest(A1), author);

        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kicker_live_matches"))
                .containsEntry("starting_attacker_a_id", null)
                .containsEntry("starting_attacker_b_id", null);
        assertThat(storedEvents()).hasSize(10).startsWith(tuple(0, "GOAL", "A", A1, null, 1000));
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT player_position FROM kicker_live_match_events",
                String.class)).containsOnlyNulls();
    }

    @Test
    void should_store_match_starting_with_three_goals_without_scorer() {
        List<KickerLiveMatchEventRequestDTO> events = new ArrayList<>(Collections.nCopies(3, goal(B, null, 0)));
        events.addAll(Collections.nCopies(10, goal(A, A1, 1000)));

        matchService.createLiveMatch(doublesRequest(10, 3, events), author);

        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kicker_matches"))
                .containsEntry("final_score_team_a", 10)
                .containsEntry("final_score_team_b", 3);
        assertThat(storedEvents()).hasSize(13).startsWith(
                tuple(0, "GOAL", "B", null, null, 0),
                tuple(1, "GOAL", "B", null, null, 0),
                tuple(2, "GOAL", "B", null, null, 0),
                tuple(3, "GOAL", "A", A1, "ATTACKER", 1000));
    }

    @Test
    void should_reject_resend_and_keep_first_match() {
        matchService.createLiveMatch(singlesLiveRequest(A1), author);
        Map<String, List<Map<String, Object>>> before = databaseState();
        Users otherUser = userRepository.save(new Users("other@mail.com"));

        assertThatThrownBy(() -> matchService.createLiveMatch(singlesLiveRequest(A1), author))
                .isInstanceOf(KickerLiveMatchAlreadyExistsException.class);
        assertThatThrownBy(() -> matchService.createLiveMatch(singlesLiveRequest(null), otherUser))
                .isInstanceOf(KickerLiveMatchAlreadyExistsException.class);

        assertThat(databaseState()).isEqualTo(before);
    }

    @Test
    void should_record_one_match_when_sent_twice_at_the_same_time() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<KickerMatches> send = () -> {
            start.await();
            return matchService.createLiveMatch(singlesLiveRequest(A1), author);
        };

        List<Future<KickerMatches>> sends;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            sends = executor.invokeAll(List.of(send, send));
        }

        assertThat(sends).extracting(Future::state)
                .containsExactlyInAnyOrder(Future.State.SUCCESS, Future.State.FAILED);
        assertThat(sends).filteredOn(sent -> sent.state() == Future.State.FAILED).singleElement()
                .satisfies(sent -> assertThat(sent.exceptionNow())
                        .isInstanceOf(KickerLiveMatchAlreadyExistsException.class));
        assertThat(count("kicker_matches")).isEqualTo(1);
        assertThat(count("kicker_live_matches")).isEqualTo(1);
        assertThat(count("kicker_live_match_events")).isEqualTo(10);
        assertThat(count("kicker_elo")).isEqualTo(2);
        assertThat(count("kicker_elo_seasonal")).isEqualTo(2);
    }

    @Test
    void should_not_store_anything_when_content_is_invalid() {
        KickerMatchRequestDTO wrongScore = liveRequest(singlesRequest(A1, B1, 10, 1), LIVE_ID, null, null,
                Collections.nCopies(10, goal(A, A1, 1000)));

        assertThatThrownBy(() -> matchService.createLiveMatch(wrongScore, author))
                .isInstanceOf(IllegalArgumentException.class);

        assertNoMatchRow();
        matchService.createLiveMatch(singlesLiveRequest(A1), author);
        assertThat(count("kicker_live_matches")).isEqualTo(1);
    }

    @Test
    void should_roll_back_everything_when_elo_fails() {
        doThrow(new IllegalStateException("ELO failure")).doCallRealMethod()
                .when(winChanceService).calculateWinChance(any());

        assertThatThrownBy(() -> matchService.createLiveMatch(singlesLiveRequest(A1), author))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("ELO failure");

        assertNoMatchRow();
        matchService.createLiveMatch(singlesLiveRequest(A1), author);
        assertThat(count("kicker_live_matches")).isEqualTo(1);
        assertThat(count("kicker_elo")).isEqualTo(2);
    }

    @Test
    void should_give_same_elo_as_a_classic_match() {
        playHistory();
        KickerMatches classic = matchService.createMatch(A1, A2, B1, B2, 10, 0, null);
        List<Map<String, Object>> classicElo = eloOf("kicker_elo", classic);
        List<Map<String, Object>> classicSeasonalElo = eloOf("kicker_elo_seasonal", classic);
        resetDatabase();
        playHistory();

        KickerMatches live = matchService.createLiveMatch(
                doublesRequest(10, 0, Collections.nCopies(10, goal(A, A1, 1000))), null);

        assertThat(classicElo).hasSize(4);
        assertThat(classicSeasonalElo).hasSize(4);
        assertThat(eloOf("kicker_elo", live)).isEqualTo(classicElo);
        assertThat(eloOf("kicker_elo_seasonal", live)).isEqualTo(classicSeasonalElo);
    }

    @Test
    void should_delete_live_match_with_the_match_and_recalculate_elo() {
        KickerMatches match = matchService.createLiveMatch(singlesLiveRequest(A1), author);

        matchService.deleteMatch(match.getId());

        assertNoMatchRow();
        assertThat(jdbcTemplate.queryForList("SELECT player_current_elo FROM player_kicker_informations",
                Integer.class)).containsOnly(1500);
        matchService.createLiveMatch(singlesLiveRequest(A1), author);
        assertThat(count("kicker_live_matches")).isEqualTo(1);
    }

    @Test
    void should_keep_live_match_when_recalculating_elo() {
        matchService.createLiveMatch(singlesLiveRequest(A1), author);
        Map<String, List<Map<String, Object>>> before = databaseState();

        matchService.recalculateElo();

        assertThat(databaseState())
                .containsEntry("kicker_live_matches", before.get("kicker_live_matches"))
                .containsEntry("kicker_live_match_events", before.get("kicker_live_match_events"));
    }

    private void resetDatabase() {
        jdbcTemplate.execute("""
                TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal, player_kicker_informations,
                         kicker_player_achievements, players, users CASCADE
                """);
        for (UUID player : List.of(A1, A2, B1, B2)) {
            insertPlayer(jdbcTemplate, player);
        }
    }

    private void playHistory() {
        matchService.createMatch(A1, null, B1, null, 10, 4, null);
        matchService.createMatch(A2, B2, A1, B1, 10, 7, null);
    }

    private static KickerMatchRequestDTO doublesRequest(int scoreA, int scoreB,
                                                        List<KickerLiveMatchEventRequestDTO> events) {
        return liveRequest(request(A1, A2, B1, B2, scoreA, scoreB), LIVE_ID, A1, B1, events);
    }

    private static KickerMatchRequestDTO singlesLiveRequest(UUID scorer) {
        return liveRequest(singlesRequest(A1, B1, 10, 0), LIVE_ID, null, null,
                Collections.nCopies(10, goal(A, scorer, 1000)));
    }

    private List<Tuple> storedEvents() {
        return jdbcTemplate.query("SELECT * FROM kicker_live_match_events ORDER BY event_index", (row, index) -> tuple(
                row.getInt("event_index"), row.getString("event_type"), row.getString("team"),
                row.getObject("player_id", UUID.class), row.getString("player_position"), row.getInt("elapsed_ms")));
    }

    private Map<String, List<Map<String, Object>>> databaseState() {
        return Stream.concat(MATCH_TABLES.stream(), Stream.of("player_kicker_informations"))
                .collect(Collectors.toMap(Function.identity(), table ->
                        jdbcTemplate.queryForList("SELECT * FROM " + table + " t ORDER BY t::text")));
    }

    private List<Map<String, Object>> eloOf(String table, KickerMatches match) {
        return jdbcTemplate.queryForList("SELECT player_id, elo_before_match, elo_after_match, elo_change FROM "
                + table + " WHERE match_id = ? ORDER BY player_id", match.getId());
    }

    private void assertNoMatchRow() {
        assertThat(MATCH_TABLES).allSatisfy(table -> assertThat(count(table)).isZero());
    }

    private Integer count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
