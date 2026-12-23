package com.leogouchon.hubscore.kicker_match_service.entity;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatches.singlesMatch;
import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static com.leogouchon.hubscore.testutil.TestPlayers.bob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KickerLiveMatchesTests {
    private static final UUID LIVE_ID = UUID.randomUUID();
    private static final UUID ATTACKER = UUID.randomUUID();

    private final KickerMatches match =
            singlesMatch(UUID.randomUUID(), alice(UUID.randomUUID()), bob(UUID.randomUUID()), 10, 7);
    private final KickerLiveMatchEvent first = goal(KickerTeam.A, 1000);
    private final KickerLiveMatchEvent second = goal(KickerTeam.B, 2000);

    @Test
    void should_keep_events_in_order() {
        KickerLiveMatches liveMatch = new KickerLiveMatches(match, LIVE_ID, null, null, List.of(first, second));

        assertThat(liveMatch.getEvents()).containsExactly(first, second);
    }

    @Test
    void should_reject_live_match_without_match() {
        assertThatThrownBy(() -> new KickerLiveMatches(null, LIVE_ID, null, null, List.of(first)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Match is required");
    }

    @Test
    void should_reject_live_match_without_submission_id() {
        assertThatThrownBy(() -> new KickerLiveMatches(match, null, null, null, List.of(first)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Submission id is required");
    }

    @Test
    void should_reject_live_match_with_a_single_starting_attacker() {
        assertThatThrownBy(() -> new KickerLiveMatches(match, LIVE_ID, ATTACKER, null, List.of(first)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Both teams or none must have a starting attacker");
        assertThatThrownBy(() -> new KickerLiveMatches(match, LIVE_ID, null, ATTACKER, List.of(first)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Both teams or none must have a starting attacker");
    }

    @Test
    void should_reject_live_match_without_events() {
        assertThatThrownBy(() -> new KickerLiveMatches(match, LIVE_ID, null, null, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A live match must have at least one event");
        assertThatThrownBy(() -> new KickerLiveMatches(match, LIVE_ID, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A live match must have at least one event");
    }

    @Test
    void should_not_expose_modifiable_events() {
        List<KickerLiveMatchEvent> events =
                new KickerLiveMatches(match, LIVE_ID, null, null, List.of(first)).getEvents();

        assertThatThrownBy(() -> events.add(second)).isInstanceOf(UnsupportedOperationException.class);
    }

    private static KickerLiveMatchEvent goal(KickerTeam team, int elapsedMs) {
        return new KickerLiveMatchEvent(KickerLiveMatchEventType.GOAL, team, null, null, elapsedMs);
    }
}
