package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static com.leogouchon.hubscore.testutil.TestPlayedMatches.playedMatch;
import static org.assertj.core.api.Assertions.assertThat;

class DistinctPartnersAchievementRuleTests {
    private static final UUID PLAYER = UUID.randomUUID();

    private final DistinctPartnersAchievementRule rule = new DistinctPartnersAchievementRule();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final UUID third = UUID.randomUUID();

    @Test
    void should_count_partner_once_whether_won_or_lost() {
        AchievementProgress progress = rule.measure(history(
                playedMatch(1, true, first, 1500),
                playedMatch(2, false, first, 1500),
                playedMatch(3, false, second, 1500),
                playedMatch(4, true, second, 1500),
                playedMatch(5, true, first, 1500)
        ));

        assertThat(progress.currentValue()).isEqualTo(2);
        assertThat(progress.steps()).extracting(AchievementStep::reachedAt).containsExactly(at(1), at(3));
        assertThat(progress.unlockedLevels(rule.thresholds())).isEmpty();
    }

    @Test
    void should_ignore_singles_matches() {
        AchievementProgress progress = rule.measure(history(
                playedMatch(1, true, first, 1500),
                playedMatch(2, true, null, 1500),
                playedMatch(3, false, second, 1500),
                playedMatch(4, true, null, 1500),
                playedMatch(5, false, third, 1500),
                playedMatch(6, true, null, 1500)
        ));

        assertThat(progress.currentValue()).isEqualTo(3);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(5)));
    }

    private static PlayerHistory history(PlayedMatch... matches) {
        return new PlayerHistory(PLAYER, List.of(matches), List.of());
    }
}
