package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchEventRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEvent;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition.ATTACKER;
import static com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition.DEFENDER;
import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.A;
import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.B;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.goal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.liveRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.ownGoal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.request;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.singlesRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveMatchTimelineTests {
    private static final UUID LIVE_ID = UUID.randomUUID();
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID ADAM = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();
    private static final UUID BEA = UUID.randomUUID();

    @Test
    void should_accept_10_9_after_9_9() {
        List<KickerLiveMatchEventRequestDTO> events = events(goals(A, 9), goals(B, 9), goals(A, 1));

        assertThat(resolveDoubles(10, 9, events)).hasSize(19);
    }

    @Test
    void should_accept_10_0() {
        assertThat(resolveDoubles(10, 0, goals(A, 10))).hasSize(10);
    }

    @Test
    void should_accept_tenth_goal_as_own_goal() {
        assertThat(resolveDoubles(10, 0, events(goals(A, 9), List.of(ownGoal(A, BOB, 0))))).hasSize(10);
    }

    @Test
    void should_accept_tenth_goal_without_scorer() {
        assertThat(resolveDoubles(0, 10, events(goals(B, 9), List.of(goal(B, null, 0))))).hasSize(10);
    }

    @Test
    void should_accept_equal_times() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 0,
                events(Collections.nCopies(9, goal(A, ALICE, 5000)), List.of(goal(A, ALICE, 5000))));

        assertThat(resolved).extracting(KickerLiveMatchEvent::getElapsedMs).containsOnly(5000);
    }

    @Test
    void should_accept_three_goals_without_scorer_at_time_zero() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 0, events(
                Collections.nCopies(3, goal(A, null, 0)), Collections.nCopies(7, goal(A, ALICE, 1000))));

        assertThat(resolved.subList(0, 3)).allSatisfy(event -> {
            assertThat(event.getPlayerId()).isNull();
            assertThat(event.getPosition()).isNull();
            assertThat(event.getElapsedMs()).isZero();
        });
    }

    @Test
    void should_accept_swap_before_first_goal_and_consecutive_swaps() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 0, events(
                List.of(swap(A, 0), swap(A, 0), swap(A, 0)), goals(A, 10)));

        assertThat(resolved).hasSize(13);
        assertThat(resolved.get(3).getPosition()).isEqualTo(DEFENDER);
    }

    @Test
    void should_resolve_position_before_and_after_a_swap() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 0, events(
                List.of(goal(A, ALICE, 0), goal(A, ADAM, 0), swap(A, 0), goal(A, ALICE, 0), goal(A, ADAM, 0)),
                Collections.nCopies(6, goal(A, null, 0))));

        assertThat(positions(resolved.subList(0, 5))).containsExactly(ATTACKER, DEFENDER, null, DEFENDER, ATTACKER);
    }

    @Test
    void should_not_change_the_other_team_when_a_team_swaps() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 2, events(
                List.of(swap(A, 0), goal(B, BOB, 0), goal(B, BEA, 0)), goals(A, 10)));

        assertThat(positions(resolved.subList(0, 3))).containsExactly(null, ATTACKER, DEFENDER);
    }

    @Test
    void should_resolve_own_goal_position_in_the_team_of_the_player() {
        List<KickerLiveMatchEvent> resolved = resolveDoubles(10, 0, events(
                List.of(ownGoal(A, BOB, 0), ownGoal(A, BEA, 0), swap(A, 0), ownGoal(A, BOB, 0),
                        swap(B, 0), ownGoal(A, BOB, 0)),
                goals(A, 6)));

        assertThat(positions(resolved.subList(0, 6)))
                .containsExactly(ATTACKER, DEFENDER, null, ATTACKER, null, DEFENDER);
    }

    @Test
    void should_resolve_no_position_in_singles() {
        List<KickerLiveMatchEvent> resolved = resolveSingles(null, null, 10, 0, events(
                List.of(ownGoal(A, BOB, 0)), goals(A, 9)));

        assertThat(resolved).hasSize(10).extracting(KickerLiveMatchEvent::getPosition).containsOnlyNulls();
        assertThat(resolved).extracting(KickerLiveMatchEvent::getPlayerId).startsWith(BOB, ALICE);
    }

    @Test
    void should_reject_starting_attacker_in_singles() {
        assertThatThrownBy(() -> resolveSingles(ALICE, null, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A 1v1 live match has no starting attacker");
        assertThatThrownBy(() -> resolveSingles(null, BOB, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A 1v1 live match has no starting attacker");
    }

    @Test
    void should_reject_missing_starting_attacker_in_doubles() {
        assertThatThrownBy(() -> resolveDoubles(ALICE, null, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A 2v2 live match needs a starting attacker in each team");
        assertThatThrownBy(() -> resolveDoubles(null, BOB, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A 2v2 live match needs a starting attacker in each team");
    }

    @Test
    void should_reject_starting_attacker_of_the_other_team() {
        assertThatThrownBy(() -> resolveDoubles(BOB, BEA, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A starting attacker must play in their team");
        assertThatThrownBy(() -> resolveDoubles(ALICE, ADAM, 10, 0, goals(A, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A starting attacker must play in their team");
    }

    @Test
    void should_reject_goal_after_the_tenth_goal() {
        assertRejected(10, 1, events(goals(A, 10), goals(B, 1)),
                "No event is allowed after the tenth goal of a team");
    }

    @Test
    void should_reject_swap_after_the_tenth_goal() {
        assertRejected(10, 0, events(goals(A, 10), List.of(swap(A, 0))),
                "No event is allowed after the tenth goal of a team");
    }

    @Test
    void should_reject_decreasing_times() {
        assertRejected(10, 0, events(List.of(goal(A, ALICE, 1000), goal(A, ALICE, 999)), goals(A, 8)),
                "Event times must not decrease");
    }

    @Test
    void should_reject_scorer_of_the_other_team() {
        assertRejected(10, 0, events(List.of(goal(A, BOB, 0)), goals(A, 9)),
                "A scorer must play in the team that gets the goal");
    }

    @Test
    void should_reject_own_goal_without_player() {
        assertRejected(10, 0, events(List.of(ownGoal(A, null, 0)), goals(A, 9)),
                "An own goal needs a player of the opposing team");
    }

    @Test
    void should_reject_own_goal_by_a_player_of_the_scoring_team() {
        assertRejected(10, 0, events(List.of(ownGoal(A, ALICE, 0)), goals(A, 9)),
                "An own goal needs a player of the opposing team");
    }

    @Test
    void should_reject_swap_in_singles() {
        assertThatThrownBy(() -> resolveSingles(null, null, 10, 0, events(List.of(swap(A, 0)), goals(A, 10))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A 1v1 live match has no position swap");
    }

    @Test
    void should_reject_swap_with_a_player() {
        KickerLiveMatchEventRequestDTO swap = swap(A, 0);
        KickerLiveMatchEventRequestDTO swapWithPlayer =
                new KickerLiveMatchEventRequestDTO(swap.type(), swap.team(), ALICE, swap.elapsedMs());

        assertRejected(10, 0, events(List.of(swapWithPlayer), goals(A, 10)),
                "A position swap must not name a player");
    }

    @Test
    void should_reject_match_without_tenth_goal() {
        assertRejected(9, 9, events(goals(A, 9), goals(B, 9)), "The last event must be the tenth goal of a team");
    }

    @Test
    void should_reject_score_off_by_one_goal() {
        assertRejected(10, 7, events(goals(B, 6), goals(A, 10)), "The score does not match the events");
    }

    @Test
    void should_reject_reversed_score() {
        assertRejected(6, 10, events(goals(B, 6), goals(A, 10)), "The score does not match the events");
    }

    private static void assertRejected(int scoreA, int scoreB, List<KickerLiveMatchEventRequestDTO> events,
                                       String message) {
        assertThatThrownBy(() -> resolveDoubles(scoreA, scoreB, events))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);
    }

    private static List<KickerLiveMatchEvent> resolveDoubles(int scoreA, int scoreB,
                                                             List<KickerLiveMatchEventRequestDTO> events) {
        return resolveDoubles(ALICE, BOB, scoreA, scoreB, events);
    }

    private static List<KickerLiveMatchEvent> resolveDoubles(UUID attackerA, UUID attackerB, int scoreA, int scoreB,
                                                             List<KickerLiveMatchEventRequestDTO> events) {
        KickerMatchRequestDTO match = request(ALICE, ADAM, BOB, BEA, scoreA, scoreB);
        return LiveMatchTimeline.resolveEvents(liveRequest(match, LIVE_ID, attackerA, attackerB, events));
    }

    private static List<KickerLiveMatchEvent> resolveSingles(UUID attackerA, UUID attackerB, int scoreA, int scoreB,
                                                             List<KickerLiveMatchEventRequestDTO> events) {
        KickerMatchRequestDTO match = singlesRequest(ALICE, BOB, scoreA, scoreB);
        return LiveMatchTimeline.resolveEvents(liveRequest(match, LIVE_ID, attackerA, attackerB, events));
    }

    // goals of Alice or Bob at the kick-off
    private static List<KickerLiveMatchEventRequestDTO> goals(KickerTeam team, int count) {
        return Collections.nCopies(count, goal(team, team == A ? ALICE : BOB, 0));
    }

    @SafeVarargs
    private static List<KickerLiveMatchEventRequestDTO> events(List<KickerLiveMatchEventRequestDTO>... parts) {
        List<KickerLiveMatchEventRequestDTO> events = new ArrayList<>();
        for (List<KickerLiveMatchEventRequestDTO> part : parts) {
            events.addAll(part);
        }
        return events;
    }

    private static List<KickerPosition> positions(List<KickerLiveMatchEvent> events) {
        return events.stream().map(KickerLiveMatchEvent::getPosition).toList();
    }
}
