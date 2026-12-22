package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.historyRow;
import static org.assertj.core.api.Assertions.assertThat;

class PlayedMatchTests {
    private static final Instant PLAYED_AT = Instant.parse("2026-01-05T12:00:00Z");

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final UUID match = UUID.randomUUID();

    @Test
    void should_read_partner_opponents_and_win_when_player_is_in_winning_team_a() {
        PlayedMatch played = PlayedMatch.from(historyRow(b, match, PLAYED_AT, a, b, c, d, 10, 7, 1510));

        assertThat(played.matchId()).isEqualTo(match);
        assertThat(played.playedAt()).isEqualTo(PLAYED_AT);
        assertThat(played.ownScore()).isEqualTo(10);
        assertThat(played.opponentScore()).isEqualTo(7);
        assertThat(played.partnerId()).isEqualTo(a);
        assertThat(played.opponentIds()).containsExactly(c, d);
        assertThat(played.globalEloAfter()).isEqualTo(1510);
        assertThat(played.won()).isTrue();
    }

    @Test
    void should_read_scores_from_team_b_when_player_is_in_losing_team_b() {
        PlayedMatch played = PlayedMatch.from(historyRow(c, match, PLAYED_AT, a, b, c, d, 10, 7, 1490));

        assertThat(played.ownScore()).isEqualTo(7);
        assertThat(played.opponentScore()).isEqualTo(10);
        assertThat(played.partnerId()).isEqualTo(d);
        assertThat(played.opponentIds()).containsExactly(a, b);
        assertThat(played.won()).isFalse();
    }

    @Test
    void should_have_no_partner_and_one_opponent_when_match_is_singles() {
        PlayedMatch played = PlayedMatch.from(historyRow(a, match, PLAYED_AT, c, null, a, null, 6, 10, 1520));

        assertThat(played.partnerId()).isNull();
        assertThat(played.opponentIds()).containsExactly(c);
        assertThat(played.won()).isTrue();
    }
}
